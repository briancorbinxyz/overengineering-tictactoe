package org.xxdc.oss.example;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.testng.annotations.Test;
import org.xxdc.oss.example.transport.tcp.TcpTransports;

public class GameServerTest {

  /** The server pairs the players who connect into games, and plays each to the end. */
  @Test(timeOut = 60000)
  public void theServerPlaysEveryPairToTheEnd() throws Exception {
    int games = 3;
    var server = new GameServer();
    try (var executor = Executors.newVirtualThreadPerTaskExecutor();
        var serverSocket = new ServerSocket(0, 10, InetAddress.getLoopbackAddress())) {
      var played =
          CompletableFuture.supplyAsync(() -> serve(server, serverSocket, executor, games));
      var clients = new ArrayList<CompletableFuture<Void>>();
      for (int i = 0; i < 2 * games; i++) {
        clients.add(
            CompletableFuture.runAsync(
                () -> {
                  try (var socket =
                      new Socket(InetAddress.getLoopbackAddress(), serverSocket.getLocalPort())) {
                    TcpTransports.newTcpTransportClient(new BotPlayer(), socket).run();
                  } catch (IOException e) {
                    throw new RuntimeException(e);
                  }
                },
                executor));
      }
      var ended = played.get(50, TimeUnit.SECONDS);
      for (var client : clients) {
        client.get(10, TimeUnit.SECONDS);
      }
      assertEquals(ended.size(), games);
      for (Game game : ended) {
        assertTrue(game.history().getLast().isTerminal(), "each game is played to the end");
      }
      assertEquals(server.totalGames(), games);
      assertTrue(server.maxConcurrentGames() >= 1);
    }
  }

  private static java.util.List<Game> serve(
      GameServer server,
      ServerSocket socket,
      java.util.concurrent.ExecutorService executor,
      int n) {
    try {
      return server.serve(socket, executor, n);
    } catch (IOException e) {
      throw new RuntimeException(e);
    }
  }

  @Test
  public void theRootCauseIsAtTheBottomOfTheChain() {
    var timeout = new SocketTimeoutException("accept timed out");
    var wrapped = new RuntimeException(new IllegalStateException(timeout));
    assertSame(GameServer.rootCause(wrapped), timeout);
    assertSame(GameServer.rootCause(timeout), timeout);
    // logs, rather than throws, either kind
    GameServer.handleException(wrapped);
    GameServer.handleException(new IllegalStateException("other"));
  }

  /** With no player within its accept timeout, the server shuts down, having played nothing. */
  @Test(timeOut = 30000)
  public void theServerStopsWhenNoOneConnects() {
    var server = GameServer.run(0, 50);
    assertEquals(server.totalGames(), 0);
  }
}
