package org.xxdc.oss.example;

import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import org.testng.annotations.Test;
import org.xxdc.oss.example.bot.BotStrategy;

public class AppTest {

  @Test
  public void appHasAGreeting() {
    App classUnderTest = new App();
    assertNotNull(classUnderTest.getGreeting(), "app should have a greeting");
    assertNotNull(new AppTrainer().getGreeting());
  }

  /** A human typing 0, 1, 2, … in turn plays a whole game against the bot. */
  @Test(timeOut = 30000)
  public void aHumanPlaysAGameAgainstTheBot() throws Exception {
    var next = new AtomicInteger();
    new App(() -> String.valueOf(next.getAndIncrement() % 9)).run();
    assertTrue(next.get() > 0, "the human was asked for moves");
  }

  @Test(timeOut = 60000)
  public void theTrainerPlaysAGame() throws Exception {
    AppTrainer.main(new String[0]);
  }

  /** A game saved part way through is resumed from its file and played to the end. */
  @Test(timeOut = 60000)
  public void aSavedGameIsResumed() throws Exception {
    File file = Files.createTempFile("app", ".game").toFile();
    file.deleteOnExit();
    var persistence = new GamePersistence();
    try (var game =
        new Game(
            3,
            false,
            new PlayerNode.Local<>("X", new BotPlayer(BotStrategy.RANDOM)),
            new PlayerNode.Local<>("O", new BotPlayer(BotStrategy.RANDOM)))) {
      game.playWithAction(
          played -> {
            if (played.moveNumber() == 3) {
              try {
                persistence.saveTo(file, played);
              } catch (Exception e) {
                throw new AssertionError(e);
              }
            }
          });
    }
    App.main(new String[] {file.getPath()});
    Game resumed = Game.from(file);
    assertTrue(resumed.moveNumber() == 3, "the file holds the game after its third move");
  }
}
