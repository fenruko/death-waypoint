package dev.fenruko.deathwaypoint.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory collection of death points for one world/server.
 *
 * <p>Insertion order is oldest → newest. The store enforces the configured
 * history cap (oldest points are evicted first) and optional de-duplication
 * of rapid repeat deaths at nearly the same spot.
 */
public final class DeathStore {

	public enum AddOutcome {
		ADDED,
		DUPLICATE_REPLACED
	}

	public record AddResult(AddOutcome outcome, DeathPoint point, List<Long> evictedIds) {
	}

	/** A point paired with its distance from a reference position. */
	public record Ranked(DeathPoint point, double distance, boolean sameDimension) {
	}

	public record Page(List<DeathPoint> items, int page, int pageCount, int total) {
	}

	private final Map<Long, DeathPoint> byId = new LinkedHashMap<>();
	private long nextId = 1L;

	public DeathStore() {
	}

	/** Creates a store pre-populated from persisted points (ids preserved). */
	public static DeathStore fromPoints(List<DeathPoint> points) {
		DeathStore store = new DeathStore();
		if (points != null) {
			for (DeathPoint p : points) {
				if (p != null) {
					store.putLoaded(p);
				}
			}
		}
		return store;
	}

	private void putLoaded(DeathPoint p) {
		long id = p.id();
		if (id <= 0L || byId.containsKey(id)) {
			id = nextId;
		}
		DeathPoint stored = p.id() == id ? p : p.withId(id);
		byId.put(id, stored);
		if (id >= nextId) {
			nextId = id + 1L;
		}
	}

	public synchronized int size() {
		return byId.size();
	}

	public synchronized boolean isEmpty() {
		return byId.isEmpty();
	}

	public synchronized Optional<DeathPoint> getById(long id) {
		return Optional.ofNullable(byId.get(id));
	}

	public synchronized Optional<DeathPoint> latest() {
		DeathPoint last = null;
		for (DeathPoint p : byId.values()) {
			last = p;
		}
		return Optional.ofNullable(last);
	}

	/** All points, oldest first (insertion order). */
	public synchronized List<DeathPoint> oldestFirst() {
		return new ArrayList<>(byId.values());
	}

	/** All points, newest first. */
	public synchronized List<DeathPoint> newestFirst() {
		List<DeathPoint> list = oldestFirst();
		java.util.Collections.reverse(list);
		return list;
	}

	/** 1-based index in newest-first order, or -1 if absent. */
	public synchronized int newestIndexOf(long id) {
		int index = 1;
		List<DeathPoint> newest = newestFirst();
		// newestFirst() is synchronized on this store re-entrantly; fine.
		for (DeathPoint p : newest) {
			if (p.id() == id) {
				return index;
			}
			index++;
		}
		return -1;
	}

	/** Looks up a point by 1-based newest-first index. */
	public synchronized Optional<DeathPoint> byNewestIndex(int index1Based) {
		if (index1Based < 1) {
			return Optional.empty();
		}
		List<DeathPoint> newest = newestFirst();
		if (index1Based > newest.size()) {
			return Optional.empty();
		}
		return Optional.of(newest.get(index1Based - 1));
	}

	/**
	 * Adds a point, assigning an id if needed. Applies de-duplication and the
	 * history cap from {@code config} (null config = defaults, no dedupe data
	 * beyond defaults).
	 */
	public synchronized AddResult add(DeathPoint point, Config config) {
		Config cfg = config == null ? new Config() : config;
		cfg.validate();

		if (cfg.deduplicate && point.isDeath()) {
			Optional<DeathPoint> dup = findDuplicate(point, cfg);
			if (dup.isPresent()) {
				DeathPoint existing = dup.get();
				DeathPoint replaced = new DeathPoint(
					existing.id(),
					DeathPoint.Kind.DEATH,
					point.x(), point.y(), point.z(),
					point.dimension(),
					point.cause().isBlank() ? existing.cause() : point.cause(),
					existing.label(),
					point.epochMillis()
				);
				// Replace in place: LinkedHashMap keeps the original slot when
				// re-putting an existing key, preserving insertion order.
				byId.put(existing.id(), replaced);
				return new AddResult(AddOutcome.DUPLICATE_REPLACED, replaced, List.of());
			}
		}

		long id = point.id() > 0L && !byId.containsKey(point.id()) ? point.id() : nextId;
		DeathPoint stored = point.id() == id ? point : point.withId(id);
		if (id >= nextId) {
			nextId = id + 1L;
		}
		byId.put(id, stored);

		List<Long> evicted = new ArrayList<>();
		while (byId.size() > cfg.maxHistory) {
			Map.Entry<Long, DeathPoint> eldest = byId.entrySet().iterator().next();
			evicted.add(eldest.getKey());
			byId.remove(eldest.getKey());
			if (cfg.pinnedId == eldest.getKey()) {
				cfg.pinnedId = 0L;
			}
		}
		return new AddResult(AddOutcome.ADDED, stored, List.copyOf(evicted));
	}

	private Optional<DeathPoint> findDuplicate(DeathPoint point, Config cfg) {
		long windowMillis = Math.max(0, cfg.dedupeSeconds) * 1000L;
		DeathPoint best = null;
		double bestDist = Double.MAX_VALUE;
		for (DeathPoint existing : byId.values()) {
			if (!existing.isDeath()) {
				continue;
			}
			if (!existing.dimension().equals(point.dimension())) {
				continue;
			}
			if (Math.abs(point.epochMillis() - existing.epochMillis()) > windowMillis) {
				continue;
			}
			double dist = existing.distanceTo(point.x(), point.y(), point.z());
			if (dist <= cfg.dedupeRadius && dist < bestDist) {
				best = existing;
				bestDist = dist;
			}
		}
		return Optional.ofNullable(best);
	}

	public synchronized boolean removeById(long id) {
		return byId.remove(id) != null;
	}

	public synchronized Optional<DeathPoint> renameById(long id, String newLabel) {
		DeathPoint existing = byId.get(id);
		if (existing == null) {
			return Optional.empty();
		}
		DeathPoint renamed = existing.withLabel(newLabel);
		byId.put(id, renamed);
		return Optional.of(renamed);
	}

	public synchronized void clear() {
		byId.clear();
		// nextId intentionally keeps increasing so old pinned ids never alias.
	}

	/** Enforces the history cap in-place; returns evicted ids. */
	public synchronized List<Long> enforceCap(Config config) {
		Config cfg = config == null ? new Config() : config;
		cfg.validate();
		List<Long> evicted = new ArrayList<>();
		while (byId.size() > cfg.maxHistory) {
			Map.Entry<Long, DeathPoint> eldest = byId.entrySet().iterator().next();
			evicted.add(eldest.getKey());
			byId.remove(eldest.getKey());
			if (cfg.pinnedId == eldest.getKey()) {
				cfg.pinnedId = 0L;
			}
		}
		return List.copyOf(evicted);
	}

	/**
	 * Ranks points by distance from a reference position. Same-dimension
	 * points always rank before other-dimension points; within each group,
	 * ascending distance.
	 */
	public synchronized List<Ranked> rankByDistance(double px, double py, double pz, String dimension) {
		List<Ranked> ranked = new ArrayList<>(byId.size());
		for (DeathPoint p : byId.values()) {
			boolean same = p.dimension().equals(dimension);
			ranked.add(new Ranked(p, p.distanceTo(px, py, pz), same));
		}
		ranked.sort(Comparator
			.comparing((Ranked r) -> !r.sameDimension())
			.thenComparingDouble(Ranked::distance)
			.thenComparingLong(r -> -r.point().id()));
		return ranked;
	}

	public synchronized Optional<Ranked> nearest(double px, double py, double pz, String dimension) {
		List<Ranked> ranked = rankByDistance(px, py, pz, dimension);
		return ranked.isEmpty() ? Optional.empty() : Optional.of(ranked.get(0));
	}

	/** Resolves the point the HUD should track, honouring the target mode. */
	public synchronized Optional<DeathPoint> resolveTarget(Config config, double px, double py, double pz, String dimension) {
		Config cfg = config == null ? new Config() : config;
		cfg.validate();
		return switch (cfg.targetMode) {
			case PINNED -> {
				DeathPoint pinned = cfg.pinnedId > 0L ? byId.get(cfg.pinnedId) : null;
				yield pinned != null ? Optional.of(pinned) : latest();
			}
			case NEAREST -> nearest(px, py, pz, dimension).map(Ranked::point);
			case LATEST -> latest();
		};
	}

	/** Applies the configured list ordering to a copy of all points. */
	public synchronized List<DeathPoint> sortedForList(Config config, double px, double py, double pz, String dimension) {
		Config cfg = config == null ? new Config() : config;
		List<DeathPoint> list = new ArrayList<>(byId.values());
		switch (cfg.listSort) {
			case OLDEST -> {
				// insertion order already oldest-first
			}
			case NEWEST -> java.util.Collections.reverse(list);
			case NEAREST -> {
				List<Ranked> ranked = rankByDistance(px, py, pz, dimension);
				list.clear();
				for (Ranked r : ranked) {
					list.add(r.point());
				}
			}
		}
		return list;
	}

	/** Splits a list into pages (page is 1-based and clamped into range). */
	public static Page paginate(List<DeathPoint> items, int requestedPage, int pageSize) {
		List<DeathPoint> all = items == null ? List.of() : items;
		int total = all.size();
		int size = Math.max(1, pageSize);
		int pageCount = Math.max(1, (total + size - 1) / size);
		int page = requestedPage;
		if (page < 1) {
			page = 1;
		}
		if (page > pageCount) {
			page = pageCount;
		}
		int from = (page - 1) * size;
		int to = Math.min(total, from + size);
		List<DeathPoint> slice = from >= total ? List.of() : List.copyOf(all.subList(from, to));
		return new Page(slice, page, pageCount, total);
	}
}
