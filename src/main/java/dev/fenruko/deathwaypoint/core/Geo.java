package dev.fenruko.deathwaypoint.core;

import java.util.Locale;

/**
 * Pure geographic helpers: distances, bearings, compass points and the
 * formatting of distances / coordinates / ages.
 *
 * <p>This class has no Minecraft dependencies so it can be unit tested
 * (and fuzzed) in isolation.
 *
 * <p>Minecraft yaw convention: {@code 0} faces south (+Z), {@code 90} faces
 * west (-X), {@code 180}/{@code -180} faces north (-Z) and {@code -90} faces
 * east (+X). The facing vector for a yaw is therefore
 * {@code (-sin(yaw), cos(yaw))} in (x, z) space.
 */
public final class Geo {
	private Geo() {
	}

	public static final String OVERWORLD = "minecraft:overworld";
	public static final String NETHER = "minecraft:the_nether";
	public static final String THE_END = "minecraft:the_end";

	/** Full 3D euclidean distance. Non-finite inputs produce a non-finite result. */
	public static double distance3d(double ax, double ay, double az, double bx, double by, double bz) {
		double dx = bx - ax;
		double dy = by - ay;
		double dz = bz - az;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** Horizontal (XZ) distance. */
	public static double distance2d(double ax, double az, double bx, double bz) {
		double dx = bx - ax;
		double dz = bz - az;
		return Math.sqrt(dx * dx + dz * dz);
	}

	/**
	 * The yaw (in Minecraft degrees, normalized to [-180, 180)) a player at
	 * {@code (fromX, fromZ)} would need to face to look at {@code (toX, toZ)}.
	 */
	public static double yawTo(double fromX, double fromZ, double toX, double toZ) {
		double dx = toX - fromX;
		double dz = toZ - fromZ;
		if (dx == 0.0 && dz == 0.0) {
			return 0.0;
		}
		// Facing vector is (-sin yaw, cos yaw), so yaw = atan2(-dx, dz).
		return normalizeYaw(Math.toDegrees(Math.atan2(-dx, dz)));
	}

	/** Normalizes any yaw to the range [-180, 180). */
	public static double normalizeYaw(double yaw) {
		double r = yaw % 360.0;
		if (r >= 180.0) {
			r -= 360.0;
		} else if (r < -180.0) {
			r += 360.0;
		}
		// NaN passes through untouched (callers sanitize), -0.0 becomes 0.0.
		return r == 0.0 ? 0.0 : r;
	}

	/** Signed smallest angle from {@code playerYaw} to {@code targetYaw}, in [-180, 180). Positive = target is to the right. */
	public static double relativeYaw(double targetYaw, double playerYaw) {
		return normalizeYaw(targetYaw - playerYaw);
	}

	/**
	 * 8-way compass name for an absolute yaw.
	 * 0 = S, 45 = SW, 90 = W, 135 = NW, +/-180 = N, -135 = NE, -90 = E, -45 = SE.
	 */
	public static String compassPoint(double yaw) {
		double y = normalizeYaw(yaw);
		// Shift so that sectors are centered on S(0), SW(45), ...
		int sector = (int) Math.floor(((y + 360.0) % 360.0 + 22.5) / 45.0) % 8;
		return switch (sector) {
			case 0 -> "South";
			case 1 -> "South-West";
			case 2 -> "West";
			case 3 -> "North-West";
			case 4 -> "North";
			case 5 -> "North-East";
			case 6 -> "East";
			default -> "South-East";
		};
	}

	/**
	 * Short ASCII arrow for a relative yaw: {@code ^} ahead, {@code v} behind,
	 * {@code >} right, {@code <} left, diagonals in between.
	 */
	public static String arrowForRelativeYaw(double relativeYaw) {
		double r = Math.abs(normalizeYaw(relativeYaw));
		boolean right = normalizeYaw(relativeYaw) > 0.0;
		if (r < 22.5) {
			return "^";
		}
		if (r < 67.5) {
			return right ? "/" : "\\";
		}
		if (r < 112.5) {
			return right ? ">" : "<";
		}
		if (r < 157.5) {
			return right ? "\\" : "/";
		}
		return "v";
	}

	/** Human word for a relative yaw, e.g. "ahead", "to your right", "behind-left". */
	public static String relativeDescription(double relativeYaw) {
		double raw = normalizeYaw(relativeYaw);
		double r = Math.abs(raw);
		boolean right = raw > 0.0;
		if (r < 22.5) {
			return "ahead of you";
		}
		if (r < 67.5) {
			return right ? "ahead-right" : "ahead-left";
		}
		if (r < 112.5) {
			return right ? "to your right" : "to your left";
		}
		if (r < 157.5) {
			return right ? "behind-right" : "behind-left";
		}
		return "behind you";
	}

	public static boolean isFinite(double... values) {
		for (double v : values) {
			if (!Double.isFinite(v)) {
				return false;
			}
		}
		return true;
	}

	public static boolean isNether(String dimensionId) {
		return NETHER.equals(dimensionId);
	}

	public static boolean isOverworld(String dimensionId) {
		return OVERWORLD.equals(dimensionId);
	}

	/** Coordinate scale of a dimension relative to the overworld (nether blocks are worth 8x). */
	public static double dimensionScale(String dimensionId) {
		return isNether(dimensionId) ? 8.0 : 1.0;
	}

	/**
	 * Converts a distance measured in {@code fromDimension} space into the
	 * equivalent distance expressed in {@code toDimension} space. Used to show
	 * "about X blocks away in Overworld distance" hints across dimensions.
	 */
	public static double equivalentDistance(double distance, String fromDimension, String toDimension) {
		if (!Double.isFinite(distance)) {
			return distance;
		}
		double fromScale = dimensionScale(fromDimension);
		double toScale = dimensionScale(toDimension);
		if (fromScale == toScale) {
			return distance;
		}
		return distance * (fromScale / toScale);
	}

	/** Pretty display name for a dimension identifier. */
	public static String prettyDimension(String dimensionId) {
		if (dimensionId == null || dimensionId.isBlank()) {
			return "Unknown";
		}
		return switch (dimensionId) {
			case OVERWORLD -> "Overworld";
			case NETHER -> "The Nether";
			case THE_END -> "The End";
			default -> {
				int colon = dimensionId.indexOf(':');
				String path = colon >= 0 && colon + 1 < dimensionId.length() ? dimensionId.substring(colon + 1) : dimensionId;
				yield path;
			}
		};
	}

	/** Formats a distance in blocks. AUTO switches to km at 1000 m. */
	public static String formatDistance(double blocks, Config.DistanceFormat format) {
		if (!Double.isFinite(blocks)) {
			return "?";
		}
		double v = Math.abs(blocks);
		Config.DistanceFormat f = format == null ? Config.DistanceFormat.AUTO : format;
		return switch (f) {
			case METERS -> (long) Math.floor(v) + " m";
			case KM -> formatKm(v);
			case AUTO -> v < 1000.0 ? (long) Math.floor(v) + " m" : formatKm(v);
		};
	}

	public static String formatDistance(double blocks) {
		return formatDistance(blocks, Config.DistanceFormat.AUTO);
	}

	private static String formatKm(double blocks) {
		double km = blocks / 1000.0;
		return String.format(Locale.ROOT, "%.2f km", km);
	}

	/** Block-accurate coordinate string, e.g. {@code "X 123 · Y 64 · Z -456"}. */
	public static String formatCoords(double x, double y, double z) {
		return "X " + formatBlock(x) + " · Y " + formatBlock(y) + " · Z " + formatBlock(z);
	}

	public static long formatBlock(double v) {
		if (!Double.isFinite(v)) {
			return 0L;
		}
		return (long) Math.floor(v);
	}

	/** Short human age: "just now", "12s ago", "3m ago", "2h ago", "5d ago". */
	public static String formatAge(long epochMillis, long nowMillis) {
		long delta = nowMillis - epochMillis;
		if (delta < 0L) {
			delta = 0L;
		}
		long seconds = delta / 1000L;
		if (seconds < 5L) {
			return "just now";
		}
		if (seconds < 60L) {
			return seconds + "s ago";
		}
		long minutes = seconds / 60L;
		if (minutes < 60L) {
			return minutes + "m ago";
		}
		long hours = minutes / 60L;
		if (hours < 24L) {
			return hours + "h ago";
		}
		return (hours / 24L) + "d ago";
	}

	/** Formats an ARGB color as {@code #RRGGBB}. */
	public static String formatHexColor(int argb) {
		return String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF);
	}
}
