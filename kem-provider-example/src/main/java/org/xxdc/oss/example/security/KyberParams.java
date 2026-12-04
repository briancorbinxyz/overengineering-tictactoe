package org.xxdc.oss.example.security;

import java.nio.charset.StandardCharsets;
import java.security.spec.AlgorithmParameterSpec;
import org.bouncycastle.pqc.crypto.crystals.kyber.KyberParameters;
import org.bouncycastle.pqc.jcajce.spec.KyberParameterSpec;

/**
 * Unify the bouncy castle kyber parameters, spec and JDK {@code AlgorithmParameterSpec}.
 *
 * <p>Each level carries its own facts: the Bouncy Castle parameters, the matching {@link
 * KyberParameterSpec}, and the length in bytes of its ciphertext (the encapsulation). Every level
 * shares a 32-byte secret.
 *
 * @author Brian Corbin
 */
public enum KyberParams {
  /** Kyber-512 */
  Kyber512(KyberParameters.kyber512, KyberParameterSpec.kyber512, 768),
  /** Kyber-768 */
  Kyber768(KyberParameters.kyber768, KyberParameterSpec.kyber768, 1088),
  /** Kyber-1024 */
  Kyber1024(KyberParameters.kyber1024, KyberParameterSpec.kyber1024, 1568);

  /** The length in bytes of the shared secret, the same at every level. */
  public static final int SECRET_BYTES = 32;

  private final KyberParameters params;

  private final KyberParameterSpec spec;

  private final int ciphertextBytes;

  KyberParams(KyberParameters params, KyberParameterSpec spec, int ciphertextBytes) {
    this.params = params;
    this.spec = spec;
    this.ciphertextBytes = ciphertextBytes;
  }

  /**
   * Returns the {@link KyberParams} instance corresponding to the given {@link KyberParameterSpec}.
   *
   * <p>Specs are matched by name, so a spec equal to one of the three levels is found even when it
   * isn't the same object.
   *
   * @param spec the {@link KyberParameterSpec} to get the {@link KyberParams} for
   * @return the matching {@link KyberParams}
   * @throws IllegalArgumentException if the spec names no Kyber level
   */
  public static KyberParams byKyberParameterSpec(KyberParameterSpec spec) {
    return byName(spec.getName());
  }

  /**
   * Returns the level whose spec has this name.
   *
   * @param name a Kyber spec's name, as {@link KyberParameterSpec#getName()} gives it
   * @return the matching {@link KyberParams}
   * @throws IllegalArgumentException if no level has that name
   */
  static KyberParams byName(String name) {
    for (var level : values()) {
      if (level.spec.getName().equals(name)) {
        return level;
      }
    }
    throw new IllegalArgumentException("Not a Kyber level: " + name);
  }

  /**
   * Returns the {@link KyberParameterSpec} for this level, as the requested spec class.
   *
   * @param <T> the type of {@link AlgorithmParameterSpec} to return
   * @param specClass the class of {@link AlgorithmParameterSpec} to return
   * @return this level's spec
   * @throws ClassCastException if this level's spec is not a {@code specClass}
   */
  public <T extends AlgorithmParameterSpec> T parameterSpec(Class<T> specClass) {
    return specClass.cast(spec);
  }

  /**
   * Returns the {@link KyberParameters} instance associated with this {@link KyberParams} enum
   * value.
   *
   * @return the {@link KyberParameters} instance associated with this {@link KyberParams} enum
   *     value
   */
  public KyberParameters parameters() {
    return this.params;
  }

  /**
   * Returns the {@link KyberParameterSpec} for this level.
   *
   * @return this level's spec
   */
  public KyberParameterSpec spec() {
    return this.spec;
  }

  /**
   * Returns the exact length in bytes of this level's ciphertext (the encapsulation).
   *
   * @return the ciphertext length in bytes
   */
  public int ciphertextBytes() {
    return this.ciphertextBytes;
  }

  /**
   * Returns the {@link KyberParams} instance corresponding to the provided encoded parameter bytes.
   *
   * @param encodedParams the encoded bytes representing a {@link KyberParams} instance
   * @return the {@link KyberParams} instance corresponding to the provided encoded parameter bytes
   * @throws IllegalArgumentException if the bytes name no Kyber level
   */
  public static KyberParams fromEncoded(byte[] encodedParams) {
    return valueOf(new String(encodedParams, StandardCharsets.UTF_8));
  }

  /**
   * Encodes this {@link KyberParams} instance as a byte array: the level's name.
   *
   * @return a byte array representation of this {@link KyberParams} instance
   */
  public byte[] encode() {
    return name().getBytes(StandardCharsets.UTF_8);
  }
}
