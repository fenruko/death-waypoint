package dev.fenruko.deathwaypoint.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal, dependency-free JSON reader/writer.
 *
 * <p>The parser builds {@code Map<String,Object>} / {@code List<Object>} /
 * {@code String} / {@code Double} / {@code Boolean} / {@code null} trees.
 * It is hardened for untrusted/garbled input: nesting is depth-limited and
 * every malformed document raises {@link JsonException} instead of crashing.
 *
 * <p>The tolerant accessors ({@link #getString}, {@link #getDouble}, ...)
 * never throw; loaders use them so corrupt config files degrade to
 * defaults instead of breaking the game.
 */
public final class Json {
	private Json() {
	}

	public static final class JsonException extends Exception {
		public JsonException(String message) {
			super(message);
		}
	}

	static final int MAX_DEPTH = 128;
	private static final int MAX_INPUT_LENGTH = 4_000_000;

	// ------------------------------------------------------------------
	// Parsing
	// ------------------------------------------------------------------

	public static Object parse(String text) throws JsonException {
		if (text == null) {
			throw new JsonException("null input");
		}
		if (text.length() > MAX_INPUT_LENGTH) {
			throw new JsonException("input too large");
		}
		Parser p = new Parser(text);
		p.skipWhitespace();
		Object value = p.parseValue(0);
		p.skipWhitespace();
		if (!p.atEnd()) {
			throw new JsonException("trailing content at index " + p.pos);
		}
		return value;
	}

	private static final class Parser {
		private final String s;
		private int pos;

		Parser(String s) {
			this.s = s;
		}

		boolean atEnd() {
			return pos >= s.length();
		}

		void skipWhitespace() {
			while (pos < s.length()) {
				char c = s.charAt(pos);
				if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
					pos++;
				} else {
					break;
				}
			}
		}

		Object parseValue(int depth) throws JsonException {
			if (depth > MAX_DEPTH) {
				throw new JsonException("nesting too deep at index " + pos);
			}
			if (atEnd()) {
				throw new JsonException("unexpected end of input");
			}
			char c = s.charAt(pos);
			return switch (c) {
				case '{' -> parseObject(depth);
				case '[' -> parseArray(depth);
				case '"' -> parseString();
				case 't' -> {
					expectLiteral("true");
					yield Boolean.TRUE;
				}
				case 'f' -> {
					expectLiteral("false");
					yield Boolean.FALSE;
				}
				case 'n' -> {
					expectLiteral("null");
					yield null;
				}
				default -> parseNumber();
			};
		}

		private void expectLiteral(String literal) throws JsonException {
			if (pos + literal.length() > s.length() || !s.regionMatches(pos, literal, 0, literal.length())) {
				throw new JsonException("invalid literal at index " + pos);
			}
			pos += literal.length();
		}

		private Map<String, Object> parseObject(int depth) throws JsonException {
			Map<String, Object> map = new LinkedHashMap<>();
			pos++; // consume '{'
			skipWhitespace();
			if (!atEnd() && s.charAt(pos) == '}') {
				pos++;
				return map;
			}
			while (true) {
				skipWhitespace();
				if (atEnd() || s.charAt(pos) != '"') {
					throw new JsonException("expected string key at index " + pos);
				}
				String key = parseString();
				skipWhitespace();
				if (atEnd() || s.charAt(pos) != ':') {
					throw new JsonException("expected ':' at index " + pos);
				}
				pos++;
				skipWhitespace();
				Object value = parseValue(depth + 1);
				map.put(key, value);
				skipWhitespace();
				if (atEnd()) {
					throw new JsonException("unterminated object");
				}
				char c = s.charAt(pos);
				if (c == ',') {
					pos++;
					continue;
				}
				if (c == '}') {
					pos++;
					return map;
				}
				throw new JsonException("expected ',' or '}' at index " + pos);
			}
		}

		private List<Object> parseArray(int depth) throws JsonException {
			List<Object> list = new ArrayList<>();
			pos++; // consume '['
			skipWhitespace();
			if (!atEnd() && s.charAt(pos) == ']') {
				pos++;
				return list;
			}
			while (true) {
				skipWhitespace();
				list.add(parseValue(depth + 1));
				skipWhitespace();
				if (atEnd()) {
					throw new JsonException("unterminated array");
				}
				char c = s.charAt(pos);
				if (c == ',') {
					pos++;
					continue;
				}
				if (c == ']') {
					pos++;
					return list;
				}
				throw new JsonException("expected ',' or ']' at index " + pos);
			}
		}

		private String parseString() throws JsonException {
			// Caller guarantees s.charAt(pos) == '"'
			StringBuilder sb = new StringBuilder();
			pos++;
			while (true) {
				if (atEnd()) {
					throw new JsonException("unterminated string");
				}
				char c = s.charAt(pos++);
				if (c == '"') {
					return sb.toString();
				}
				if (c == '\\') {
					if (atEnd()) {
						throw new JsonException("unterminated escape");
					}
					char e = s.charAt(pos++);
					switch (e) {
						case '"' -> sb.append('"');
						case '\\' -> sb.append('\\');
						case '/' -> sb.append('/');
						case 'b' -> sb.append('\b');
						case 'f' -> sb.append('\f');
						case 'n' -> sb.append('\n');
						case 'r' -> sb.append('\r');
						case 't' -> sb.append('\t');
						case 'u' -> sb.append(parseUnicodeEscape());
						default -> throw new JsonException("invalid escape '\\" + e + "' at index " + (pos - 1));
					}
				} else if (c < 0x20) {
					throw new JsonException("control character in string at index " + (pos - 1));
				} else {
					sb.append(c);
				}
			}
		}

		private String parseUnicodeEscape() throws JsonException {
			int first = readHex4();
			if (first >= 0xD800 && first <= 0xDBFF) {
				// High surrogate: try to consume a following low surrogate escape.
				int save = pos;
				if (pos + 1 < s.length() && s.charAt(pos) == '\\' && s.charAt(pos + 1) == 'u') {
					pos += 2;
					int second = readHex4();
					if (second >= 0xDC00 && second <= 0xDFFF) {
						int cp = 0x10000 + ((first - 0xD800) << 10) + (second - 0xDC00);
						return new String(Character.toChars(cp));
					}
					pos = save;
				}
			}
			return String.valueOf((char) first);
		}

		private int readHex4() throws JsonException {
			if (pos + 4 > s.length()) {
				throw new JsonException("truncated unicode escape at index " + pos);
			}
			int value = 0;
			for (int i = 0; i < 4; i++) {
				char c = s.charAt(pos++);
				int digit = Character.digit(c, 16);
				if (digit < 0) {
					throw new JsonException("invalid hex digit '" + c + "' at index " + (pos - 1));
				}
				value = (value << 4) | digit;
			}
			return value;
		}

		private Double parseNumber() throws JsonException {
			int start = pos;
			if (!atEnd() && s.charAt(pos) == '-') {
				pos++;
			}
			if (atEnd()) {
				throw new JsonException("invalid number at index " + start);
			}
			char c = s.charAt(pos);
			if (c == '0') {
				pos++;
			} else if (c >= '1' && c <= '9') {
				while (!atEnd() && Character.isDigit(s.charAt(pos))) {
					pos++;
				}
			} else {
				throw new JsonException("invalid number at index " + start);
			}
			if (!atEnd() && s.charAt(pos) == '.') {
				pos++;
				if (atEnd() || !Character.isDigit(s.charAt(pos))) {
					throw new JsonException("invalid fraction at index " + start);
				}
				while (!atEnd() && Character.isDigit(s.charAt(pos))) {
					pos++;
				}
			}
			if (!atEnd() && (s.charAt(pos) == 'e' || s.charAt(pos) == 'E')) {
				pos++;
				if (!atEnd() && (s.charAt(pos) == '+' || s.charAt(pos) == '-')) {
					pos++;
				}
				if (atEnd() || !Character.isDigit(s.charAt(pos))) {
					throw new JsonException("invalid exponent at index " + start);
				}
				while (!atEnd() && Character.isDigit(s.charAt(pos))) {
					pos++;
				}
			}
			String literal = s.substring(start, pos);
			try {
				double d = Double.parseDouble(literal);
				// Overflow like 1e999 yields Infinity; keep it so tolerant
				// accessors / validators can clamp, never crash.
				return d;
			} catch (NumberFormatException ex) {
				throw new JsonException("invalid number '" + literal + "'");
			}
		}
	}

	// ------------------------------------------------------------------
	// Writing
	// ------------------------------------------------------------------

	public static String stringify(Object value) {
		StringBuilder sb = new StringBuilder();
		writeValue(sb, value, 0);
		return sb.toString();
	}

	private static void writeValue(StringBuilder sb, Object value, int indent) {
		if (value == null) {
			sb.append("null");
		} else if (value instanceof String str) {
			writeString(sb, str);
		} else if (value instanceof Boolean b) {
			sb.append(b.booleanValue() ? "true" : "false");
		} else if (value instanceof Double d) {
			if (!Double.isFinite(d)) {
				sb.append("null");
			} else if (d == Math.rint(d) && Math.abs(d) < 1.0e15) {
				sb.append(Long.toString(d.longValue()));
			} else {
				sb.append(Double.toString(d));
			}
		} else if (value instanceof Number n) {
			sb.append(n.toString());
		} else if (value instanceof Map<?, ?> map) {
			writeObject(sb, map, indent);
		} else if (value instanceof List<?> list) {
			writeArray(sb, list, indent);
		} else {
			writeString(sb, String.valueOf(value));
		}
	}

	private static void writeIndent(StringBuilder sb, int indent) {
		for (int i = 0; i < indent; i++) {
			sb.append("  ");
		}
	}

	private static void writeObject(StringBuilder sb, Map<?, ?> map, int indent) {
		if (map.isEmpty()) {
			sb.append("{}");
			return;
		}
		sb.append("{\n");
		boolean first = true;
		for (Map.Entry<?, ?> entry : map.entrySet()) {
			if (!first) {
				sb.append(",\n");
			}
			first = false;
			writeIndent(sb, indent + 1);
			writeString(sb, String.valueOf(entry.getKey()));
			sb.append(": ");
			writeValue(sb, entry.getValue(), indent + 1);
		}
		sb.append("\n");
		writeIndent(sb, indent);
		sb.append("}");
	}

	private static void writeArray(StringBuilder sb, List<?> list, int indent) {
		if (list.isEmpty()) {
			sb.append("[]");
			return;
		}
		sb.append("[\n");
		boolean first = true;
		for (Object item : list) {
			if (!first) {
				sb.append(",\n");
			}
			first = false;
			writeIndent(sb, indent + 1);
			writeValue(sb, item, indent + 1);
		}
		sb.append("\n");
		writeIndent(sb, indent);
		sb.append("]");
	}

	private static void writeString(StringBuilder sb, String value) {
		sb.append('"');
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			switch (c) {
				case '"' -> sb.append("\\\"");
				case '\\' -> sb.append("\\\\");
				case '\b' -> sb.append("\\b");
				case '\f' -> sb.append("\\f");
				case '\n' -> sb.append("\\n");
				case '\r' -> sb.append("\\r");
				case '\t' -> sb.append("\\t");
				default -> {
					if (c < 0x20) {
						sb.append(String.format("\\u%04x", (int) c));
					} else {
						sb.append(c);
					}
				}
			}
		}
		sb.append('"');
	}

	// ------------------------------------------------------------------
	// Tolerant accessors (never throw)
	// ------------------------------------------------------------------

	@SuppressWarnings("unchecked")
	public static Map<String, Object> asObject(Object value) {
		if (value instanceof Map<?, ?>) {
			return (Map<String, Object>) value;
		}
		return Map.of();
	}

	@SuppressWarnings("unchecked")
	public static List<Object> asArray(Object value) {
		if (value instanceof List<?>) {
			return (List<Object>) value;
		}
		return List.of();
	}

	public static String getString(Map<String, Object> map, String key, String fallback) {
		Object v = map == null ? null : map.get(key);
		if (v instanceof String s) {
			return s;
		}
		if (v instanceof Number || v instanceof Boolean) {
			return String.valueOf(v);
		}
		return fallback;
	}

	public static double getDouble(Map<String, Object> map, String key, double fallback) {
		Object v = map == null ? null : map.get(key);
		if (v instanceof Number n) {
			double d = n.doubleValue();
			return Double.isFinite(d) ? d : fallback;
		}
		if (v instanceof String s) {
			try {
				double d = Double.parseDouble(s.trim());
				return Double.isFinite(d) ? d : fallback;
			} catch (NumberFormatException ignored) {
				return fallback;
			}
		}
		return fallback;
	}

	public static long getLong(Map<String, Object> map, String key, long fallback) {
		Object v = map == null ? null : map.get(key);
		if (v instanceof Number n) {
			return n.longValue();
		}
		if (v instanceof String s) {
			try {
				return Long.parseLong(s.trim());
			} catch (NumberFormatException ignored) {
				return fallback;
			}
		}
		return fallback;
	}

	public static int getInt(Map<String, Object> map, String key, int fallback) {
		long v = getLong(map, key, Long.MIN_VALUE);
		if (v == Long.MIN_VALUE) {
			// Distinguish "missing" from an actual Long.MIN_VALUE stored value.
			Object raw = map == null ? null : map.get(key);
			if (!(raw instanceof Number)) {
				return fallback;
			}
		}
		if (v > Integer.MAX_VALUE) {
			return Integer.MAX_VALUE;
		}
		if (v < Integer.MIN_VALUE) {
			return Integer.MIN_VALUE;
		}
		return (int) v;
	}

	public static boolean getBoolean(Map<String, Object> map, String key, boolean fallback) {
		Object v = map == null ? null : map.get(key);
		if (v instanceof Boolean b) {
			return b;
		}
		if (v instanceof String s) {
			if ("true".equalsIgnoreCase(s.trim())) {
				return true;
			}
			if ("false".equalsIgnoreCase(s.trim())) {
				return false;
			}
		}
		return fallback;
	}

	/** Parses an enum by name, falling back to {@code fallback} on any mismatch. */
	public static <E extends Enum<E>> E getEnum(Map<String, Object> map, String key, Class<E> type, E fallback) {
		String raw = getString(map, key, null);
		if (raw == null) {
			return fallback;
		}
		try {
			return Enum.valueOf(type, raw.trim().toUpperCase(java.util.Locale.ROOT));
		} catch (IllegalArgumentException ex) {
			return fallback;
		}
	}
}
