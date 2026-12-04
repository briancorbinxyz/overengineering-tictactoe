package org.xxdc.oss.example.interop;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.ref.Cleaner;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.xxdc.oss.example.GameBoard;
import org.xxdc.oss.example.GameBoardLocalImpl;
import org.xxdc.oss.example.InvalidMoveException;
import org.xxdc.oss.example.JsonSerializable;
import org.xxdc.oss.example.PlayerIds;

/**
 * Implements the GameBoard interface for a Tic-Tac-Toe game board. This class manages the state of
 * the game board, including tracking player moves, checking for winning conditions, and providing
 * methods to interact with the game board. The implementation uses native functions to manage the
 * game board state.
 */
class TicTacToeGameBoard implements GameBoard {

  private static final Logger log =
      System.getLogger(MethodHandles.lookup().lookupClass().getName());

  private final MemorySegment board;

  private final int boardChainLength;

  private final Linker linker = Linker.nativeLinker();

  private final SymbolLookup libTicTacToe;

  private final PlayerIds playerIds;

  private final Map<String, Integer> playerMarkerToId;
  private final Map<Integer, String> idToPlayerMarker;

  private final Cleaner cleaner;

  static class CleanupTask implements Runnable {
    private final MemorySegment board;
    private final MethodHandle freeGameBoard;

    CleanupTask(MemorySegment board, MethodHandle freeGameBoard) {
      this.board = board;
      this.freeGameBoard = freeGameBoard;
    }

    public void run() {
      try {
        log.log(Level.DEBUG, "Cleaning up native resources for TicTacToeGameBoard");
        freeGameBoard.invoke(board);
      } catch (Throwable t) {
        log.log(Level.ERROR, "Failed to free game board", t);
      }
    }
  }

  private MethodHandle newGameBoard;
  private MethodHandle freeGameBoard;
  private MethodHandle getDimension;
  private MethodHandle withMove;
  private MethodHandle getValueAtIndex;
  private MethodHandle getGameBoardIsFull;
  private MethodHandle getGameBoardHasChain;

  /**
   * Constructs a new TicTacToeGameBoard instance with the specified dimension, chain length,
   * SymbolLookup, and Cleaner.
   *
   * @param dimension the dimension of the game board (e.g. 3 for a 3x3 board)
   * @param chainLength the number of consecutive markers required to win
   * @param libTicTacToe the SymbolLookup instance for looking up native functions
   * @param cleaner the Cleaner instance for managing native resources
   */
  public TicTacToeGameBoard(
      int dimension, int chainLength, SymbolLookup libTicTacToe, Cleaner cleaner) {
    // Refused as the local board refuses them, before Rust sees them: it takes the sizes as
    // unsigned, divides by the dimension, and allocates dimension² cells
    if (chainLength < 2) {
      throw new IllegalArgumentException("Chain length must be at least 2, got: " + chainLength);
    }
    if (chainLength > dimension) {
      throw new IllegalArgumentException(
          "Chain length must not exceed dimension, got chainLength="
              + chainLength
              + " for dimension="
              + dimension);
    }
    this.libTicTacToe = libTicTacToe;
    this.boardChainLength = chainLength;
    this.playerMarkerToId = new HashMap<>();
    this.idToPlayerMarker = new HashMap<>();
    this.playerIds = new PlayerIds(1);
    this.initGameBoardMethods();
    this.board = newGameBoard(dimension, chainLength);
    this.cleaner = cleaner;
    cleaner.register(this, new CleanupTask(board, freeGameBoard));
  }

  /**
   * Constructs a new TicTacToeGameBoard instance with the specified board, chain length, player
   * marker to ID mapping, ID to player marker mapping, initial player ID value, SymbolLookup, and
   * Cleaner.
   *
   * @param board the MemorySegment representing the game board
   * @param chainLength the number of consecutive markers required to win
   * @param playerMarkerToId a map of player markers to their unique IDs
   * @param idToPlayerMarker a map of player IDs to their markers
   * @param initialValue the initial value for the next player ID
   * @param libTicTacToe the SymbolLookup instance for looking up native functions
   * @param cleaner the Cleaner instance for managing native resources
   */
  TicTacToeGameBoard(
      MemorySegment board,
      int chainLength,
      Map<String, Integer> playerMarkerToId,
      Map<Integer, String> idToPlayerMarker,
      int initialValue,
      SymbolLookup libTicTacToe,
      Cleaner cleaner) {
    this.libTicTacToe = libTicTacToe;
    this.boardChainLength = chainLength;
    this.playerMarkerToId = new HashMap<>(playerMarkerToId);
    this.idToPlayerMarker = new HashMap<>(idToPlayerMarker);
    this.playerIds = new PlayerIds(initialValue);
    this.initGameBoardMethods();
    this.board = board;
    this.cleaner = cleaner;
    cleaner.register(this, new CleanupTask(board, freeGameBoard));
  }

  @Override
  public boolean isValidMove(int location) {
    return location >= 0 && location < dimension() * dimension() && getValueAtIndex(location) == 0;
  }

  @Override
  public boolean hasChain(String playerMarker) {
    return playerMarkerToId.containsKey(playerMarker)
        && getGameBoardHasChain(playerMarkerToId.get(playerMarker));
  }

  @Override
  public boolean hasMovesAvailable() {
    return !getGameBoardIsFull();
  }

  @Override
  public boolean hasWinnableChain() {
    // The Rust board has no such function: ask a local board with the same cells
    return new GameBoardLocalImpl(dimension(), chainLength(), content()).hasWinnableChain();
  }

  @Override
  public GameBoard withMove(String playerMarker, int location) {
    // Checked here, not only by GameBoardNativeImpl: the boards this returns are moved on too
    if (!isValidMove(location)) {
      throw new InvalidMoveException("Invalid move: " + playerMarker + "@" + location);
    }
    if (!playerMarkerToId.containsKey(playerMarker)) {
      int id = playerIds.getNextIdAndIncrement();
      playerMarkerToId.put(playerMarker, id);
      idToPlayerMarker.put(id, playerMarker);
    }

    try {
      int playerId = playerMarkerToId.get(playerMarker).intValue();
      MemorySegment newBoard = (MemorySegment) withMove.invoke(board, location, playerId);
      return new TicTacToeGameBoard(
          newBoard,
          boardChainLength,
          playerMarkerToId,
          idToPlayerMarker,
          playerIds.getNextId(),
          libTicTacToe,
          cleaner);
    } catch (Throwable e) {
      throw new RuntimeException(e);
    }
  }

  @Override
  public int chainLength() {
    return boardChainLength;
  }

  @Override
  public int dimension() {
    try {
      return (Integer) getDimension.invoke(board);
    } catch (Throwable e) {
      log.log(Level.ERROR, "Error while getting board dimension", e);
      throw new RuntimeException(e);
    }
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    int dimension = dimension();
    for (int i = 0; i < dimension; i++) {
      for (int j = 0; j < dimension; j++) {
        int value = getValueAtIndex(i * dimension + j);
        sb.append(idToPlayerMarker.getOrDefault(value, "_"));
        if (j + 1 < dimension) {
          sb.append(" ");
        }
      }
      sb.append("\n");
    }
    return sb.toString();
  }

  @Override
  public String asJsonString() {
    int dimension = dimension();
    StringBuilder json = new StringBuilder();
    json.append("{");
    json.append("\"dimension\":").append(dimension).append(",");
    json.append("\"chainLength\":").append(boardChainLength).append(",");
    json.append("\"content\":")
        .append(
            IntStream.range(0, dimension * dimension)
                .mapToObj(i -> getPlayerMarkerAtIndex(i))
                .map(m -> m == null ? "null" : JsonSerializable.quote(m))
                .collect(Collectors.joining(",", "[", "]")));
    json.append("}");
    return json.toString();
  }

  private void initGameBoardMethods() {
    newGameBoard =
        libTicTacToe
            .find("new_game_board")
            .map(
                m ->
                    linker.downcallHandle(
                        m,
                        FunctionDescriptor.of(
                            ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)))
            .orElseThrow(
                () -> new IllegalArgumentException("Unable to find method 'new_game_board'"));
    freeGameBoard =
        libTicTacToe
            .find("free_game_board")
            .map(m -> linker.downcallHandle(m, FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)))
            .orElseThrow(
                () -> new IllegalArgumentException("Unable to find method 'free_game_board'"));
    getDimension =
        libTicTacToe
            .find("get_game_board_dimension")
            .map(
                m ->
                    linker.downcallHandle(
                        m, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)))
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Unable to find method" + " 'get_game_board_dimension'"));
    withMove =
        libTicTacToe
            .find("get_game_board_with_value_at_index")
            .map(
                m ->
                    linker.downcallHandle(
                        m,
                        FunctionDescriptor.of(
                            ValueLayout.ADDRESS,
                            ValueLayout.ADDRESS,
                            ValueLayout.JAVA_INT,
                            ValueLayout.JAVA_INT)))
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Unable to find method" + " 'get_game_board_with_value_at_index'"));
    getValueAtIndex =
        libTicTacToe
            .find("get_game_board_value_at_index")
            .map(
                m ->
                    linker.downcallHandle(
                        m,
                        FunctionDescriptor.of(
                            ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)))
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Unable to find method" + " 'get_game_board_value_at_index'"));
    getGameBoardIsFull =
        libTicTacToe
            .find("get_game_board_is_full")
            .map(
                m ->
                    linker.downcallHandle(
                        m, FunctionDescriptor.of(ValueLayout.JAVA_BOOLEAN, ValueLayout.ADDRESS)))
            .orElseThrow(
                () ->
                    new IllegalArgumentException("Unable to find method 'get_game_board_is_full'"));
    getGameBoardHasChain =
        libTicTacToe
            .find("get_game_board_has_chain")
            .map(
                m ->
                    linker.downcallHandle(
                        m,
                        FunctionDescriptor.of(
                            ValueLayout.JAVA_BOOLEAN, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)))
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Unable to find method" + " 'get_game_board_has_chain'"));
  }

  private MemorySegment newGameBoard(int dimension, int chainLength) {
    try {
      return (MemorySegment) newGameBoard.invokeExact(dimension, chainLength);
    } catch (Throwable e) {
      log.log(Level.ERROR, "Error creating new game board of dimension {0}", dimension, e);
      throw new RuntimeException(e);
    }
  }

  String getPlayerMarkerAtIndex(int index) {
    Integer valueAtIndex = getValueAtIndex(index);
    return idToPlayerMarker.get(valueAtIndex);
  }

  Integer getValueAtIndex(int index) {
    try {
      return (Integer) getValueAtIndex.invoke(board, index);
    } catch (Throwable e) {
      throw new RuntimeException(e);
    }
  }

  boolean getGameBoardIsFull() {
    try {
      return (Boolean) getGameBoardIsFull.invoke(board);
    } catch (Throwable e) {
      throw new RuntimeException(e);
    }
  }

  private boolean getGameBoardHasChain(Integer playerId) {
    try {
      return (Boolean) getGameBoardHasChain.invoke(board, playerId);
    } catch (Throwable e) {
      throw new RuntimeException(e);
    }
  }

  @Override
  public String[] content() {
    String[] contents = new String[dimension() * dimension()];
    for (int i = 0; i < contents.length; i++) {
      contents[i] = getPlayerMarkerAtIndex(i);
    }
    return contents;
  }

  @Override
  public boolean hasPlayer(String playerMarker, int location) {
    // Rust indexes without a bounds check, and its panic aborts the JVM
    if (location < 0 || location >= dimension() * dimension()) {
      return false;
    }
    return Optional.ofNullable(getPlayerMarkerAtIndex(location))
        .filter(playerMarker::equals)
        .isPresent();
  }
}
