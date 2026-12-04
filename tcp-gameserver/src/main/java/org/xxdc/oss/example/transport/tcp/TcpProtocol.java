package org.xxdc.oss.example.transport.tcp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.xxdc.oss.example.GameBoard;
import org.xxdc.oss.example.GameState;
import org.xxdc.oss.example.InvalidMoveException;
import org.xxdc.oss.example.JsonSerializable;

/**
 * Provides utility methods for parsing and formatting JSON messages used in the TCP protocol for
 * the game. The protocol defines two main message types: "start" to indicate the game has started,
 * and "nextMove" to communicate the current game state.
 *
 * <p>Protocol version 2 adds chainLength support: the board section of nextMove messages includes a
 * chainLength field, so every state a client receives carries the rule it is played by. Clients
 * receiving a v1 message (no chainLength) default to chainLength = dimension. The start message
 * carries only the assigned marker: the server sends it as each player connects, before the game
 * and its board exist.
 */
public class TcpProtocol {

  private TcpProtocol() {}

  /**
   * A constant representing an empty JSON object, which can be used to indicate an exit or
   * termination condition in the TCP protocol.
   */
  public static final String EXIT_CODE = "{}";

  /**
   * A constant representing the JSON format for a "game started" message (v2), which includes the
   * version, message type and assigned player marker.
   */
  public static final String GAME_STARTED_JSON_FORMAT =
      "{" + "\"version\":2," + "\"message\":\"start\"," + "\"assignedPlayerMarker\":\"%s\"" + "}";

  /// Next Move Message (v2) — includes chainLength in the board section.
  public static final String NEXT_MOVE_JSON_FORMAT =
      "{" + "\"version\":2," + "\"message\":\"nextMove\"," + "\"state\":%s" + "}";

  /**
   * Parses a JSON string representing a "next move" message and returns a {@link GameState} object.
   * Supports both v1 (no chainLength — defaults to dimension) and v2 (explicit chainLength).
   *
   * @param serverMessage the JSON string representing the "next move" message
   * @return an {@link Optional} containing the parsed {@link GameState} object, or {@link
   *     Optional#empty()} if the input string does not match the expected format
   */
  public static Optional<GameState> fromNextMoveState(String serverMessage) {
    if (serverMessage == null) {
      // the server hung up: there is no message to read
      return Optional.empty();
    }
    try {
      Map<?, ?> message = object(JsonReader.read(serverMessage));
      if (!"nextMove".equals(message.get("message"))) {
        return Optional.empty();
      }
      Map<?, ?> state = object(message.get("state"));
      List<String> playerMarkers = new ArrayList<>();
      for (Object marker : list(state.get("playerMarkers"))) {
        playerMarkers.add(string(marker));
      }
      int currentPlayerIndex = whole(state.get("currentPlayerIndex"));
      Map<?, ?> boardJson = object(state.get("board"));
      int dimension = whole(boardJson.get("dimension"));
      int chainLength =
          boardJson.get("chainLength") == null ? dimension : whole(boardJson.get("chainLength"));
      List<?> content = list(boardJson.get("content"));
      if (playerMarkers.isEmpty()
          || currentPlayerIndex < 0
          || currentPlayerIndex >= playerMarkers.size()
          || dimension < 1
          || dimension > MAX_DIMENSION
          || content.size() != dimension * dimension) {
        return Optional.empty();
      }
      var board = GameBoard.withDimension(dimension, chainLength);
      for (int i = 0; i < content.size(); i++) {
        if (content.get(i) != null) {
          board = board.withMove(string(content.get(i)), i);
        }
      }
      return Optional.of(new GameState(board, List.copyOf(playerMarkers), currentPlayerIndex));
    } catch (IllegalArgumentException | ClassCastException | InvalidMoveException e) {
      // Not JSON, not this message's shape, or a board no game can reach
      return Optional.empty();
    }
  }

  /**
   * Parses a JSON string representing a "game started" message and returns the player marker
   * assigned to the client.
   *
   * @param serverMessage the JSON string representing the "game started" message
   * @return an {@link Optional} containing the player marker, or {@link Optional#empty()} if the
   *     input string does not match the expected format
   */
  public static Optional<String> fromGameStartedState(String serverMessage) {
    if (serverMessage == null) {
      // the server hung up: there is no message to read
      return Optional.empty();
    }
    try {
      Map<?, ?> message = object(JsonReader.read(serverMessage));
      if (!"start".equals(message.get("message"))) {
        return Optional.empty();
      }
      return Optional.of(string(message.get("assignedPlayerMarker")));
    } catch (IllegalArgumentException | ClassCastException e) {
      return Optional.empty();
    }
  }

  /**
   * The "game started" message assigning a player its marker, which may be any text.
   *
   * @param playerMarker the marker the player plays as
   * @return the message
   */
  public static String startMessage(String playerMarker) {
    String quoted = JsonSerializable.quote(playerMarker);
    return String.format(GAME_STARTED_JSON_FORMAT, quoted.substring(1, quoted.length() - 1));
  }

  /**
   * The "next move" message carrying a state to the player who moves next.
   *
   * @param state the state
   * @return the message
   */
  public static String nextMoveMessage(GameState state) {
    return String.format(NEXT_MOVE_JSON_FORMAT, state.asJsonString());
  }

  /** The largest board a message may describe, so a peer can't ask for a huge one. */
  static final int MAX_DIMENSION = 64;

  private static Map<?, ?> object(Object value) {
    if (value instanceof Map<?, ?> map) {
      return map;
    }
    throw new IllegalArgumentException("an object expected");
  }

  private static List<?> list(Object value) {
    if (value instanceof List<?> list) {
      return list;
    }
    throw new IllegalArgumentException("an array expected");
  }

  private static String string(Object value) {
    if (value instanceof String string) {
      return string;
    }
    throw new IllegalArgumentException("a string expected");
  }

  private static int whole(Object value) {
    if (value instanceof Long number && number == number.intValue()) {
      return number.intValue();
    }
    throw new IllegalArgumentException("a whole number expected");
  }
}
