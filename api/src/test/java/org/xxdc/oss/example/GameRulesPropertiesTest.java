package org.xxdc.oss.example;

import static io.proptastic.Proptastic.any;
import static io.proptastic.Proptastic.classify;
import static io.proptastic.Proptastic.domain;
import static io.proptastic.Proptastic.elements;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static io.proptastic.Proptastic.lists;
import static io.proptastic.Proptastic.require;
import static io.proptastic.Proptastic.target;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNotEquals;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

import io.proptastic.Domain;
import io.proptastic.Source;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.testng.annotations.Test;
import org.xxdc.oss.example.Boards.Rules;
import org.xxdc.oss.example.Boards.Symmetry;

/**
 * The game's rules as properties. On 3×3, three in a row, they are checked over every state two
 * players can reach; on boards up to 5×5 with any chain length, over states reached by random legal
 * play. Each is checked against {@link Rules}, the rules written the plainest way.
 */
public class GameRulesPropertiesTest {

  /** Every reachable 3×3 state, written in a pin as {@code Boards.state(3, "X_O______")}. */
  private static final Domain<GameState> REACHABLE =
      elements(Boards.REACHABLE_3X3).writtenAs(Boards::source);

  @Test
  public void everyReachableStateIsCounted() {
    // The known count of legal tic-tac-toe positions, the empty board among them
    assertEquals(Boards.REACHABLE_3X3.size(), 5478);
  }

  @Test
  public void reachableStatesFollowTheRules() {
    forAll(REACHABLE)
        .exhaustively()
        .id("rules-3x3-reachable")
        .check(GameRulesPropertiesTest::followsTheRules);
  }

  @Test
  public void aMoveIsValidExactlyWhenItIsAnEmptyCell() {
    forAll(REACHABLE, integers().atLeast(-2).atMost(10))
        .exhaustively()
        .id("valid-move-3x3")
        .check(
            (state, cell) -> {
              boolean empty = cell >= 0 && cell < 9 && state.board().content()[cell] == null;
              assertEquals(state.board().isValidMove(cell), empty);
              assertEquals(state.board().availableMoves().contains(cell), empty);
              for (String player : Boards.PLAYERS) {
                boolean holds =
                    cell >= 0 && cell < 9 && player.equals(state.board().content()[cell]);
                assertEquals(state.board().hasPlayer(player, cell), holds, "hasPlayer " + player);
              }
              if (!empty) {
                assertThrows(InvalidMoveException.class, () -> state.board().withMove("X", cell));
              }
            });
  }

  /**
   * The last player is whoever made the last move; a state with no last move recorded (the empty
   * board, or a board rebuilt from its cells) has none.
   */
  @Test
  public void theLastPlayerIsWhoeverMovedLast() {
    forAll(REACHABLE)
        .exhaustively()
        .id("last-player-3x3")
        .check(
            state -> {
              if (state.lastMove() < 0) {
                assertThrows(GameServiceException.class, state::lastPlayer);
              } else {
                assertEquals(state.lastPlayer(), state.board().content()[state.lastMove()]);
              }
              GameState rebuilt = Boards.state(Boards.cells(state.board()));
              assertThrows(GameServiceException.class, rebuilt::lastPlayer);
            });
  }

  @Test
  public void symmetricBoardsAgree() {
    forAll(REACHABLE, any(Symmetry.class))
        .exhaustively()
        .id("symmetry-3x3")
        .check(
            (state, symmetry) -> assertSameOutcome(state.board(), symmetry.apply(state.board())));
  }

  @Test
  public void aMoveChangesOnlyItsOwnCell() {
    forAll(PLACEMENTS)
        .exhaustively()
        .id("move-purity-3x3")
        .check(placement -> assertMoveChangesOnlyItsCell(placement.state(), placement.move()));
  }

  /** A state and one of its legal moves. */
  public record Placement(GameState state, int move) {}

  private static final Domain<Placement> PLACEMENTS =
      elements(
              Boards.REACHABLE_3X3.stream()
                  .filter(s -> !s.isTerminal())
                  .flatMap(s -> s.board().availableMoves().stream().map(m -> new Placement(s, m)))
                  .toList())
          .writtenAs(p -> "new Placement(" + Boards.source(p.state()) + ", " + p.move() + ")");

  // Boards up to 5×5, any chain length, reached by random legal play.

  /**
   * A game played from an empty board for at most {@code moves} moves: each pick chooses among the
   * moves then available (pick modulo their number), until the moves or picks run out or play is
   * over.
   */
  public record Play(int dimension, int chainLength, int moves, List<Integer> picks) {

    public List<GameState> states() {
      var states = new ArrayList<GameState>();
      var state = new GameState(GameBoard.withDimension(dimension, chainLength), Boards.PLAYERS, 0);
      states.add(state);
      for (int pick : picks.subList(0, Math.min(moves, picks.size()))) {
        if (state.isTerminal()) {
          break;
        }
        List<Integer> moves = state.board().availableMoves();
        state = state.afterPlayerMoves(moves.get(pick % moves.size()));
        states.add(state);
      }
      return states;
    }

    public GameState last() {
      return states().getLast();
    }
  }

  /** Games on boards of the given dimensions, any chain length from 2 to the dimension. */
  static Domain<Play> plays(int fewest, int most) {
    return domain(
        source -> {
          int dimension = source.draw(integers().atLeast(fewest).atMost(most));
          int chainLength = source.draw(integers().atLeast(2).atMost(dimension));
          return play(source, dimension, chainLength);
        });
  }

  /** Up to a whole game's moves, and a pick for every cell. */
  private static Play play(Source source, int dimension, int chainLength) {
    int cells = dimension * dimension;
    int moves = source.draw(integers().atLeast(0).atMost(cells));
    List<Integer> picks = source.draw(lists(integers().atLeast(0).atMost(cells - 1)).ofSize(cells));
    return new Play(dimension, chainLength, moves, picks);
  }

  private static String outcome(GameState state) {
    if (Rules.hasChain(state.board(), "X")) {
      return "X wins";
    }
    if (Rules.hasChain(state.board(), "O")) {
      return "O wins";
    }
    return Rules.isTerminal(state.board(), Boards.PLAYERS) ? "draw" : "in play";
  }

  @Test
  public void playedStatesFollowTheRules() {
    forAll(plays(3, 5))
        .tries(300)
        .id("rules-played")
        .check(
            play -> {
              GameState state = play.last();
              String outcome = outcome(state);
              classify(true, outcome + " on " + play.dimension() + "x" + play.dimension());
              require(5, outcome.equals("X wins"), "X wins");
              require(5, outcome.equals("O wins"), "O wins");
              require(1, outcome.equals("draw"), "draw");
              require(5, outcome.equals("in play"), "in play");
              followsTheRules(state);
            });
  }

  @Test
  public void playedBoardsAgreeWithTheirSymmetries() {
    forAll(plays(3, 5), any(Symmetry.class))
        .tries(300)
        .id("symmetry-played")
        .check(
            (play, symmetry) ->
                assertSameOutcome(play.last().board(), symmetry.apply(play.last().board())));
  }

  @Test
  public void playedMovesChangeOnlyTheirOwnCell() {
    forAll(plays(3, 5))
        .tries(200)
        .id("move-purity-played")
        .check(
            play -> {
              List<GameState> states = play.states();
              for (int i = 1; i < states.size(); i++) {
                assertMoveChangesOnlyItsCell(states.get(i - 1), states.get(i).lastMove());
              }
            });
  }

  /**
   * On 4×4 and 5×5 boards where a chain must span the board, random play rarely makes one: the
   * tries climb toward longer runs, so the chain checks meet full rows, columns and diagonals.
   */
  @Test
  public void fullLengthChainsOnLargeBoards() {
    forAll(fullLength(4, 5))
        .tries(400)
        .id("full-length-chains")
        .check(
            play -> {
              GameState state = play.last();
              target(Rules.longestRun(state.board()), "longest run");
              require(
                  2,
                  Rules.hasChain(state.board(), "X") || Rules.hasChain(state.board(), "O"),
                  "someone wins");
              followsTheRules(state);
            });
  }

  private static Domain<Play> fullLength(int fewest, int most) {
    return domain(
        source -> {
          int dimension = source.draw(integers().atLeast(fewest).atMost(most));
          return play(source, dimension, dimension);
        });
  }

  /** Whole games: as {@link #plays}, never stopped early. */
  static Domain<Play> games(int fewest, int most) {
    return plays(fewest, most)
        .map(p -> new Play(p.dimension(), p.chainLength(), p.picks().size(), p.picks()));
  }

  /** A game stops at the first state where play is over, and not before. */
  @Test
  public void aGameStopsWhenPlayIsOver() {
    forAll(games(3, 5))
        // Played on after a draw: XOXOXOXOXOXXOXO_ leaves no chain to win, one cell empty
        .example(new Play(4, 4, 16, List.of(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3, 0, 0, 0, 0)))
        .tries(100)
        .id("game-stops-when-over")
        .check(
            play -> {
              var picks = new ArrayDeque<>(play.picks());
              BotPlayer scripted =
                  new BotPlayer(
                      state -> {
                        List<Integer> moves = state.board().availableMoves();
                        int pick = picks.isEmpty() ? 0 : picks.poll();
                        return moves.get(pick % moves.size());
                      });
              var game =
                  new Game(
                      play.dimension(),
                      play.chainLength(),
                      false,
                      new PlayerNode.Local<>("X", scripted),
                      new PlayerNode.Local<>("O", scripted));
              game.play();
              List<GameState> history = new ArrayList<>(game.history());
              for (GameState state : history.subList(0, history.size() - 1)) {
                assertFalse(
                    Rules.isTerminal(state.board(), Boards.PLAYERS),
                    "play went on after it was over at " + Boards.source(state));
              }
              assertTrue(Rules.isTerminal(history.getLast().board(), Boards.PLAYERS));
            });
  }

  // The checks.

  private static void followsTheRules(GameState state) {
    GameBoard board = state.board();
    for (String player : Boards.PLAYERS) {
      assertEquals(board.hasChain(player), Rules.hasChain(board, player), "hasChain " + player);
    }
    assertEquals(board.hasWinnableChain(), Rules.hasWinnableChain(board), "hasWinnableChain");
    assertEquals(state.isTerminal(), Rules.isTerminal(board, Boards.PLAYERS), "isTerminal");
    assertFalse(Rules.hasChain(board, "X") && Rules.hasChain(board, "O"), "two winners");

    int xs = Rules.count(board, "X");
    int os = Rules.count(board, "O");
    assertTrue(xs - os == 0 || xs - os == 1, "X moves first and turns alternate");
    assertEquals(state.currentPlayer(), xs == os ? "X" : "O", "whose turn");

    List<Integer> empties =
        IntStream.range(0, board.content().length)
            .filter(i -> board.content()[i] == null)
            .boxed()
            .collect(Collectors.toList());
    assertEquals(board.availableMoves(), empties, "available moves are the empty cells");
    assertEquals(board.hasMovesAvailable(), !empties.isEmpty());
    assertEquals(board.isEmpty(), xs + os == 0);
  }

  private static void assertSameOutcome(GameBoard board, GameBoard image) {
    for (String player : Boards.PLAYERS) {
      assertEquals(image.hasChain(player), board.hasChain(player), "hasChain " + player);
    }
    assertEquals(image.hasWinnableChain(), board.hasWinnableChain(), "hasWinnableChain");
    assertEquals(image.availableMoves().size(), board.availableMoves().size());
  }

  private static void assertMoveChangesOnlyItsCell(GameState before, int move) {
    String[] cellsBefore = before.board().content().clone();
    GameState after = before.afterPlayerMoves(move);
    assertEquals(before.board().content(), cellsBefore, "the receiver is unchanged");
    String[] cellsAfter = after.board().content();
    for (int i = 0; i < cellsBefore.length; i++) {
      if (i == move) {
        assertEquals(cellsAfter[i], before.currentPlayer(), "the mover's marker is placed");
      } else {
        assertEquals(cellsAfter[i], cellsBefore[i], "cell " + i + " is unchanged");
      }
    }
    assertEquals(after.lastMove(), move);
    assertEquals(after.lastPlayer(), before.currentPlayer());
    assertEquals(after.lastPlayerIndex(), before.currentPlayerIndex());
    assertNotEquals(after.currentPlayerIndex(), before.currentPlayerIndex());
    assertEquals(after.board().chainLength(), before.board().chainLength());
  }
}
