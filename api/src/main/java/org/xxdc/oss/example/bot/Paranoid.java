package org.xxdc.oss.example.bot;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import org.xxdc.oss.example.GameState;

/**
 * The paranoid search (Sturtevant and Korf, "On Pruning Techniques for Multi-Player Games", AAAI
 * 2000) for any number of players. The player to move at the root maximizes its own score, and
 * every other player, as one coalition against it, minimizes that same score: a win by any of them
 * is the root's loss. A node is the root's when the root player is to move there, the coalition's
 * otherwise, so with three players the levels run root, coalition, coalition. That reduces the game
 * to two sides, and alpha-beta pruning applies as it does to any two-player game.
 *
 * <p>Wins and losses count by how soon they come; a full board is a draw; a search cut off at the
 * configured maximum depth scores the position as unknown, a draw, never as a loss.
 */
public final class Paranoid implements BotStrategy {

  private static final Logger log = System.getLogger(Paranoid.class.getName());

  private static final int MAX_SCORE = 100;
  private static final int MIN_SCORE = -100;
  private static final int DRAW_SCORE = 0;

  private final GameState initialState;
  private final BotStrategyConfig config;
  private final boolean prune;

  /**
   * Constructs a new Paranoid bot strategy with the given initial game state.
   *
   * @param initialState the initial game state for the bot to analyze
   */
  public Paranoid(GameState initialState) {
    this(initialState, BotStrategyConfig.empty());
  }

  /**
   * Constructs a new Paranoid bot strategy with the given initial game state and configuration.
   *
   * @param initialState the initial game state for the bot to analyze
   * @param config the configuration settings for the bot strategy
   */
  public Paranoid(GameState initialState, BotStrategyConfig config) {
    this(initialState, config, true);
  }

  /**
   * Constructs a Paranoid bot that searches every node, without pruning: the reference its pruned
   * search is tested against.
   */
  static Paranoid unpruned(GameState initialState, BotStrategyConfig config) {
    return new Paranoid(initialState, config, false);
  }

  private Paranoid(GameState initialState, BotStrategyConfig config, boolean prune) {
    this.initialState = initialState;
    this.config = config;
    this.prune = prune;
  }

  @Override
  public int bestMove() {
    int bestMove = -1;
    int maxScore = Integer.MIN_VALUE;
    int alpha = -Integer.MAX_VALUE;
    for (int move : initialState.board().availableMoves()) {
      GameState newState = initialState.afterPlayerMoves(move);
      int score = paranoid(newState, 0, alpha, Integer.MAX_VALUE);
      log(move, score, 0);
      // strict: the first best move wins a tie, pruned or not
      if (score > maxScore) {
        maxScore = score;
        bestMove = move;
      }
      if (prune) {
        alpha = Math.max(alpha, maxScore);
      }
    }
    return bestMove;
  }

  private int paranoid(GameState state, int depth, int alpha, int beta) {
    // Terminal state checks
    if (state.hasChain(maximizer())) {
      return MAX_SCORE - depth;
    } else if (state.lastPlayerIndex() != maximizerIndex() && state.lastPlayerHasChain()) {
      // someone else won: the coalition wins
      return MIN_SCORE + depth;
    } else if (!state.hasMovesAvailable()) {
      // A draw is neither side's win: it scores between any win and any loss
      return DRAW_SCORE;
    } else if (config.exceedsMaxDepth(depth)) {
      // Not looked at, so not known: neutral, as Minimax scores it, never a loss
      return DRAW_SCORE;
    }

    if (maximizerIndex() == state.currentPlayerIndex()) {
      // Our turn: maximize our score
      int value = -Integer.MAX_VALUE;
      for (int move : state.availableMoves()) {
        value = Math.max(value, paranoid(state.afterPlayerMoves(move), depth + 1, alpha, beta));
        alpha = Math.max(alpha, value);
        if (prune && alpha >= beta) {
          break; // the coalition already has something better elsewhere
        }
      }
      return value;
    } else {
      // Any other player's turn: the coalition minimizes our score
      int value = Integer.MAX_VALUE;
      for (int move : state.availableMoves()) {
        value = Math.min(value, paranoid(state.afterPlayerMoves(move), depth + 1, alpha, beta));
        beta = Math.min(beta, value);
        if (prune && alpha >= beta) {
          break; // we already have something better elsewhere
        }
      }
      return value;
    }
  }

  private String maximizer() {
    return initialState.currentPlayer();
  }

  private int maximizerIndex() {
    return initialState.currentPlayerIndex();
  }

  private void log(int location, int score, int depth) {
    String indent = "-".repeat(depth);
    log.log(Level.DEBUG, "{0}{1}: Location: {2} Score: {3}", indent, maximizer(), location, score);
  }
}
