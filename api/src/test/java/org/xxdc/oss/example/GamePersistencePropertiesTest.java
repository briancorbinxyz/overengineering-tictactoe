package org.xxdc.oss.example;

import static io.proptastic.Proptastic.elements;
import static io.proptastic.Proptastic.forAll;
import static org.testng.Assert.assertEquals;

import io.proptastic.Domain;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import org.testng.annotations.Test;
import org.xxdc.oss.example.bot.BotStrategy;

/** A saved game loads back as it was: its id, its move number and every state of its history. */
public class GamePersistencePropertiesTest {

  /** A bot strategy by the name of its constant in {@link BotStrategy}. */
  public record Strategy(String name, ToIntFunction<GameState> function) {
    @Override
    public String toString() {
      return name;
    }
  }

  private static final List<Strategy> STRATEGIES =
      List.of(
          new Strategy("RANDOM", BotStrategy.RANDOM),
          new Strategy("MINIMAX", BotStrategy.MINIMAX),
          new Strategy("ALPHABETA", BotStrategy.ALPHABETA),
          new Strategy("MAXN", BotStrategy.MAXN),
          new Strategy("PARANOID", BotStrategy.PARANOID));

  private static final Domain<Strategy> BOTS =
      elements(STRATEGIES).writtenAs(s -> "STRATEGIES.get(" + STRATEGIES.indexOf(s) + ")");

  @Test
  public void aSavedGameLoadsBackAfterEveryMove() {
    forAll(BOTS, BOTS)
        // Failed for any pair before the strategies were serializable
        .example(STRATEGIES.get(0), STRATEGIES.get(0))
        .exhaustively()
        .id("save-load-every-move")
        .check(
            (x, o) -> {
              File file = Files.createTempFile("game", ".game").toFile();
              file.deleteOnExit();
              var persistence = new GamePersistence();
              var game =
                  new Game(
                      3,
                      false,
                      new PlayerNode.Local<>("X", new BotPlayer(x.function())),
                      new PlayerNode.Local<>("O", new BotPlayer(o.function())));
              game.playWithAction(
                  played -> {
                    try {
                      persistence.saveTo(file, played);
                      Game loaded = persistence.loadFrom(file);
                      assertEquals(loaded.id(), played.id());
                      assertEquals(loaded.moveNumber(), played.moveNumber());
                      assertEquals(cells(loaded), cells(played));
                    } catch (Exception e) {
                      throw new AssertionError("save and load failed: " + e, e);
                    }
                  });
            });
  }

  private static List<String> cells(Game game) {
    var cells = new ArrayList<String>();
    for (GameState state : game.history()) {
      cells.add(
          Boards.cells(state.board()) + "/" + state.currentPlayerIndex() + "/" + state.lastMove());
    }
    return cells;
  }
}
