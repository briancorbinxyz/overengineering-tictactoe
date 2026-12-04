package org.xxdc.oss.example.transport.tcp;

import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.spec;

import io.proptastic.Spec;
import io.proptastic.StepBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.testng.annotations.Test;
import org.xxdc.oss.example.BotPlayer;
import org.xxdc.oss.example.GameBoard;
import org.xxdc.oss.example.GameState;
import org.xxdc.oss.example.transport.MessageHandler;
import org.xxdc.oss.example.transport.TransportException;

/**
 * The game client's session follows its TLA+ spec (tcp-gameserver/models/tla/Session.tla): each
 * step is a message the server sends the client, and after each, the client's phase and the moves
 * it has answered must be a state the spec allows from the one before.
 */
public class SessionSpecTest {

  /** Spec Session's actions, each a message the server sends: named for the action. */
  @StepBuilder
  interface Session {
    void start();

    void nextMove();

    void exit();

    void garbage();

    void hangUp();
  }

  /**
   * A TcpTransportClient running on its own thread, over a handler the test feeds one message at a
   * time; each step waits until the client has taken the message and either waits for the next or
   * has stopped.
   */
  static final class Client implements Session, MessageHandler {
    private final LinkedBlockingQueue<Optional<String>> inbox = new LinkedBlockingQueue<>();
    private final Thread thread;

    /**
     * How many messages the client had taken when it began waiting for the next; -1 while not
     * waiting.
     */
    private volatile int waitingAfter = -1;

    private volatile int received;
    private volatile int moves;
    private volatile Throwable stopped;
    private volatile boolean finished;

    Client() {
      thread =
          Thread.ofVirtual()
              .start(
                  () -> {
                    try {
                      new TcpTransportClient<>(this, new BotPlayer()).run();
                    } catch (Throwable e) {
                      stopped = e;
                    } finally {
                      finished = true;
                    }
                  });
      settle(0);
    }

    @Override
    public void init() {}

    @Override
    public void sendMessage(String message) {
      moves++;
    }

    @Override
    public String receiveMessage() throws java.io.IOException {
      waitingAfter = received;
      try {
        Optional<String> message = inbox.take();
        waitingAfter = -1;
        received++;
        return message.orElse(null);
      } catch (InterruptedException e) {
        throw new java.io.InterruptedIOException();
      }
    }

    @Override
    public void close() {}

    private void send(Optional<String> message) {
      int before = received;
      inbox.add(message);
      settle(before + 1);
    }

    /** Waits until the client has taken every message sent and waits again, or has stopped. */
    private void settle(int taken) {
      long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
      // One read of waitingAfter, so the client can't be seen half way from one wait to the next
      while (!(finished || waitingAfter >= taken)) {
        if (System.nanoTime() > until) {
          throw new AssertionError("the client neither waited nor stopped");
        }
        Thread.onSpinWait();
      }
    }

    @Override
    public void start() {
      send(Optional.of(TcpProtocol.startMessage("X")));
    }

    @Override
    public void nextMove() {
      var state = new GameState(GameBoard.withDimension(3), List.of("X", "O"), 0);
      send(Optional.of(TcpProtocol.nextMoveMessage(state)));
    }

    @Override
    public void exit() {
      send(Optional.of(TcpProtocol.EXIT_CODE));
    }

    @Override
    public void garbage() {
      send(Optional.of("not a message"));
    }

    @Override
    public void hangUp() {
      send(Optional.empty());
    }

    /** The phase, as the spec names it, from what the client did. */
    String phase() {
      if (finished) {
        if (stopped == null) {
          return "done";
        }
        // A refusal is a TransportException; anything else is a state the spec doesn't have
        return stopped instanceof TransportException
            ? "failed"
            : "crashed: " + stopped.getClass().getSimpleName();
      }
      return received == 0 ? "connected" : "playing";
    }

    boolean live() {
      return !finished;
    }

    @Override
    public String toString() {
      return "phase " + phase() + ", moves " + moves;
    }
  }

  /** Spec Session, as TLC checked it with at most three moves: the client named as it names it. */
  static Spec<Client> session() {
    return spec(
        "Session",
        client -> Map.of("phase", client.phase(), "moves", client.moves),
        client -> client.moves <= 3);
  }

  @Test
  public void theClientFollowsTheSessionSpec() {
    var steps =
        SessionSteps.steps(Client::new)
            .start()
            .when(Client::live)
            .nextMove()
            .when(Client::live)
            .exit()
            .when(Client::live)
            .garbage()
            .when(Client::live)
            .hangUp()
            .when(Client::live);
    forAll(steps)
        // A hang-up before the start message threw NullPointerException
        .example(SessionStep.hangUp())
        // Every action comes up in every run, however few tries a profile gives (pr: 10)
        .example(SessionStep.start(), SessionStep.nextMove(), SessionStep.exit())
        .example(SessionStep.start(), SessionStep.garbage())
        .example(SessionStep.start(), SessionStep.hangUp())
        .id("session-spec")
        .follows(session());
  }
}
