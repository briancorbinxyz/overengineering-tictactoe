package org.xxdc.oss.example.security;

import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertTrue;

import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Security;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import javax.crypto.KEM;
import org.bouncycastle.pqc.jcajce.provider.BouncyCastlePQCProvider;
import org.bouncycastle.pqc.jcajce.spec.KyberParameterSpec;
import org.testng.annotations.Test;
import org.xxdc.oss.example.transport.DuplexMessageHandler;
import org.xxdc.oss.example.transport.SecureBouncyCastleKyberClient;
import org.xxdc.oss.example.transport.SecureBouncyCastleKyberServer;

/** What the Bouncy Castle Kyber channel sets up, and the randomness the encapsulator is given. */
public class KyberProvidersTest {

  private static final String[] PROVIDERS = {"BC", "BCPQC", "BCPQC.KEM"};

  /** Each end of the channel registers the three providers it needs, whatever was there. */
  @Test
  public void eachEndRegistersItsProviders() {
    for (Consumer<DuplexMessageHandler> end :
        new Consumer[] {
          (Consumer<DuplexMessageHandler>) SecureBouncyCastleKyberClient::new,
          (Consumer<DuplexMessageHandler>) SecureBouncyCastleKyberServer::new
        }) {
      for (String name : PROVIDERS) {
        Security.removeProvider(name);
      }
      end.accept(new DuplexMessageHandler(null, null));
      for (String name : PROVIDERS) {
        assertNotNull(Security.getProvider(name), name + " is registered");
      }
    }
  }

  /** An encapsulator given a source of randomness draws from it. */
  @Test
  public void theGivenRandomnessIsUsed() throws Exception {
    Security.addProvider(new BouncyCastlePQCProvider());
    Security.removeProvider("BCPQC.KEM");
    Security.addProvider(new KyberKEMProvider());
    var generator = KeyPairGenerator.getInstance("Kyber", "BCPQC");
    generator.initialize(KyberParameterSpec.kyber512);
    var keys = generator.generateKeyPair();
    var draws = new AtomicInteger();
    var counting =
        new SecureRandom() {
          @Override
          public void nextBytes(byte[] bytes) {
            draws.incrementAndGet();
            super.nextBytes(bytes);
          }
        };
    KEM.getInstance("Kyber", "BCPQC.KEM").newEncapsulator(keys.getPublic(), counting).encapsulate();
    assertTrue(draws.get() > 0, "the encapsulator drew from the randomness it was given");
  }
}
