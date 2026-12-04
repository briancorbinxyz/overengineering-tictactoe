package org.xxdc.oss.example;

import static io.proptastic.Proptastic.elements;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static io.proptastic.Proptastic.lists;
import static io.proptastic.Proptastic.oneOf;
import static io.proptastic.Proptastic.strings;
import static io.proptastic.bounds.Bounds.atMost;
import static org.testng.Assert.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import org.testng.annotations.Test;

/**
 * A human player typing at standard input gets the first legal cell they type: lines that aren't a
 * number, or name a taken or off-board cell, are asked again.
 */
public class HumanPlayerPropertiesTest {

  private static final GameState STATE = Boards.state("XO__X____");

  @Test
  public void theFirstLegalLineIsTheMove() {
    forAll(
            lists(
                    oneOf(
                        strings().singleLine(),
                        integers().atLeast(-3).atMost(12).map(String::valueOf),
                        elements("0", "1", "4")))
                .ofSize(atMost(6)),
            elements(STATE.board().availableMoves()))
        .tries(200)
        .id("human-first-legal-line")
        .check(
            (noise, legal) -> {
              var lines = new ArrayList<>(noise);
              lines.add(String.valueOf(legal));
              int expected =
                  lines.stream()
                      .map(HumanPlayerPropertiesTest::cell)
                      .filter(STATE.board()::isValidMove)
                      .findFirst()
                      .orElseThrow();
              InputStream stdin = System.in;
              try {
                System.setIn(
                    new ByteArrayInputStream(
                        (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8)));
                assertEquals(new HumanPlayer().nextMove(STATE), expected);
              } finally {
                System.setIn(stdin);
              }
            });
  }

  private static int cell(String line) {
    try {
      return Integer.parseInt(line);
    } catch (NumberFormatException e) {
      return -1;
    }
  }
}
