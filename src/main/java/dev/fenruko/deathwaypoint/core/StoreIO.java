package dev.fenruko.deathwaypoint.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * File persistence for {@link Config} and per-world {@link DeathStore}s.
 *
 * <p>All loads are total functions: missing/unreadable/corrupt files yield
 * defaults or an empty store and never throw. Saves are atomic
 * (write-to-temp then move) so a crash mid-write can't corrupt existing data.
 */
public final class StoreIO {
	private StoreIO() {
	}

	public static final int DEATHS_FILE_VERSION = 1;
	public static final int CONFIG_FILE_VERSION = 1;

	// ------------------------------------------------------------------
	// Config
	// ------------------------------------------------------------------

	public static synchronized Config loadConfig(Path file) {
		try {
			if (file == null || !Files.isRegularFile(file)) {
				return new Config();
			}
			String text = Files.readString(file, StandardCharsets.UTF_8);
			Object parsed = Json.parse(text);
			Config cfg = Config.fromJsonMap(Json.asObject(parsed));
			cfg.validate();
			return cfg;
		} catch (Exception ex) {
			// Corrupt config must never break startup.
			return new Config();
		}
	}

	public static synchronized boolean saveConfig(Path file, Config config) {
		if (file == null || config == null) {
			return false;
		}
		try {
			String json = Json.stringify(config.toJsonMap());
			writeAtomically(file, json);
			return true;
		} catch (Exception ex) {
			return false;
		}
	}

	// ------------------------------------------------------------------
	// Deaths
	// ------------------------------------------------------------------

	public static synchronized DeathStore loadDeaths(Path file) {
		return loadDeaths(file, null);
	}

	public static synchronized DeathStore loadDeaths(Path file, Config config) {
		try {
			if (file == null || !Files.isRegularFile(file)) {
				return new DeathStore();
			}
			String text = Files.readString(file, StandardCharsets.UTF_8);
			Object parsed = Json.parse(text);
			Map<String, Object> root = Json.asObject(parsed);
			List<Object> arr = Json.asArray(root.get("points"));
			List<DeathPoint> points = new ArrayList<>();
			for (Object item : arr) {
				DeathPoint p = pointFromJson(Json.asObject(item));
				if (p != null) {
					points.add(p);
				}
			}
			DeathStore store = DeathStore.fromPoints(points);
			if (config != null) {
				store.enforceCap(config);
			}
			return store;
		} catch (Exception ex) {
			return new DeathStore();
		}
	}

	public static synchronized boolean saveDeaths(Path file, DeathStore store) {
		if (file == null || store == null) {
			return false;
		}
		try {
			Map<String, Object> root = new LinkedHashMap<>();
			root.put("version", DEATHS_FILE_VERSION);
			List<Object> arr = new ArrayList<>();
			for (DeathPoint p : store.oldestFirst()) {
				arr.add(pointToJson(p));
			}
			root.put("points", arr);
			writeAtomically(file, Json.stringify(root));
			return true;
		} catch (Exception ex) {
			return false;
		}
	}

	static Map<String, Object> pointToJson(DeathPoint p) {
		Map<String, Object> map = new LinkedHashMap<>();
		map.put("id", p.id());
		map.put("kind", p.kind().name());
		map.put("x", p.x());
		map.put("y", p.y());
		map.put("z", p.z());
		map.put("dimension", p.dimension());
		map.put("cause", p.cause());
		map.put("label", p.label());
		map.put("epochMillis", p.epochMillis());
		return map;
	}

	/** Returns null for records that should be skipped (bad coordinates etc.). */
	static DeathPoint pointFromJson(Map<String, Object> map) {
		if (map == null || map.isEmpty()) {
			return null;
		}
		double x = Json.getDouble(map, "x", Double.NaN);
		double y = Json.getDouble(map, "y", Double.NaN);
		double z = Json.getDouble(map, "z", Double.NaN);
		if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
			return null;
		}
		// Reject absurd coordinates (hand-edited/forged files) instead of
		// letting them break HUD math: sane worlds stay within 60M blocks.
		if (Math.abs(x) > 100_000_000.0 || Math.abs(y) > 10_000_000.0 || Math.abs(z) > 100_000_000.0) {
			return null;
		}
		long id = Json.getLong(map, "id", 0L);
		DeathPoint.Kind kind = Json.getEnum(map, "kind", DeathPoint.Kind.class, DeathPoint.Kind.DEATH);
		String dimension = Json.getString(map, "dimension", Geo.OVERWORLD);
		String cause = Json.getString(map, "cause", "");
		String label = Json.getString(map, "label", "");
		long epoch = Json.getLong(map, "epochMillis", 0L);
		return new DeathPoint(id, kind, x, y, z, dimension, cause, label, epoch);
	}

	private static void writeAtomically(Path file, String content) throws IOException {
		Path parent = file.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Path tmp = file.resolveSibling(file.getFileName().toString() + ".tmp");
		Files.writeString(tmp, content, StandardCharsets.UTF_8);
		try {
			Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException ex) {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
