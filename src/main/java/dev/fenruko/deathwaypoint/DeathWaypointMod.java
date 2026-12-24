package dev.fenruko.deathwaypoint;

import net.minecraft.resources.Identifier;

import net.fabricmc.api.ModInitializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common entrypoint. All gameplay features of Death Waypoint are
 * client-side (see the {@code client} entrypoint); this class only exists
 * so the mod loads cleanly on dedicated servers too.
 */
public final class DeathWaypointMod implements ModInitializer {
	public static final String MOD_ID = "deathwaypoint";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("Death Waypoint initialized (client features load on the client).");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
