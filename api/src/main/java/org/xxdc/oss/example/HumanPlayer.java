package org.xxdc.oss.example;

import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Objects;
import java.util.Scanner;

/**
 * Represents a human player in the game. The human player interacts with the game by providing
 * their next move through the console.
 */
public final class HumanPlayer implements Player, Serializable {

  private static final Logger log = System.getLogger(HumanPlayer.class.getName());

  private static final long serialVersionUID = 1L;

  /** Where the moves are read from; chosen on the first move when not given. */
  private transient Input input;

  /** A player reading from the console, or from standard input when there is none. */
  public HumanPlayer() {}

  /**
   * A player reading its moves from the given input, one line each.
   *
   * @param input where the moves are read from
   */
  public HumanPlayer(Input input) {
    this.input = Objects.requireNonNull(input);
  }

  @Override
  public int nextMove(GameState state) {
    int move;
    var io = input();
    do {
      log.log(
          Level.INFO,
          "Player {0}: choose an available location from [0-{1}]: ",
          state.currentPlayer(),
          (state.board().dimension() * state.board().dimension() - 1));
      try {
        var msg = io.readLine();
        move = Integer.parseInt(msg);
      } catch (NumberFormatException e) {
        // expected if user enters non-integer carry on.
        log.log(Level.TRACE, "Invalid location: {0}", e.getMessage(), e);
        move = -1;
      }
    } while (!state.board().isValidMove(move));
    return move;
  }

  private Input input() {
    if (input == null) {
      input = System.console() != null ? new ConsoleInput() : new ScannerInput(System.in);
    }
    return input;
  }

  @Override
  public String toString() {
    return "HumanPlayer";
  }

  /** Where a human player's moves come from, a line at a time. */
  @FunctionalInterface
  public interface Input {
    /**
     * Reads the next line.
     *
     * @return the line, without its line ending
     * @throws java.util.NoSuchElementException when there are no more lines
     */
    String readLine();
  }

  static final class ConsoleInput implements Input {
    @Override
    public String readLine() {
      return System.console().readLine();
    }
  }

  /**
   * Reads lines from a stream through one {@link Scanner} for the input's life: a Scanner reads
   * ahead, so a new one per line would lose the lines already read.
   */
  static final class ScannerInput implements Input {
    private final Scanner scanner;

    ScannerInput(InputStream in) {
      this.scanner = new Scanner(new CloseOnExitInputStream(in));
    }

    @Override
    public String readLine() {
      return scanner.nextLine();
    }
  }

  static class CloseOnExitInputStream extends InputStream {

    private final InputStream in;

    /**
     * An {@link InputStream} implementation that closes the underlying input stream when the JVM
     * thread exits. This is useful for ensuring that the input stream is properly closed, even if
     * an exception is thrown or the method is interrupted.
     */
    public CloseOnExitInputStream(InputStream in) {
      this.in = in;
    }

    @Override
    public void close() {
      // no op
    }

    @Override
    public int read() throws IOException {
      return in.read();
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
      return in.read(b, off, len);
    }

    @Override
    public int read(byte[] b) throws IOException {
      return in.read(b);
    }
  }
}
