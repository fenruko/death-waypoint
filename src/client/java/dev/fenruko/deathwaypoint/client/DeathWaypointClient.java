package dev.fenruko.deathwaypoint.client;

import java.nio.file.Path;
import java.util.Objects;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;

import dev.fenruko.deathwaypoint.DeathWaypointMod;
import dev.fenruko.deathwaypoint.core.Config;
import dev.fenruko.deathwaypoint.core.DeathPoint;
import dev.fenruko.deathwaypoint.core.DeathStore;
import dev.fenruko.deathwaypoint.core.DeathWatch;
import dev.fenruko.deathwaypoint.core.Geo;
import dev.fenruko.deathwaypoint.core.StoreIO;
import dev.fenruko.deathwaypoint.core.Strings;

/**
 * Client entrypoint: owns the live {@link Config} + {@link DeathStore},
 * the per-tick death watcher, world switching and persistence.
 */
public final class DeathWaypointClient implements ClientModInitializer {

	// -- shared state (client thread only) -----------------------------------
	static Config config = new Config();
	static DeathStore store = new DeathStore();
	static Path configFile;
	static Path configDir;
	static Path worldsDir;
	static String currentWorldKey = "";
	static boolean storeLoadedForCurrentWorld = false;

	static final DeathWatch WATCH = new DeathWatch();

	static KeyMapping openConfigKey;
	static KeyMapping toggleHudKey;

	private boolean wasInWorld = false;

	@Override
	public void onInitializeClient() {
		configDir = FabricLoader.getInstance().getConfigDir().resolve(DeathWaypointMod.MOD_ID);
		worldsDir = configDir.resolve("worlds");
		configFile = configDir.resolve("config.json");
		config = StoreIO.loadConfig(configFile);
		config.validate();

		try {
			java.nio.file.Files.createDirectories(worldsDir);
		} catch (Exception ex) {
			DeathWaypointMod.LOGGER.warn("Could not create Death Waypoint config directories", ex);
		}

		KeyMapping.Category category = KeyMapping.Category.register(DeathWaypointMod.id("main"));
		openConfigKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.deathwaypoint.open_config", InputConstants.Type.KEYBOARD, InputConstants.KEY_O, category));
		toggleHudKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.deathwaypoint.toggle_hud", InputConstants.Type.KEYBOARD, InputConstants.KEY_H, category));

		ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);

		DeathCommands.register();
		HudRenderer.register();

		DeathWaypointMod.LOGGER.info("Death Waypoint client ready ({} remembered deaths in current world).",
			store.size());
	}

	// ------------------------------------------------------------------
	// Accessors used by commands / HUD / config screen
	// ------------------------------------------------------------------

	public static Config config() {
		return config;
	}

	public static DeathStore store() {
		return store;
	}

	public static void saveConfig() {
		config.validate();
		StoreIO.saveConfig(configFile, config);
	}

	public static void saveStore() {
		if (currentWorldKey == null || currentWorldKey.isBlank() || !storeLoadedForCurrentWorld) {
			return;
		}
		StoreIO.saveDeaths(worldsFileFor(currentWorldKey), store);
	}

	static Path worldsFileFor(String worldKey) {
		return worldsDir.resolve(worldKey + ".json");
	}

	public static void openConfigScreen(Screen parent) {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new ConfigScreen(parent));
	}

	// ------------------------------------------------------------------
	// Per-tick logic
	// ------------------------------------------------------------------

	private void onClientTick(Minecraft client) {
		// Keybinds ---------------------------------------------------------
		if (openConfigKey != null) {
			while (openConfigKey.consumeClick()) {
				if (client.player != null) {
					openConfigScreen(null);
				}
			}
		}
		if (toggleHudKey != null) {
			while (toggleHudKey.consumeClick()) {
				config.hudEnabled = !config.hudEnabled;
				config.validate();
				saveConfig();
				if (client.player != null) {
					client.player.sendSystemMessage(Component.literal(
						"Death Waypoint HUD " + (config.hudEnabled ? "enabled" : "disabled") + ".")
						.withStyle(ChatFormatting.AQUA));
				}
			}
		}

		// World / player presence -----------------------------------------
		if (client.player == null || client.level == null) {
			if (wasInWorld) {
				wasInWorld = false;
				WATCH.onDisconnect();
				saveStore();
			}
			return;
		}
		wasInWorld = true;

		String worldKey = resolveWorldKey(client);
		if (!worldKey.equals(currentWorldKey) || !storeLoadedForCurrentWorld) {
			switchWorld(worldKey);
		}

		if (!config.enabled) {
			WATCH.onDisconnect();
			return;
		}

		// Death watching -----------------------------------------------------
		ClientLevel level = client.level;
		String dimension = level.dimension().identifier().toString();
		boolean dead = client.player.isDeadOrDying() || client.player.getHealth() <= 0.0F;
		DeathWatch.Sample sample = new DeathWatch.Sample(
			dead,
			client.player.getX(),
			client.player.getY(),
			client.player.getZ(),
			dimension,
			System.currentTimeMillis()
		);
		WATCH.onSample(sample).ifPresent(event -> handleDeath(client, event));
	}

	private void switchWorld(String worldKey) {
		// Persist the previous world's deaths before swapping stores.
		saveStore();
		currentWorldKey = worldKey;
		Path file = worldsFileFor(worldKey);
		store = StoreIO.loadDeaths(file, config);
		storeLoadedForCurrentWorld = true;
		WATCH.onDisconnect();
		DeathWaypointMod.LOGGER.info("Death Waypoint: loaded {} point(s) for world '{}'.", store.size(), worldKey);
	}

	private void handleDeath(Minecraft client, DeathWatch.DeathEvent event) {
		String cause = resolveDeathCause(client);
		DeathPoint point = DeathPoint.death(event.x(), event.y(), event.z(), event.dimension(), cause, event.epochMillis());
		DeathStore.AddResult result = store.add(point, config);
		saveStore();
		saveConfig(); // pinned id may have been cleared by eviction

		if (!config.notifyOnDeath || client.player == null) {
			return;
		}
		DeathPoint stored = result.point();
		client.player.sendSystemMessage(Component.literal("— Death recorded —")
			.withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
		client.player.sendSystemMessage(Component.literal("  " + Geo.formatCoords(stored.x(), stored.y(), stored.z())
			+ "  ·  " + Geo.prettyDimension(stored.dimension()))
			.setStyle(net.minecraft.network.chat.Style.EMPTY
				.withColor(ChatFormatting.YELLOW)
				.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(
					Component.literal("Run /deathwaypoint for full details")))));
		if (!stored.cause().isBlank()) {
			client.player.sendSystemMessage(Component.literal("  " + stored.cause())
				.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
		}
		client.player.sendSystemMessage(Component.literal("  Tip: /deathwaypoint list — click /deathwaypoint to target it")
			.withStyle(ChatFormatting.GRAY));
	}

	/**
	 * Best-effort death cause text via reflection so a vanilla rename only
	 * loses the flavour text instead of breaking death tracking.
	 */
	private static String resolveDeathCause(Minecraft client) {
		try {
			if (client.player == null) {
				return "";
			}
			Object source = Reflect.callNoArg(client.player, "getLastDamageSource");
			if (source == null) {
				return "";
			}
			Object message = Reflect.callOneArg(source, "getLocalizedDeathMessage", client.player);
			if (message == null) {
				return "";
			}
			Object text = Reflect.callNoArg(message, "getString");
			return text == null ? "" : Strings.clean(String.valueOf(text), DeathPoint.MAX_CAUSE_LENGTH);
		} catch (RuntimeException ex) {
			return "";
		}
	}

	/**
	 * Stable per-world/per-server storage key:
	 * singleplayer uses the world folder name; multiplayer uses a hash of
	 * the server identity (best effort via reflection), falling back to a
	 * shared bucket.
	 */
	static String resolveWorldKey(Minecraft mc) {
		try {
			IntegratedServer integrated = mc.getSingleplayerServer();
			if (integrated != null) {
				Path root = integrated.getWorldPath(LevelResource.ROOT);
				String folder = root.getFileName() == null ? "world" : root.getFileName().toString();
				return "sp_" + Strings.sanitizeFileKey(folder);
			}
		} catch (RuntimeException ignored) {
			// fall through to multiplayer resolution
		}
		try {
			Object serverData = Reflect.callNoArg(mc, "getCurrentServer");
			if (serverData == null) {
				serverData = Reflect.field(mc, "currentServer");
			}
			if (serverData != null) {
				Object ip = Reflect.property(serverData, "ip");
				Object name = Reflect.property(serverData, "name");
				String raw = (ip == null ? "" : String.valueOf(ip)) + "|" + (name == null ? "" : String.valueOf(name));
				if (!raw.equals("|") && !raw.isBlank()) {
					return "mp_" + Strings.sanitizeFileKey(raw) + "_" + Strings.shortHash(raw).substring(0, 8);
				}
			}
		} catch (RuntimeException ignored) {
			// fall through to fallback
		}
		return "mp_unknown";
	}
}
