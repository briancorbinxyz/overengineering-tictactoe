package org.xxdc.oss.example;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Test helpers for board properties: states written as text, every reachable 3×3 state, the board's
 * eight symmetries, and a reference rule book written the plainest way, to check the boards
 * against.
 */
public final class Boards {

  private Boards() {}

  /** The two players of every game here: X moves first. */
  public static final List<String> PLAYERS = List.of("X", "O");

  /**
   * A two-player state from its cells, row by row, {@code X}, {@code O} or {@code _}; the dimension
   * is the square root of their number. X moves first, so the counts say whose turn it is. The
   * state has no last move.
   */
  public static GameState state(int chainLength, String cells) {
    int dimension = (int) Math.round(Math.sqrt(cells.length()));
    if (dimension * dimension != cells.length()) {
      throw new IllegalArgumentException("not a square board: " + cells);
    }
    GameBoard board = GameBoard.withDimension(dimension, chainLength);
    int xs = 0;
    int os = 0;
    for (int i = 0; i < cells.length(); i++) {
      char cell = cells.charAt(i);
      if (cell == 'X') {
        board = board.withMove("X", i);
        xs++;
      } else if (cell == 'O') {
        board = board.withMove("O", i);
        os++;
      }
    }
    return new GameState(board, PLAYERS, xs > os ? 1 : 0);
  }

  /** A 3×3 state, three in a row to win, from its nine cells. */
  public static GameState state(String cells) {
    return state(3, cells);
  }

  /** A board's cells, row by row, as {@link #state(int, String)} reads them. */
  public static String cells(GameBoard board) {
    var text = new StringBuilder();
    for (String cell : board.content()) {
      text.append(cell == null ? "_" : cell);
    }
    return text.toString();
  }

  /** How a failing state is written in a pin: {@code Boards.state(3, "XO_______")}. */
  public static String source(GameState state) {
    return "Boards.state(" + state.board().chainLength() + ", \"" + cells(state.board()) + "\")";
  }

  /**
   * Every state two players reach on an empty 3×3 board, three in a row to win, playing until the
   * state is terminal: each once, in the order they are first reached (fewest moves first).
   */
  public static final List<GameState> REACHABLE_3X3 = reachable(3, 3);

  /** Every state reachable from an empty board of this size, played until terminal. */
  public static List<GameState> reachable(int dimension, int chainLength) {
    Map<String, GameState> seen = new LinkedHashMap<>();
    var start = new GameState(GameBoard.withDimension(dimension, chainLength), PLAYERS, 0);
    var queue = new ArrayDeque<GameState>();
    seen.put(cells(start.board()), start);
    queue.add(start);
    while (!queue.isEmpty()) {
      GameState state = queue.poll();
      if (state.isTerminal()) {
        continue;
      }
      for (int move : state.board().availableMoves()) {
        GameState next = state.afterPlayerMoves(move);
        if (seen.putIfAbsent(cells(next.board()), next) == null) {
          queue.add(next);
        }
      }
    }
    return Collections.unmodifiableList(new ArrayList<>(seen.values()));
  }

  /**
   * The eight symmetries of a square board (four rotations, each with and without a mirror), as
   * maps from a cell's row and column to the index of the cell it moves to.
   */
  public enum Symmetry {
    IDENTITY((d, r, c) -> r * d + c),
    ROTATE_90((d, r, c) -> c * d + (d - 1 - r)),
    ROTATE_180((d, r, c) -> (d - 1 - r) * d + (d - 1 - c)),
    ROTATE_270((d, r, c) -> (d - 1 - c) * d + r),
    MIRROR((d, r, c) -> r * d + (d - 1 - c)),
    MIRROR_ROTATE_90((d, r, c) -> (d - 1 - c) * d + (d - 1 - r)),
    MIRROR_ROTATE_180((d, r, c) -> (d - 1 - r) * d + c),
    MIRROR_ROTATE_270((d, r, c) -> c * d + r);

    private final CellMap map;

    Symmetry(CellMap map) {
      this.map = map;
    }

    /** The index a cell moves to on a board of this dimension. */
    public int apply(int dimension, int index) {
      return map.to(dimension, index / dimension, index % dimension);
    }

    /** The board with every marker moved to its cell's image. */
    public GameBoard apply(GameBoard board) {
      GameBoard image = GameBoard.withDimension(board.dimension(), board.chainLength());
      String[] content = board.content();
      for (int i = 0; i < content.length; i++) {
        if (content[i] != null) {
          image = image.withMove(content[i], apply(board.dimension(), i));
        }
      }
      return image;
    }

    @FunctionalInterface
    private interface CellMap {
      int to(int dimension, int row, int column);
    }
  }

  /**
   * The rules written the plainest way, to check the boards against: from every cell, look along
   * each of the four directions for {@code chainLength} cells in a row.
   */
  public static final class Rules {

    private static final int[][] DIRECTIONS = {{0, 1}, {1, 0}, {1, 1}, {1, -1}};

    private Rules() {}

    /** Whether the player has {@code chainLength} markers in a row in any direction. */
    public static boolean hasChain(GameBoard board, String player) {
      return anyWindow(board, (owners, empties) -> owners == 1 && empties == 0, player);
    }

    /**
     * Whether some {@code chainLength} cells in a row hold no two different markers, so some player
     * could still fill them.
     */
    public static boolean hasWinnableChain(GameBoard board) {
      return anyWindow(board, (owners, empties) -> owners <= 1, null);
    }

    /** Whether play is over: a player has a chain, the board is full, or no chain is winnable. */
    public static boolean isTerminal(GameBoard board, List<String> players) {
      return players.stream().anyMatch(p -> hasChain(board, p))
          || empties(board) == 0
          || !hasWinnableChain(board);
    }

    /** The number of empty cells. */
    public static int empties(GameBoard board) {
      int count = 0;
      for (String cell : board.content()) {
        if (cell == null) {
          count++;
        }
      }
      return count;
    }

    /** The number of cells holding this player's marker. */
    public static int count(GameBoard board, String player) {
      int count = 0;
      for (String cell : board.content()) {
        if (player.equals(cell)) {
          count++;
        }
      }
      return count;
    }

    /** The longest run of one marker in a row, in any direction. */
    public static int longestRun(GameBoard board) {
      int d = board.dimension();
      String[] content = board.content();
      int longest = 0;
      for (int r = 0; r < d; r++) {
        for (int c = 0; c < d; c++) {
          String marker = content[r * d + c];
          if (marker == null) {
            continue;
          }
          for (int[] direction : DIRECTIONS) {
            int run = 0;
            int rr = r;
            int cc = c;
            while (rr >= 0 && rr < d && cc >= 0 && cc < d && marker.equals(content[rr * d + cc])) {
              run++;
              rr += direction[0];
              cc += direction[1];
            }
            longest = Math.max(longest, run);
          }
        }
      }
      return longest;
    }

    /**
     * Whether any window of {@code chainLength} cells in a row passes the test, given the number of
     * different markers in it (only this player's, when one is named) and of empty cells.
     */
    private static boolean anyWindow(GameBoard board, WindowTest test, String player) {
      int d = board.dimension();
      int k = board.chainLength();
      String[] content = board.content();
      for (int r = 0; r < d; r++) {
        for (int c = 0; c < d; c++) {
          for (int[] direction : DIRECTIONS) {
            int endRow = r + (k - 1) * direction[0];
            int endColumn = c + (k - 1) * direction[1];
            if (endRow < 0 || endRow >= d || endColumn < 0 || endColumn >= d) {
              continue;
            }
            var markers = new HashSet<String>();
            int empties = 0;
            boolean others = false;
            for (int i = 0; i < k; i++) {
              String cell = content[(r + i * direction[0]) * d + (c + i * direction[1])];
              if (cell == null) {
                empties++;
              } else {
                markers.add(cell);
                others |= player != null && !player.equals(cell);
              }
            }
            if (!others && test.holds(markers.size(), empties)) {
              return true;
            }
          }
        }
      }
      return false;
    }

    @FunctionalInterface
    private interface WindowTest {
      boolean holds(int owners, int empties);
    }
  }
}
