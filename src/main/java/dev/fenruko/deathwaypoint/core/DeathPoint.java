package dev.fenruko.deathwaypoint.core;

/**
 * One recorded death (or manually added waypoint).
 *
 * @param id          stable unique id inside its world store; {@code <= 0} means "not yet assigned"
 * @param kind        {@link Kind#DEATH} or {@link Kind#MANUAL}
 * @param x           block-space-ish double coordinates (exact player position at death)
 * @param y           vertical coordinate
 * @param z           horizontal coordinate
 * @param dimension   dimension identifier, e.g. {@code minecraft:overworld}
 * @param cause       human readable death cause (may be empty for manual points)
 * @param label       optional user label (may be empty)
 * @param epochMillis wall-clock time the point was recorded
 */
public record DeathPoint(long id, Kind kind, double x, double y, double z,
						 String dimension, String cause, String label, long epochMillis) {

	public enum Kind {
		DEATH,
		MANUAL;

		public static Kind fromString(String raw) {
			if (raw != null) {
				try {
					return Kind.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
				} catch (IllegalArgumentException ignored) {
					// fall through to the default
				}
			}
			return DEATH;
		}
	}

	public static final int MAX_LABEL_LENGTH = 64;
	public static final int MAX_CAUSE_LENGTH = 160;
	public static final int MAX_DIMENSION_LENGTH = 128;

	public DeathPoint {
		if (kind == null) {
			kind = Kind.DEATH;
		}
		dimension = Strings.clean(dimension, MAX_DIMENSION_LENGTH);
		if (dimension.isBlank()) {
			dimension = Geo.OVERWORLD;
		}
		cause = Strings.clean(cause, MAX_CAUSE_LENGTH);
		label = Strings.clean(label, MAX_LABEL_LENGTH);
		if (!Double.isFinite(x)) {
			x = 0.0;
		}
		if (!Double.isFinite(y)) {
			y = 0.0;
		}
		if (!Double.isFinite(z)) {
			z = 0.0;
		}
	}

	/** Creates a death point without an id (the store assigns one on {@code add}). */
	public static DeathPoint death(double x, double y, double z, String dimension, String cause, long epochMillis) {
		return new DeathPoint(0L, Kind.DEATH, x, y, z, dimension, cause, "", epochMillis);
	}

	/** Creates a manual waypoint without an id. */
	public static DeathPoint manual(double x, double y, double z, String dimension, String label, long epochMillis) {
		return new DeathPoint(0L, Kind.MANUAL, x, y, z, dimension, "", label, epochMillis);
	}

	public DeathPoint withId(long newId) {
		return new DeathPoint(newId, kind, x, y, z, dimension, cause, label, epochMillis);
	}

	public DeathPoint withLabel(String newLabel) {
		return new DeathPoint(id, kind, x, y, z, dimension, cause, newLabel, epochMillis);
	}

	/** Display title: label if set, otherwise a kind-based default. */
	public String title() {
		if (!label.isBlank()) {
			return label;
		}
		return kind == Kind.MANUAL ? "Waypoint" : "Death";
	}

	public boolean isDeath() {
		return kind == Kind.DEATH;
	}

	public double distanceTo(double px, double py, double pz) {
		return Geo.distance3d(x, y, z, px, py, pz);
	}

	public double horizontalDistanceTo(double px, double pz) {
		return Geo.distance2d(x, z, px, pz);
	}
}
