package org.xxdc.oss.example;

import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.maps;
import static io.proptastic.Proptastic.strings;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;

import java.util.HashMap;
import org.testng.annotations.Test;

/** A built context holds every entry put in it, a null value as "", and can't be changed. */
public class GameContextPropertiesTest {

  @Test
  public void aContextHoldsWhatWasPut() {
    forAll(strings(), maps(strings(), strings()), strings())
        .tries(200)
        .id("context-holds-entries")
        .check(
            (id, entries, nullKey) -> {
              var built =
                  new GameContext.Builder().id(id).putAll(entries).put(nullKey, null).build();
              var expected = new HashMap<>(entries);
              expected.put(nullKey, "");
              assertEquals(built.id(), id);
              assertEquals(built.metadata(), expected);
              assertThrows(
                  UnsupportedOperationException.class, () -> built.metadata().put("k", "v"));
            });
  }

  @Test
  public void aContextNeedsAnId() {
    assertThrows(NullPointerException.class, () -> new GameContext.Builder().build());
    assertThrows(NullPointerException.class, () -> new GameContext.Builder().put(null, "v"));
    assertEquals(new GameContext.Builder().id("g").putAll(null).build().metadata().size(), 0);
  }
}
