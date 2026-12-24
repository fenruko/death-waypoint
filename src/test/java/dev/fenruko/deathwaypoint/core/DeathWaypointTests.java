package dev.fenruko.deathwaypoint.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/**
 * Dependency-free test harness for the pure core (no Minecraft classes).
 *
 * <p>Run with {@code ./gradlew modTest}. Covers: geometry edge cases, JSON
 * round-trips and fuzzing, config clamping + fuzzing, store semantics
 * (dedupe/cap/pagination/targeting), persistence corruption handling, and
 * randomized DeathWatch simulations checked against an independent oracle.
 * Exits non-zero on any failure.
 */
public final class DeathWaypointTests {
	private static int checks;
	private static int failures;
	private static final List<String> failureLog = new ArrayList<>();

	private DeathWaypointTests() {
	}

	public static void main(String[] args) throws Exception {
		System.out.println("== DeathWaypoint core tests ==");
		geoTests();
		jsonTests();
		configTests();
		storeTests();
		deathWatchTests();
		simulationTests();
		persistenceTests();

		System.out.println("checks: " + checks + ", failures: " + failures);
		for (String f : failureLog) {
			System.out.println("  FAIL: " + f);
		}
		if (failures > 0) {
			System.out.println("RESULT: FAILED");
			System.exit(1);
		}
		System.out.println("RESULT: ALL PASSED");
	}

	// ------------------------------------------------------------------
	// harness
	// ------------------------------------------------------------------

	private static void check(boolean condition, String name) {
		checks++;
		if (!condition) {
			failures++;
			failureLog.add(name);
		}
	}

	private static void checkEq(double expected, double actual, double eps, String name) {
		checks++;
		if (Double.isNaN(actual) || Math.abs(expected - actual) > eps) {
			failures++;
			failureLog.add(name + " expected=" + expected + " actual=" + actual);
		}
	}

	private static void checkEqObj(Object expected, Object actual, String name) {
		checks++;
		if (!java.util.Objects.equals(expected, actual)) {
			failures++;
			failureLog.add(name + " expected=" + expected + " actual=" + actual);
		}
	}

	// ------------------------------------------------------------------
	// Geo
	// ------------------------------------------------------------------

	private static void geoTests() {
		checkEq(13.0, Geo.distance3d(0, 0, 0, 3, 4, 12), 1e-9, "geo distance 3-4-12");
		checkEq(0.0, Geo.distance3d(5, 5, 5, 5, 5, 5), 1e-9, "geo distance zero");
		checkEq(5.0, Geo.distance2d(0, 0, 3, 4), 1e-9, "geo distance2d");

		// yawTo under Minecraft convention (0 = south/+Z, 90 = west/-X)
		checkEq(0.0, Geo.yawTo(0, 0, 0, 5), 1e-9, "yaw south");
		checkEq(-180.0, Geo.yawTo(0, 0, 0, -5), 1e-9, "yaw north wraps to -180");
		checkEq(90.0, Geo.yawTo(0, 0, -5, 0), 1e-9, "yaw west");
		checkEq(-90.0, Geo.yawTo(0, 0, 5, 0), 1e-9, "yaw east");
		checkEq(-45.0, Geo.yawTo(0, 0, 5, 5), 1e-9, "yaw south-east");
		checkEq(45.0, Geo.yawTo(0, 0, -5, 5), 1e-9, "yaw south-west");
		checkEq(0.0, Geo.yawTo(3, 3, 3, 3), 1e-9, "yaw same point");

		checkEq(-20.0, Geo.relativeYaw(170, -170), 1e-9, "relative wrap +");
		checkEq(20.0, Geo.relativeYaw(-170, 170), 1e-9, "relative wrap -");
		checkEq(0.0, Geo.relativeYaw(180, -180), 1e-9, "relative 180/-180 same");

		checkEqObj("South", Geo.compassPoint(0), "compass S");
		checkEqObj("South", Geo.compassPoint(22.4), "compass S edge in");
		checkEqObj("South-West", Geo.compassPoint(22.6), "compass SW edge");
		checkEqObj("West", Geo.compassPoint(90), "compass W");
		checkEqObj("North-West", Geo.compassPoint(135), "compass NW");
		checkEqObj("North", Geo.compassPoint(180), "compass N (180)");
		checkEqObj("North", Geo.compassPoint(-180), "compass N (-180)");
		checkEqObj("North-East", Geo.compassPoint(-135), "compass NE");
		checkEqObj("East", Geo.compassPoint(-90), "compass E");
		checkEqObj("South-East", Geo.compassPoint(-45), "compass SE");

		checkEqObj("^", Geo.arrowForRelativeYaw(0), "arrow ahead");
		checkEqObj("^", Geo.arrowForRelativeYaw(22.4), "arrow ahead edge");
		checkEqObj("/", Geo.arrowForRelativeYaw(45), "arrow ahead-right");
		checkEqObj("\\", Geo.arrowForRelativeYaw(-45), "arrow ahead-left");
		checkEqObj(">", Geo.arrowForRelativeYaw(90), "arrow right");
		checkEqObj("<", Geo.arrowForRelativeYaw(-90), "arrow left");
		checkEqObj("\\", Geo.arrowForRelativeYaw(135), "arrow behind-right");
		checkEqObj("/", Geo.arrowForRelativeYaw(-135), "arrow behind-left");
		checkEqObj("v", Geo.arrowForRelativeYaw(180), "arrow behind");
		checkEqObj("v", Geo.arrowForRelativeYaw(-179), "arrow behind-leftedge");

		checkEq(80.0, Geo.equivalentDistance(10, Geo.NETHER, Geo.OVERWORLD), 1e-9, "nether->overworld x8");
		checkEq(10.0, Geo.equivalentDistance(80, Geo.OVERWORLD, Geo.NETHER), 1e-9, "overworld->nether /8");
		checkEq(10.0, Geo.equivalentDistance(10, Geo.OVERWORLD, Geo.THE_END), 1e-9, "end identity");

		checkEqObj("999 m", Geo.formatDistance(999.9, Config.DistanceFormat.AUTO), "fmt auto meters");
		checkEqObj("1.00 km", Geo.formatDistance(1000, Config.DistanceFormat.AUTO), "fmt auto km boundary");
		checkEqObj("123.46 km", Geo.formatDistance(123456, Config.DistanceFormat.AUTO), "fmt km");
		checkEqObj("1999 m", Geo.formatDistance(1999.9, Config.DistanceFormat.METERS), "fmt meters only");
		checkEqObj("0.50 km", Geo.formatDistance(500, Config.DistanceFormat.KM), "fmt km only");
		checkEqObj("?", Geo.formatDistance(Double.NaN, Config.DistanceFormat.AUTO), "fmt NaN");
		checkEqObj("?", Geo.formatDistance(Double.POSITIVE_INFINITY, Config.DistanceFormat.AUTO), "fmt inf");

		check(Geo.formatCoords(-0.5, 64.9, 12.2).contains("X -1"), "coords floor negative");
		check(Geo.formatCoords(-0.5, 64.9, 12.2).contains("Y 64"), "coords floor positive");

		checkEqObj("just now", Geo.formatAge(1000, 1000), "age now");
		checkEqObj("just now", Geo.formatAge(1000, 4999), "age 4s");
		checkEqObj("5s ago", Geo.formatAge(1000, 6000), "age 5s");
		checkEqObj("59s ago", Geo.formatAge(0, 59_000), "age 59s");
		checkEqObj("1m ago", Geo.formatAge(0, 60_000), "age 1m");
		checkEqObj("1h ago", Geo.formatAge(0, 3_600_000), "age 1h");
		checkEqObj("1d ago", Geo.formatAge(0, 86_400_000), "age 1d");
		checkEqObj("just now", Geo.formatAge(5000, 1000), "age future clamps");

		checkEqObj("Overworld", Geo.prettyDimension("minecraft:overworld"), "pretty overworld");
		checkEqObj("The Nether", Geo.prettyDimension("minecraft:the_nether"), "pretty nether");
		checkEqObj("The End", Geo.prettyDimension("minecraft:the_end"), "pretty end");
		checkEqObj("twilight_forest", Geo.prettyDimension("twilightforest:twilight_forest"), "pretty custom");
		checkEqObj("Unknown", Geo.prettyDimension(""), "pretty empty");
		checkEqObj("Unknown", Geo.prettyDimension(null), "pretty null");
	}

	// ------------------------------------------------------------------
	// Json
	// ------------------------------------------------------------------

	private static void jsonTests() throws Exception {
		Object parsed = Json.parse("{\"a\": [1, 2.5, true, null, \"x\"], \"b\": {\"c\": -3}}");
		Map<String, Object> root = Json.asObject(parsed);
		List<Object> arr = Json.asArray(root.get("a"));
		checkEqObj(5, arr.size(), "json array size");
		checkEq(2.5, (Double) arr.get(1), 1e-9, "json number");
		checkEqObj(Boolean.TRUE, arr.get(2), "json bool");
		check(arr.get(3) == null, "json null");
		checkEq(-3.0, Json.getDouble(Json.asObject(root.get("b")), "c", 0), 1e-9, "json nested");

		// Escapes incl. surrogate pair
		Object s = Json.parse("\"a\\n\\u0041\\uD83D\\uDE00\\\\\"");
		checkEqObj("a\nA\uD83D\uDE00\\", s, "json escapes");

		// Numbers
		checkEq(-50.0, (Double) Json.parse("-0.5e2"), 1e-9, "json exponent");
		Object huge = Json.parse("1e999");
		check(huge instanceof Double d && Double.isInfinite(d), "json 1e999 -> infinity, no crash");

		// Invalid inputs must throw JsonException (and only that)
		String[] invalid = {"", "   ", "{", "[1,]", "{'a':1}", "tru", "01", "1e", "\"unterminated",
			"\"bad\\x\"", "{\"a\":}", "[1 2]", "{\"a\" 1}", "nul", "-", "+1", ".5", "1.", "{\"a\":1}extra"};
		for (String bad : invalid) {
			boolean threw = false;
			try {
				Json.parse(bad);
			} catch (Json.JsonException expected) {
				threw = true;
			} catch (Throwable t) {
				check(false, "json invalid threw wrong type for <" + bad + ">: " + t);
				threw = true;
			}
			check(threw, "json rejects <" + bad + ">");
		}

		// Control char inside string
		boolean ctrlThrew = false;
		try {
			Json.parse("\"a\nb\"");
		} catch (Json.JsonException expected) {
			ctrlThrew = true;
		}
		check(ctrlThrew, "json rejects literal newline in string");

		// Deep nesting must fail cleanly, not blow the stack
		String deep = "[".repeat(100_000) + "]".repeat(100_000);
		boolean deepThrew = false;
		try {
			Json.parse(deep);
		} catch (Json.JsonException expected) {
			deepThrew = true;
		} catch (StackOverflowError soe) {
			check(false, "json deep nesting overflowed stack");
			deepThrew = true;
		}
		check(deepThrew, "json deep nesting rejected");

		// Round trip
		Map<String, Object> doc = new LinkedHashMap2();
		doc.put("name", "Café \"☠\" \\ tab\tnewline\n");
		doc.put("n", 42.0);
		doc.put("frac", 0.125);
		doc.put("big", 123456789012345.0);
		doc.put("yes", Boolean.TRUE);
		doc.put("no", Boolean.FALSE);
		doc.put("nil", null);
		doc.put("list", List.of(1.0, "two", Boolean.TRUE));
		String written = Json.stringify(doc);
		Object reparsed = Json.parse(written);
		checkEqObj(Json.asObject(reparsed).get("name"), doc.get("name"), "json roundtrip string");
		checkEq(42.0, Json.getDouble(Json.asObject(reparsed), "n", -1), 1e-9, "json roundtrip int");
		checkEq(0.125, Json.getDouble(Json.asObject(reparsed), "frac", -1), 1e-12, "json roundtrip frac");
		checkEqObj(Json.asArray(Json.asObject(reparsed).get("list")).size(), 3, "json roundtrip list");

		// Tolerant accessors
		Map<String, Object> mixed = Map.of("s", "12.5", "i", 7.0, "b", "true", "junk", Map.of());
		checkEq(12.5, Json.getDouble(mixed, "s", -1), 1e-9, "getDouble from string");
		checkEq(-1.0, Json.getDouble(mixed, "missing", -1), 1e-9, "getDouble missing fallback");
		checkEqObj(7, Json.getInt(mixed, "i", -1), "getInt");
		check(Json.getBoolean(mixed, "b", false), "getBoolean from string");
		checkEqObj("x", Json.getString(Map.of("k", "x"), "k", "y"), "getString");

		// Fuzz: mutations of valid docs must never throw anything but JsonException
		Random rnd = new Random(0xC0FFEE);
		String[] seeds = {
			written,
			"{\"points\":[{\"id\":1,\"x\":1.5,\"y\":64,\"z\":-2,\"kind\":\"DEATH\"}]}",
			"[1,2,3,{\"a\":\"b\\u0041\"},null,true]"
		};
		int crashes = 0;
		for (int iter = 0; iter < 30_000; iter++) {
			String base = seeds[rnd.nextInt(seeds.length)];
			StringBuilder mutated = new StringBuilder(base);
			int mutations = 1 + rnd.nextInt(4);
			for (int m = 0; m < mutations; m++) {
				if (mutated.isEmpty() || rnd.nextBoolean()) {
					int pos = mutated.isEmpty() ? 0 : rnd.nextInt(mutated.length());
					char c = (char) rnd.nextInt(128);
					if (mutated.isEmpty()) {
						mutated.append(c);
					} else {
						mutated.setCharAt(pos, c);
					}
				} else {
					mutated.deleteCharAt(rnd.nextInt(mutated.length()));
				}
			}
			try {
				Json.parse(mutated.toString());
			} catch (Json.JsonException expected) {
				// fine
			} catch (Throwable t) {
				crashes++;
				if (crashes <= 3) {
					System.out.println("  fuzz crash on: " + mutated + " -> " + t);
				}
			}
		}
		check(crashes == 0, "json fuzz: no unexpected throwables (" + crashes + ")");

		// Random garbage
		int garbageCrashes = 0;
		for (int iter = 0; iter < 10_000; iter++) {
			int len = rnd.nextInt(64);
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < len; i++) {
				sb.append((char) rnd.nextInt(256));
			}
			try {
				Json.parse(sb.toString());
			} catch (Json.JsonException expected) {
				// fine
			} catch (Throwable t) {
				garbageCrashes++;
			}
		}
		check(garbageCrashes == 0, "json garbage fuzz: no unexpected throwables");
	}

	/** Tiny LinkedHashMap alias to keep the test readable. */
	private static final class LinkedHashMap2 extends java.util.LinkedHashMap<String, Object> {
	}

	// ------------------------------------------------------------------
	// Config
	// ------------------------------------------------------------------

	private static void configTests() throws Exception {
		Config def = new Config();
		def.validate();
		check(def.equals(new Config()), "config defaults valid & equal");
		checkEqObj(def.hashCode(), new Config().hashCode(), "config hashCode consistent");

		Config c = new Config();
		c.maxHistory = 0;
		c.hudScale = Double.NaN;
		c.bgOpacity = 5.0;
		c.hudOffsetX = 99_999;
		c.closeThreshold = -3;
		c.pinnedId = -9;
		c.validate();
		checkEqObj(Config.MIN_HISTORY, c.maxHistory, "clamp maxHistory low");
		checkEq(1.0, c.hudScale, 1e-9, "clamp NaN scale");
		checkEq(1.0, c.bgOpacity, 1e-9, "clamp opacity high");
		checkEqObj(500, c.hudOffsetX, "clamp offset");
		checkEqObj(0, c.closeThreshold, "clamp closeThreshold");
		checkEqObj(0L, c.pinnedId, "clamp pinnedId negative");

		c.maxHistory = 99_999;
		c.bgOpacity = -2.0;
		c.validate();
		checkEqObj(Config.MAX_HISTORY, c.maxHistory, "clamp maxHistory high");
		checkEq(0.0, c.bgOpacity, 1e-9, "clamp opacity low");

		// Round trip through JSON text
		Config orig = new Config();
		orig.enabled = false;
		orig.maxHistory = 17;
		orig.hudAnchor = Config.HudAnchor.BOTTOM_RIGHT;
		orig.targetMode = Config.TargetMode.PINNED;
		orig.pinnedId = 123L;
		orig.hudScale = 1.75;
		orig.bgOpacity = 0.8;
		orig.textColor = 0xFF123456;
		orig.listSort = Config.ListSort.NEAREST;
		orig.distanceFormat = Config.DistanceFormat.KM;
		String text = Json.stringify(orig.toJsonMap());
		Config restored = Config.fromJsonMap(Json.asObject(Json.parse(text)));
		check(orig.equals(restored), "config JSON round trip equals");

		// Wrong types fall back to defaults
		Map<String, Object> wrong = new java.util.HashMap<>();
		wrong.put("maxHistory", "banana");
		wrong.put("enabled", "yes");
		wrong.put("hudAnchor", "SOMEWHERE");
		wrong.put("hudScale", Map.of("nested" , 1));
		Config fromWrong = Config.fromJsonMap(wrong);
		checkEqObj(50, fromWrong.maxHistory, "wrong-type maxHistory default");
		check(fromWrong.enabled, "wrong-type enabled default");
		checkEqObj(Config.HudAnchor.TOP_CENTER, fromWrong.hudAnchor, "wrong enum default");
		checkEq(1.0, fromWrong.hudScale, 1e-9, "wrong-type scale default");

		// Enum cycling wraps both ways
		checkEqObj(Config.HudAnchor.TOP_CENTER, Config.HudAnchor.next(Config.HudAnchor.TOP_LEFT, -1), "anchor cycle wrap back");
		checkEqObj(Config.HudAnchor.TOP_LEFT, Config.HudAnchor.next(Config.HudAnchor.BOTTOM_RIGHT, 1), "anchor cycle wrap fwd");
		checkEqObj(Config.TargetMode.LATEST, Config.TargetMode.next(Config.TargetMode.PINNED, 1), "target cycle wrap");

		// Palette
		check(ColorPalette.cycle(0xFFFF5555, 1) != 0xFFFF5555, "palette steps forward");
		checkEqObj(0xFFFF5555, ColorPalette.cycle(ColorPalette.cycle(0xFFFF5555, 1), -1), "palette steps back");
		int cycledAll = 0xFFFFFFFF;
		for (int i = 0; i < ColorPalette.COLORS.size(); i++) {
			cycledAll = ColorPalette.cycle(cycledAll, 1);
		}
		checkEqObj(0xFFFFFFFF, cycledAll, "palette full cycle returns to start");

		// Fuzz config loading: mutated JSON must always yield a valid config
		Random rnd = new Random(4242);
		String base = Json.stringify(new Config().toJsonMap());
		int invalid = 0;
		for (int iter = 0; iter < 20_000; iter++) {
			StringBuilder mutated = new StringBuilder(base);
			for (int m = 0, n = 1 + rnd.nextInt(3); m < n; m++) {
				mutated.setCharAt(rnd.nextInt(mutated.length()), (char) rnd.nextInt(128));
			}
			Config fuzzed;
			try {
				Object parsed = Json.parse(mutated.toString());
				fuzzed = Config.fromJsonMap(Json.asObject(parsed));
			} catch (Json.JsonException expected) {
				continue;
			} catch (Throwable t) {
				invalid++;
				continue;
			}
			fuzzed.validate();
			if (!configWithinRanges(fuzzed)) {
				invalid++;
				System.out.println("  invalid fuzzed config from: " + mutated);
			}
		}
		check(invalid == 0, "config fuzz: always valid (" + invalid + " bad)");
	}

	private static boolean configWithinRanges(Config c) {
		return c.maxHistory >= Config.MIN_HISTORY && c.maxHistory <= Config.MAX_HISTORY
			&& c.dedupeRadius >= Config.MIN_DEDUPE_RADIUS && c.dedupeRadius <= Config.MAX_DEDUPE_RADIUS
			&& c.dedupeSeconds >= Config.MIN_DEDUPE_SECONDS && c.dedupeSeconds <= Config.MAX_DEDUPE_SECONDS
			&& c.hudOffsetX >= Config.MIN_HUD_OFFSET && c.hudOffsetX <= Config.MAX_HUD_OFFSET
			&& c.hudOffsetY >= Config.MIN_HUD_OFFSET && c.hudOffsetY <= Config.MAX_HUD_OFFSET
			&& c.hudScale >= Config.MIN_HUD_SCALE && c.hudScale <= Config.MAX_HUD_SCALE && Double.isFinite(c.hudScale)
			&& c.bgOpacity >= 0.0 && c.bgOpacity <= 1.0 && Double.isFinite(c.bgOpacity)
			&& c.bgPadding >= Config.MIN_BG_PADDING && c.bgPadding <= Config.MAX_BG_PADDING
			&& c.closeThreshold >= Config.MIN_CLOSE_THRESHOLD && c.closeThreshold <= Config.MAX_CLOSE_THRESHOLD
			&& c.listSort != null && c.hudAnchor != null && c.targetMode != null && c.distanceFormat != null
			&& c.pinnedId >= 0;
	}

	// ------------------------------------------------------------------
	// DeathStore
	// ------------------------------------------------------------------

	private static DeathPoint deathAt(double x, double y, double z, String dim, long t) {
		return DeathPoint.death(x, y, z, dim, "test cause", t);
	}

	private static void storeTests() {
		Config cfg = new Config();
		DeathStore store = new DeathStore();
		DeathStore.AddResult r1 = store.add(deathAt(0, 64, 0, Geo.OVERWORLD, 1_000), cfg);
		DeathStore.AddResult r2 = store.add(deathAt(500, 64, 0, Geo.OVERWORLD, 2_000), cfg);
		checkEqObj(1L, r1.point().id(), "store first id");
		checkEqObj(2L, r2.point().id(), "store second id");
		checkEqObj(2L, store.latest().orElseThrow().id(), "store latest");
		checkEqObj(2L, store.newestFirst().get(0).id(), "store newest first order");
		checkEqObj(1, store.newestIndexOf(r2.point().id()), "newestIndexOf newest");
		checkEqObj(2, store.newestIndexOf(r1.point().id()), "newestIndexOf oldest");
		checkEqObj(2L, store.byNewestIndex(1).orElseThrow().id(), "byNewestIndex 1");
		check(store.byNewestIndex(0).isEmpty(), "byNewestIndex 0 empty");
		check(store.byNewestIndex(3).isEmpty(), "byNewestIndex overflow empty");
		check(store.byNewestIndex(-1).isEmpty(), "byNewestIndex negative empty");

		// Cap eviction
		Config small = new Config();
		small.maxHistory = 3;
		DeathStore capped = new DeathStore();
		for (int i = 0; i < 5; i++) {
			capped.add(deathAt(i * 1000.0, 64, 0, Geo.OVERWORLD, 10_000 + i * 100_000L), small);
		}
		checkEqObj(3, capped.size(), "cap size");
		checkEqObj(5L, capped.latest().orElseThrow().id(), "cap keeps newest");
		check(capped.getById(1).isEmpty() && capped.getById(2).isEmpty(), "cap evicted oldest");
		checkEqObj(List.of(3L, 4L, 5L), capped.oldestFirst().stream().map(DeathPoint::id).toList(), "cap remaining ids");

		// Dedupe: same spot-ish, soon after
		Config dedupe = new Config();
		DeathStore ds = new DeathStore();
		ds.add(deathAt(0, 64, 0, Geo.OVERWORLD, 100_000), dedupe);
		DeathStore.AddResult dup = ds.add(deathAt(10, 64, 0, Geo.OVERWORLD, 110_000), dedupe);
		checkEqObj(DeathStore.AddOutcome.DUPLICATE_REPLACED, dup.outcome(), "dedupe replaced");
		checkEqObj(1, ds.size(), "dedupe size stays 1");
		checkEq(10.0, ds.latest().orElseThrow().x(), 1e-9, "dedupe updates coords");
		// exactly at radius boundary (16 from updated (10,64,0) -> (26,64,0))
		DeathStore.AddResult dupEdge = ds.add(deathAt(26, 64, 0, Geo.OVERWORLD, 120_000), dedupe);
		checkEqObj(DeathStore.AddOutcome.DUPLICATE_REPLACED, dupEdge.outcome(), "dedupe at exact radius");
		// too far
		DeathStore.AddResult far = ds.add(deathAt(100, 64, 0, Geo.OVERWORLD, 125_000), dedupe);
		checkEqObj(DeathStore.AddOutcome.ADDED, far.outcome(), "dedupe too far adds");
		// too late (window 30s from the far point at 125s)
		DeathStore.AddResult late = ds.add(deathAt(104, 64, 0, Geo.OVERWORLD, 125_000 + 31_000), dedupe);
		checkEqObj(DeathStore.AddOutcome.ADDED, late.outcome(), "dedupe window expired adds");
		// other dimension never dedupes
		DeathStore.AddResult nether = ds.add(deathAt(104, 64, 0, Geo.NETHER, 157_000), dedupe);
		checkEqObj(DeathStore.AddOutcome.ADDED, nether.outcome(), "dedupe ignores other dimension");
		// dedupe disabled
		Config noDedupe = new Config();
		noDedupe.deduplicate = false;
		DeathStore.AddResult nd = ds.add(deathAt(104, 64, 0, Geo.OVERWORLD, 158_000), noDedupe);
		checkEqObj(DeathStore.AddOutcome.ADDED, nd.outcome(), "dedupe off adds");
		// manual points never dedupe and aren't dedupe targets
		DeathStore.AddResult manual = ds.add(
			DeathPoint.manual(104, 64, 0, Geo.OVERWORLD, "Base", 159_000), dedupe);
		checkEqObj(DeathStore.AddOutcome.ADDED, manual.outcome(), "manual never dedupes");

		// Remove / rename
		DeathStore ops = new DeathStore();
		ops.add(deathAt(0, 64, 0, Geo.OVERWORLD, 1), cfg);
		ops.add(deathAt(10, 64, 0, Geo.OVERWORLD, 2), cfg);
		check(ops.renameById(1, "  Home  ").isPresent(), "rename ok");
		checkEqObj("Home", ops.getById(1).orElseThrow().label(), "rename trims label");
		check(ops.renameById(99, "x").isEmpty(), "rename missing empty");
		check(ops.removeById(1), "remove ok");
		check(!ops.removeById(1), "remove twice false");
		checkEqObj(1, ops.newestIndexOf(2), "index shifts after remove");

		// Ranking: same-dimension first, then by distance
		DeathStore rank = new DeathStore();
		rank.add(deathAt(30, 64, 0, Geo.OVERWORLD, 1), cfg);   // id1, 30m
		rank.add(deathAt(0, 64, 10, Geo.OVERWORLD, 2), cfg);   // id2, 10m
		rank.add(deathAt(1, 64, 0, Geo.NETHER, 3), cfg);       // id3, 1m but nether
		List<DeathStore.Ranked> ranked = rank.rankByDistance(0, 64, 0, Geo.OVERWORLD);
		checkEqObj(2L, ranked.get(0).point().id(), "rank nearest same-dim first");
		checkEqObj(1L, ranked.get(1).point().id(), "rank second same-dim");
		checkEqObj(3L, ranked.get(2).point().id(), "rank other-dim last despite closer");
		checkEqObj(2L, rank.nearest(0, 64, 0, Geo.OVERWORLD).orElseThrow().point().id(), "nearest picks same-dim");
		checkEqObj(3L, rank.nearest(0, 64, 0, Geo.NETHER).orElseThrow().point().id(), "nearest in nether picks nether");

		// Target resolution modes
		Config latestCfg = new Config();
		checkEqObj(3L, rank.resolveTarget(latestCfg, 0, 64, 0, Geo.OVERWORLD).orElseThrow().id(), "target LATEST");
		Config nearestCfg = new Config();
		nearestCfg.targetMode = Config.TargetMode.NEAREST;
		checkEqObj(2L, rank.resolveTarget(nearestCfg, 0, 64, 0, Geo.OVERWORLD).orElseThrow().id(), "target NEAREST");
		Config pinnedCfg = new Config();
		pinnedCfg.targetMode = Config.TargetMode.PINNED;
		pinnedCfg.pinnedId = 1L;
		checkEqObj(1L, rank.resolveTarget(pinnedCfg, 0, 64, 0, Geo.OVERWORLD).orElseThrow().id(), "target PINNED hit");
		pinnedCfg.pinnedId = 999L;
		checkEqObj(3L, rank.resolveTarget(pinnedCfg, 0, 64, 0, Geo.OVERWORLD).orElseThrow().id(), "target PINNED missing falls back");
		check(new DeathStore().resolveTarget(new Config(), 0, 0, 0, Geo.OVERWORLD).isEmpty(), "target empty store");

		// List sorting
		Config sortCfg = new Config();
		sortCfg.listSort = Config.ListSort.OLDEST;
		checkEqObj(List.of(1L, 2L, 3L), rank.sortedForList(sortCfg, 0, 64, 0, Geo.OVERWORLD).stream().map(DeathPoint::id).toList(), "sort oldest");
		sortCfg.listSort = Config.ListSort.NEWEST;
		checkEqObj(List.of(3L, 2L, 1L), rank.sortedForList(sortCfg, 0, 64, 0, Geo.OVERWORLD).stream().map(DeathPoint::id).toList(), "sort newest");
		sortCfg.listSort = Config.ListSort.NEAREST;
		checkEqObj(List.of(2L, 1L, 3L), rank.sortedForList(sortCfg, 0, 64, 0, Geo.OVERWORLD).stream().map(DeathPoint::id).toList(), "sort nearest");

		// Pagination
		List<DeathPoint> many = new ArrayList<>();
		for (int i = 1; i <= 17; i++) {
			many.add(deathAt(i, 64, 0, Geo.OVERWORLD, i));
		}
		DeathStore.Page p2 = DeathStore.paginate(many, 2, 8);
		checkEqObj(3, p2.pageCount(), "page count 17/8");
		checkEqObj(8, p2.items().size(), "page 2 size");
		checkEqObj(9L, p2.items().get(0).id() == 0 ? -1 : p2.items().get(0).epochMillis(), "page 2 first item");
		DeathStore.Page pLast = DeathStore.paginate(many, 99, 8);
		checkEqObj(3, pLast.page(), "page clamped high");
		checkEqObj(1, pLast.items().size(), "last page size");
		DeathStore.Page pFirst = DeathStore.paginate(many, 0, 8);
		checkEqObj(1, pFirst.page(), "page clamped low");
		DeathStore.Page pEmpty = DeathStore.paginate(List.of(), 5, 8);
		checkEqObj(1, pEmpty.pageCount(), "empty page count");
		check(pEmpty.items().isEmpty(), "empty page items");

		// Sanitization
		DeathPoint nasty = new DeathPoint(-5, null, Double.NaN, Double.POSITIVE_INFINITY, -1e18, null,
			"  a\nb\tc  ", "x".repeat(200), -50);
		check(nasty.kind() == DeathPoint.Kind.DEATH, "sanitize kind");
		checkEq(0.0, nasty.x(), 0, "sanitize NaN x");
		checkEq(0.0, nasty.y(), 0, "sanitize inf y");
		checkEqObj(Geo.OVERWORLD, nasty.dimension(), "sanitize dimension");
		checkEqObj("a b c", nasty.cause(), "sanitize control chars");
		checkEqObj(64, nasty.label().length(), "sanitize label cap");
	}

	// ------------------------------------------------------------------
	// DeathWatch
	// ------------------------------------------------------------------

	private static DeathWatch.Sample alive(double x, double y, double z, String dim, long t) {
		return new DeathWatch.Sample(false, x, y, z, dim, t);
	}

	private static DeathWatch.Sample dead(double x, double y, double z, String dim, long t) {
		return new DeathWatch.Sample(true, x, y, z, dim, t);
	}

	private static void deathWatchTests() {
		DeathWatch w = new DeathWatch();
		check(w.onSample(alive(0, 64, 0, Geo.OVERWORLD, 100)).isEmpty(), "watch alive no event");
		check(w.onSample(alive(10, 64, 5, Geo.OVERWORLD, 200)).isEmpty(), "watch walk no event");
		Optional<DeathWatch.DeathEvent> ev = w.onSample(dead(10, 64, 5, Geo.OVERWORLD, 300));
		check(ev.isPresent(), "watch death event emitted");
		checkEq(10.0, ev.orElseThrow().x(), 1e-9, "watch event uses last alive x");
		checkEq(300L, ev.orElseThrow().epochMillis(), 0, "watch event time = death tick");
		check(w.onSample(dead(10, 64, 5, Geo.OVERWORLD, 400)).isEmpty(), "watch no double event while dead");
		check(w.onSample(alive(0, 70, 0, Geo.OVERWORLD, 500)).isEmpty(), "watch respawn no event");
		Optional<DeathWatch.DeathEvent> ev2 = w.onSample(dead(0, 70, 0, Geo.OVERWORLD, 600));
		check(ev2.isPresent(), "watch second death event");
		checkEqObj(2L, w.deathCount(), "watch count 2");

		// Joining already dead: no event without a prior alive sample
		DeathWatch w2 = new DeathWatch();
		check(w2.onSample(dead(1, 2, 3, Geo.OVERWORLD, 1)).isEmpty(), "watch join-dead no event");

		// Disconnect resets tracking
		DeathWatch w3 = new DeathWatch();
		w3.onSample(alive(0, 64, 0, Geo.OVERWORLD, 1));
		w3.onDisconnect();
		check(w3.onSample(dead(0, 64, 0, Geo.OVERWORLD, 2)).isEmpty(), "watch disconnect reset");

		// Dimension change while alive, then die in the new dimension
		DeathWatch w4 = new DeathWatch();
		w4.onSample(alive(0, 64, 0, Geo.OVERWORLD, 1));
		w4.onSample(alive(3, 32, 3, Geo.NETHER, 2));
		Optional<DeathWatch.DeathEvent> ev4 = w4.onSample(dead(3, 32, 3, Geo.NETHER, 3));
		check(ev4.isPresent(), "watch nether death event");
		checkEqObj(Geo.NETHER, ev4.orElseThrow().dimension(), "watch nether dimension");
		checkEq(3.0, ev4.orElseThrow().x(), 1e-9, "watch nether coords");

		// Null samples are ignored without losing state
		DeathWatch w5 = new DeathWatch();
		w5.onSample(alive(7, 64, 7, Geo.OVERWORLD, 1));
		check(w5.onSample(null).isEmpty(), "watch null sample ignored");
		check(w5.onSample(dead(7, 64, 7, Geo.OVERWORLD, 2)).isPresent(), "watch still fires after null");

		// Randomized simulation vs independent oracle.
		// The generator moves the player even while "dead" (death-screen
		// drift), which catches implementations that wrongly use the dead
		// sample's position instead of the last alive one.
		Random rnd = new Random(777);
		int mismatches = 0;
		for (int trial = 0; trial < 300; trial++) {
			List<DeathWatch.Sample> samples = new ArrayList<>();
			double x = 0, y = 64, z = 0;
			boolean deadNow = false;
			long t = 0;
			for (int i = 0; i < 500; i++) {
				x += rnd.nextInt(21) - 10;
				z += rnd.nextInt(21) - 10;
				y = 64 + rnd.nextInt(5);
				if (rnd.nextDouble() < 0.03) {
					deadNow = !deadNow;
				}
				if (rnd.nextDouble() < 0.02) {
					x = rnd.nextInt(2000) - 1000;
					z = rnd.nextInt(2000) - 1000;
				}
				String dim = rnd.nextDouble() < 0.1 ? Geo.NETHER : Geo.OVERWORLD;
				samples.add(new DeathWatch.Sample(deadNow, x, y, z, dim, t += 50));
			}
			// Independent oracle
			List<DeathWatch.DeathEvent> expected = new ArrayList<>();
			boolean prevAlive = false;
			DeathWatch.Sample lastAlive = null;
			for (DeathWatch.Sample s : samples) {
				if (!s.dead()) {
					prevAlive = true;
					lastAlive = s;
				} else if (prevAlive) {
					expected.add(new DeathWatch.DeathEvent(lastAlive.x(), lastAlive.y(), lastAlive.z(), lastAlive.dimension(), s.epochMillis()));
					prevAlive = false;
				}
			}
			DeathWatch watch = new DeathWatch();
			List<DeathWatch.DeathEvent> actual = new ArrayList<>();
			for (DeathWatch.Sample s : samples) {
				watch.onSample(s).ifPresent(actual::add);
			}
			if (!expected.equals(actual)) {
				mismatches++;
				if (mismatches <= 2) {
					System.out.println("  oracle mismatch trial " + trial + ": expected " + expected.size() + " got " + actual.size());
				}
			}
		}
		check(mismatches == 0, "watch randomized oracle sim (" + mismatches + " mismatches)");
	}

	// ------------------------------------------------------------------
	// End-to-end simulation: watch -> store -> queries -> persistence
	// ------------------------------------------------------------------

	private static void simulationTests() throws Exception {
		Config cfg = new Config();
		DeathStore store = new DeathStore();
		DeathWatch watch = new DeathWatch();
		long t = 1_000_000L;

		// Walk out from spawn and die to a creeper at (100,64,200)
		for (int i = 0; i <= 10; i++) {
			watch.onSample(alive(i * 10.0, 64, i * 20.0, Geo.OVERWORLD, t += 100));
		}
		watch.onSample(dead(100, 64, 200, Geo.OVERWORLD, t += 100))
			.ifPresent(e -> store.add(DeathPoint.death(e.x(), e.y(), e.z(), e.dimension(), "Blown up by a creeper", e.epochMillis()), cfg));

		// Respawn at spawn, walk a little, check nearest distance math
		watch.onSample(alive(0, 64, 0, Geo.OVERWORLD, t += 1000));
		DeathStore.Ranked nearest = store.nearest(0, 64, 0, Geo.OVERWORLD).orElseThrow();
		checkEq(Math.sqrt(100.0 * 100.0 + 200.0 * 200.0), nearest.distance(), 1e-9, "sim nearest distance");
		checkEqObj(1L, nearest.point().id(), "sim nearest is first death");

		// Die again near the same spot moments later -> deduped
		for (int i = 1; i <= 5; i++) {
			watch.onSample(alive(i * 20.0, 64, i * 40.0, Geo.OVERWORLD, t += 100));
		}
		Optional<DeathWatch.DeathEvent> second = watch.onSample(dead(103, 63, 198, Geo.OVERWORLD, t += 100));
		DeathStore.AddResult secondAdd = second.map(e -> store.add(
			DeathPoint.death(e.x(), e.y(), e.z(), e.dimension(), "Fell out of the world", e.epochMillis()), cfg)).orElseThrow();
		checkEqObj(DeathStore.AddOutcome.DUPLICATE_REPLACED, secondAdd.outcome(), "sim rapid re-death deduped");
		checkEqObj(1, store.size(), "sim still one point after dedupe");

		// Long trek, die far away much later
		watch.onSample(alive(0, 64, 0, Geo.OVERWORLD, t += 60_000));
		watch.onSample(alive(1000, 70, -500, Geo.OVERWORLD, t += 60_000));
		watch.onSample(dead(1000, 70, -500, Geo.OVERWORLD, t += 100))
			.ifPresent(e -> store.add(DeathPoint.death(e.x(), e.y(), e.z(), e.dimension(), "Drowned", e.epochMillis()), cfg));
		checkEqObj(2, store.size(), "sim far death recorded");

		// Manual base waypoint
		store.add(DeathPoint.manual(5, 65, 5, Geo.OVERWORLD, "Base", t += 100), cfg);
		checkEqObj(3, store.size(), "sim manual waypoint added");
		checkEqObj("Base", store.latest().orElseThrow().label(), "sim latest is manual base");

		// Newest-first list: Base(#1), far death(#2), first death(#3)
		List<DeathPoint> newest = store.newestFirst();
		checkEqObj("Base", newest.get(0).label(), "sim list newest first");
		checkEqObj(1000.0, newest.get(1).x(), 1e-9, "sim list middle is far death");
		checkEqObj(3, store.newestIndexOf(newest.get(2).id()), "sim oldest death is #3");

		// Pin the first death and resolve through every mode
		cfg.targetMode = Config.TargetMode.PINNED;
		cfg.pinnedId = newest.get(2).id();
		checkEqObj(newest.get(2).id(),
			store.resolveTarget(cfg, 0, 64, 0, Geo.OVERWORLD).orElseThrow().id(), "sim pinned resolves");
		cfg.targetMode = Config.TargetMode.NEAREST;
		checkEqObj(newest.get(0).id(),
			store.resolveTarget(cfg, 0, 64, 0, Geo.OVERWORLD).orElseThrow().id(), "sim nearest resolves to Base");

		// Persist and reload mid-journey: everything survives identically
		Path dir = Files.createTempDirectory("dw-sim");
		Path file = dir.resolve("worlds").resolve("sp_test.json");
		check(StoreIO.saveDeaths(file, store), "sim save deaths");
		DeathStore reloaded = StoreIO.loadDeaths(file, cfg);
		checkEqObj(store.size(), reloaded.size(), "sim reload size");
		checkEqObj(store.newestFirst().stream().map(DeathPoint::id).toList(),
			reloaded.newestFirst().stream().map(DeathPoint::id).toList(), "sim reload ids");
		checkEqObj(store.latest().orElseThrow().label(), reloaded.latest().orElseThrow().label(), "sim reload label");
		checkEq(200.0, reloaded.getById(newest.get(2).id()).orElseThrow().z(), 1e-9, "sim reload coords");

		// Config round trip through a real file
		Path cfgFile = dir.resolve("config.json");
		check(StoreIO.saveConfig(cfgFile, cfg), "sim save config");
		Config cfgReloaded = StoreIO.loadConfig(cfgFile);
		check(cfg.equals(cfgReloaded), "sim config file round trip");
	}

	// ------------------------------------------------------------------
	// Persistence corruption handling
	// ------------------------------------------------------------------

	private static void persistenceTests() throws Exception {
		Path dir = Files.createTempDirectory("dw-persist");

		// Missing file -> empty/defaults (no throw)
		checkEqObj(0, StoreIO.loadDeaths(dir.resolve("nope.json")).size(), "missing deaths file empty");
		check(new Config().equals(StoreIO.loadConfig(dir.resolve("nope.json"))), "missing config defaults");

		// Garbage files -> empty/defaults (no throw)
		Path garbage = dir.resolve("garbage.json");
		Files.writeString(garbage, "not json at all {{{");
		checkEqObj(0, StoreIO.loadDeaths(garbage).size(), "garbage deaths empty");
		check(new Config().equals(StoreIO.loadConfig(garbage)), "garbage config defaults");

		// Truncated JSON
		Path truncated = dir.resolve("trunc.json");
		Files.writeString(truncated, "{\"version\":1,\"points\":[{\"id\":1,\"x\":1");
		checkEqObj(0, StoreIO.loadDeaths(truncated).size(), "truncated deaths empty");

		// Wrong root shapes
		Path arr = dir.resolve("arr.json");
		Files.writeString(arr, "[1,2,3]");
		checkEqObj(0, StoreIO.loadDeaths(arr).size(), "array root empty");
		Path obj = dir.resolve("obj.json");
		Files.writeString(obj, "{\"points\":\"nope\"}");
		checkEqObj(0, StoreIO.loadDeaths(obj).size(), "non-array points empty");

		// Mixed valid/invalid records: valid ones survive, bad ones skipped
		Path mixed = dir.resolve("mixed.json");
		Files.writeString(mixed, """
			{"version":1,"points":[
			  {"id":5,"kind":"DEATH","x":10,"y":64,"z":-20,"dimension":"minecraft:overworld","cause":"Fell","label":"","epochMillis":123},
			  {"id":6,"kind":"DEATH","x":"oops","y":64,"z":0},
			  {"id":7,"kind":"MANUAL","x":1e999,"y":64,"z":0},
			  {"id":8,"kind":"MANUAL","x":200000000,"y":64,"z":0,"label":"too far"},
			  {"id":9,"kind":"BOGUS","x":1,"y":2,"z":3,"epochMillis":9},
			  "not an object",
			  {"x":4,"y":5,"z":6}
			]}""");
		DeathStore loaded = StoreIO.loadDeaths(mixed);
		checkEqObj(3, loaded.size(), "mixed records: 3 survive");
		check(loaded.getById(5).isPresent(), "mixed keeps valid death");
		checkEqObj("Fell", loaded.getById(5).orElseThrow().cause(), "mixed cause preserved");
		check(loaded.getById(9).orElseThrow().kind() == DeathPoint.Kind.DEATH, "mixed bogus kind -> DEATH");

		// Cap enforced on load
		Config small = new Config();
		small.maxHistory = 2;
		DeathStore cappedLoad = StoreIO.loadDeaths(mixed, small);
		checkEqObj(2, cappedLoad.size(), "load enforces cap");

		// Nasty strings survive a round trip
		DeathStore nasty = new DeathStore();
		Config cfg = new Config();
		nasty.add(new DeathPoint(0, DeathPoint.Kind.DEATH, -123.25, 64.5, 9876.75, Geo.NETHER,
			"Killed by \"quoted\" \\ cause", "café ☠ newline\ninside", 42L), cfg);
		Path nastyFile = dir.resolve("nasty.json");
		check(StoreIO.saveDeaths(nastyFile, nasty), "nasty save");
		DeathStore nastyReloaded = StoreIO.loadDeaths(nastyFile);
		DeathPoint origPoint = nasty.latest().orElseThrow();
		DeathPoint back = nastyReloaded.latest().orElseThrow();
		checkEqObj(origPoint.label(), back.label(), "nasty label round trip");
		checkEqObj(origPoint.cause(), back.cause(), "nasty cause round trip");
		checkEq(origPoint.x(), back.x(), 1e-9, "nasty x round trip");
		checkEqObj(origPoint.id(), back.id(), "nasty id round trip");

		// Randomized store fuzz: random ops never break invariants
		Random rnd = new Random(31337);
		Config fz = new Config();
		fz.maxHistory = 10;
		DeathStore fuzz = new DeathStore();
		for (int i = 0; i < 5000; i++) {
			switch (rnd.nextInt(4)) {
				case 0 -> fuzz.add(deathAt(rnd.nextInt(2000) - 1000, 64, rnd.nextInt(2000) - 1000,
					rnd.nextBoolean() ? Geo.OVERWORLD : Geo.NETHER, rnd.nextInt(100000)), fz);
				case 1 -> fuzz.removeById(rnd.nextInt(6000));
				case 2 -> fuzz.renameById(rnd.nextInt(6000), "l" + rnd.nextInt(100));
				case 3 -> {
					if (!fuzz.isEmpty()) {
						fuzz.rankByDistance(0, 64, 0, Geo.OVERWORLD);
						fuzz.resolveTarget(fz, 0, 64, 0, Geo.OVERWORLD);
					}
				}
				default -> throw new IllegalStateException();
			}
			if (fuzz.size() > fz.maxHistory) {
				check(false, "store fuzz exceeded cap at iter " + i);
				break;
			}
		}
		check(fuzz.size() <= fz.maxHistory, "store fuzz cap invariant");
		// ids stay unique
		long distinct = fuzz.oldestFirst().stream().map(DeathPoint::id).distinct().count();
		checkEqObj((long) fuzz.size(), distinct, "store fuzz ids unique");
	}
}
