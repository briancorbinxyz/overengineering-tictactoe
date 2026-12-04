package org.xxdc.oss.example.bot;

import static io.proptastic.Proptastic.elements;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

import io.proptastic.Domain;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.testng.annotations.Test;
import org.xxdc.oss.example.Boards;
import org.xxdc.oss.example.GameBoard;
import org.xxdc.oss.example.GameState;

/**
 * Paranoid (Sturtevant and Korf, 2000) against a two-team solver written apart from it: the player
 * to move at the root plays against every other player as one coalition, and a win by anyone else
 * is the root's loss. Checked on every state two and three players reach on 3×3.
 */
public class ParanoidPropertiesTest {

  static final List<String> THREE = List.of("X", "O", "Y");

  /** Every state the players reach from an empty 3×3 board, three in a row, still in play. */
  static List<GameState> inPlay(List<String> players) {
    Map<String, GameState> seen = new LinkedHashMap<>();
    var queue = new ArrayDeque<GameState>();
    var start = new GameState(GameBoard.withDimension(3, 3), players, 0);
    seen.put(Boards.cells(start.board()), start);
    queue.add(start);
    while (!queue.isEmpty()) {
      GameState state = queue.poll();
      if (state.isTerminal()) {
        continue;
      }
      for (int move : state.board().availableMoves()) {
        GameState next = state.afterPlayerMoves(move);
        if (seen.putIfAbsent(Boards.cells(next.board()), next) == null) {
          queue.add(next);
        }
      }
    }
    return seen.values().stream().filter(s -> !s.isTerminal()).toList();
  }

  static final List<GameState> TWO_PLAYERS = inPlay(Boards.PLAYERS);
  static final List<GameState> THREE_PLAYERS = inPlay(THREE);

  /** A state, shown by its cells and players (not a record: see BotPropertiesTest.Position). */
  public static final class Position {
    final GameState state;

    Position(GameState state) {
      this.state = state;
    }

    /** A position from its cells and its players in turn order, the first having moved first. */
    static Position of(String cells, String players) {
      List<String> markers = players.chars().mapToObj(c -> String.valueOf((char) c)).toList();
      GameBoard board = GameBoard.withDimension(3, 3);
      int moves = 0;
      for (int i = 0; i < cells.length(); i++) {
        if (cells.charAt(i) != '_') {
          board = board.withMove(String.valueOf(cells.charAt(i)), i);
          moves++;
        }
      }
      return new Position(new GameState(board, markers, moves % markers.size()));
    }

    @Override
    public String toString() {
      return Boards.cells(state.board())
          + " "
          + state.playerMarkers()
          + " to move: "
          + state.currentPlayer();
    }
  }

  static Domain<Position> positions(List<GameState> states) {
    return elements(states.stream().map(Position::new).toList())
        .writtenAs(
            p ->
                "Position.of(\""
                    + Boards.cells(p.state.board())
                    + "\", \""
                    + String.join("", p.state.playerMarkers())
                    + "\")");
  }

  static Domain<Position> both() {
    var all = new ArrayList<GameState>(TWO_PLAYERS);
    all.addAll(THREE_PLAYERS);
    return positions(all);
  }

  /** With any number of players and no depth limit, Paranoid takes a move the solver ranks best. */
  @Test
  public void paranoidPlaysAsTheTwoTeamSolverSays() {
    forAll(both())
        .exhaustively()
        .id("paranoid-two-team")
        .check(
            position -> {
              GameState state = position.state;
              int move = new Paranoid(state).bestMove();
              List<Integer> best = TwoTeam.bestMoves(state);
              assertTrue(best.contains(move), "took " + move + "; best are " + best);
            });
  }

  /**
   * With a depth limit, a line it couldn't finish is not a loss: when some move isn't a loss the
   * coalition can force within the horizon, Paranoid doesn't take one that is.
   */
  @Test
  public void aLineItCouldNotFinishIsNotALoss() {
    forAll(both(), integers().atLeast(1).atMost(3))
        // A cutoff scored as a loss tied with a real one; Paranoid (O) took 3
        .example(Position.of("XOX______", "XO"), 3)
        .exhaustively()
        .id("paranoid-depth-limit")
        .check(
            (position, maxDepth) -> {
              GameState state = position.state;
              var config = BotStrategyConfig.newBuilder().maxDepth(maxDepth).build();
              int move = new Paranoid(state, config).bestMove();
              boolean someMoveSurvives =
                  state.board().availableMoves().stream()
                      .anyMatch(m -> !TwoTeam.lostWithin(state, m, maxDepth));
              if (someMoveSurvives) {
                assertFalse(
                    TwoTeam.lostWithin(state, move, maxDepth),
                    "took " + move + ", a loss within " + maxDepth + " moves");
              }
            });
  }

  /**
   * The two-team reduction, by plain memoized search. A value is the root's: a root win in p moves
   * scores 100 - p, a coalition win -(100 - p), a full board 0.
   */
  static final class TwoTeam {

    private static final Map<String, Integer> VALUES = new HashMap<>();

    private TwoTeam() {}

    static int value(GameState state, String root) {
      String key =
          Boards.cells(state.board()) + state.currentPlayerIndex() + root + state.playerMarkers();
      Integer known = VALUES.get(key);
      if (known != null) {
        return known;
      }
      int value;
      String winner = winner(state);
      if (winner != null) {
        value = winner.equals(root) ? 100 : -100;
      } else if (!state.board().hasMovesAvailable()) {
        value = 0;
      } else {
        boolean rootMoves = state.currentPlayer().equals(root);
        value = rootMoves ? Integer.MIN_VALUE : Integer.MAX_VALUE;
        for (int move : state.board().availableMoves()) {
          int next = later(value(state.afterPlayerMoves(move), root));
          value = rootMoves ? Math.max(value, next) : Math.min(value, next);
        }
      }
      VALUES.put(key, value);
      return value;
    }

    /** A value one move further off: a win or loss a move later counts a little less. */
    private static int later(int value) {
      return value > 0 ? value - 1 : value < 0 ? value + 1 : 0;
    }

    static List<Integer> bestMoves(GameState state) {
      String root = state.currentPlayer();
      int best = Integer.MIN_VALUE;
      var moves = new ArrayList<Integer>();
      for (int move : state.board().availableMoves()) {
        int value = later(value(state.afterPlayerMoves(move), root));
        if (value > best) {
          best = value;
          moves.clear();
        }
        if (value == best) {
          moves.add(move);
        }
      }
      return moves;
    }

    /** Whether, after the root's move, the coalition can force a win before the horizon. */
    static boolean lostWithin(GameState state, int move, int horizon) {
      return forced(state.afterPlayerMoves(move), state.currentPlayer(), 0, horizon);
    }

    private static boolean forced(GameState state, String root, int depth, int horizon) {
      String winner = winner(state);
      if (winner != null) {
        return !winner.equals(root);
      }
      if (!state.board().hasMovesAvailable() || depth >= horizon) {
        return false;
      }
      boolean rootMoves = state.currentPlayer().equals(root);
      for (int move : state.board().availableMoves()) {
        boolean lost = forced(state.afterPlayerMoves(move), root, depth + 1, horizon);
        if (rootMoves && !lost) {
          return false;
        }
        if (!rootMoves && lost) {
          return true;
        }
      }
      return rootMoves;
    }

    private static String winner(GameState state) {
      for (String player : state.playerMarkers()) {
        if (state.board().hasChain(player)) {
          return player;
        }
      }
      return null;
    }
  }

  /** Alpha-beta prunes only what the full search would never pick: both take the same move. */
  @Test
  public void pruningNeverChangesTheMove() {
    forAll(both())
        .exhaustively()
        .id("paranoid-pruned-is-unpruned")
        .check(
            position ->
                org.testng.Assert.assertEquals(
                    new Paranoid(position.state).bestMove(),
                    Paranoid.unpruned(position.state, BotStrategyConfig.empty()).bestMove()));
  }

  /** The same on 4×4, three in a row, three players, searched four moves deep. */
  @Test
  public void pruningNeverChangesTheMoveOnLargerBoards() {
    var config = BotStrategyConfig.newBuilder().maxDepth(4).build();
    forAll(fourByFour())
        .tries(100)
        .id("paranoid-pruned-is-unpruned-4x4")
        .check(
            position ->
                org.testng.Assert.assertEquals(
                    new Paranoid(position.state, config).bestMove(),
                    Paranoid.unpruned(position.state, config).bestMove()));
  }

  /** States three players reach on 4×4, three in a row, by random legal play. */
  static Domain<Position> fourByFour() {
    return io.proptastic.Proptastic.domain(
        source -> {
          GameState state = new GameState(GameBoard.withDimension(4, 3), THREE, 0);
          int moves = source.draw(integers().atLeast(0).atMost(12));
          for (int i = 0; i < moves && !state.isTerminal(); i++) {
            List<Integer> open = state.board().availableMoves();
            state =
                state.afterPlayerMoves(
                    open.get(source.draw(integers().atLeast(0).atMost(open.size() - 1))));
          }
          if (state.isTerminal()) {
            // a finished game has no move to choose: step back to the state before it
            state = new GameState(GameBoard.withDimension(4, 3), THREE, 0);
          }
          return new Position(state);
        });
  }
}
