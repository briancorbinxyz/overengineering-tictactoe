package org.example.security;

import java.io.IOException;
import java.security.AlgorithmParametersSpi;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidParameterSpecException;
import org.bouncycastle.pqc.jcajce.spec.KyberParameterSpec;

/**
 * An implementation of the {@link AlgorithmParametersSpi} interface for Kyber parameters. This
 * class is responsible for handling the initialization and retrieval of Kyber algorithm parameters.
 *
 * <p>The parameters encode as the level's name (for example {@code Kyber1024}). That is the only
 * encoding, so the only format accepted is the default one, a {@code null} format.
 *
 * @author Brian Corbin
 */
public class KyberParametersSpi extends AlgorithmParametersSpi {

    private KyberParams params;

    /** Constructs a new, uninitialized KyberParametersSpi. */
    public KyberParametersSpi() {}

    @Override
    protected void engineInit(AlgorithmParameterSpec paramSpec)
            throws InvalidParameterSpecException {
        this.params =
                switch (paramSpec) {
                    case KyberParameterSpec p -> {
                        try {
                            yield KyberParams.byKyberParameterSpec(p);
                        } catch (IllegalArgumentException e) {
                            throw new InvalidParameterSpecException(e.getMessage());
                        }
                    }
                    case null ->
                            throw new InvalidParameterSpecException("The parameter spec is null.");
                    default ->
                            throw new InvalidParameterSpecException(
                                    paramSpec + " is not a supported parameter spec.");
                };
    }

    @Override
    protected void engineInit(byte[] params) throws IOException {
        try {
            this.params = KyberParams.fromEncoded(params);
        } catch (IllegalArgumentException e) {
            throw new IOException("Not encoded Kyber parameters.", e);
        }
    }

    @Override
    protected void engineInit(byte[] params, String format) throws IOException {
        checkFormat(format);
        engineInit(params);
    }

    @Override
    protected <T extends AlgorithmParameterSpec> T engineGetParameterSpec(Class<T> paramSpec)
            throws InvalidParameterSpecException {
        if (!paramSpec.isAssignableFrom(KyberParameterSpec.class)) {
            throw new InvalidParameterSpecException(
                    paramSpec + " is not a supported parameter spec.");
        }
        return initialized().parameterSpec(paramSpec);
    }

    @Override
    protected byte[] engineGetEncoded() throws IOException {
        return initialized().encode();
    }

    @Override
    protected byte[] engineGetEncoded(String format) throws IOException {
        checkFormat(format);
        return engineGetEncoded();
    }

    @Override
    protected String engineToString() {
        return params == null ? "uninitialized" : params.toString();
    }

    private KyberParams initialized() {
        if (params == null) {
            throw new IllegalStateException("Kyber parameters are not initialized.");
        }
        return params;
    }

    private static void checkFormat(String format) throws IOException {
        if (format != null) {
            throw new IOException(
                    "Unsupported format " + format + "; Kyber parameters encode as their name.");
        }
    }
}
