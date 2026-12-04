package org.xxdc.oss.example.transport.tcp;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

import java.io.IOException;
import java.net.Socket;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.testng.annotations.Test;
import org.xxdc.oss.example.BotPlayer;
import org.xxdc.oss.example.GameBoard;
import org.xxdc.oss.example.GameState;
import org.xxdc.oss.example.transport.MessageHandler;
import org.xxdc.oss.example.transport.TransportConfiguration;
import org.xxdc.oss.example.transport.TransportException;

/** The TCP transport's two ends over a scripted message handler, failures included. */
public class TransportErrorsTest {

  /** A handler that answers from a script and records what is sent; it can fail on demand. */
  static final class Scripted implements MessageHandler {
    final ArrayDeque<String> answers = new ArrayDeque<>();
    final List<String> sent = new ArrayList<>();
    boolean failing;
    boolean closed;

    Scripted(String... answers) {
      this.answers.addAll(List.of(answers));
    }

    @Override
    public void init() throws IOException {
      if (failing) throw new IOException("init failed");
    }

    @Override
    public void sendMessage(String message) throws IOException {
      if (failing) throw new IOException("send failed");
      sent.add(message);
    }

    @Override
    public String receiveMessage() throws IOException {
      if (failing) throw new IOException("receive failed");
      return answers.poll();
    }

    @Override
    public void close() {
      closed = true;
    }
  }

  private static final GameState STATE =
      new GameState(GameBoard.withDimension(3), List.of("X", "O"), 0);

  @Test
  public void theServerEndSendsAndReceives() throws Exception {
    var handler = new Scripted("4");
    var server = new TcpTransportServer(new Socket(), handler);
    server.initialize(new TransportConfiguration("X"));
    server.send(STATE);
    assertEquals(server.accept(), 4);
    server.close();
    assertEquals(handler.sent.getFirst(), TcpProtocol.startMessage("X"));
    assertEquals(handler.sent.getLast(), TcpProtocol.EXIT_CODE);
    assertTrue(handler.closed);
  }

  @Test
  public void theServerEndTurnsIoFailuresIntoTransportExceptions() throws Exception {
    var handler = new Scripted();
    handler.failing = true;
    var server = new TcpTransportServer(new Socket(), handler);
    assertThrows(
        TransportException.class, () -> server.initialize(new TransportConfiguration("X")));
    assertThrows(TransportException.class, () -> server.send(STATE));
    assertThrows(TransportException.class, server::accept);
  }

  @Test
  public void aClosedSocketIsNotWrittenTo() throws Exception {
    var socket = new Socket();
    socket.close();
    var handler = new Scripted();
    new TcpTransportServer(socket, handler).close();
    assertTrue(handler.sent.isEmpty());
  }

  @Test
  public void theClientPlaysUntilTheExitCode() {
    var handler =
        new Scripted(
            TcpProtocol.startMessage("X"),
            TcpProtocol.nextMoveMessage(STATE),
            TcpProtocol.EXIT_CODE);
    new TcpTransportClient<>(handler, new BotPlayer()).run();
    assertEquals(handler.sent.size(), 1, "one move sent");
  }

  @Test
  public void theClientStopsWhenTheServerHangsUp() {
    var handler = new Scripted(TcpProtocol.startMessage("O"));
    new TcpTransportClient<>(handler, new BotPlayer()).run();
    assertTrue(handler.sent.isEmpty());
  }

  @Test
  public void theClientRefusesMessagesItCannotRead() throws Exception {
    assertThrows(
        TransportException.class,
        () -> new TcpTransportClient<>(new Scripted("hello"), new BotPlayer()).run());
    assertThrows(
        TransportException.class,
        () ->
            new TcpTransportClient<>(
                    new Scripted(TcpProtocol.startMessage("X"), "not a move"), new BotPlayer())
                .run());
    var failing = new Scripted(TcpProtocol.startMessage("X"));
    var client = new TcpTransportClient<>(failing, new BotPlayer());
    failing.failing = true;
    assertThrows(TransportException.class, client::run);
    client.close();
    assertTrue(failing.closed);
    var refusing = new Scripted();
    refusing.failing = true;
    assertThrows(
        TransportException.class, () -> new TcpTransportClient<>(refusing, new BotPlayer()));
  }
}
