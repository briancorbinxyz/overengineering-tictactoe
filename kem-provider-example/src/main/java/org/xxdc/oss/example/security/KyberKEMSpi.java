package org.xxdc.oss.example.security;

import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Arrays;
import java.util.Objects;
import javax.crypto.DecapsulateException;
import javax.crypto.KEM.Encapsulated;
import javax.crypto.KEMSpi;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.bouncycastle.jcajce.SecretKeyWithEncapsulation;
import org.bouncycastle.jcajce.interfaces.MLKEMKey;
import org.bouncycastle.jcajce.spec.KEMExtractSpec;
import org.bouncycastle.jcajce.spec.KEMGenerateSpec;
import org.bouncycastle.jcajce.spec.MLKEMParameterSpec;

/**
 * Implements the Kyber Key Encapsulation Mechanism (KEM) as a Java Cryptography Extension (JCE)
 * provider. The `KyberKEMSpi` class provides the implementation of the `KEMSpi` interface, which
 * allows for the creation of Kyber-based encapsulators and decapsulators.
 *
 * <p>The `KyberEncapsulatorDecapsulatorSpi` inner class implements the actual encapsulation and
 * decapsulation logic, using the Bouncy Castle provider's ML-KEM (FIPS 203, the standardized Kyber)
 * for the underlying algorithm.
 *
 * <p>The key decides the Kyber level. A {@link MLKEMParameterSpec} is optional: when given, it must
 * name the key's own level; when {@code null}, the key's level is used.
 *
 * @author Brian Corbin
 */
public class KyberKEMSpi implements KEMSpi {

  /** Constructs a new KyberKEMSpi instance. */
  public KyberKEMSpi() {}

  @Override
  public EncapsulatorSpi engineNewEncapsulator(
      PublicKey publicKey, AlgorithmParameterSpec spec, SecureRandom secureRandom)
      throws InvalidAlgorithmParameterException, InvalidKeyException {
    var level = levelOf(publicKey, spec);
    return new KyberEncapsulatorDecapsulatorSpi(publicKey, level, secureRandom);
  }

  @Override
  public DecapsulatorSpi engineNewDecapsulator(PrivateKey privateKey, AlgorithmParameterSpec spec)
      throws InvalidAlgorithmParameterException, InvalidKeyException {
    var level = levelOf(privateKey, spec);
    return new KyberEncapsulatorDecapsulatorSpi(privateKey, level);
  }

  /**
   * Returns the key's Kyber level, after checking the key is a Kyber key and that the spec, if
   * there is one, names the same level.
   */
  private static KyberParams levelOf(Key key, AlgorithmParameterSpec spec)
      throws InvalidAlgorithmParameterException, InvalidKeyException {
    if (key == null) {
      throw new InvalidKeyException("input key is null");
    }
    if (!(key instanceof MLKEMKey kyberKey)) {
      throw new InvalidKeyException("Not an ML-KEM key: " + key.getAlgorithm());
    }
    var keyLevel = KyberParams.byKyberParameterSpec(kyberKey.getParameterSpec());
    return switch (spec) {
      case null -> keyLevel;
      case MLKEMParameterSpec kSpec when kSpec.getName().equals(keyLevel.spec().getName()) ->
          keyLevel;
      case MLKEMParameterSpec kSpec ->
          throw new InvalidAlgorithmParameterException(
              "The key is " + keyLevel.spec().getName() + " but the spec says " + kSpec.getName());
      default ->
          throw new InvalidAlgorithmParameterException(
              "Incompatible spec " + spec.getClass() + " for Kyber.");
    };
  }

  static class KyberEncapsulatorDecapsulatorSpi implements EncapsulatorSpi, DecapsulatorSpi {

    private static final int SECRET_BITS = KyberParams.SECRET_BYTES * Byte.SIZE;

    private final PublicKey publicKey;

    private final PrivateKey privateKey;

    private final KyberParams level;

    private final SecureRandom random;

    /**
     * Constructs a new `KyberEncapsulatorDecapsulatorSpi` instance with the given public key, Kyber
     * level, and secure random number generator.
     *
     * @param publicKey the public key to use for encapsulation
     * @param level the key's Kyber level
     * @param random the secure random number generator to use, or {@code null} for the default
     */
    KyberEncapsulatorDecapsulatorSpi(PublicKey publicKey, KyberParams level, SecureRandom random) {
      this.publicKey = publicKey;
      this.privateKey = null;
      this.level = level;
      this.random = random;
    }

    /**
     * Constructs a new `KyberEncapsulatorDecapsulatorSpi` instance with the given private key and
     * Kyber level.
     *
     * @param privateKey the private key to use for decapsulation
     * @param level the key's Kyber level
     */
    KyberEncapsulatorDecapsulatorSpi(PrivateKey privateKey, KyberParams level) {
      this.publicKey = null;
      this.privateKey = privateKey;
      this.level = level;
      this.random = null;
    }

    @Override
    public Encapsulated engineEncapsulate(int from, int to, String algorithm) {
      checkSlice(from, to, algorithm);
      try {
        KeyGenerator keyGenerator = KeyGenerator.getInstance("ML-KEM", "BC");
        // No KDF: the secret is ML-KEM's own shared secret, as the JDK's KEM gives it
        KEMGenerateSpec kemGenerateSpec =
            new KEMGenerateSpec.Builder(publicKey, level.spec().getName(), SECRET_BITS)
                .withNoKdf()
                .build();
        if (random == null) {
          keyGenerator.init(kemGenerateSpec);
        } else {
          keyGenerator.init(kemGenerateSpec, random);
        }
        var key = (SecretKeyWithEncapsulation) keyGenerator.generateKey();
        return new Encapsulated(
            slice(key.getEncoded(), from, to, algorithm), key.getEncapsulation(), level.encode());
      } catch (NoSuchAlgorithmException
          | NoSuchProviderException
          | InvalidAlgorithmParameterException e) {
        throw new UnsupportedOperationException(e);
      }
    }

    @Override
    public SecretKey engineDecapsulate(byte[] encapsulation, int from, int to, String algorithm)
        throws DecapsulateException {
      Objects.requireNonNull(encapsulation, "encapsulation");
      checkSlice(from, to, algorithm);
      if (encapsulation.length != level.ciphertextBytes()) {
        throw new DecapsulateException(
            "Expected a "
                + level.ciphertextBytes()
                + "-byte "
                + level
                + " ciphertext, got "
                + encapsulation.length
                + " bytes.");
      }
      try {
        KeyGenerator keyGenerator = KeyGenerator.getInstance("ML-KEM", "BC");
        KEMExtractSpec kemExtractSpec =
            new KEMExtractSpec.Builder(
                    privateKey, encapsulation, level.spec().getName(), SECRET_BITS)
                .withNoKdf()
                .build();
        keyGenerator.init(kemExtractSpec);
        return slice(keyGenerator.generateKey().getEncoded(), from, to, algorithm);
      } catch (NoSuchAlgorithmException
          | NoSuchProviderException
          | InvalidAlgorithmParameterException e) {
        throw new DecapsulateException("Failed whilst decapsulating.", e);
      }
    }

    @Override
    public int engineSecretSize() {
      return KyberParams.SECRET_BYTES;
    }

    @Override
    public int engineEncapsulationSize() {
      return level.ciphertextBytes();
    }

    /** Checks a requested slice as {@link KEMSpi} requires, before any work is done. */
    private static void checkSlice(int from, int to, String algorithm) {
      Objects.checkFromToIndex(from, to, KyberParams.SECRET_BYTES);
      Objects.requireNonNull(algorithm, "algorithm");
    }

    /**
     * The caller's slice of the shared secret, labelled with the caller's algorithm. The secret's
     * buffer is zeroed before this returns, so the whole secret doesn't stay in memory beside the
     * slice; the caller hands over the buffer and doesn't read it again.
     */
    static SecretKey slice(byte[] secret, int from, int to, String algorithm) {
      try {
        // SecretKeySpec refuses an empty array, but KEMSpi allows from == to, as the JDK's own
        // ML-KEM does: that slice is an empty key
        return from == to
            ? new EmptySecretKey(algorithm)
            : new SecretKeySpec(Arrays.copyOfRange(secret, from, to), algorithm);
      } finally {
        Arrays.fill(secret, (byte) 0);
      }
    }
  }

  /** The empty slice of a shared secret: a key of no bytes. */
  private record EmptySecretKey(String algorithm) implements SecretKey {
    private static final long serialVersionUID = 1L;

    @Override
    public String getAlgorithm() {
      return algorithm;
    }

    @Override
    public String getFormat() {
      return "RAW";
    }

    @Override
    public byte[] getEncoded() {
      return new byte[0];
    }
  }
}
