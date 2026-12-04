package org.xxdc.oss.example.transport.tcp;

import static org.testng.Assert.assertTrue;

import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.testng.annotations.Ignore;
import org.testng.annotations.Test;
import org.xxdc.oss.example.BotPlayer;
import org.xxdc.oss.example.Game;
import org.xxdc.oss.example.HumanPlayer;
import org.xxdc.oss.example.Player;
import org.xxdc.oss.example.PlayerNode;

public class TcpTransportTest {

  private static final Logger log = System.getLogger(TcpTransportTest.class.getName());

  @Test(timeOut = 30000)
  public void testCanCreateClientServerBotGame() throws Exception {
    createClientServerGame(BotPlayer::new, BotPlayer::new);
  }

  @Test(timeOut = 30000)
  public void testCanPlayThreeInARowOnFiveByFiveOverTcp() throws Exception {
    createClientServerGame(BotPlayer::new, BotPlayer::new, 5, 3);
  }

  @Ignore("This is a manual test that needs to be run manually")
  public void testCanCreateClientServerHumanBotGame() throws Exception {
    createClientServerGame(HumanPlayer::new, BotPlayer::new);
  }

  /**
   * Plays one game over TCP between two clients and checks it ran to the end on both sides. The
   * server socket is bound (on a port the system picks) before either client starts, so a client
   * can always connect, and any failure on the server or in a client fails the test.
   */
  private void createClientServerGame(Supplier<Player> p1Supplier, Supplier<Player> p2Supplier)
      throws Exception {
    createClientServerGame(p1Supplier, p2Supplier, 3, 3);
  }

  private void createClientServerGame(
      Supplier<Player> p1Supplier, Supplier<Player> p2Supplier, int dimension, int chainLength)
      throws Exception {
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        var serverSocket = new ServerSocket(0, 2, InetAddress.getLoopbackAddress())) {
      int port = serverSocket.getLocalPort();
      log.log(Level.INFO, "[Server] Game Server started. Listening on port {0,number,#}.", port);

      var client1 = startClientAsync(port, p1Supplier, executor);
      // The accepted sockets close if the server side fails, so the clients stop waiting and the
      // server's exception fails the test rather than the timeout.
      try (var client1Socket = serverSocket.accept()) {
        var client2 = startClientAsync(port, p2Supplier, executor);
        try (var client2Socket = serverSocket.accept();
            var game = createSecureGame(client1Socket, client2Socket, dimension, chainLength)) {
          log.log(Level.INFO, "[Server] Game started.");
          game.play();
          log.log(Level.INFO, "[Server] Game complete.");
          assertTrue(game.history().getLast().isTerminal(), "the game should play to the end");
        }
        // A client that failed (connecting, negotiating keys, or on a message it couldn't read)
        // fails the test here, with its exception as the cause.
        client2.get(10, TimeUnit.SECONDS);
      }
      client1.get(10, TimeUnit.SECONDS);
    }
  }

  private Game createSecureGame(
      Socket client1Socket, Socket client2Socket, int dimension, int chainLength) {
    log.log(
        Level.INFO,
        "[Server] Clients [{0,number,#}, {1,number,#}] connected. Game ready to start.",
        client1Socket.getPort(),
        client2Socket.getPort());
    return new Game(
        dimension,
        chainLength,
        false,
        new PlayerNode.Remote("X", new TcpTransportServer(client1Socket)),
        new PlayerNode.Remote("O", new TcpTransportServer(client2Socket)));
  }

  private static CompletableFuture<Void> startClientAsync(
      int port, Supplier<Player> player, ExecutorService executor) {
    return CompletableFuture.runAsync(
        () -> {
          try (var socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            log.log(
                Level.INFO,
                "[Client] Client connected to server on port {0,number,#} using local port"
                    + " {1,number,#}",
                port,
                socket.getLocalPort());
            var client = TcpTransports.newTcpTransportClient(player.get(), socket);
            client.run();
          } catch (IOException e) {
            throw new RuntimeException("Error connecting to server on port " + port, e);
          }
        },
        executor);
  }
}
