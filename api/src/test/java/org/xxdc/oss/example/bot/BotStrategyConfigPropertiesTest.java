package org.xxdc.oss.example.bot;

import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static io.proptastic.Proptastic.longs;
import static io.proptastic.Proptastic.optionals;
import static org.testng.Assert.assertEquals;

import java.util.Optional;
import org.testng.annotations.Test;

/** A limit is exceeded from the limit itself up; an unset limit is never exceeded. */
public class BotStrategyConfigPropertiesTest {

  @Test
  public void aLimitIsReachedAtTheLimit() {
    forAll(
            optionals(integers().atLeast(0).atMost(1000)),
            optionals(integers().atLeast(0).atMost(1000)),
            optionals(longs().atLeast(0).atMost(10_000)),
            integers().atLeast(-2).atMost(2).edges(-1, 0, 1))
        .tries(300)
        .id("config-limits")
        .check(
            (iterations, depth, millis, offset) -> {
              var config =
                  BotStrategyConfig.newBuilder()
                      .maxIterations(iterations.orElse(null))
                      .maxDepth(depth.orElse(null))
                      .maxTimeMillis(millis.orElse(null))
                      .build();
              assertEquals(config.hasMaxIterations(), iterations.isPresent());
              assertEquals(config.hasMaxDepth(), depth.isPresent());
              assertEquals(config.hasMaxTimeMillis(), millis.isPresent());
              int i = iterations.orElse(5) + offset;
              int d = depth.orElse(5) + offset;
              long t = millis.orElse(5L) + offset;
              assertEquals(config.exceedsMaxIterations(i), reached(iterations, i));
              assertEquals(config.exceedsMaxDepth(d), reached(depth, d));
              assertEquals(config.exceedsMaxTimeMillis(t), millis.isPresent() && t >= millis.get());
              assertEquals(config.getMaxIterations(), iterations.orElse(null));
              assertEquals(config.getMaxDepth(), depth.orElse(null));
              assertEquals(config.getMaxTimeMillis(), millis.orElse(null));
            });
  }

  private static boolean reached(Optional<Integer> limit, int value) {
    return limit.isPresent() && value >= limit.get();
  }
}
