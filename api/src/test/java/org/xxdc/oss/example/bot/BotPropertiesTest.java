package org.xxdc.oss.example.bot;

import static io.proptastic.Proptastic.elements;
import static io.proptastic.Proptastic.forAll;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

import io.proptastic.Domain;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.stream.IntStream;
import org.testng.annotations.Test;
import org.xxdc.oss.example.Boards;
import org.xxdc.oss.example.GameState;

/**
 * The search bots against the game's value, over every reachable 3×3 state: a perfect two-player
 * bot never gives up value, wins as soon as it can and loses as late as it must. The value comes
 * from {@link Solver}, a memoized search written apart from the bots.
 */
public class BotPropertiesTest {

  /** A bot by the name its constant has in {@link BotStrategy}. */
  public record Bot(String name, ToIntFunction<GameState> strategy) {
    int move(GameState state) {
      return strategy.applyAsInt(state);
    }

    @Override
    public String toString() {
      return name;
    }
  }

  private static final List<Bot> PERFECT =
      List.of(
          new Bot("MINIMAX", BotStrategy.MINIMAX),
          new Bot("ALPHABETA", BotStrategy.ALPHABETA),
          new Bot("PARANOID", BotStrategy.PARANOID),
          new Bot("MAXN", BotStrategy.MAXN));

  private static final Domain<Bot> BOTS =
      elements(PERFECT)
          .writtenAs(bot -> "PERFECT.get(" + PERFECT.indexOf(bot) + ") /* " + bot + " */");

  private static final List<GameState> IN_PLAY =
      Boards.REACHABLE_3X3.stream().filter(s -> !s.isTerminal()).toList();

  /**
   * A state, shown as its source form. Not a record: proptastic (at the pinned commit) fails with a
   * NullPointerException when it shows a failing record that holds a null, as a board's empty cells
   * are, and loses the counterexample. A plain class is shown by its toString.
   */
  public static final class Position {
    private final GameState state;

    Position(GameState state) {
      this.state = state;
    }

    GameState state() {
      return state;
    }

    @Override
    public String toString() {
      return Boards.source(state);
    }
  }

  private static Domain<Position> positions(List<GameState> states) {
    return elements(states.stream().map(Position::new).toList())
        .writtenAs(p -> "new Position(" + p + ")");
  }

  private static final Domain<Position> STATES = positions(IN_PLAY);

  /** The search bots take a move that keeps the most value: the best result, soonest if a win. */
  @Test
  public void searchBotsPlayPerfectly() {
    forAll(BOTS, STATES)
        .exhaustively()
        .example(PERFECT.get(2), new Position(Boards.state(3, "OX______X")))
        .id("bots-play-perfectly")
        .check(
            (bot, position) -> {
              GameState state = position.state();
              int move = bot.move(state);
              assertTrue(
                  Solver.bestMoves(state).contains(move),
                  bot
                      + " took "
                      + move
                      + " in "
                      + Boards.source(state)
                      + "; best are "
                      + Solver.bestMoves(state));
            });
  }

  /** AlphaBeta only prunes what Minimax would never pick: both take the same move. */
  @Test
  public void alphaBetaMovesAsMinimaxDoes() {
    forAll(STATES)
        .exhaustively()
        .id("alphabeta-is-minimax")
        .check(
            position ->
                assertEquals(
                    BotStrategy.ALPHABETA.applyAsInt(position.state()),
                    BotStrategy.MINIMAX.applyAsInt(position.state())));
  }

  /** With a win on the board, a search bot takes it. */
  @Test
  public void searchBotsTakeAWin() {
    List<GameState> winnable =
        IN_PLAY.stream().filter(s -> !Solver.winningMoves(s).isEmpty()).toList();
    forAll(BOTS, positions(winnable))
        .exhaustively()
        .id("bots-take-a-win")
        .check(
            (bot, position) ->
                assertTrue(
                    Solver.winningMoves(position.state()).contains(bot.move(position.state())),
                    bot + " missed it"));
  }

  /** With no win, and one cell where the opponent would win next, a search bot blocks it. */
  @Test
  public void searchBotsBlockALoss() {
    List<GameState> threatened =
        IN_PLAY.stream()
            .filter(s -> Solver.winningMoves(s).isEmpty())
            .filter(s -> Solver.threats(s).size() == 1)
            .toList();
    forAll(BOTS, positions(threatened))
        .exhaustively()
        .example(PERFECT.get(2), new Position(Boards.state(3, "XOXOXXO__")))
        .id("bots-block-a-loss")
        .check(
            (bot, position) ->
                assertEquals(
                    bot.move(position.state()),
                    (int) Solver.threats(position.state()).getFirst(),
                    bot + ""));
  }

  /** Two copies of a search bot, from any state, reach the result the game's value says. */
  @Test
  public void searchBotsReachTheGamesValue() {
    forAll(BOTS, STATES)
        .exhaustively()
        .example(PERFECT.get(2), new Position(Boards.state(3, "_X_______")))
        .id("bots-reach-the-value")
        .check(
            (bot, position) -> {
              GameState state = position.state();
              GameState end = state;
              while (!end.isTerminal()) {
                end = end.afterPlayerMoves(bot.move(end));
              }
              int value = Integer.signum(Solver.value(state));
              String mover = state.currentPlayer();
              String other = mover.equals("X") ? "O" : "X";
              int result = end.board().hasChain(mover) ? 1 : end.board().hasChain(other) ? -1 : 0;
              assertEquals(result, value, "from " + Boards.source(state));
            });
  }

  /** From the empty board, two copies of a search bot draw. */
  @Test
  public void selfPlayFromTheStartDraws() {
    forAll(BOTS)
        .exhaustively()
        .id("bots-self-play-draws")
        .check(
            bot -> {
              GameState end = Boards.state("_________");
              while (!end.isTerminal()) {
                end = end.afterPlayerMoves(bot.move(end));
              }
              assertTrue(!end.board().hasChain("X") && !end.board().hasChain("O"), bot + " won");
            });
  }

  /**
   * The game's value by plain memoized search, apart from the bots. A value is for the player to
   * move: a win in p moves scores 100 - p, a loss in p moves -(100 - p), a draw 0, so the sooner
   * win and the later loss score higher.
   */
  static final class Solver {

    private static final Map<String, Integer> VALUES = new HashMap<>();

    private Solver() {}

    static int value(GameState state) {
      String key = Boards.cells(state.board());
      Integer known = VALUES.get(key);
      if (known != null) {
        return known;
      }
      int value;
      String last = state.currentPlayer().equals("X") ? "O" : "X";
      if (state.board().hasChain(last)) {
        value = -100;
      } else if (state.isTerminal()) {
        value = 0;
      } else {
        value = Integer.MIN_VALUE;
        for (int move : state.board().availableMoves()) {
          value = Math.max(value, afterMove(state, move));
        }
      }
      VALUES.put(key, value);
      return value;
    }

    /** The value of a move to the player making it: the next state's value, one move further. */
    static int afterMove(GameState state, int move) {
      int theirs = value(state.afterPlayerMoves(move));
      int ours = -theirs;
      return ours > 0 ? ours - 1 : ours < 0 ? ours + 1 : 0;
    }

    static List<Integer> bestMoves(GameState state) {
      int best = value(state);
      return state.board().availableMoves().stream()
          .filter(m -> afterMove(state, m) == best)
          .toList();
    }

    /** The moves that win at once. */
    static List<Integer> winningMoves(GameState state) {
      return state.board().availableMoves().stream()
          .filter(m -> state.afterPlayerMoves(m).board().hasChain(state.currentPlayer()))
          .toList();
    }

    /** The cells where the opponent, were it their move, would win at once. */
    static List<Integer> threats(GameState state) {
      var theirs =
          new GameState(state.board(), state.playerMarkers(), 1 - state.currentPlayerIndex());
      return IntStream.range(0, 9)
          .filter(theirs.board()::isValidMove)
          .filter(m -> theirs.afterPlayerMoves(m).board().hasChain(theirs.currentPlayer()))
          .boxed()
          .toList();
    }
  }
}
