package dev.fenruko.deathwaypoint.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * All user-tunable settings. Pure data + validation + (de)serialization.
 *
 * <p>Every numeric field has a hard range enforced by {@link #validate()},
 * so no matter what a corrupt or hand-edited config file contains, the
 * resulting object is always safe to use.
 */
public final class Config {

	public enum HudAnchor {
		TOP_LEFT, TOP_CENTER, TOP_RIGHT,
		MIDDLE_LEFT, CENTER, MIDDLE_RIGHT,
		BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT;

		public boolean isLeft() {
			return this == TOP_LEFT || this == MIDDLE_LEFT || this == BOTTOM_LEFT;
		}

		public boolean isRight() {
			return this == TOP_RIGHT || this == MIDDLE_RIGHT || this == BOTTOM_RIGHT;
		}

		public boolean isCenterColumn() {
			return this == TOP_CENTER || this == CENTER || this == BOTTOM_CENTER;
		}

		public boolean isTop() {
			return this == TOP_LEFT || this == TOP_CENTER || this == TOP_RIGHT;
		}

		public boolean isBottom() {
			return this == BOTTOM_LEFT || this == BOTTOM_CENTER || this == BOTTOM_RIGHT;
		}

		public String displayName() {
			return switch (this) {
				case TOP_LEFT -> "Top Left";
				case TOP_CENTER -> "Top Center";
				case TOP_RIGHT -> "Top Right";
				case MIDDLE_LEFT -> "Middle Left";
				case CENTER -> "Center";
				case MIDDLE_RIGHT -> "Middle Right";
				case BOTTOM_LEFT -> "Bottom Left";
				case BOTTOM_CENTER -> "Bottom Center";
				case BOTTOM_RIGHT -> "Bottom Right";
			};
		}

		public static HudAnchor next(HudAnchor current, int direction) {
			HudAnchor[] values = values();
			int idx = current == null ? 0 : current.ordinal();
			return values[Math.floorMod(idx + Integer.signum(direction), values.length)];
		}
	}

	/** Which point the HUD tracks. */
	public enum TargetMode {
		LATEST, NEAREST, PINNED;

		public String displayName() {
			return switch (this) {
				case LATEST -> "Latest death";
				case NEAREST -> "Nearest point";
				case PINNED -> "Pinned point";
			};
		}

		public static TargetMode next(TargetMode current, int direction) {
			TargetMode[] values = values();
			int idx = current == null ? 0 : current.ordinal();
			return values[Math.floorMod(idx + Integer.signum(direction), values.length)];
		}
	}

	/** Default ordering for {@code /deathwaypoint list}. */
	public enum ListSort {
		NEWEST, OLDEST, NEAREST;

		public String displayName() {
			return switch (this) {
				case NEWEST -> "Newest first";
				case OLDEST -> "Oldest first";
				case NEAREST -> "Nearest first";
			};
		}

		public static ListSort next(ListSort current, int direction) {
			ListSort[] values = values();
			int idx = current == null ? 0 : current.ordinal();
			return values[Math.floorMod(idx + Integer.signum(direction), values.length)];
		}
	}

	public enum DistanceFormat {
		AUTO, METERS, KM;

		public String displayName() {
			return switch (this) {
				case AUTO -> "Auto (m / km)";
				case METERS -> "Meters only";
				case KM -> "Kilometers (1 decimal+)";
			};
		}

		public static DistanceFormat next(DistanceFormat current, int direction) {
			DistanceFormat[] values = values();
			int idx = current == null ? 0 : current.ordinal();
			return values[Math.floorMod(idx + Integer.signum(direction), values.length)];
		}
	}

	// -- ranges ------------------------------------------------------------
	public static final int MIN_HISTORY = 1;
	public static final int MAX_HISTORY = 500;
	public static final int MIN_DEDUPE_RADIUS = 0;
	public static final int MAX_DEDUPE_RADIUS = 256;
	public static final int MIN_DEDUPE_SECONDS = 0;
	public static final int MAX_DEDUPE_SECONDS = 3600;
	public static final int MIN_HUD_OFFSET = -500;
	public static final int MAX_HUD_OFFSET = 500;
	public static final double MIN_HUD_SCALE = 0.5;
	public static final double MAX_HUD_SCALE = 2.0;
	public static final int MIN_BG_PADDING = 0;
	public static final int MAX_BG_PADDING = 16;
	public static final int MIN_CLOSE_THRESHOLD = 0;
	public static final int MAX_CLOSE_THRESHOLD = 500;

	// -- general ------------------------------------------------------------
	public boolean enabled = true;
	public boolean notifyOnDeath = true;
	public int maxHistory = 50;
	public boolean deduplicate = true;
	public int dedupeRadius = 16;
	public int dedupeSeconds = 30;
	public ListSort listSort = ListSort.NEWEST;

	// -- hud ----------------------------------------------------------------
	public boolean hudEnabled = true;
	public HudAnchor hudAnchor = HudAnchor.TOP_CENTER;
	public int hudOffsetX = 0;
	public int hudOffsetY = 10;
	public double hudScale = 1.0;
	public boolean showBackground = true;
	public double bgOpacity = 0.45;
	public int bgPadding = 4;
	public boolean showArrow = true;
	public boolean showCoords = true;
	public boolean showDimension = true;
	public boolean showCause = true;
	public boolean showNetherHint = true;
	public DistanceFormat distanceFormat = DistanceFormat.AUTO;
	public int closeThreshold = 25;

	// -- targeting ------------------------------------------------------------
	public TargetMode targetMode = TargetMode.LATEST;
	/** DeathPoint id pinned by the HUD; 0 = none. Only used in {@link TargetMode#PINNED}. */
	public long pinnedId = 0L;

	// -- colors (ARGB) --------------------------------------------------------
	public int textColor = 0xFFFFFFFF;
	public int accentColor = 0xFFFF5555;
	public int bgColor = 0xFF000000;
	public int dimColor = 0xFFAAAAAA;
	public int closeColor = 0xFF55FF55;

	public Config() {
	}

	public Config copy() {
		Config c = new Config();
		c.enabled = enabled;
		c.notifyOnDeath = notifyOnDeath;
		c.maxHistory = maxHistory;
		c.deduplicate = deduplicate;
		c.dedupeRadius = dedupeRadius;
		c.dedupeSeconds = dedupeSeconds;
		c.listSort = listSort;
		c.hudEnabled = hudEnabled;
		c.hudAnchor = hudAnchor;
		c.hudOffsetX = hudOffsetX;
		c.hudOffsetY = hudOffsetY;
		c.hudScale = hudScale;
		c.showBackground = showBackground;
		c.bgOpacity = bgOpacity;
		c.bgPadding = bgPadding;
		c.showArrow = showArrow;
		c.showCoords = showCoords;
		c.showDimension = showDimension;
		c.showCause = showCause;
		c.showNetherHint = showNetherHint;
		c.distanceFormat = distanceFormat;
		c.closeThreshold = closeThreshold;
		c.targetMode = targetMode;
		c.pinnedId = pinnedId;
		c.textColor = textColor;
		c.accentColor = accentColor;
		c.bgColor = bgColor;
		c.dimColor = dimColor;
		c.closeColor = closeColor;
		return c;
	}

	/** Overwrites this config with the values of {@code other}. */
	public void assignFrom(Config other) {
		Config c = other.copy();
		this.enabled = c.enabled;
		this.notifyOnDeath = c.notifyOnDeath;
		this.maxHistory = c.maxHistory;
		this.deduplicate = c.deduplicate;
		this.dedupeRadius = c.dedupeRadius;
		this.dedupeSeconds = c.dedupeSeconds;
		this.listSort = c.listSort;
		this.hudEnabled = c.hudEnabled;
		this.hudAnchor = c.hudAnchor;
		this.hudOffsetX = c.hudOffsetX;
		this.hudOffsetY = c.hudOffsetY;
		this.hudScale = c.hudScale;
		this.showBackground = c.showBackground;
		this.bgOpacity = c.bgOpacity;
		this.bgPadding = c.bgPadding;
		this.showArrow = c.showArrow;
		this.showCoords = c.showCoords;
		this.showDimension = c.showDimension;
		this.showCause = c.showCause;
		this.showNetherHint = c.showNetherHint;
		this.distanceFormat = c.distanceFormat;
		this.closeThreshold = c.closeThreshold;
		this.targetMode = c.targetMode;
		this.pinnedId = c.pinnedId;
		this.textColor = c.textColor;
		this.accentColor = c.accentColor;
		this.bgColor = c.bgColor;
		this.dimColor = c.dimColor;
		this.closeColor = c.closeColor;
	}

	/** Restores every field to its default. */
	public void resetToDefaults() {
		assignFrom(new Config());
	}

	/** Clamps every field into its valid range. Never throws. */
	public void validate() {
		maxHistory = clampInt(maxHistory, MIN_HISTORY, MAX_HISTORY);
		dedupeRadius = clampInt(dedupeRadius, MIN_DEDUPE_RADIUS, MAX_DEDUPE_RADIUS);
		dedupeSeconds = clampInt(dedupeSeconds, MIN_DEDUPE_SECONDS, MAX_DEDUPE_SECONDS);
		hudOffsetX = clampInt(hudOffsetX, MIN_HUD_OFFSET, MAX_HUD_OFFSET);
		hudOffsetY = clampInt(hudOffsetY, MIN_HUD_OFFSET, MAX_HUD_OFFSET);
		if (!Double.isFinite(hudScale)) {
			hudScale = 1.0;
		}
		hudScale = clampDouble(hudScale, MIN_HUD_SCALE, MAX_HUD_SCALE);
		if (!Double.isFinite(bgOpacity)) {
			bgOpacity = 0.45;
		}
		bgOpacity = clampDouble(bgOpacity, 0.0, 1.0);
		bgPadding = clampInt(bgPadding, MIN_BG_PADDING, MAX_BG_PADDING);
		closeThreshold = clampInt(closeThreshold, MIN_CLOSE_THRESHOLD, MAX_CLOSE_THRESHOLD);
		if (listSort == null) {
			listSort = ListSort.NEWEST;
		}
		if (hudAnchor == null) {
			hudAnchor = HudAnchor.TOP_CENTER;
		}
		if (targetMode == null) {
			targetMode = TargetMode.LATEST;
		}
		if (distanceFormat == null) {
			distanceFormat = DistanceFormat.AUTO;
		}
		if (pinnedId < 0L) {
			pinnedId = 0L;
		}
	}

	public static int clampInt(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	public static double clampDouble(double value, double min, double max) {
		if (Double.isNaN(value)) {
			return min;
		}
		return Math.max(min, Math.min(max, value));
	}

	public static double roundToStep(double value, double step) {
		if (!Double.isFinite(value) || !Double.isFinite(step) || step <= 0.0) {
			return value;
		}
		return Math.rint(value / step) * step;
	}

	// ------------------------------------------------------------------
	// JSON mapping
	// ------------------------------------------------------------------

	public Map<String, Object> toJsonMap() {
		validate();
		Map<String, Object> map = new LinkedHashMap<>();
		map.put("version", 1);
		map.put("enabled", enabled);
		map.put("notifyOnDeath", notifyOnDeath);
		map.put("maxHistory", maxHistory);
		map.put("deduplicate", deduplicate);
		map.put("dedupeRadius", dedupeRadius);
		map.put("dedupeSeconds", dedupeSeconds);
		map.put("listSort", listSort.name());
		map.put("hudEnabled", hudEnabled);
		map.put("hudAnchor", hudAnchor.name());
		map.put("hudOffsetX", hudOffsetX);
		map.put("hudOffsetY", hudOffsetY);
		map.put("hudScale", hudScale);
		map.put("showBackground", showBackground);
		map.put("bgOpacity", bgOpacity);
		map.put("bgPadding", bgPadding);
		map.put("showArrow", showArrow);
		map.put("showCoords", showCoords);
		map.put("showDimension", showDimension);
		map.put("showCause", showCause);
		map.put("showNetherHint", showNetherHint);
		map.put("distanceFormat", distanceFormat.name());
		map.put("closeThreshold", closeThreshold);
		map.put("targetMode", targetMode.name());
		map.put("pinnedId", pinnedId);
		map.put("textColor", textColor);
		map.put("accentColor", accentColor);
		map.put("bgColor", bgColor);
		map.put("dimColor", dimColor);
		map.put("closeColor", closeColor);
		return map;
	}

	/**
	 * Builds a config from a parsed JSON tree. Missing/wrong-typed values
	 * fall back to defaults; the result is always {@link #validate() validated}.
	 */
	public static Config fromJsonMap(Map<String, Object> map) {
		Config c = new Config();
		if (map == null || map.isEmpty()) {
			c.validate();
			return c;
		}
		c.enabled = Json.getBoolean(map, "enabled", c.enabled);
		c.notifyOnDeath = Json.getBoolean(map, "notifyOnDeath", c.notifyOnDeath);
		c.maxHistory = Json.getInt(map, "maxHistory", c.maxHistory);
		c.deduplicate = Json.getBoolean(map, "deduplicate", c.deduplicate);
		c.dedupeRadius = Json.getInt(map, "dedupeRadius", c.dedupeRadius);
		c.dedupeSeconds = Json.getInt(map, "dedupeSeconds", c.dedupeSeconds);
		c.listSort = Json.getEnum(map, "listSort", ListSort.class, c.listSort);
		c.hudEnabled = Json.getBoolean(map, "hudEnabled", c.hudEnabled);
		c.hudAnchor = Json.getEnum(map, "hudAnchor", HudAnchor.class, c.hudAnchor);
		c.hudOffsetX = Json.getInt(map, "hudOffsetX", c.hudOffsetX);
		c.hudOffsetY = Json.getInt(map, "hudOffsetY", c.hudOffsetY);
		c.hudScale = Json.getDouble(map, "hudScale", c.hudScale);
		c.showBackground = Json.getBoolean(map, "showBackground", c.showBackground);
		c.bgOpacity = Json.getDouble(map, "bgOpacity", c.bgOpacity);
		c.bgPadding = Json.getInt(map, "bgPadding", c.bgPadding);
		c.showArrow = Json.getBoolean(map, "showArrow", c.showArrow);
		c.showCoords = Json.getBoolean(map, "showCoords", c.showCoords);
		c.showDimension = Json.getBoolean(map, "showDimension", c.showDimension);
		c.showCause = Json.getBoolean(map, "showCause", c.showCause);
		c.showNetherHint = Json.getBoolean(map, "showNetherHint", c.showNetherHint);
		c.distanceFormat = Json.getEnum(map, "distanceFormat", DistanceFormat.class, c.distanceFormat);
		c.closeThreshold = Json.getInt(map, "closeThreshold", c.closeThreshold);
		c.targetMode = Json.getEnum(map, "targetMode", TargetMode.class, c.targetMode);
		c.pinnedId = Json.getLong(map, "pinnedId", c.pinnedId);
		c.textColor = Json.getInt(map, "textColor", c.textColor);
		c.accentColor = Json.getInt(map, "accentColor", c.accentColor);
		c.bgColor = Json.getInt(map, "bgColor", c.bgColor);
		c.dimColor = Json.getInt(map, "dimColor", c.dimColor);
		c.closeColor = Json.getInt(map, "closeColor", c.closeColor);
		c.validate();
		return c;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof Config other)) {
			return false;
		}
		return enabled == other.enabled
			&& notifyOnDeath == other.notifyOnDeath
			&& maxHistory == other.maxHistory
			&& deduplicate == other.deduplicate
			&& dedupeRadius == other.dedupeRadius
			&& dedupeSeconds == other.dedupeSeconds
			&& listSort == other.listSort
			&& hudEnabled == other.hudEnabled
			&& hudAnchor == other.hudAnchor
			&& hudOffsetX == other.hudOffsetX
			&& hudOffsetY == other.hudOffsetY
			&& Double.compare(hudScale, other.hudScale) == 0
			&& showBackground == other.showBackground
			&& Double.compare(bgOpacity, other.bgOpacity) == 0
			&& bgPadding == other.bgPadding
			&& showArrow == other.showArrow
			&& showCoords == other.showCoords
			&& showDimension == other.showDimension
			&& showCause == other.showCause
			&& showNetherHint == other.showNetherHint
			&& distanceFormat == other.distanceFormat
			&& closeThreshold == other.closeThreshold
			&& targetMode == other.targetMode
			&& pinnedId == other.pinnedId
			&& textColor == other.textColor
			&& accentColor == other.accentColor
			&& bgColor == other.bgColor
			&& dimColor == other.dimColor
			&& closeColor == other.closeColor;
	}

	@Override
	public int hashCode() {
		int h = Boolean.hashCode(enabled);
		h = 31 * h + Boolean.hashCode(notifyOnDeath);
		h = 31 * h + maxHistory;
		h = 31 * h + Boolean.hashCode(deduplicate);
		h = 31 * h + dedupeRadius;
		h = 31 * h + dedupeSeconds;
		h = 31 * h + listSort.hashCode();
		h = 31 * h + Boolean.hashCode(hudEnabled);
		h = 31 * h + hudAnchor.hashCode();
		h = 31 * h + hudOffsetX;
		h = 31 * h + hudOffsetY;
		h = 31 * h + Double.hashCode(hudScale);
		h = 31 * h + Boolean.hashCode(showBackground);
		h = 31 * h + Double.hashCode(bgOpacity);
		h = 31 * h + bgPadding;
		h = 31 * h + Boolean.hashCode(showArrow);
		h = 31 * h + Boolean.hashCode(showCoords);
		h = 31 * h + Boolean.hashCode(showDimension);
		h = 31 * h + Boolean.hashCode(showCause);
		h = 31 * h + Boolean.hashCode(showNetherHint);
		h = 31 * h + distanceFormat.hashCode();
		h = 31 * h + closeThreshold;
		h = 31 * h + targetMode.hashCode();
		h = 31 * h + Long.hashCode(pinnedId);
		h = 31 * h + textColor;
		h = 31 * h + accentColor;
		h = 31 * h + bgColor;
		h = 31 * h + dimColor;
		h = 31 * h + closeColor;
		return h;
	}

	@Override
	public String toString() {
		return "Config{maxHistory=" + maxHistory + ", hudAnchor=" + hudAnchor
			+ ", targetMode=" + targetMode + ", pinnedId=" + pinnedId + "}";
	}
}
