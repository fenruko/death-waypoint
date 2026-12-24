package dev.fenruko.deathwaypoint.core;

import java.util.List;

/** Curated named colors the config screen cycles through. Pure/testable. */
public final class ColorPalette {
	private ColorPalette() {
	}

	public record NamedColor(String name, int argb) {
	}

	public static final List<NamedColor> COLORS = List.of(
		new NamedColor("White", 0xFFFFFFFF),
		new NamedColor("Black", 0xFF000000),
		new NamedColor("Gray", 0xFFAAAAAA),
		new NamedColor("Dark Gray", 0xFF555555),
		new NamedColor("Red", 0xFFFF5555),
		new NamedColor("Dark Red", 0xFFAA0000),
		new NamedColor("Gold", 0xFFFFAA00),
		new NamedColor("Yellow", 0xFFFFFF55),
		new NamedColor("Green", 0xFF55FF55),
		new NamedColor("Dark Green", 0xFF00AA00),
		new NamedColor("Cyan", 0xFF55FFFF),
		new NamedColor("Aqua Blue", 0xFF3FA7FF),
		new NamedColor("Blue", 0xFF5555FF),
		new NamedColor("Purple", 0xFFFF55FF),
		new NamedColor("Light Purple", 0xFFFFAAFF),
		new NamedColor("Pink", 0xFFFF8FC7),
		new NamedColor("Orange", 0xFFFF7B2E),
		new NamedColor("Brown", 0xFFA06A42)
	);

	/** Nearest palette index for an arbitrary ARGB value (ignores alpha). */
	public static int nearestIndex(int argb) {
		int r = (argb >> 16) & 0xFF;
		int g = (argb >> 8) & 0xFF;
		int b = argb & 0xFF;
		int best = 0;
		int bestDist = Integer.MAX_VALUE;
		for (int i = 0; i < COLORS.size(); i++) {
			int c = COLORS.get(i).argb();
			int dr = ((c >> 16) & 0xFF) - r;
			int dg = ((c >> 8) & 0xFF) - g;
			int db = (c & 0xFF) - b;
			int dist = dr * dr + dg * dg + db * db;
			if (dist < bestDist) {
				bestDist = dist;
				best = i;
				if (dist == 0) {
					break;
				}
			}
		}
		return best;
	}

	/** Steps {@code direction} (+1/-1) through the palette, preserving full opacity. */
	public static int cycle(int argb, int direction) {
		int idx = nearestIndex(argb);
		int next = Math.floorMod(idx + Integer.signum(direction), COLORS.size());
		return COLORS.get(next).argb();
	}

	public static String nameOf(int argb) {
		return COLORS.get(nearestIndex(argb)).name();
	}
}
