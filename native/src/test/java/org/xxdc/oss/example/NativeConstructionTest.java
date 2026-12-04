package org.xxdc.oss.example;

import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static org.testng.Assert.assertEquals;

import org.testng.annotations.Test;

public class NativeConstructionTest {

  /** A board size the local board refuses, the native board refuses too, before Rust sees it. */
  @Test
  public void bothBoardsRefuseTheSameSizes() {
    forAll(integers().atLeast(-3).atMost(6), integers().atLeast(-3).atMost(7))
        // Rust took 0x0 boards, and negative sizes as huge unsigned ones (an abort)
        .example(0, 0)
        .exhaustively()
        .id("native-refuses-sizes")
        .check(
            (dimension, chainLength) ->
                assertEquals(
                    refused(() -> new GameBoardNativeImpl(dimension, chainLength)),
                    refused(() -> new GameBoardLocalImpl(dimension, chainLength)),
                    dimension + "x" + dimension + ", " + chainLength + " in a row"));
  }

  private static boolean refused(Runnable make) {
    try {
      make.run();
      return false;
    } catch (IllegalArgumentException e) {
      return true;
    }
  }
}
