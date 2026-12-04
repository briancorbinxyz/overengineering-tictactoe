package org.xxdc.oss.example.commentary;

import org.xxdc.oss.example.analysis.StrategicTurningPoint;

/**
 * Persona that provides esports-style post-game analysis commentary on a strategic turning point in the game.
 */
public class EsportsPostAnalysisCommentaryPersona implements CommentaryPersona {

  @Override
  public String comment(StrategicTurningPoint turningPoint) {
    return switch (turningPoint) {
      case StrategicTurningPoint.GameWon _ ->
          "With a well-timed %s move, %s takes the game!"
              .formatted(withOrdinal(turningPoint.moveNumber()), turningPoint.playerMarker());
      case StrategicTurningPoint.CenterSquareControl _ ->
          "After the %s move %s seized the high ground - in textbook tic-tac-toe strategy by taking control of the critical center square."
              .formatted(withOrdinal(turningPoint.moveNumber()), turningPoint.playerMarker());
      case StrategicTurningPoint.ImmediateLossPrevention _ ->
          "With the %s move of the game %s made a critical defensive play that prevented an immediate loss. Clutch!"
              .formatted(withOrdinal(turningPoint.moveNumber()), turningPoint.playerMarker());
    };
  }

  public String withOrdinal(int number) {
    // 11th, 12th and 13th, and so 111th, 112th, 1013th: the last two digits decide first
    int lastTwoDigits = number % 100;
    String suffix =
        (lastTwoDigits >= 11 && lastTwoDigits <= 13)
            ? "th"
            : switch (number % 10) {
              case 1 -> "st";
              case 2 -> "nd";
              case 3 -> "rd";
              default -> "th";
            };
    return number + suffix;
  }

  /** The persona's name, the same in every run. */
  @Override
  public String toString() {
    return "EsportsPostAnalysisCommentaryPersona";
  }
}
