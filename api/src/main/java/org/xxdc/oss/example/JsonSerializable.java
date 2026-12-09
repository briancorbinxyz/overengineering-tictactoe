package org.xxdc.oss.example;

/// This interface defines a contract for classes that can be serialized to JSON strings. Any class
/// that implements this interface must provide an implementation of the `asJsonString()` method,
/// which returns the JSON representation of the object.
public interface JsonSerializable {

  /// Returns the JSON representation of the object.
  ///
  /// @return the JSON string representation of the object.
  String asJsonString();

  /// A string as JSON writes it: in double quotes, with quotes, backslashes and control characters
  /// escaped, so any text survives the trip.
  ///
  /// @param text the string
  /// @return the JSON string literal
  static String quote(String text) {
    var json = new StringBuilder(text.length() + 2).append('"');
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '"' -> json.append("\\\"");
        case '\\' -> json.append("\\\\");
        case '\n' -> json.append("\\n");
        case '\r' -> json.append("\\r");
        case '\t' -> json.append("\\t");
        default -> {
          if (c < 0x20 || c == 0x2028 || c == 0x2029 || c == 0x85) {
            json.append(String.format("\\u%04x", (int) c));
          } else {
            json.append(c);
          }
        }
      }
    }
    return json.append('"').toString();
  }
}
