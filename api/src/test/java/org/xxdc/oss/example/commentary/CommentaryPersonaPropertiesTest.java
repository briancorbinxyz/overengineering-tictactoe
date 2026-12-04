package org.xxdc.oss.example.commentary;

import static io.proptastic.Proptastic.domain;
import static io.proptastic.Proptastic.elements;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static io.proptastic.Proptastic.oneOf;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

import io.proptastic.Domain;
import java.util.List;
import org.testng.annotations.Test;
import org.xxdc.oss.example.Boards;
import org.xxdc.oss.example.GameState;
import org.xxdc.oss.example.analysis.StrategicTurningPoint;
import org.xxdc.oss.example.analysis.StrategicTurningPoint.CenterSquareControl;
import org.xxdc.oss.example.analysis.StrategicTurningPoint.GameWon;
import org.xxdc.oss.example.analysis.StrategicTurningPoint.ImmediateLossPrevention;

/** Every persona comments on every kind of turning point, naming who made it. */
public class CommentaryPersonaPropertiesTest {

  private static final List<CommentaryPersona> PERSONAS =
      List.of(
          new DefaultAckCommentaryPersona(),
          new DefaultLiveCommentaryPersona(),
          new DefaultPostAnalysisCommentaryPersona(),
          new EsportsLiveCommentaryPersona(),
          new EsportsPostAnalysisCommentaryPersona());

  private interface Make {
    StrategicTurningPoint of(String player, GameState state, int move);
  }

  private static Domain<StrategicTurningPoint> turningPoints(Make make) {
    return domain(
        source -> {
          String player = source.draw(elements("X", "O"));
          GameState state = source.draw(elements(Boards.REACHABLE_3X3));
          int move = source.draw(integers().atLeast(1).atMost(9));
          return make.of(player, state, move);
        });
  }

  @Test
  public void everyPersonaNamesThePlayer() {
    forAll(
            elements(PERSONAS).writtenAs(p -> "new " + p.getClass().getSimpleName() + "()"),
            oneOf(
                turningPoints(GameWon::new),
                turningPoints(CenterSquareControl::new),
                turningPoints(ImmediateLossPrevention::new)))
        .tries(300)
        .id("personas-name-the-player")
        .check(
            (persona, point) -> {
              String comment = persona.comment(point);
              assertFalse(comment.isBlank());
              assertTrue(comment.contains(point.playerMarker()), comment);
            });
  }

  /** The kinds of turning point, each made from a player, a state and a move number. */
  private static final List<Make> KINDS =
      List.of(GameWon::new, CenterSquareControl::new, ImmediateLossPrevention::new);

  /**
   * Every persona, every kind of turning point, every move number of a 3×3 game and the teens: all
   * of them, whatever the number of tries a profile gives.
   */
  @Test
  public void everyPersonaCommentsOnEveryKind() {
    GameState state = Boards.state("XO_X_____");
    forAll(
            elements(PERSONAS).writtenAs(p -> "new " + p.getClass().getSimpleName() + "()"),
            elements(0, 1, 2),
            integers().atLeast(1).atMost(13))
        .exhaustively()
        .id("personas-every-kind")
        .check(
            (persona, kind, move) -> {
              String comment = persona.comment(KINDS.get(kind).of("O", state, move));
              assertFalse(comment.isBlank());
              assertTrue(comment.contains("O"), comment);
            });
  }
}
