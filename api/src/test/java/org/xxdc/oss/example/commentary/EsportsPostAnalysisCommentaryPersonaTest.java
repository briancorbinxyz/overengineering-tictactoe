package org.xxdc.oss.example.commentary;

import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static org.testng.Assert.assertEquals;

import org.testng.annotations.Test;

public class EsportsPostAnalysisCommentaryPersonaTest {

  private final EsportsPostAnalysisCommentaryPersona persona =
      new EsportsPostAnalysisCommentaryPersona();

  /**
   * English ordinals: a number whose last two digits are 11, 12 or 13 takes "th" (11th, 112th,
   * 1013th); any other takes "st", "nd" or "rd" after a last digit of 1, 2 or 3, else "th". The
   * edges are where the teens rule bites past the first hundred.
   */
  @Test
  public void ordinalSuffixFollowsTheLastTwoDigits() {
    forAll(integers().atLeast(1).edges(11, 12, 13, 111, 112, 113, 1011))
        .example(111)
        .id("esports-ordinal-suffix")
        .check(n -> assertEquals(persona.withOrdinal(n), n + suffix(n)));
  }

  private static String suffix(int n) {
    if (n % 100 >= 11 && n % 100 <= 13) {
      return "th";
    }
    return switch (n % 10) {
      case 1 -> "st";
      case 2 -> "nd";
      case 3 -> "rd";
      default -> "th";
    };
  }
}
