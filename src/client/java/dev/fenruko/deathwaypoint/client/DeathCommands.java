package dev.fenruko.deathwaypoint.client;

import java.util.List;
import java.util.Optional;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

import dev.fenruko.deathwaypoint.core.Config;
import dev.fenruko.deathwaypoint.core.DeathPoint;
import dev.fenruko.deathwaypoint.core.DeathStore;
import dev.fenruko.deathwaypoint.core.Geo;
import dev.fenruko.deathwaypoint.core.StoreIO;

/**
 * The {@code /deathwaypoint} command tree (aliases: {@code /dw},
 * {@code /deathpos}, {@code /lastdeath}).
 *
 * <p>Points are addressed by their 1-based position in newest-first order
 * (the {@code #n} shown by {@code /deathwaypoint list}), regardless of the
 * list's display sorting.
 */
final class DeathCommands {
	private DeathCommands() {
	}

	static final int LIST_PAGE_SIZE = 8;
	static final String VERSION = "1.0.0";

	static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			dispatcher.register(root("deathwaypoint"));
			dispatcher.register(root("dw"));
			dispatcher.register(root("deathpos"));
			dispatcher.register(root("lastdeath"));
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> root(String name) {
		return ClientCommands.literal(name)
			.executes(ctx -> info(ctx.getSource()))
			.then(ClientCommands.literal("list")
				.executes(ctx -> list(ctx.getSource(), null, 1))
				.then(ClientCommands.argument("page", IntegerArgumentType.integer(1))
					.executes(ctx -> list(ctx.getSource(), null, IntegerArgumentType.getInteger(ctx, "page"))))
				.then(ClientCommands.literal("nearest")
					.executes(ctx -> list(ctx.getSource(), Config.ListSort.NEAREST, 1))
					.then(ClientCommands.argument("page", IntegerArgumentType.integer(1))
						.executes(ctx -> list(ctx.getSource(), Config.ListSort.NEAREST, IntegerArgumentType.getInteger(ctx, "page")))))
				.then(ClientCommands.literal("newest")
					.executes(ctx -> list(ctx.getSource(), Config.ListSort.NEWEST, 1))
					.then(ClientCommands.argument("page", IntegerArgumentType.integer(1))
						.executes(ctx -> list(ctx.getSource(), Config.ListSort.NEWEST, IntegerArgumentType.getInteger(ctx, "page")))))
				.then(ClientCommands.literal("oldest")
					.executes(ctx -> list(ctx.getSource(), Config.ListSort.OLDEST, 1))
					.then(ClientCommands.argument("page", IntegerArgumentType.integer(1))
						.executes(ctx -> list(ctx.getSource(), Config.ListSort.OLDEST, IntegerArgumentType.getInteger(ctx, "page"))))))
			.then(ClientCommands.literal("nearest")
				.executes(ctx -> nearest(ctx.getSource(), 1))
				.then(ClientCommands.argument("rank", IntegerArgumentType.integer(1))
					.executes(ctx -> nearest(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "rank")))))
			.then(ClientCommands.literal("target")
				.executes(ctx -> {
					ctx.getSource().sendError(Component.literal("Usage: /deathwaypoint target <id>  (see /deathwaypoint list)")
						.withStyle(ChatFormatting.RED));
					return 0;
				})
				.then(ClientCommands.argument("id", IntegerArgumentType.integer(1))
					.executes(ctx -> target(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id"))))
				.then(ClientCommands.literal("clear")
					.executes(ctx -> targetClear(ctx.getSource()))))
			.then(ClientCommands.literal("add")
				.then(ClientCommands.argument("x", DoubleArgumentType.doubleArg())
					.then(ClientCommands.argument("y", DoubleArgumentType.doubleArg())
						.then(ClientCommands.argument("z", DoubleArgumentType.doubleArg())
							.executes(ctx -> add(ctx.getSource(), null))
							.then(ClientCommands.argument("label", StringArgumentType.greedyString())
								.executes(ctx -> add(ctx.getSource(), StringArgumentType.getString(ctx, "label"))))))))
			.then(ClientCommands.literal("rename")
				.then(ClientCommands.argument("id", IntegerArgumentType.integer(1))
					.then(ClientCommands.argument("label", StringArgumentType.greedyString())
						.executes(ctx -> rename(ctx.getSource(),
							IntegerArgumentType.getInteger(ctx, "id"),
							StringArgumentType.getString(ctx, "label"))))))
			.then(ClientCommands.literal("remove")
				.then(ClientCommands.argument("id", IntegerArgumentType.integer(1))
					.executes(ctx -> remove(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id")))))
			.then(ClientCommands.literal("clear")
				.executes(ctx -> clearWarn(ctx.getSource()))
				.then(ClientCommands.literal("confirm")
					.executes(ctx -> clearConfirm(ctx.getSource()))))
			.then(ClientCommands.literal("hud")
				.executes(ctx -> hudSet(ctx.getSource(), null))
				.then(ClientCommands.literal("on").executes(ctx -> hudSet(ctx.getSource(), Boolean.TRUE)))
				.then(ClientCommands.literal("off").executes(ctx -> hudSet(ctx.getSource(), Boolean.FALSE))))
			.then(ClientCommands.literal("config")
				.executes(ctx -> {
					DeathWaypointClient.openConfigScreen(null);
					return 1;
				}))
			.then(ClientCommands.literal("reload")
				.executes(ctx -> reload(ctx.getSource())))
			.then(ClientCommands.literal("pos")
				.executes(ctx -> pos(ctx.getSource())))
			.then(ClientCommands.literal("help")
				.executes(ctx -> help(ctx.getSource())))
			.then(ClientCommands.literal("version")
				.executes(ctx -> {
					ctx.getSource().sendFeedback(Component.literal("Death Waypoint v" + VERSION + " (Minecraft 26.3, Fabric)")
						.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
					return 1;
				}));
	}

	// ------------------------------------------------------------------
	// Helpers
	// ------------------------------------------------------------------

	private static final class Ctx {
		final FabricClientCommandSource src;
		final Config cfg;
		final DeathStore store;
		final double px;
		final double py;
		final double pz;
		final double yaw;
		final String dimension;

		Ctx(FabricClientCommandSource src) {
			this.src = src;
			this.cfg = DeathWaypointClient.config();
			this.store = DeathWaypointClient.store();
			this.px = src.getPlayer().getX();
			this.py = src.getPlayer().getY();
			this.pz = src.getPlayer().getZ();
			this.yaw = src.getPlayer().getYRot();
			this.dimension = src.getLevel().dimension().identifier().toString();
		}
	}

	private static MutableComponent clickable(String text, String command, String hover, ChatFormatting... formats) {
		return Component.literal(text).setStyle(Style.EMPTY
			.withColor(formats.length > 0 ? formats[0] : ChatFormatting.WHITE)
			.withClickEvent(new ClickEvent.RunCommand(command))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	private static void sendCard(FabricClientCommandSource src, DeathPoint point, Ctx ctx) {
		int displayId = ctx.store.newestIndexOf(point.id());
		boolean sameDim = point.dimension().equals(ctx.dimension);
		double dist = point.distanceTo(ctx.px, ctx.py, ctx.pz);

		src.sendFeedback(Component.literal("— " + point.title() + "  ·  #" + displayId + " —")
			.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
			.append(Component.literal("   [target it]").setStyle(Style.EMPTY
				.withColor(ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.RunCommand("/deathwaypoint target " + displayId))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Pin this point to the HUD"))))));

		src.sendFeedback(Component.literal("  " + Geo.formatCoords(point.x(), point.y(), point.z())
			+ "  ·  " + Geo.prettyDimension(point.dimension()))
			.withStyle(ChatFormatting.YELLOW));

		if (sameDim) {
			double flat = point.horizontalDistanceTo(ctx.px, ctx.pz);
			src.sendFeedback(Component.literal("  Distance: " + Geo.formatDistance(dist, ctx.cfg.distanceFormat)
				+ "  (horizontal " + Geo.formatDistance(flat, ctx.cfg.distanceFormat) + ")")
				.withStyle(ChatFormatting.GREEN));
			double yawTo = Geo.yawTo(ctx.px, ctx.pz, point.x(), point.z());
			double rel = Geo.relativeYaw(yawTo, ctx.yaw);
			src.sendFeedback(Component.literal("  Direction: " + Geo.arrowForRelativeYaw(rel) + " "
				+ Geo.compassPoint(yawTo) + " (" + Geo.relativeDescription(rel) + ")")
				.withStyle(ChatFormatting.AQUA));
		} else {
			src.sendFeedback(Component.literal("  Distance: " + Geo.formatDistance(dist, ctx.cfg.distanceFormat)
				+ "  (in " + Geo.prettyDimension(point.dimension()) + ")")
				.withStyle(ChatFormatting.GRAY));
			if (ctx.cfg.showNetherHint) {
				double equiv = Geo.equivalentDistance(dist, point.dimension(), ctx.dimension);
				if (Math.abs(equiv - dist) > 0.5) {
					src.sendFeedback(Component.literal("  Overworld-scale equivalent: "
						+ Geo.formatDistance(equiv, ctx.cfg.distanceFormat))
						.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
				}
			}
		}

		StringBuilder meta = new StringBuilder("  Recorded: ").append(Geo.formatAge(point.epochMillis(), System.currentTimeMillis()));
		if (!point.cause().isBlank()) {
			meta.append("  ·  ").append(point.cause());
		}
		src.sendFeedback(Component.literal(meta.toString()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));

		src.sendFeedback(clickable("  [ copy-friendly coords ]", "/deathwaypoint pos",
			"Prints just the coordinates of this point's kind (latest death) for easy copying"));
	}

	// ------------------------------------------------------------------
	// Command implementations
	// ------------------------------------------------------------------

	private static int info(FabricClientCommandSource src) {
		Ctx ctx = new Ctx(src);
		src.sendFeedback(Component.literal("Death Waypoint").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
			.append(Component.literal("  ·  /deathwaypoint help").setStyle(Style.EMPTY
				.withColor(ChatFormatting.GRAY)
				.withClickEvent(new ClickEvent.RunCommand("/deathwaypoint help"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Show all commands"))))));
		if (ctx.store.isEmpty()) {
			src.sendFeedback(Component.literal("No deaths recorded in this world yet. Die once — or add a point:")
				.withStyle(ChatFormatting.YELLOW));
			src.sendFeedback(clickable("  /deathwaypoint add <x> <y> <z> [label]", "/deathwaypoint help",
				"Add a manual waypoint at your current dimension"));
			return 1;
		}
		Optional<DeathPoint> target = ctx.store.resolveTarget(ctx.cfg, ctx.px, ctx.py, ctx.pz, ctx.dimension);
		if (target.isEmpty()) {
			src.sendError(Component.literal("No target point available.").withStyle(ChatFormatting.RED));
			return 0;
		}
		sendCard(src, target.get(), ctx);

		List<DeathStore.Ranked> ranked = ctx.store.rankByDistance(ctx.px, ctx.py, ctx.pz, ctx.dimension);
		int show = Math.min(3, ranked.size());
		if (show > 0) {
			src.sendFeedback(Component.literal("Nearest points:").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
			for (int i = 0; i < show; i++) {
				DeathStore.Ranked r = ranked.get(i);
				int displayId = ctx.store.newestIndexOf(r.point().id());
				String where = r.sameDimension()
					? Geo.formatDistance(r.distance(), ctx.cfg.distanceFormat)
					: Geo.formatDistance(r.distance(), ctx.cfg.distanceFormat) + " (" + Geo.prettyDimension(r.point().dimension()) + ")";
				src.sendFeedback(Component.literal("  " + (i + 1) + ". #" + displayId + " " + r.point().title()
					+ " — " + where + " away").setStyle(Style.EMPTY
						.withColor(ChatFormatting.WHITE)
						.withClickEvent(new ClickEvent.RunCommand("/deathwaypoint target " + displayId))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal("Target this point")))));
			}
			src.sendFeedback(clickable("  Browse all: /deathwaypoint list", "/deathwaypoint list nearest",
				"Open the organized list, nearest first"));
		}
		return 1;
	}

	private static int list(FabricClientCommandSource src, Config.ListSort overrideSort, int page) {
		Ctx ctx = new Ctx(src);
		if (ctx.store.isEmpty()) {
			src.sendFeedback(Component.literal("Nothing recorded yet in this world.").withStyle(ChatFormatting.YELLOW));
			return 1;
		}
		Config cfgView = ctx.cfg.copy();
		if (overrideSort != null) {
			cfgView.listSort = overrideSort;
		}
		String sortName = switch (cfgView.listSort) {
			case NEWEST -> "newest first";
			case OLDEST -> "oldest first";
			case NEAREST -> "nearest first";
		};
		List<DeathPoint> ordered = ctx.store.sortedForList(cfgView, ctx.px, ctx.py, ctx.pz, ctx.dimension);
		DeathStore.Page pageData = DeathStore.paginate(ordered, page, LIST_PAGE_SIZE);

		src.sendFeedback(Component.literal("Death Waypoint — all points (" + pageData.total() + ")")
			.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
			.append(Component.literal("  ·  " + sortName + "  ·  page " + pageData.page() + "/" + pageData.pageCount())
				.withStyle(ChatFormatting.GRAY)));
		src.sendFeedback(Component.literal("  #n = command id. Click a line to pin it to the HUD.")
			.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));

		long now = System.currentTimeMillis();
		for (DeathPoint p : pageData.items()) {
			int displayId = ctx.store.newestIndexOf(p.id());
			boolean sameDim = p.dimension().equals(ctx.dimension);
			double dist = p.distanceTo(ctx.px, ctx.py, ctx.pz);
			String distText = sameDim
				? Geo.formatDistance(dist, ctx.cfg.distanceFormat)
				: Geo.formatDistance(dist, ctx.cfg.distanceFormat) + " [" + Geo.prettyDimension(p.dimension()) + "]";
			MutableComponent line = Component.literal("  #" + displayId + "  " + p.title()
				+ "  ·  " + Geo.formatCoords(p.x(), p.y(), p.z())
				+ "  ·  " + distText
				+ "  ·  " + Geo.formatAge(p.epochMillis(), now));
			line.setStyle(Style.EMPTY
				.withColor(p.isDeath() ? ChatFormatting.RED : ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.RunCommand("/deathwaypoint target " + displayId))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(distText + " away — click to target"))));
			src.sendFeedback(line);
		}
		if (pageData.page() < pageData.pageCount()) {
			src.sendFeedback(clickable("  Next page: /deathwaypoint list " + (pageData.page() + 1),
				"/deathwaypoint list " + (pageData.page() + 1), "Show the next page"));
		}
		return 1;
	}

	private static int nearest(FabricClientCommandSource src, int rank1Based) {
		Ctx ctx = new Ctx(src);
		List<DeathStore.Ranked> ranked = ctx.store.rankByDistance(ctx.px, ctx.py, ctx.pz, ctx.dimension);
		if (ranked.isEmpty()) {
			src.sendError(Component.literal("No points recorded yet in this world.").withStyle(ChatFormatting.RED));
			return 0;
		}
		if (rank1Based < 1 || rank1Based > ranked.size()) {
			src.sendError(Component.literal("Rank " + rank1Based + " out of range (1.." + ranked.size() + ").")
				.withStyle(ChatFormatting.RED));
			return 0;
		}
		src.sendFeedback(Component.literal("Nearest point #" + rank1Based + ":")
			.withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
		sendCard(src, ranked.get(rank1Based - 1).point(), ctx);
		return 1;
	}

	private static int target(FabricClientCommandSource src, int displayId) {
		Ctx ctx = new Ctx(src);
		Optional<DeathPoint> point = ctx.store.byNewestIndex(displayId);
		if (point.isEmpty()) {
			src.sendError(Component.literal("No point with id #" + displayId + ". See /deathwaypoint list")
				.withStyle(ChatFormatting.RED));
			return 0;
		}
		ctx.cfg.targetMode = Config.TargetMode.PINNED;
		ctx.cfg.pinnedId = point.get().id();
		ctx.cfg.validate();
		DeathWaypointClient.saveConfig();
		src.sendFeedback(Component.literal("HUD pinned to #" + displayId + " " + point.get().title() + ".")
			.withStyle(ChatFormatting.GREEN));
		sendCard(src, point.get(), ctx);
		return 1;
	}

	private static int targetClear(FabricClientCommandSource src) {
		Config cfg = DeathWaypointClient.config();
		cfg.targetMode = Config.TargetMode.LATEST;
		cfg.pinnedId = 0L;
		cfg.validate();
		DeathWaypointClient.saveConfig();
		src.sendFeedback(Component.literal("HUD target cleared — tracking the latest death again.")
			.withStyle(ChatFormatting.GREEN));
		return 1;
	}

	private static int add(FabricClientCommandSource src, String label) {
		Ctx ctx = new Ctx(src);
		com.mojang.brigadier.context.CommandContext<FabricClientCommandSource> brigCtx =
			((com.mojang.brigadier.context.CommandContext<FabricClientCommandSource>) lastContext.get());
		// Coordinates are re-read from the live brigadier context via the
		// thread-local captured in the executing lambda wrapper below.
		double x = DoubleArgumentType.getDouble(brigCtx, "x");
		double y = DoubleArgumentType.getDouble(brigCtx, "y");
		double z = DoubleArgumentType.getDouble(brigCtx, "z");
		if (!Geo.isFinite(x, y, z)) {
			src.sendError(Component.literal("Coordinates must be finite numbers.").withStyle(ChatFormatting.RED));
			return 0;
		}
		DeathPoint point = DeathPoint.manual(x, y, z, ctx.dimension,
			label == null ? "" : label, System.currentTimeMillis());
		DeathStore.AddResult result = ctx.store.add(point, ctx.cfg);
		DeathWaypointClient.saveStore();
		DeathWaypointClient.saveConfig();
		src.sendFeedback(Component.literal("Waypoint added: " + result.point().title()
			+ "  ·  " + Geo.formatCoords(x, y, z))
			.withStyle(ChatFormatting.GREEN));
		return 1;
	}

	private static int rename(FabricClientCommandSource src, int displayId, String label) {
		Ctx ctx = new Ctx(src);
		Optional<DeathPoint> point = ctx.store.byNewestIndex(displayId);
		if (point.isEmpty()) {
			src.sendError(Component.literal("No point with id #" + displayId + ".").withStyle(ChatFormatting.RED));
			return 0;
		}
		String clean = "clear".equalsIgnoreCase(label.trim()) ? "" : label;
		ctx.store.renameById(point.get().id(), clean);
		DeathWaypointClient.saveStore();
		src.sendFeedback(Component.literal(clean.isBlank()
			? "#" + displayId + " label cleared."
			: "#" + displayId + " renamed to \"" + clean + "\".")
			.withStyle(ChatFormatting.GREEN));
		return 1;
	}

	private static int remove(FabricClientCommandSource src, int displayId) {
		Ctx ctx = new Ctx(src);
		Optional<DeathPoint> point = ctx.store.byNewestIndex(displayId);
		if (point.isEmpty()) {
			src.sendError(Component.literal("No point with id #" + displayId + ".").withStyle(ChatFormatting.RED));
			return 0;
		}
		DeathPoint removed = point.get();
		ctx.store.removeById(removed.id());
		if (ctx.cfg.pinnedId == removed.id()) {
			ctx.cfg.pinnedId = 0L;
			ctx.cfg.validate();
			DeathWaypointClient.saveConfig();
		}
		DeathWaypointClient.saveStore();
		src.sendFeedback(Component.literal("Removed #" + displayId + " " + removed.title() + ".")
			.withStyle(ChatFormatting.GREEN));
		return 1;
	}

	private static int clearWarn(FabricClientCommandSource src) {
		if (DeathWaypointClient.store().isEmpty()) {
			src.sendError(Component.literal("There is nothing to clear in this world.")
				.withStyle(ChatFormatting.YELLOW));
			return 1;
		}
		src.sendError(Component.literal("This permanently deletes every point in this world. Confirm:")
			.withStyle(ChatFormatting.RED)
			.append(clickable("  [ CLEAR ALL ]", "/deathwaypoint clear confirm",
				"Permanently delete all points in this world", ChatFormatting.RED, ChatFormatting.BOLD)));
		return 0;
	}

	private static int clearConfirm(FabricClientCommandSource src) {
		DeathStore store = DeathWaypointClient.store();
		int count = store.size();
		store.clear();
		Config cfg = DeathWaypointClient.config();
		cfg.pinnedId = 0L;
		cfg.validate();
		DeathWaypointClient.saveStore();
		DeathWaypointClient.saveConfig();
		src.sendFeedback(Component.literal("Cleared " + count + " point(s) in this world.")
			.withStyle(ChatFormatting.GREEN));
		return 1;
	}

	private static int hudSet(FabricClientCommandSource src, Boolean value) {
		Config cfg = DeathWaypointClient.config();
		boolean next = value == null ? !cfg.hudEnabled : value.booleanValue();
		cfg.hudEnabled = next;
		cfg.validate();
		DeathWaypointClient.saveConfig();
		src.sendFeedback(Component.literal("Death Waypoint HUD " + (next ? "enabled" : "disabled") + ".")
			.withStyle(ChatFormatting.AQUA));
		return 1;
	}

	private static int reload(FabricClientCommandSource src) {
		DeathWaypointClient.config = StoreIO.loadConfig(DeathWaypointClient.configFile);
		DeathWaypointClient.config.validate();
		DeathWaypointClient.store = StoreIO.loadDeaths(
			DeathWaypointClient.worldsFileFor(DeathWaypointClient.currentWorldKey), DeathWaypointClient.config);
		DeathWaypointClient.storeLoadedForCurrentWorld = true;
		src.sendFeedback(Component.literal("Reloaded config and " + DeathWaypointClient.store().size()
			+ " point(s) from disk.").withStyle(ChatFormatting.GREEN));
		return 1;
	}

	private static int pos(FabricClientCommandSource src) {
		Ctx ctx = new Ctx(src);
		Optional<DeathPoint> latestDeath = ctx.store.newestFirst().stream()
			.filter(DeathPoint::isDeath)
			.findFirst();
		Optional<DeathPoint> target = latestDeath.isPresent()
			? latestDeath
			: ctx.store.resolveTarget(ctx.cfg, ctx.px, ctx.py, ctx.pz, ctx.dimension);
		if (target.isEmpty()) {
			src.sendError(Component.literal("No points recorded yet — nothing to print.").withStyle(ChatFormatting.RED));
			return 0;
		}
		DeathPoint p = target.get();
		src.sendFeedback(Component.literal("X: " + Geo.formatBlock(p.x()) + "  Y: " + Geo.formatBlock(p.y())
			+ "  Z: " + Geo.formatBlock(p.z())).withStyle(ChatFormatting.WHITE));
		src.sendFeedback(Component.literal(p.x() + " " + p.y() + " " + p.z()).withStyle(ChatFormatting.WHITE));
		return 1;
	}

	private static int help(FabricClientCommandSource src) {
		src.sendFeedback(Component.literal("Death Waypoint — commands").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		helpLine(src, "/deathwaypoint", "Show your tracked death: distance, direction and coords");
		helpLine(src, "/deathwaypoint list [page]", "Organized list of every point (#id, coords, distance, age)");
		helpLine(src, "/deathwaypoint list nearest|newest|oldest", "Same list in a different order");
		helpLine(src, "/deathwaypoint nearest [rank]", "Details for the n-th nearest point");
		helpLine(src, "/deathwaypoint target <id|clear>", "Pin a point to the HUD (clear = back to latest)");
		helpLine(src, "/deathwaypoint add <x> <y> <z> [label]", "Save a manual waypoint in this dimension");
		helpLine(src, "/deathwaypoint rename <id> <label|clear>", "Rename a point (or clear its label)");
		helpLine(src, "/deathwaypoint remove <id>", "Delete one point");
		helpLine(src, "/deathwaypoint clear confirm", "Delete every point in this world");
		helpLine(src, "/deathwaypoint hud on|off", "Toggle the on-screen tracker");
		helpLine(src, "/deathwaypoint config", "Open the settings screen (or Mod Menu)");
		helpLine(src, "/deathwaypoint pos", "Print plain coordinates, easy to copy");
		helpLine(src, "/deathwaypoint reload", "Reload config + points from disk");
		src.sendFeedback(Component.literal("Tip: list rows are clickable and pin points to the HUD. "
			+ "Settings live in config/deathwaypoint/config.json.")
			.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
		return 1;
	}

	private static void helpLine(FabricClientCommandSource src, String usage, String desc) {
		src.sendFeedback(Component.literal(usage).withStyle(ChatFormatting.AQUA)
			.append(Component.literal(" — " + desc).withStyle(ChatFormatting.WHITE)));
	}
}
