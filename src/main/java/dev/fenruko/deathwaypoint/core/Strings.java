package dev.fenruko.deathwaypoint.core;

/** Small string sanitization helpers shared by the pure core. */
public final class Strings {
	private Strings() {
	}

	/**
	 * Trims, strips control characters (chat/HUD text must stay single-line)
	 * and caps the length. Returns {@code ""} for null input.
	 */
	public static String clean(String input, int maxLength) {
		if (input == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder(Math.min(input.length(), Math.max(0, maxLength)));
		for (int i = 0; i < input.length(); i++) {
			char c = input.charAt(i);
			if (c < 0x20 || c == 0x7F) {
				// Newlines/tabs and other control chars become a single space.
				if (sb.length() > 0 && sb.charAt(sb.length() - 1) != ' ') {
					sb.append(' ');
				}
				continue;
			}
			sb.append(c);
			if (sb.length() >= maxLength) {
				break;
			}
		}
		// Trim trailing spaces introduced by control-char replacement.
		int end = sb.length();
		while (end > 0 && sb.charAt(end - 1) == ' ') {
			end--;
		}
		return sb.substring(0, end).trim();
	}

	/** {@code null}/blank-safe fallback. */
	public static String orDefault(String value, String fallback) {
		return value == null || value.isBlank() ? fallback : value;
	}

	/** Makes a string safe to use as a file name component. */
	public static String sanitizeFileKey(String raw) {
		if (raw == null || raw.isBlank()) {
			return "unknown";
		}
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < raw.length() && sb.length() < 64; i++) {
			char c = raw.charAt(i);
			if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '_') {
				sb.append(c);
			} else {
				sb.append('_');
			}
		}
		// Collapse runs of underscores and trim edges.
		String s = sb.toString().replaceAll("_+", "_");
		while (s.startsWith("_")) {
			s = s.substring(1);
		}
		while (s.endsWith("_")) {
			s = s.substring(0, s.length() - 1);
		}
		return s.isBlank() ? "unknown" : s;
	}

	/** Lower-case hex hash (stable across JVMs, FNV-1a) used to shorten world keys. */
	public static String shortHash(String value) {
		if (value == null) {
			value = "";
		}
		long hash = 0xcbf29ce484222325L;
		for (int i = 0; i < value.length(); i++) {
			hash ^= value.charAt(i);
			hash *= 0x100000001b3L;
		}
		return String.format("%016x", hash);
	}
}
