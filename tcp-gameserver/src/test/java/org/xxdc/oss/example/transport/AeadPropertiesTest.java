package org.xxdc.oss.example.transport;

import static io.proptastic.Proptastic.bytes;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static io.proptastic.Proptastic.strings;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotEquals;
import static org.testng.Assert.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.testng.annotations.Test;

/**
 * The encrypted channel (AES-GCM under a key derived with HKDF from the shared secret): what one
 * side sends the other reads, each message under a fresh IV, and a damaged message is refused.
 */
public class AeadPropertiesTest {

  private static final SecretKey SHARED =
      new SecretKeySpec(new byte[32], "AES"); // the KEM's shared secret, fixed for the test

  /** A secure handler with the shared secret already agreed. */
  static final class Agreed extends SecureDuplexMessageHandler {
    Agreed(DuplexMessageHandler handler) {
      super(handler);
    }

    @Override
    public void init() {
      handler.init();
      sharedKey = SHARED;
      initialized = true;
    }

    @Override
    protected SecretKey exchangeSharedKey() {
      return SHARED;
    }
  }

  /** The frames a secure handler sends for these messages. */
  static byte[] wire(String... messages) throws Exception {
    var bytes = new ByteArrayOutputStream();
    var out = new ObjectOutputStream(bytes);
    var sender = new Agreed(new DuplexMessageHandler(out, null));
    sender.init();
    for (String message : messages) {
      sender.sendMessage(message);
    }
    out.flush();
    return bytes.toByteArray();
  }

  static Agreed reading(byte[] wire) throws IOException {
    var receiver =
        new Agreed(
            new DuplexMessageHandler(null, new ObjectInputStream(new ByteArrayInputStream(wire))));
    receiver.init();
    return receiver;
  }

  /** The frames inside the wire bytes, as plain frames. */
  static byte[] frame(byte[] wire) throws IOException {
    var plain =
        new DuplexMessageHandler(null, new ObjectInputStream(new ByteArrayInputStream(wire)));
    plain.init();
    return plain.receiveBytes();
  }

  static byte[] framed(byte[] frame) throws IOException {
    var bytes = new ByteArrayOutputStream();
    var out = new ObjectOutputStream(bytes);
    var plain = new DuplexMessageHandler(out, null);
    plain.init();
    plain.sendBytes(frame);
    out.flush();
    return bytes.toByteArray();
  }

  @Test
  public void whatIsSentIsRead() {
    forAll(strings())
        .tries(200)
        .id("aead-round-trip")
        .check(message -> assertEquals(reading(wire(message)).receiveMessage(), message));
  }

  /** A frame is a 12-byte IV, the message's UTF-8 bytes, then a 16-byte tag. */
  @Test
  public void aFrameIsIvMessageAndTag() {
    forAll(strings())
        .tries(200)
        .id("aead-frame-length")
        .check(
            message ->
                assertEquals(
                    frame(wire(message)).length,
                    12 + message.getBytes(StandardCharsets.UTF_8).length + 16));
  }

  /** The same message sent twice is encrypted differently: each under a fresh IV. */
  @Test
  public void theSameMessageIsNeverSentTheSameWay() {
    forAll(strings())
        .tries(100)
        .id("aead-fresh-iv")
        .check(
            message -> {
              var receiver = reading(wire(message, message));
              assertNotEquals(frame(wire(message)), frame(wire(message)));
              assertEquals(receiver.receiveMessage(), message);
              assertEquals(receiver.receiveMessage(), message);
            });
  }

  /** Any one bit flipped anywhere in a frame, and it is refused, never read as something else. */
  @Test
  public void aDamagedFrameIsRefused() {
    forAll(strings(), integers().atLeast(0))
        // Refused, but as a bad security configuration (IllegalArgumentException)
        .example("", 0)
        .tries(300)
        .id("aead-damaged-frame")
        .check(
            (message, bit) -> {
              byte[] frame = frame(wire(message));
              int at = bit % (frame.length * 8);
              frame[at / 8] ^= (byte) (1 << (at % 8));
              assertThrows(IOException.class, () -> reading(framed(frame)).receiveMessage());
            });
  }

  /** Any bytes as a frame, too short or not, are refused. */
  @Test
  public void anyFrameNotSentIsRefused() {
    forAll(bytes())
        // An empty frame was read past its end
        .example(new byte[0])
        .tries(300)
        .id("aead-any-frame")
        .check(
            frame ->
                assertThrows(IOException.class, () -> reading(framed(frame)).receiveMessage()));
  }
}
