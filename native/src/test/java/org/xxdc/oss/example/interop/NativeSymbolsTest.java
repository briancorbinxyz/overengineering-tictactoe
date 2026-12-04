package org.xxdc.oss.example.interop;

import static io.proptastic.Proptastic.elements;
import static io.proptastic.Proptastic.forAll;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.ref.Cleaner;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.testng.annotations.Test;
import org.xxdc.oss.example.interop.loader.NativeLoader;

/** The board's binding to the Rust library: a missing function, and freeing a board. */
public class NativeSymbolsTest {

  private static final SymbolLookup LIBRARY =
      NativeLoader.loadLibrary(TicTacToeLibrary.LIBRARY_NAME, Arena.ofAuto());

  private static final List<String> FUNCTIONS =
      List.of(
          "new_game_board",
          "free_game_board",
          "get_game_board_dimension",
          "get_game_board_with_value_at_index",
          "get_game_board_value_at_index",
          "get_game_board_is_full",
          "get_game_board_has_chain");

  /** A library missing any one of the board's functions is refused, naming that function. */
  @Test
  public void aMissingFunctionIsNamed() {
    forAll(elements(FUNCTIONS))
        .exhaustively()
        .id("native-missing-function")
        .check(
            missing -> {
              SymbolLookup without =
                  name -> name.equals(missing) ? Optional.empty() : LIBRARY.find(name);
              var e =
                  expectThrows(
                      IllegalArgumentException.class,
                      () -> new TicTacToeGameBoard(3, 3, without, Cleaner.create()));
              assertTrue(e.getMessage().contains(missing), e.getMessage());
            });
  }

  static final List<MemorySegment> FREED = new ArrayList<>();

  static void free(MemorySegment board) {
    FREED.add(board);
  }

  static void failToFree(MemorySegment board) {
    throw new IllegalStateException("cannot free");
  }

  @Test
  public void cleanupFreesItsBoardOnce() throws Exception {
    MethodHandle free =
        MethodHandles.lookup()
            .findStatic(
                NativeSymbolsTest.class,
                "free",
                MethodType.methodType(void.class, MemorySegment.class));
    MemorySegment board = MemorySegment.ofAddress(42);
    FREED.clear();
    new TicTacToeGameBoard.CleanupTask(board, free).run();
    assertEquals(FREED.size(), 1);
    assertSame(FREED.getFirst(), board);
  }

  @Test
  public void cleanupThatFailsIsLoggedNotThrown() throws Exception {
    MethodHandle fail =
        MethodHandles.lookup()
            .findStatic(
                NativeSymbolsTest.class,
                "failToFree",
                MethodType.methodType(void.class, MemorySegment.class));
    // The Cleaner's thread must not die of it: run() logs the failure
    new TicTacToeGameBoard.CleanupTask(MemorySegment.ofAddress(42), fail).run();
  }
}
