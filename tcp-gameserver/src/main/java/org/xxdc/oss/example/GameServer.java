package org.xxdc.oss.example;

import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.LongAccumulator;
import java.util.concurrent.atomic.LongAdder;
import org.xxdc.oss.example.transport.tcp.TcpTransportServer;

/**
 * The `GameServer` class is responsible for managing the game server that hosts the tic-tac-toe
 * game. It listens for incoming connections, creates game sessions, and tracks various game
 * statistics.
 */
public class GameServer {

  private static final Logger log = System.getLogger(GameServer.class.getName());

  private static final int CONNECTION_TIMEOUT = 30000;

  private final LongAdder concurrentGames = new LongAdder();

  private final LongAccumulator maxConcurrentGames = new LongAccumulator(Long::max, 0);

  private final LongAccumulator totalGames = new LongAccumulator(Long::sum, 0);

  /**
   * The `main` method is the entry point for the GameServer application. It creates a new
   * `GameServer` instance, sets up a `ServerSocket` to listen for incoming connections, and starts
   * the `listenForPlayers` method to handle incoming players and start new games.
   *
   * <p>The method first creates a `ServerSocket` on the specified port (or 9090 if no port is
   * provided) with a backlog of 10,000 connections. It then creates a new `ExecutorService` using
   * the `newVirtualThreadExecutor` method to handle the asynchronous game sessions.
   *
   * <p>The `listenForPlayers` method is called to start the server and listen for incoming player
   * connections. If any exceptions occur during the server's operation, the `handleException`
   * method is called to log the error.
   *
   * <p>Finally, the method logs the total number of games played and the maximum number of
   * concurrent games before the server shuts down.
   *
   * @param args the command-line arguments passed to the application
   * @throws Exception if there is an error starting the server
   */
  public static void main(String[] args) throws Exception {
    run(args.length > 0 ? Integer.parseInt(args[0]) : 9090, CONNECTION_TIMEOUT);
  }

  /**
   * Serves games on the port until no player connects within the timeout.
   *
   * @param port the port to listen on, or 0 for one the system picks
   * @param timeoutMillis how long to wait for a player before shutting down
   * @return the server, with its statistics
   */
  static GameServer run(int port, int timeoutMillis) {
    GameServer server = new GameServer();
    try (ServerSocket serverSocket = new ServerSocket(port, 10000);
        ExecutorService executor = newVirtualThreadExecutor(); ) {
      serverSocket.setSoTimeout(timeoutMillis);
      log.log(Level.INFO, "Starting tic-tac-toe game server at {0}", serverSocket);
      server.serve(serverSocket, executor, Long.MAX_VALUE);
    } catch (Exception e) {
      handleException(e);
    } finally {
      log.log(Level.INFO, "Server shutting down...");
      log.log(Level.INFO, "Total games played: {0}", server.totalGames());
      log.log(Level.INFO, "Maximum number of concurrent games: {0}", server.maxConcurrentGames());
    }
    return server;
  }

  /**
   * Pairs the players who connect to the socket into games, played on the executor, until {@code
   * games} games have started; then waits for them to end.
   *
   * @param serverSocket where players connect
   * @param executor where the games are played
   * @param games how many games to start
   * @return the games, each ended
   * @throws IOException if accepting a player fails
   */
  public List<Game> serve(ServerSocket serverSocket, ExecutorService executor, long games)
      throws IOException {
    var started = new ArrayList<CompletableFuture<Game>>();
    for (long i = 0; i < games; i++) {
      started.add(nextGame(serverSocket, executor));
    }
    return started.stream().map(CompletableFuture::join).toList();
  }

  /** The total number of games started. */
  public long totalGames() {
    return totalGames.get();
  }

  /** The most games played at once. */
  public long maxConcurrentGames() {
    return maxConcurrentGames.get();
  }

  /** The exception at the bottom of a chain of causes. */
  static Throwable rootCause(Throwable e) {
    Throwable cause = e;
    while (cause.getCause() != null) {
      cause = cause.getCause();
    }
    return cause;
  }

  private static ExecutorService newVirtualThreadExecutor() {
    var threadFactory = Thread.ofVirtual().name("ttt-virtual-", 1).factory();
    ExecutorService executor = Executors.newThreadPerTaskExecutor(threadFactory);
    return executor;
  }

  static void handleException(Exception e) {
    switch (rootCause(e)) {
      case SocketTimeoutException se ->
          log.log(Level.INFO, "Server connection timed out after {0}ms.", CONNECTION_TIMEOUT);
      default -> log.log(Level.ERROR, "Unexpected exception: {0}", e.getMessage(), e);
    }
  }

  private CompletableFuture<Game> nextGame(ServerSocket serverSocket, ExecutorService executor)
      throws IOException {
    log.log(Level.INFO, "Waiting for players to connect...");
    Socket clientSocket1 = serverSocket.accept();
    Socket clientSocket2 = serverSocket.accept();
    // run game asynchronously
    return CompletableFuture.supplyAsync(
        () -> {
          try (var playerX = new PlayerNode.Remote("X", new TcpTransportServer(clientSocket1));
              var playerO = new PlayerNode.Remote("O", new TcpTransportServer(clientSocket2))) {
            log.log(
                Level.INFO,
                "{0} concurrent games in progress.",
                updateStatsAndGetConcurrentGames());
            Game game = new Game(3, false, playerX, playerO);
            game.play();
            return game;
          } catch (Exception e) {
            throw new CompletionException(e);
          } finally {
            concurrentGames.decrement();
          }
        },
        executor);
  }

  private long updateStatsAndGetConcurrentGames() {
    concurrentGames.increment();
    totalGames.accumulate(1);
    long currentConcurrentGames = concurrentGames.longValue();
    maxConcurrentGames.accumulate(currentConcurrentGames);
    return currentConcurrentGames;
  }
}
