package org.xxdc.oss.example.transport.tcp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the JSON the protocol's messages are written in (RFC 8259): objects as maps, arrays as
 * lists, strings, whole numbers as {@code Long}, other numbers as {@code Double}, booleans and
 * null. Anything else, or anything after the value, is refused with {@link
 * IllegalArgumentException}. The messages are small, so nesting is limited to keep a hostile
 * message from exhausting the stack.
 */
final class JsonReader {

  private static final int MAX_DEPTH = 32;

  private final String text;
  private int at;
  private int depth;

  private JsonReader(String text) {
    this.text = text;
  }

  /** The value the text holds, all of it. */
  static Object read(String text) {
    var reader = new JsonReader(text);
    Object value = reader.value();
    reader.whitespace();
    if (reader.at != text.length()) {
      throw reader.refused("text after the value");
    }
    return value;
  }

  private Object value() {
    whitespace();
    if (at >= text.length()) {
      throw refused("no value");
    }
    char c = text.charAt(at);
    return switch (c) {
      case '{' -> object();
      case '[' -> array();
      case '"' -> string();
      case 't' -> word("true", Boolean.TRUE);
      case 'f' -> word("false", Boolean.FALSE);
      case 'n' -> word("null", null);
      default -> {
        if (c == '-' || (c >= '0' && c <= '9')) {
          yield number();
        }
        throw refused("unexpected '" + c + "'");
      }
    };
  }

  private Map<String, Object> object() {
    nest();
    at++;
    var map = new LinkedHashMap<String, Object>();
    whitespace();
    if (peek('}')) {
      at++;
      depth--;
      return map;
    }
    while (true) {
      whitespace();
      if (!peek('"')) {
        throw refused("a key must be a string");
      }
      String key = string();
      whitespace();
      expect(':');
      map.put(key, value());
      whitespace();
      if (peek(',')) {
        at++;
      } else {
        expect('}');
        depth--;
        return map;
      }
    }
  }

  private List<Object> array() {
    nest();
    at++;
    var list = new ArrayList<Object>();
    whitespace();
    if (peek(']')) {
      at++;
      depth--;
      return list;
    }
    while (true) {
      list.add(value());
      whitespace();
      if (peek(',')) {
        at++;
      } else {
        expect(']');
        depth--;
        return list;
      }
    }
  }

  private String string() {
    at++;
    var out = new StringBuilder();
    while (true) {
      if (at >= text.length()) {
        throw refused("unterminated string");
      }
      char c = text.charAt(at++);
      if (c == '"') {
        return out.toString();
      }
      if (c < 0x20) {
        throw refused("unescaped control character in a string");
      }
      if (c != '\\') {
        out.append(c);
        continue;
      }
      if (at >= text.length()) {
        throw refused("unterminated escape");
      }
      char e = text.charAt(at++);
      switch (e) {
        case '"' -> out.append('"');
        case '\\' -> out.append('\\');
        case '/' -> out.append('/');
        case 'b' -> out.append('\b');
        case 'f' -> out.append('\f');
        case 'n' -> out.append('\n');
        case 'r' -> out.append('\r');
        case 't' -> out.append('\t');
        case 'u' -> {
          if (at + 4 > text.length()) {
            throw refused("short \\u escape");
          }
          int code = 0;
          for (int i = 0; i < 4; i++) {
            int digit = Character.digit(text.charAt(at++), 16);
            if (digit < 0) {
              throw refused("bad \\u escape");
            }
            code = code * 16 + digit;
          }
          out.append((char) code);
        }
        default -> throw refused("bad escape \\" + e);
      }
    }
  }

  private Object number() {
    int start = at;
    if (peek('-')) {
      at++;
    }
    digits();
    boolean whole = true;
    if (peek('.')) {
      whole = false;
      at++;
      digits();
    }
    if (peek('e') || peek('E')) {
      whole = false;
      at++;
      if (peek('+') || peek('-')) {
        at++;
      }
      digits();
    }
    String number = text.substring(start, at);
    try {
      return whole ? (Object) Long.parseLong(number) : (Object) Double.parseDouble(number);
    } catch (NumberFormatException e) {
      throw refused("bad number " + number);
    }
  }

  private void digits() {
    int start = at;
    while (at < text.length() && text.charAt(at) >= '0' && text.charAt(at) <= '9') {
      at++;
    }
    if (at == start) {
      throw refused("digits expected");
    }
  }

  private Object word(String word, Object value) {
    if (!text.startsWith(word, at)) {
      throw refused("unexpected text");
    }
    at += word.length();
    return value;
  }

  private void nest() {
    if (++depth > MAX_DEPTH) {
      throw refused("nested too deeply");
    }
  }

  private void whitespace() {
    while (at < text.length()) {
      char c = text.charAt(at);
      if (c != ' ' && c != '\t' && c != '\n' && c != '\r') {
        return;
      }
      at++;
    }
  }

  private boolean peek(char c) {
    return at < text.length() && text.charAt(at) == c;
  }

  private void expect(char c) {
    if (!peek(c)) {
      throw refused("'" + c + "' expected");
    }
    at++;
  }

  private IllegalArgumentException refused(String why) {
    return new IllegalArgumentException("not JSON at " + at + ": " + why);
  }
}
