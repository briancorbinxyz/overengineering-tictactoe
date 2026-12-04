package org.xxdc.oss.example.transport.tcp;

import static io.proptastic.Proptastic.domain;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static io.proptastic.Proptastic.lists;
import static io.proptastic.Proptastic.sets;
import static io.proptastic.Proptastic.strings;
import static io.proptastic.bounds.Bounds.atLeast;
import static io.proptastic.bounds.Bounds.atMost;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

import io.proptastic.Domain;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.testng.annotations.Test;
import org.xxdc.oss.example.GameBoard;
import org.xxdc.oss.example.GameState;

/**
 * What the server writes, the client reads back: player markers of any text, whose turn it is, the
 * board's size, chain length and cells. (The last move isn't sent; the client doesn't need it.)
 */
public class TcpProtocolPropertiesTest {

  /** A state of two to four players with any markers, a few moves into a game. */
  public record Sent(List<String> markers, int dimension, int chainLength, List<Integer> picks) {
    GameState state() {
      GameBoard board = GameBoard.withDimension(dimension, chainLength);
      var state = new GameState(board, markers, 0);
      for (int pick : picks) {
        List<Integer> moves = state.board().availableMoves();
        if (moves.isEmpty()) {
          break;
        }
        state = state.afterPlayerMoves(moves.get(pick % moves.size()));
      }
      return state;
    }
  }

  static Domain<Sent> sent() {
    return domain(
        source -> {
          List<String> markers =
              new ArrayList<>(
                  source.draw(sets(strings().nonEmpty()).ofSize(atLeast(2), atMost(4))));
          int dimension = source.draw(integers().atLeast(2).atMost(5));
          int chainLength = source.draw(integers().atLeast(2).atMost(dimension));
          List<Integer> picks =
              source.draw(lists(integers().atLeast(0).atMost(24)).ofSize(atMost(6)));
          return new Sent(markers, dimension, chainLength, picks);
        });
  }

  @Test
  public void aNextMoveMessageRoundTrips() {
    forAll(sent())
        .tries(300)
        .id("protocol-next-move-round-trip")
        .check(
            sent -> {
              GameState state = sent.state();
              String message =
                  String.format(TcpProtocol.NEXT_MOVE_JSON_FORMAT, state.asJsonString());
              GameState read = TcpProtocol.fromNextMoveState(message).orElseThrow();
              assertEquals(read.playerMarkers(), state.playerMarkers(), "markers");
              assertEquals(read.currentPlayerIndex(), state.currentPlayerIndex(), "whose turn");
              assertEquals(read.board().dimension(), state.board().dimension());
              assertEquals(read.board().chainLength(), state.board().chainLength());
              assertEquals(
                  Arrays.asList(read.board().content()), Arrays.asList(state.board().content()));
            });
  }

  @Test
  public void aStartMessageRoundTrips() {
    forAll(strings().nonEmpty())
        .tries(300)
        .id("protocol-start-round-trip")
        .check(
            marker -> {
              String message = String.format(TcpProtocol.GAME_STARTED_JSON_FORMAT, marker);
              assertEquals(TcpProtocol.fromGameStartedState(message).orElseThrow(), marker);
            });
  }

  /** Text from the wire is read or refused, never thrown on. */
  @Test
  public void anyTextIsReadOrRefused() {
    forAll(strings())
        .tries(500)
        .id("protocol-any-text")
        .check(
            text -> {
              assertTrue(TcpProtocol.fromNextMoveState(text) != null);
              assertTrue(TcpProtocol.fromGameStartedState(text) != null);
            });
  }
}
