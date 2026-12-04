package org.xxdc.oss.example;

import static io.proptastic.Proptastic.elements;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.lean;

import io.proptastic.Domain;
import java.nio.file.Files;
import java.nio.file.Path;
import org.testng.SkipException;
import org.testng.annotations.Test;
import org.xxdc.oss.example.bot.BotStrategy;

/**
 * The game against a model of it written in Lean (api/models/lean): on every reachable 3×3
 * position, the code's status and the result of perfect play are what the model says. The model's
 * rules are written to be read, and Lean checks the theorems beside them.
 */
public class LeanModelTest {

  /** A position, as the model reads it: its nine cells, row by row, X, O or _. */
  public record Position(String cells) {}

  /** What the code says of a position: its status, and how perfect play from it ends. */
  public record Answer(String status, String perfect) {}

  private static final Domain<Position> POSITIONS =
      elements(
          Boards.REACHABLE_3X3.stream().map(s -> new Position(Boards.cells(s.board()))).toList());

  @Test
  public void theGameFollowsTheLeanModel() {
    if (!Files.isExecutable(Path.of("models/lean/.lake/build/bin/tic-tac-toe"))) {
      if (System.getenv("CI") != null) {
        throw new AssertionError("the Lean model isn't built: run lake build in api/models/lean");
      }
      throw new SkipException("the Lean model isn't built: run lake build in api/models/lean");
    }
    forAll(POSITIONS)
        .exhaustively()
        .id("lean-model")
        .follows(lean("TicTacToe"), LeanModelTest::answer);
  }

  static Answer answer(Position position) {
    GameState state = Boards.state(position.cells());
    String status =
        state.board().hasChain("X")
            ? "x-wins"
            : state.board().hasChain("O") ? "o-wins" : state.isTerminal() ? "draw" : "ongoing";
    // Perfect play from here: AlphaBeta for both sides, to the end
    GameState end = state;
    while (!end.isTerminal()) {
      end = end.afterPlayerMoves(BotStrategy.ALPHABETA.applyAsInt(end));
    }
    String perfect = end.board().hasChain("X") ? "x" : end.board().hasChain("O") ? "o" : "draw";
    return new Answer(status, perfect);
  }
}
