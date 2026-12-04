package org.xxdc.oss.example.security;

import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertThrows;

import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.stream.IntStream;
import org.bouncycastle.pqc.jcajce.spec.KyberParameterSpec;
import org.testng.annotations.Test;
import org.xxdc.oss.example.security.KyberKEMSpi.KyberEncapsulatorDecapsulatorSpi;

/** How the provider handles the shared secret, and which Kyber levels it knows. */
public class KyberSecretsTest {

  /**
   * Any slice of a secret is what the caller asked for, and the whole secret's buffer is zeros by
   * the time the slice is handed back.
   */
  @Test
  public void aSliceLeavesTheSecretZeroed() {
    forAll(integers().atLeast(0).atMost(32), integers().atLeast(0).atMost(32))
        .exhaustively()
        .id("kyber-slice-zeroes")
        .check(
            (from, to) -> {
              if (from > to) {
                return;
              }
              byte[] secret = new byte[32];
              IntStream.range(0, 32).forEach(i -> secret[i] = (byte) (i + 1));
              byte[] expected = Arrays.copyOfRange(secret, from, to);
              var key = KyberEncapsulatorDecapsulatorSpi.slice(secret, from, to, "AES");
              assertEquals(key.getEncoded(), expected);
              assertEquals(key.getAlgorithm(), "AES");
              assertEquals(secret, new byte[32], "the whole secret is zeroed");
            });
  }

  /**
   * Every Kyber spec Bouncy Castle offers maps to exactly one level: a level a Bouncy Castle
   * upgrade adds fails here until KyberParams knows it.
   */
  @Test
  public void everyBouncyCastleSpecIsALevel() throws Exception {
    int specs = 0;
    for (var field : KyberParameterSpec.class.getFields()) {
      if (Modifier.isStatic(field.getModifiers()) && field.getType() == KyberParameterSpec.class) {
        var spec = (KyberParameterSpec) field.get(null);
        var level = KyberParams.byKyberParameterSpec(spec);
        assertSame(level.spec(), spec, field.getName());
        long matching = Arrays.stream(KyberParams.values()).filter(p -> p.spec() == spec).count();
        assertEquals(matching, 1L, field.getName());
        specs++;
      }
    }
    assertEquals(specs, KyberParams.values().length, "a level for each spec, and no more");
  }

  @Test
  public void aNameThatIsNoLevelIsRefused() {
    var e =
        org.testng.Assert.expectThrows(
            IllegalArgumentException.class, () -> KyberParams.byName("kyber9999"));
    assertEquals(e.getMessage(), "Not a Kyber level: kyber9999");
    assertThrows(IllegalArgumentException.class, () -> KyberParams.byName(""));
  }
}
