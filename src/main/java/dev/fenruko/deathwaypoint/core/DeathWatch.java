package dev.fenruko.deathwaypoint.core;

import java.util.Optional;

/**
 * Pure death-detection state machine (no Minecraft knowledge).
 *
 * <p>The client layer samples the player once per tick and feeds samples
 * here. The watcher remembers the last <em>alive</em> sample and emits a
 * death event on the alive → dead transition, using the last alive position
 * (accurate to a single tick and immune to death-screen/respawn teleports).
 */
public final class DeathWatch {

	/** One per-tick observation of the player. */
	public record Sample(boolean dead, double x, double y, double z, String dimension, long epochMillis) {
		public Sample {
			if (!Double.isFinite(x)) {
				x = 0.0;
			}
			if (!Double.isFinite(y)) {
				y = 0.0;
			}
			if (!Double.isFinite(z)) {
				z = 0.0;
			}
			dimension = Strings.clean(dimension, DeathPoint.MAX_DIMENSION_LENGTH);
			if (dimension.isBlank()) {
				dimension = Geo.OVERWORLD;
			}
		}
	}

	/** Emitted when a death is detected. Carries the last-alive position. */
	public record DeathEvent(double x, double y, double z, String dimension, long epochMillis) {
	}

	private boolean wasAlive;
	private Sample lastAlive;
	private long deathCount;

	public DeathWatch() {
		reset();
	}

	public synchronized void reset() {
		wasAlive = false;
		lastAlive = null;
	}

	/** Call when the player disconnects / changes world so the next join can't false-trigger. */
	public synchronized void onDisconnect() {
		reset();
	}

	public synchronized boolean isTracking() {
		return wasAlive && lastAlive != null;
	}

	public synchronized Sample lastAlive() {
		return lastAlive;
	}

	public synchronized long deathCount() {
		return deathCount;
	}

	/**
	 * Feeds one tick sample. Returns a {@link DeathEvent} exactly once per
	 * death: on the first dead sample that follows an alive sample.
	 */
	public synchronized Optional<DeathEvent> onSample(Sample sample) {
		if (sample == null) {
			return Optional.empty();
		}
		if (!sample.dead()) {
			wasAlive = true;
			lastAlive = sample;
			return Optional.empty();
		}
		// dead sample
		if (wasAlive && lastAlive != null) {
			wasAlive = false;
			deathCount++;
			Sample at = lastAlive;
			return Optional.of(new DeathEvent(at.x(), at.y(), at.z(), at.dimension(), sample.epochMillis()));
		}
		return Optional.empty();
	}
}
