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
        // A line terminator in a marker stopped the old regular expression matching at all
        .example(new Sent(List.of("a", "\u0085"), 2, 2, List.of()))
        .tries(300)
        .id("protocol-next-move-round-trip")
        .check(
            sent -> {
              GameState state = sent.state();
              String message = TcpProtocol.nextMoveMessage(state);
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
        // A quote ended the old unescaped marker early
        .example("a\"")
        .tries(300)
        .id("protocol-start-round-trip")
        .check(
            marker -> {
              String message = TcpProtocol.startMessage(marker);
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

  /** A real message with one character changed is read or refused, never thrown on. */
  @Test
  public void aDamagedMessageIsReadOrRefused() {
    forAll(sent(), integers().atLeast(0).atMost(400), strings().ofLength(1))
        .tries(500)
        .id("protocol-damaged-message")
        .check(
            (sent, at, replacement) -> {
              String message = TcpProtocol.nextMoveMessage(sent.state());
              int i = at % message.length();
              String damaged = message.substring(0, i) + replacement + message.substring(i + 1);
              assertTrue(TcpProtocol.fromNextMoveState(damaged) != null);
            });
  }
}
