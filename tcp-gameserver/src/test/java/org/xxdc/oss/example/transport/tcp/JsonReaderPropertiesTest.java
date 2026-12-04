package org.xxdc.oss.example.transport.tcp;

import static io.proptastic.Proptastic.booleans;
import static io.proptastic.Proptastic.elements;
import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.lists;
import static io.proptastic.Proptastic.longs;
import static io.proptastic.Proptastic.maps;
import static io.proptastic.Proptastic.oneOf;
import static io.proptastic.Proptastic.strings;
import static io.proptastic.bounds.Bounds.atMost;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;

import io.proptastic.Domain;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.testng.annotations.Test;
import org.xxdc.oss.example.JsonSerializable;

/** The protocol's JSON reader reads back any JSON value, and refuses text that isn't JSON. */
public class JsonReaderPropertiesTest {

  private static final Domain<Object> SCALARS =
      oneOf(strings(), longs(), booleans(), elements((Object) "null-marker"));

  /** Values two levels deep: scalars, then lists and maps of them, then lists of those. */
  private static final Domain<Object> VALUES =
      oneOf(
          SCALARS,
          lists(SCALARS).ofSize(atMost(4)),
          maps(strings(), SCALARS).ofSize(atMost(4)),
          lists(lists(SCALARS).ofSize(atMost(3))).ofSize(atMost(3)));

  @Test
  public void anyValueWrittenIsReadBack() {
    forAll(VALUES, elements("", " ", "\n\t "))
        .tries(300)
        .id("json-round-trip")
        .check(
            (value, space) ->
                assertEquals(JsonReader.read(space + write(value, space) + space), read(value)));
  }

  @Test
  public void textThatIsNotJsonIsRefused() {
    for (String text :
        List.of(
            "",
            "{",
            "[1,",
            "\"open",
            "\"\\x\"",
            "\"\\u12\"",
            "\"\\u12zz\"",
            "tru",
            "nul",
            "-",
            "1.",
            "1e",
            "01x",
            "{\"a\" 1}",
            "{1:2}",
            "[1 2]",
            "@",
            "1 2",
            "\"\u0001\"",
            "[".repeat(40) + "]".repeat(40),
            "99999999999999999999")) {
      assertThrows(IllegalArgumentException.class, () -> JsonReader.read(text));
    }
    assertEquals(JsonReader.read("[1.5e2,-0.25,\"\\b\\f\\/\"]"), List.of(150.0, -0.25, "\b\f/"));
  }

  /** The value as the reader gives it: the marker for null becomes null. */
  private static Object read(Object value) {
    return switch (value) {
      case String s when s.equals("null-marker") -> null;
      case List<?> list -> list.stream().map(JsonReaderPropertiesTest::read).toList();
      case Map<?, ?> map ->
          map.entrySet().stream()
              .collect(
                  java.util.LinkedHashMap::new,
                  (m, e) -> m.put(e.getKey(), read(e.getValue())),
                  Map::putAll);
      default -> value;
    };
  }

  private static String write(Object value, String space) {
    return switch (value) {
      case String s when s.equals("null-marker") -> "null";
      case String s -> JsonSerializable.quote(s);
      case List<?> list ->
          list.stream()
              .map(v -> write(v, space))
              .collect(Collectors.joining("," + space, "[" + space, space + "]"));
      case Map<?, ?> map ->
          map.entrySet().stream()
              .map(
                  e ->
                      JsonSerializable.quote((String) e.getKey())
                          + space
                          + ":"
                          + write(e.getValue(), space))
              .collect(Collectors.joining(",", "{", "}"));
      default -> String.valueOf(value);
    };
  }
}
