package org.example.security;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

import java.io.IOException;
import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Security;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidParameterSpecException;
import java.util.Arrays;
import javax.crypto.DecapsulateException;
import javax.crypto.KEM;
import javax.crypto.spec.IvParameterSpec;
import org.bouncycastle.pqc.crypto.crystals.kyber.KyberParameters;
import org.bouncycastle.pqc.jcajce.provider.BouncyCastlePQCProvider;
import org.bouncycastle.pqc.jcajce.spec.KyberParameterSpec;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Checks {@link KyberKEMSpi} and {@link KyberParametersSpi} keep the contracts of {@code KEMSpi}
 * and {@code AlgorithmParametersSpi}, one test (or more) per issue #32 to #39.
 */
public class KyberKEMSpiContractTest {

    private static KeyPair kyber512;
    private static KeyPair kyber768;
    private static KeyPair kyber1024;

    @BeforeClass
    public static void registerProvidersAndGenerateKeys() throws Exception {
        Security.addProvider(new BouncyCastlePQCProvider());
        // The provider list is JVM-wide, and addProvider ignores a name that's already there, so a
        // provider another test registered would win. Replace it, so these tests check this class.
        Security.removeProvider("BCPQC.KEM");
        Security.addProvider(new KyberKEMProvider());
        kyber512 = keyPair(KyberParameterSpec.kyber512);
        kyber768 = keyPair(KyberParameterSpec.kyber768);
        kyber1024 = keyPair(KyberParameterSpec.kyber1024);
    }

    private static KeyPair keyPair(KyberParameterSpec spec) throws Exception {
        var generator = KeyPairGenerator.getInstance("Kyber", "BCPQC");
        generator.initialize(spec);
        return generator.generateKeyPair();
    }

    private static KEM kem() throws Exception {
        return KEM.getInstance("Kyber", "BCPQC.KEM");
    }

    @DataProvider
    public static Object[][] levels() {
        return new Object[][] {
            {KyberParams.Kyber512, kyber512, 768},
            {KyberParams.Kyber768, kyber768, 1088},
            {KyberParams.Kyber1024, kyber1024, 1568},
        };
    }

    // #32: the no-spec entry points pass a null spec, and get the key's own level.

    @Test(dataProvider = "levels")
    public void nullSpecUsesTheKeysLevel(KyberParams level, KeyPair keys, int ciphertextBytes)
            throws Exception {
        var encapsulated = kem().newEncapsulator(keys.getPublic()).encapsulate();
        assertEquals(encapsulated.encapsulation().length, ciphertextBytes);
        assertEquals(encapsulated.params(), level.encode());
        var secret =
                kem().newDecapsulator(keys.getPrivate()).decapsulate(encapsulated.encapsulation());
        assertEquals(secret.getEncoded(), encapsulated.key().getEncoded());
    }

    // #34: only a Kyber key is accepted.

    @Test
    public void aKeyThatIsNotKyberIsRefused() throws Exception {
        var rsa = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        assertThrows(InvalidKeyException.class, () -> kem().newEncapsulator(rsa.getPublic()));
        assertThrows(InvalidKeyException.class, () -> kem().newDecapsulator(rsa.getPrivate()));
    }

    @Test
    public void aSpecThatIsNotKyberIsRefused() throws Exception {
        AlgorithmParameterSpec notKyber = new IvParameterSpec(new byte[16]);
        assertThrows(
                InvalidAlgorithmParameterException.class,
                () -> kem().newEncapsulator(kyber1024.getPublic(), notKyber, null));
    }

    // #35: a spec has to name the key's own level.

    @Test
    public void aSpecForAnotherLevelIsRefused() throws Exception {
        assertThrows(
                InvalidAlgorithmParameterException.class,
                () ->
                        kem().newEncapsulator(
                                        kyber512.getPublic(), KyberParameterSpec.kyber1024, null));
        assertThrows(
                InvalidAlgorithmParameterException.class,
                () -> kem().newDecapsulator(kyber768.getPrivate(), KyberParameterSpec.kyber512));
    }

    @Test(dataProvider = "levels")
    public void aSpecForTheKeysLevelIsAccepted(KyberParams level, KeyPair keys, int ciphertextBytes)
            throws Exception {
        var encapsulator = kem().newEncapsulator(keys.getPublic(), level.spec(), null);
        var decapsulator = kem().newDecapsulator(keys.getPrivate(), level.spec());
        var encapsulated = encapsulator.encapsulate();
        assertEquals(
                decapsulator.decapsulate(encapsulated.encapsulation()).getEncoded(),
                encapsulated.key().getEncoded());
    }

    // #38: sizes are in bytes, and the two sizes are different things.

    @Test(dataProvider = "levels")
    public void sizesAreInBytes(KyberParams level, KeyPair keys, int ciphertextBytes)
            throws Exception {
        var encapsulator = kem().newEncapsulator(keys.getPublic());
        var decapsulator = kem().newDecapsulator(keys.getPrivate());
        assertEquals(encapsulator.secretSize(), 32);
        assertEquals(decapsulator.secretSize(), 32);
        assertEquals(encapsulator.encapsulationSize(), ciphertextBytes);
        assertEquals(decapsulator.encapsulationSize(), ciphertextBytes);
        assertEquals(encapsulator.encapsulate().key().getEncoded().length, 32);
    }

    // #37: the slice and the algorithm asked for are the ones returned, on both sides.

    @Test
    public void theSliceAndAlgorithmAskedForAreReturned() throws Exception {
        var encapsulator = kem().newEncapsulator(kyber1024.getPublic());
        var whole = encapsulator.encapsulate();
        var part = encapsulator.encapsulate(8, 24, "AES");
        assertEquals(part.key().getAlgorithm(), "AES");
        assertEquals(part.key().getEncoded().length, 16);

        var decapsulator = kem().newDecapsulator(kyber1024.getPrivate());
        var decapsulated = decapsulator.decapsulate(part.encapsulation(), 8, 24, "AES");
        assertEquals(decapsulated.getAlgorithm(), "AES");
        assertEquals(decapsulated.getEncoded(), part.key().getEncoded());

        var wholeSecret = decapsulator.decapsulate(whole.encapsulation()).getEncoded();
        assertEquals(
                decapsulator.decapsulate(whole.encapsulation(), 8, 24, "AES").getEncoded(),
                Arrays.copyOfRange(wholeSecret, 8, 24));
    }

    @Test
    public void aSliceOutsideTheSecretIsRefused() throws Exception {
        var encapsulator = kem().newEncapsulator(kyber1024.getPublic());
        assertThrows(IndexOutOfBoundsException.class, () -> encapsulator.encapsulate(0, 33, "AES"));
        assertThrows(
                IndexOutOfBoundsException.class, () -> encapsulator.encapsulate(-1, 16, "AES"));
        assertThrows(IndexOutOfBoundsException.class, () -> encapsulator.encapsulate(16, 8, "AES"));
        var ciphertext = encapsulator.encapsulate().encapsulation();
        var decapsulator = kem().newDecapsulator(kyber1024.getPrivate());
        assertThrows(
                IndexOutOfBoundsException.class,
                () -> decapsulator.decapsulate(ciphertext, 0, 33, "AES"));
    }

    @Test
    public void aNullAlgorithmIsRefused() throws Exception {
        var encapsulator = kem().newEncapsulator(kyber1024.getPublic());
        assertThrows(NullPointerException.class, () -> encapsulator.encapsulate(0, 32, null));
    }

    // #39: a ciphertext has to be exactly the level's length.

    @Test(dataProvider = "levels")
    public void aCiphertextOfTheWrongLengthIsRefused(
            KyberParams level, KeyPair keys, int ciphertextBytes) throws Exception {
        var ciphertext = kem().newEncapsulator(keys.getPublic()).encapsulate().encapsulation();
        var decapsulator = kem().newDecapsulator(keys.getPrivate());
        var oneLonger = Arrays.copyOf(ciphertext, ciphertextBytes + 1);
        var oneShorter = Arrays.copyOf(ciphertext, ciphertextBytes - 1);
        assertThrows(DecapsulateException.class, () -> decapsulator.decapsulate(oneLonger));
        assertThrows(DecapsulateException.class, () -> decapsulator.decapsulate(oneShorter));
        assertEquals(decapsulator.decapsulate(ciphertext).getEncoded().length, 32);
    }

    // #36: the spec read back is the level that was set, however it was set.

    @Test(dataProvider = "levels")
    public void theSpecReadBackIsTheLevelThatWasSet(
            KyberParams level, KeyPair keys, int ciphertextBytes) throws Exception {
        var fromSpec = AlgorithmParameters.getInstance("Kyber", "BCPQC.KEM");
        fromSpec.init(level.spec());
        assertEquals(
                fromSpec.getParameterSpec(KyberParameterSpec.class).getName(),
                level.spec().getName());

        var fromEncoded = AlgorithmParameters.getInstance("Kyber", "BCPQC.KEM");
        fromEncoded.init(level.encode());
        assertEquals(
                fromEncoded.getParameterSpec(KyberParameterSpec.class).getName(),
                level.spec().getName());
        assertEquals(fromEncoded.getEncoded(), level.encode());
    }

    // #33: the only format is the default one; any other is refused, not ignored.

    @Test
    public void anUnsupportedFormatIsRefused() throws Exception {
        var params = AlgorithmParameters.getInstance("Kyber", "BCPQC.KEM");
        assertThrows(IOException.class, () -> params.init(KyberParams.Kyber768.encode(), "ASN.1"));
        params.init(KyberParams.Kyber768.encode(), null);
        assertThrows(IOException.class, () -> params.getEncoded("ASN.1"));
        assertEquals(params.getEncoded(null), KyberParams.Kyber768.encode());
    }

    @Test
    public void bytesThatNameNoLevelAreRefused() throws Exception {
        var params = AlgorithmParameters.getInstance("Kyber", "BCPQC.KEM");
        assertThrows(IOException.class, () -> params.init("Kyber999".getBytes()));
    }

    @Test
    public void aSpecClassThatIsNotKyberIsRefused() throws Exception {
        var params = AlgorithmParameters.getInstance("Kyber", "BCPQC.KEM");
        params.init(KyberParams.Kyber512.encode());
        assertThrows(
                InvalidParameterSpecException.class,
                () -> params.getParameterSpec(IvParameterSpec.class));
        var asGeneralSpec = params.getParameterSpec(AlgorithmParameterSpec.class);
        assertSame(asGeneralSpec, KyberParameterSpec.kyber512);
        assertTrue(params.toString().contains("Kyber512"));
    }

    @Test
    public void aCallersRandomIsUsedToEncapsulate() throws Exception {
        var encapsulator = kem().newEncapsulator(kyber768.getPublic(), null, new SecureRandom());
        var encapsulated = encapsulator.encapsulate();
        var decapsulated =
                kem().newDecapsulator(kyber768.getPrivate())
                        .decapsulate(encapsulated.encapsulation());
        assertEquals(decapsulated.getEncoded(), encapsulated.key().getEncoded());
    }

    @Test(dataProvider = "levels")
    public void eachLevelCarriesItsBouncyCastleParameters(
            KyberParams level, KeyPair keys, int ciphertextBytes) {
        var expected =
                switch (level) {
                    case Kyber512 -> KyberParameters.kyber512;
                    case Kyber768 -> KyberParameters.kyber768;
                    case Kyber1024 -> KyberParameters.kyber1024;
                };
        assertSame(level.parameters(), expected);
    }

    // Guards the JDK's own wrappers check first, reached by calling the SPIs directly.

    @Test
    public void aNullKeyIsRefusedByTheSpiItself() {
        var spi = new KyberKEMSpi();
        assertThrows(InvalidKeyException.class, () -> spi.engineNewEncapsulator(null, null, null));
        assertThrows(InvalidKeyException.class, () -> spi.engineNewDecapsulator(null, null));
    }

    @Test
    public void uninitializedParametersSaySo() {
        var spi = new KyberParametersSpi();
        assertEquals(spi.engineToString(), "uninitialized");
        assertThrows(IllegalStateException.class, spi::engineGetEncoded);
    }
}
