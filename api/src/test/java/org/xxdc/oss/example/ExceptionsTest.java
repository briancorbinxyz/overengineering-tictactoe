package org.xxdc.oss.example;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertThrows;

import org.testng.annotations.Test;
import org.xxdc.oss.example.transport.TransportException;

/** The exceptions keep the message and cause they are given. */
public class ExceptionsTest {

  private final Exception cause = new IllegalStateException("cause");

  @Test
  public void gameServiceExceptionNeedsItsCause() {
    assertEquals(new GameServiceException("m").getMessage(), "m");
    var e = new GameServiceException("m", cause);
    assertEquals(e.getMessage(), "m");
    assertSame(e.getCause(), cause);
    assertThrows(NullPointerException.class, () -> new GameServiceException("m", null));
  }

  @Test
  public void invalidMoveExceptionKeepsItsMessage() {
    assertNull(new InvalidMoveException().getMessage());
    assertEquals(new InvalidMoveException("m").getMessage(), "m");
  }

  @Test
  public void transportExceptionKeepsItsCause() {
    assertEquals(new TransportException("m").getMessage(), "m");
    assertSame(new TransportException("m", cause).getCause(), cause);
    assertSame(new TransportException(cause).getCause(), cause);
  }
}
