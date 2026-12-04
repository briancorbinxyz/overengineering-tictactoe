package org.xxdc.oss.example.transport;

import static io.proptastic.Proptastic.bytes;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static io.proptastic.Proptastic.lists;
import static io.proptastic.bounds.Bounds.atMost;
import static org.testng.Assert.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import org.testng.annotations.Test;

/** A frame is a length then that many bytes: what one side sends, the other receives. */
public class FramingPropertiesTest {

  /** A handler that reads what the bytes hold, as the peer sent them. */
  static DuplexMessageHandler reading(byte[] sent) throws IOException {
    var handler =
        new DuplexMessageHandler(null, new ObjectInputStream(new ByteArrayInputStream(sent)));
    handler.init();
    return handler;
  }

  /** The bytes a handler sends, written by {@code send}. */
  static byte[] sent(IoAction send) throws Exception {
    var bytes = new ByteArrayOutputStream();
    var out = new ObjectOutputStream(bytes);
    var handler = new DuplexMessageHandler(out, null);
    handler.init();
    send.run(handler);
    out.flush();
    return bytes.toByteArray();
  }

  interface IoAction {
    void run(DuplexMessageHandler handler) throws Exception;
  }

  @Test
  public void framesRoundTrip() {
    forAll(lists(bytes()).ofSize(atMost(5)))
        .tries(200)
        .id("framing-round-trip")
        .check(
            frames -> {
              byte[] wire =
                  sent(
                      handler -> {
                        for (byte[] frame : frames) {
                          handler.sendBytes(frame);
                        }
                      });
              var reader = reading(wire);
              for (byte[] frame : frames) {
                assertEquals(reader.receiveBytes(), frame);
              }
            });
  }

  /**
   * Whatever length a peer claims, the frame is read or refused with an IOException: never an
   * unchecked exception, and never an allocation of whatever size it asks for.
   */
  @Test
  public void anyClaimedLengthIsReadOrRefused() {
    forAll(integers().edges(-1, 0, Integer.MIN_VALUE), bytes())
        // receiveBytes allocated what the peer claimed, or threw on a negative length
        .example(839072878, new byte[] {3})
        .example(-1, new byte[0])
        .tries(300)
        .id("framing-any-length")
        .check(
            (claimed, body) -> {
              var bytes = new ByteArrayOutputStream();
              var out = new ObjectOutputStream(bytes);
              out.writeInt(claimed);
              out.write(body);
              out.flush();
              byte[] wire = bytes.toByteArray();
              var reader = reading(wire);
              try {
                byte[] frame = reader.receiveBytes();
                assertEquals(frame.length, (int) claimed);
              } catch (IOException refused) {
                // a short frame, or a length out of range: the transport's own error
              }
            });
  }
}
