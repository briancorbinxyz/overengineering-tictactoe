package org.xxdc.oss.example;

import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.record;
import static io.proptastic.Proptastic.step;
import static io.proptastic.Proptastic.steps;
import static io.proptastic.Proptastic.thread;

import io.proptastic.Steps;
import org.testng.annotations.Test;

/**
 * Player ids handed out on two threads at once are what some one-at-a-time order of the same calls
 * would hand out: no id twice, none skipped. The proptastic agent (see the api build) lets the
 * threads switch at each of PlayerIds' field reads and writes, not only between calls.
 */
public class PlayerIdsConcurrencyTest {

  static Steps<PlayerIds> ids() {
    return steps(() -> new PlayerIds(1))
        .step("next", ids -> record(ids.getNextIdAndIncrement()))
        .step("peek", ids -> record(ids.getNextId()));
  }

  @Test
  public void idsDrawnOnTwoThreadsAreDistinct() {
    forAll(ids())
        .threads(2)
        .example(thread(step("next"), step("next")), thread(step("next"), step("peek")))
        .id("player-ids-two-threads")
        .check();
  }
}
