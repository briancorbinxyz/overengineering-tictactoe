package org.xxdc.oss.example;

import static io.proptastic.Proptastic.domain;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static io.proptastic.Proptastic.lists;
import static io.proptastic.Proptastic.oneOf;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;

import io.proptastic.Domain;
import java.util.List;
import org.testng.annotations.Test;

/**
 * The native (Rust) board against the local (Java) one: the same moves from an empty board give
 * boards that answer every question alike, inside the board and outside it.
 */
public class NativeBoardPropertiesTest {

  private static final List<String> PLAYERS = List.of("X", "O");

  /**
   * Moves from an empty board: each pick chooses among the cells then empty, taken in turn by X and
   * O, for at most {@code moves} moves, stopping when play is over.
   */
  public record Play(int dimension, int chainLength, int moves, List<Integer> picks) {

    /** The boards after each move, local and native side by side. */
    Pair last() {
      GameBoard local = new GameBoardLocalImpl(dimension, chainLength);
      GameBoard nativeBoard = new GameBoardNativeImpl(dimension, chainLength);
      var state = new GameState(local, PLAYERS, 0);
      for (int pick : picks.subList(0, Math.min(moves, picks.size()))) {
        if (state.isTerminal()) {
          break;
        }
        List<Integer> empty = state.board().availableMoves();
        int move = empty.get(pick % empty.size());
        nativeBoard = nativeBoard.withMove(state.currentPlayer(), move);
        state = state.afterPlayerMoves(move);
      }
      return new Pair(state.board(), nativeBoard);
    }
  }

  record Pair(GameBoard local, GameBoard nativeBoard) {}

  static Domain<Play> plays() {
    return domain(
        source -> {
          int dimension = source.draw(integers().atLeast(3).atMost(5));
          int chainLength = source.draw(integers().atLeast(2).atMost(dimension));
          int cells = dimension * dimension;
          int moves = source.draw(integers().atLeast(0).atMost(cells));
          List<Integer> picks =
              source.draw(lists(integers().atLeast(0).atMost(cells - 1)).ofSize(cells));
          return new Play(dimension, chainLength, moves, picks);
        });
  }

  @Test
  public void nativeBoardsAnswerAsLocalOnesDo() {
    forAll(plays())
        // The native board's hasWinnableChain and chainLength were the interface's defaults
        .example(new Play(3, 3, 8, List.of(0, 0, 0, 1, 0, 0, 1, 0, 0)))
        .example(new Play(4, 2, 0, List.of(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)))
        .tries(200)
        .id("native-as-local")
        .check(
            play -> {
              Pair boards = play.last();
              GameBoard local = boards.local();
              GameBoard nativeBoard = boards.nativeBoard();
              assertEquals(nativeBoard.dimension(), local.dimension());
              assertEquals(nativeBoard.chainLength(), local.chainLength(), "chainLength");
              assertEquals(nativeBoard.content(), local.content(), "content");
              assertEquals(nativeBoard.availableMoves(), local.availableMoves());
              assertEquals(nativeBoard.hasMovesAvailable(), local.hasMovesAvailable());
              assertEquals(
                  nativeBoard.hasWinnableChain(), local.hasWinnableChain(), "hasWinnableChain");
              assertEquals(nativeBoard.asJsonString(), local.asJsonString(), "JSON");
              for (String player : PLAYERS) {
                assertEquals(nativeBoard.hasChain(player), local.hasChain(player), "hasChain");
              }
            });
  }

  /** Any cell, on the board or off it, is valid and held alike on both boards. */
  @Test
  public void anyCellIsAnsweredAlike() {
    // Cells on the board as often as off it, whatever the number of tries
    var cells =
        oneOf(
            integers().atLeast(0).atMost(24),
            integers().edges(-1, 9, 16, 25, Integer.MIN_VALUE, Integer.MAX_VALUE));
    forAll(plays(), cells)
        // The native board passed an off-board cell to Rust, whose panic aborts the JVM
        .example(new Play(3, 3, 0, List.of(0, 0, 0, 0, 0, 0, 0, 0, 0)), -1)
        .example(new Play(3, 3, 9, List.of(0, 0, 0, 0, 0, 0, 0, 0, 0)), 0)
        .tries(300)
        .id("native-any-cell")
        .check(
            (play, cell) -> {
              Pair boards = play.last();
              assertEquals(
                  boards.nativeBoard().isValidMove(cell), boards.local().isValidMove(cell));
              for (String player : PLAYERS) {
                assertEquals(
                    boards.nativeBoard().hasPlayer(player, cell),
                    boards.local().hasPlayer(player, cell),
                    "hasPlayer " + player + " at " + cell);
              }
            });
  }

  /** A taken cell can't be taken again, however many moves the board has had. */
  @Test
  public void aTakenCellCannotBeTakenAgain() {
    forAll(plays(), integers().atLeast(0).atMost(24))
        // A board the native withMove returned took any cell, taken or not
        .example(new Play(3, 2, 1, List.of(0, 0, 0, 0, 0, 0, 0, 0, 0)), 0)
        .tries(300)
        .id("native-no-overwrite")
        .check(
            (play, pick) -> {
              Pair boards = play.last();
              List<Integer> taken =
                  java.util.stream.IntStream.range(0, boards.local().content().length)
                      .filter(i -> boards.local().content()[i] != null)
                      .boxed()
                      .toList();
              io.proptastic.Proptastic.assume(!taken.isEmpty());
              int cell = taken.get(pick % taken.size());
              assertThrows(InvalidMoveException.class, () -> boards.local().withMove("O", cell));
              assertThrows(
                  InvalidMoveException.class, () -> boards.nativeBoard().withMove("O", cell));
            });
  }
}
