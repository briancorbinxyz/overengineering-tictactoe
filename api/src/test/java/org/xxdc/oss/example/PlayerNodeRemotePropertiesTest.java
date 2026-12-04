package org.xxdc.oss.example;

import static io.proptastic.Proptastic.elements;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.integers;
import static io.proptastic.Proptastic.lists;
import static io.proptastic.Proptastic.oneOf;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

import java.util.ArrayDeque;
import java.util.List;
import org.testng.annotations.Test;
import org.xxdc.oss.example.transport.TransportConfiguration;
import org.xxdc.oss.example.transport.TransportServer;

/**
 * A remote player's node asks its client until it gets a legal move: an answer that isn't a number,
 * or names a taken or off-board cell, is asked again, never returned or thrown.
 */
public class PlayerNodeRemotePropertiesTest {

  /** A client that answers from a script: a number, or {@link #GARBAGE} for one that isn't. */
  /** An answer that isn't a number. */
  static final int GARBAGE = Integer.MIN_VALUE;

  static final class ScriptedClient implements TransportServer {
    final ArrayDeque<Integer> answers;
    String marker;
    int sent;
    boolean closed;

    ScriptedClient(List<Integer> answers) {
      this.answers = new ArrayDeque<>(answers);
    }

    @Override
    public void initialize(TransportConfiguration config) {
      marker = config.playerMarker();
    }

    @Override
    public void send(GameState state) {
      sent++;
    }

    @Override
    public int accept() {
      int answer = answers.remove();
      if (answer == GARBAGE) {
        throw new NumberFormatException("For input string: \"garbage\"");
      }
      return answer;
    }

    @Override
    public void close() {
      closed = true;
    }
  }

  @Test
  public void theFirstLegalAnswerIsTheMove() {
    GameState state = Boards.state("XO__X____");
    forAll(
            lists(oneOf(integers().atLeast(-3).atMost(12), elements(GARBAGE)))
                .ofSize(io.proptastic.bounds.Bounds.atMost(8)),
            integers().atLeast(0).atMost(8))
        .tries(300)
        .id("remote-first-legal-answer")
        .check(
            (noise, legalPick) -> {
              List<Integer> legal = state.board().availableMoves();
              int move = legal.get(legalPick % legal.size());
              var script = new java.util.ArrayList<>(noise);
              script.add(move);
              var client = new ScriptedClient(script);
              try (var node = new PlayerNode.Remote("O", client)) {
                assertEquals(client.marker, "O");
                int expected =
                    script.stream()
                        .filter(a -> a != GARBAGE && state.board().isValidMove(a))
                        .findFirst()
                        .orElseThrow();
                assertEquals(node.applyAsInt(state), expected);
                assertEquals(client.sent, script.indexOf(expected) + 1, "asked once per answer");
              } catch (Exception e) {
                throw new AssertionError(e);
              }
              assertTrue(client.closed);
            });
  }
}
