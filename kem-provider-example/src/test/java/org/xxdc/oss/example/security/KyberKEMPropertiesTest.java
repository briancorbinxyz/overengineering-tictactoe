package org.xxdc.oss.example.security;

import static io.proptastic.Proptastic.any;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Security;
import javax.crypto.DecapsulateException;
import javax.crypto.KEM;
import org.bouncycastle.pqc.jcajce.provider.BouncyCastlePQCProvider;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/** The Kyber KEM provider's contract, at every level, over every length and slice. */
public class KyberKEMPropertiesTest {

  private static final java.util.Map<KyberParams, KeyPair> KEYS =
      new java.util.EnumMap<>(KyberParams.class);

  @BeforeClass
  public static void registerAndGenerateKeys() throws Exception {
    Security.addProvider(new BouncyCastlePQCProvider());
    // addProvider ignores a name already registered: replace it, so this class is tested
    Security.removeProvider("BCPQC.KEM");
    Security.addProvider(new KyberKEMProvider());
    for (KyberParams level : KyberParams.values()) {
      var generator = KeyPairGenerator.getInstance("Kyber", "BCPQC");
      generator.initialize(level.spec());
      KEYS.put(level, generator.generateKeyPair());
    }
  }

  private static KEM kem() throws Exception {
    return KEM.getInstance("Kyber", "BCPQC.KEM");
  }

  @Test
  public void encodedParamsReadBack() {
    forAll(any(KyberParams.class))
        .exhaustively()
        .id("kyber-params-encode")
        .check(level -> assertEquals(KyberParams.fromEncoded(level.encode()), level));
  }

  /** At each level, a ciphertext of any other length is refused, not decapsulated. */
  @Test
  public void aCiphertextOfAnyOtherLengthIsRefused() {
    for (KyberParams level : KyberParams.values()) {
      forAll(integers().atLeast(0).atMost(4096).excluding(level.ciphertextBytes()))
          .exhaustively()
          .id("kyber-wrong-length-" + level.name())
          .check(
              length -> {
                var decapsulator = kem().newDecapsulator(KEYS.get(level).getPrivate());
                assertThrows(
                    DecapsulateException.class, () -> decapsulator.decapsulate(new byte[length]));
              });
    }
  }

  /**
   * At each level, any slice {@code from ≤ to} of the 32-byte secret is what both sides get, of
   * length {@code to - from}; any other pair is refused.
   */
  @Test
  public void everySliceOfTheSecretAgrees() {
    forAll(
            any(KyberParams.class),
            integers().atLeast(-1).atMost(33),
            integers().atLeast(-1).atMost(33))
        // An empty slice threw IllegalArgumentException("Empty key")
        .example(KyberParams.Kyber512, 0, 0)
        .exhaustively()
        .id("kyber-slices")
        .check(
            (level, from, to) -> {
              KeyPair keys = KEYS.get(level);
              var encapsulator = kem().newEncapsulator(keys.getPublic());
              var decapsulator = kem().newDecapsulator(keys.getPrivate());
              if (0 <= from && from <= to && to <= KyberParams.SECRET_BYTES) {
                var sent = encapsulator.encapsulate(from, to, "AES");
                var received = decapsulator.decapsulate(sent.encapsulation(), from, to, "AES");
                assertEquals(sent.key().getEncoded().length, to - from);
                assertEquals(received.getEncoded(), sent.key().getEncoded());
              } else {
                assertThrows(
                    IndexOutOfBoundsException.class,
                    () -> encapsulator.encapsulate(from, to, "AES"));
                byte[] ciphertext = encapsulator.encapsulate().encapsulation();
                assertThrows(
                    IndexOutOfBoundsException.class,
                    () -> decapsulator.decapsulate(ciphertext, from, to, "AES"));
              }
            });
  }
}
