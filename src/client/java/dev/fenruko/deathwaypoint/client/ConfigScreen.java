package dev.fenruko.deathwaypoint.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import dev.fenruko.deathwaypoint.core.ColorPalette;
import dev.fenruko.deathwaypoint.core.Config;
import dev.fenruko.deathwaypoint.core.DeathPoint;
import dev.fenruko.deathwaypoint.core.Geo;

/**
 * Button-driven settings screen (opened from Mod Menu, the
 * {@code /deathwaypoint config} command, or the configurable keybind).
 *
 * <p>Everything is a real clickable/tappable button: toggles flip, cycles
 * step with click (Shift+click steps backwards), numbers use −/+ steppers
 * (Shift = large step) and colors cycle through a named palette with a
 * live swatch and HUD preview. Every change saves immediately.
 */
public final class ConfigScreen extends Screen {

	enum Page {
		GENERAL("General"), HUD("HUD"), COLORS("Colors"), DATA("Data");

		final String label;

		Page(String label) {
			this.label = label;
		}
	}

	private record RowLabel(String text, int y) {
	}

	private static final class Preview {
		final int x;
		final int y;
		int color;

		Preview(int x, int y, int color) {
			this.x = x;
			this.y = y;
			this.color = color;
		}
	}

	private static final int CONTENT_HALF = 196;
	private static final int ROW_H = 24;
	private static final int START_Y = 58;
	private static final int CONTROL_W = 150;

	private final Screen parent;
	private final Page page;

	private final List<RowLabel> rowLabels = new ArrayList<>();
	private final List<Preview> previews = new ArrayList<>();
	private boolean confirmClear;
	private boolean confirmReset;

	public ConfigScreen(Screen parent) {
		this(parent, Page.GENERAL);
	}

	public ConfigScreen(Screen parent, Page page) {
		super(Component.literal("Death Waypoint — Settings"));
		this.parent = parent;
		this.page = page;
	}

	@Override
	protected void init() {
		rowLabels.clear();
		previews.clear();

		buildTabs();

		int left = this.width / 2 - CONTENT_HALF;
		int right = this.width / 2 + CONTENT_HALF;
		int controlX = right - CONTROL_W;

		switch (page) {
			case GENERAL -> buildGeneral(left, controlX);
			case HUD -> buildHud(left, controlX);
			case COLORS -> buildColors(left, controlX);
			case DATA -> buildData(left, controlX);
		}

		Button done = Button.builder(Component.literal("Done"), button -> {
			DeathWaypointClient.saveConfig();
			this.minecraft.gui.setScreen(parent);
		}).pos(this.width / 2 - 100, this.height - 30).size(200, 20).build();
		this.addRenderableWidget(done);
	}

	// ------------------------------------------------------------------
	// Layout helpers
	// ------------------------------------------------------------------

	private int rowY(int index) {
		return START_Y + index * ROW_H;
	}

	private void label(String text, int y) {
		rowLabels.add(new RowLabel(text, y));
	}

	private void buildTabs() {
		int tabW = 92;
		int gap = 6;
		int total = Page.values().length * tabW + (Page.values().length - 1) * gap;
		int x = this.width / 2 - total / 2;
		for (Page p : Page.values()) {
			boolean active = p == page;
			MutableCompText text = new MutableCompText(p.label, active);
			Button tab = Button.builder(text.get(), button -> {
				if (p != page) {
					this.minecraft.gui.setScreen(new ConfigScreen(parent, p));
				}
			}).pos(x, 28).size(tabW, 20).build();
			tab.active = !active;
			this.addRenderableWidget(tab);
			x += tabW + gap;
		}
	}

	/** Small holder so tab labels can be built inline. */
	private record MutableCompText(String raw, boolean active) {
		Component get() {
			MutableComponent c = Component.literal(active ? "[ " + raw + " ]" : raw);
			return active ? c.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD) : c;
		}
	}

	private void save() {
		DeathWaypointClient.saveConfig();
	}

	private Button toggleRow(int y, String text, BooleanSupplier get, Consumer<Boolean> set) {
		label(text, y);
		int controlX = this.width / 2 + CONTENT_HALF - CONTROL_W;
		Button button = Button.builder(onOff(get.getAsBoolean()), b -> {
			set.accept(!get.getAsBoolean());
			save();
			b.setMessage(onOff(get.getAsBoolean()));
		}).pos(controlX, y).size(CONTROL_W, 20).build();
		this.addRenderableWidget(button);
		return button;
	}

	private Component onOff(boolean value) {
		return Component.literal(value ? "ON" : "OFF")
			.withStyle(value ? ChatFormatting.GREEN : ChatFormatting.RED);
	}

	private void cycleRow(int y, String text, Supplier<String> current, Consumer<Integer> apply) {
		label(text, y);
		int controlX = this.width / 2 + CONTENT_HALF - CONTROL_W;
		Button button = Button.builder(Component.literal(current.get()), b -> {
			int dir = this.minecraft.hasShiftDown() ? -1 : 1;
			apply.accept(dir);
			save();
			b.setMessage(Component.literal(current.get()));
		}).pos(controlX, y).size(CONTROL_W, 20).build();
		this.addRenderableWidget(button);
	}

	private void intStepperRow(int y, String text, IntSupplier get, IntConsumer set, int min, int max,
							   int step, int bigStep, java.util.function.IntFunction<String> format) {
		label(text, y);
		int right = this.width / 2 + CONTENT_HALF;
		int minusW = 28;
		int valueW = 62;
		int valueX = right - minusW - 2 - valueW;
		int plusX = valueX - 2 - minusW;

		Button minus = Button.builder(Component.literal("-"), b -> {
			int delta = this.minecraft.hasShiftDown() ? bigStep : step;
			set.accept(Config.clampInt(get.getAsInt() - delta, min, max));
			save();
			refreshStepperLabels();
		}).pos(plusX, y).size(minusW, 20).build();
		Button value = Button.builder(Component.literal(format.apply(get.getAsInt())), b -> {
			int delta = this.minecraft.hasShiftDown() ? bigStep : step;
			set.accept(Config.clampInt(get.getAsInt() + delta, min, max));
			save();
			refreshStepperLabels();
		}).pos(valueX, y).size(valueW, 20).build();
		Button plus = Button.builder(Component.literal("+"), b -> {
			int delta = this.minecraft.hasShiftDown() ? bigStep : step;
			set.accept(Config.clampInt(get.getAsInt() + delta, min, max));
			save();
			refreshStepperLabels();
		}).pos(right - minusW, y).size(minusW, 20).build();
		this.addRenderableWidget(minus);
		this.addRenderableWidget(value);
		this.addRenderableWidget(plus);
		this.stepperDisplays.add(() -> value.setMessage(Component.literal(format.apply(get.getAsInt()))));
	}

	private final List<Runnable> stepperDisplays = new ArrayList<>();

	private void refreshStepperLabels() {
		for (Runnable r : stepperDisplays) {
			r.run();
		}
	}

	private void doubleStepperRow(int y, String text, DoubleSupplier get, DoubleConsumer set,
								  double min, double max, double step, double bigStep,
								  java.util.function.DoubleFunction<String> format) {
		label(text, y);
		int right = this.width / 2 + CONTENT_HALF;
		int minusW = 28;
		int valueW = 62;
		int valueX = right - minusW - 2 - valueW;
		int plusX = valueX - 2 - minusW;

		Button minus = Button.builder(Component.literal("-"), b -> {
			double delta = this.minecraft.hasShiftDown() ? bigStep : step;
			set.accept(Config.clampDouble(get.getAsDouble() - delta, min, max));
			save();
			refreshStepperLabels();
		}).pos(plusX, y).size(minusW, 20).build();
		Button value = Button.builder(Component.literal(format.apply(get.getAsDouble())), b -> {
			double delta = this.minecraft.hasShiftDown() ? bigStep : step;
			set.accept(Config.clampDouble(get.getAsDouble() + delta, min, max));
			save();
			refreshStepperLabels();
		}).pos(valueX, y).size(valueW, 20).build();
		Button plus = Button.builder(Component.literal("+"), b -> {
			double delta = this.minecraft.hasShiftDown() ? bigStep : step;
			set.accept(Config.clampDouble(get.getAsDouble() + delta, min, max));
			save();
			refreshStepperLabels();
		}).pos(right - minusW, y).size(minusW, 20).build();
		this.addRenderableWidget(minus);
		this.addRenderableWidget(value);
		this.addRenderableWidget(plus);
		this.stepperDisplays.add(() -> value.setMessage(Component.literal(format.apply(get.getAsDouble()))));
	}

	private void colorRow(int y, String text, IntSupplier get, IntConsumer set) {
		label(text, y);
		int right = this.width / 2 + CONTENT_HALF;
		int controlX = right - CONTROL_W;
		Preview preview = new Preview(controlX - 24, y + 3, get.getAsInt());
		previews.add(preview);
		Button button = Button.builder(Component.literal(colorLabel(get.getAsInt())), b -> {
			int dir = this.minecraft.hasShiftDown() ? -1 : 1;
			set.accept(ColorPalette.cycle(get.getAsInt(), dir));
			save();
			preview.color = get.getAsInt();
			b.setMessage(Component.literal(colorLabel(get.getAsInt())));
		}).pos(controlX, y).size(CONTROL_W, 20).build();
		this.addRenderableWidget(button);
	}

	private static String colorLabel(int argb) {
		return ColorPalette.nameOf(argb) + " " + Geo.formatHexColor(argb);
	}

	private Button actionButton(int x, int y, int w, String text, ChatFormatting color, Runnable action) {
		Button button = Button.builder(
			Component.literal(text).withStyle(color), b -> action.run()
		).pos(x, y).size(w, 20).build();
		this.addRenderableWidget(button);
		return button;
	}

	// ------------------------------------------------------------------
	// Pages
	// ------------------------------------------------------------------

	private Config cfg() {
		return DeathWaypointClient.config();
	}

	private void buildGeneral(int left, int controlX) {
		Config cfg = cfg();
		int i = 0;
		toggleRow(rowY(i++), "Mod enabled", () -> cfg.enabled, v -> cfg.enabled = v);
		toggleRow(rowY(i++), "Chat notice on death", () -> cfg.notifyOnDeath, v -> cfg.notifyOnDeath = v);
		toggleRow(rowY(i++), "De-duplicate rapid deaths", () -> cfg.deduplicate, v -> cfg.deduplicate = v);
		intStepperRow(rowY(i++), "De-dupe radius (blocks)",
			() -> cfg.dedupeRadius, v -> cfg.dedupeRadius = v,
			Config.MIN_DEDUPE_RADIUS, Config.MAX_DEDUPE_RADIUS, 1, 10, v -> v + " m");
		intStepperRow(rowY(i++), "De-dupe window (seconds)",
			() -> cfg.dedupeSeconds, v -> cfg.dedupeSeconds = v,
			Config.MIN_DEDUPE_SECONDS, Config.MAX_DEDUPE_SECONDS, 5, 30, v -> v + "s");
		intStepperRow(rowY(i++), "Max remembered points",
			() -> cfg.maxHistory, v -> cfg.maxHistory = v,
			Config.MIN_HISTORY, Config.MAX_HISTORY, 5, 25, v -> String.valueOf(v));
		cycleRow(rowY(i++), "Default list order",
			() -> cfg.listSort.displayName(),
			dir -> cfg.listSort = Config.ListSort.next(cfg.listSort, dir));
		cycleRow(rowY(i++), "HUD tracks",
			() -> cfg.targetMode.displayName(),
			dir -> cfg.targetMode = Config.TargetMode.next(cfg.targetMode, dir));
		cycleRow(rowY(i++), "Distance format",
			() -> cfg.distanceFormat.displayName(),
			dir -> cfg.distanceFormat = Config.DistanceFormat.next(cfg.distanceFormat, dir));
		toggleRow(rowY(i), "Nether/Overworld hint", () -> cfg.showNetherHint, v -> cfg.showNetherHint = v);
	}

	private void buildHud(int left, int controlX) {
		Config cfg = cfg();
		int i = 0;
		toggleRow(rowY(i++), "Show HUD tracker", () -> cfg.hudEnabled, v -> cfg.hudEnabled = v);
		cycleRow(rowY(i++), "HUD anchor",
			() -> cfg.hudAnchor.displayName(),
			dir -> cfg.hudAnchor = Config.HudAnchor.next(cfg.hudAnchor, dir));
		intStepperRow(rowY(i++), "Offset X",
			() -> cfg.hudOffsetX, v -> cfg.hudOffsetX = v,
			Config.MIN_HUD_OFFSET, Config.MAX_HUD_OFFSET, 2, 10, v -> (v > 0 ? "+" : "") + v);
		intStepperRow(rowY(i++), "Offset Y",
			() -> cfg.hudOffsetY, v -> cfg.hudOffsetY = v,
			Config.MIN_HUD_OFFSET, Config.MAX_HUD_OFFSET, 2, 10, v -> (v > 0 ? "+" : "") + v);
		doubleStepperRow(rowY(i++), "HUD scale",
			() -> cfg.hudScale, v -> cfg.hudScale = Config.roundToStep(v, 0.25),
			Config.MIN_HUD_SCALE, Config.MAX_HUD_SCALE, 0.25, 0.5,
			v -> String.format(java.util.Locale.ROOT, "%.2fx", v));
		toggleRow(rowY(i++), "Background panel", () -> cfg.showBackground, v -> cfg.showBackground = v);
		doubleStepperRow(rowY(i++), "Background opacity",
			() -> cfg.bgOpacity, v -> cfg.bgOpacity = v,
			0.0, 1.0, 0.05, 0.25,
			v -> Math.round(v * 100.0) + "%");
		intStepperRow(rowY(i++), "Panel padding",
			() -> cfg.bgPadding, v -> cfg.bgPadding = v,
			Config.MIN_BG_PADDING, Config.MAX_BG_PADDING, 1, 4, v -> v + " px");
		toggleRow(rowY(i++), "Direction arrow", () -> cfg.showArrow, v -> cfg.showArrow = v);
		toggleRow(rowY(i++), "Coordinates line", () -> cfg.showCoords, v -> cfg.showCoords = v);
		toggleRow(rowY(i++), "Dimension line", () -> cfg.showDimension, v -> cfg.showDimension = v);
		toggleRow(rowY(i), "Death cause line", () -> cfg.showCause, v -> cfg.showCause = v);
	}

	private void buildColors(int left, int controlX) {
		Config cfg = cfg();
		int i = 0;
		colorRow(rowY(i++), "Title / accent", () -> cfg.accentColor, v -> cfg.accentColor = v);
		colorRow(rowY(i++), "Main text", () -> cfg.textColor, v -> cfg.textColor = v);
		colorRow(rowY(i++), "Panel background", () -> cfg.bgColor, v -> cfg.bgColor = v);
		colorRow(rowY(i++), "Secondary / other-dimension", () -> cfg.dimColor, v -> cfg.dimColor = v);
		colorRow(rowY(i++), "Close-range highlight", () -> cfg.closeColor, v -> cfg.closeColor = v);
		intStepperRow(rowY(i), "Close-range threshold",
			() -> cfg.closeThreshold, v -> cfg.closeThreshold = v,
			Config.MIN_CLOSE_THRESHOLD, Config.MAX_CLOSE_THRESHOLD, 5, 25, v -> v + " m");
	}

	private void buildData(int left, int controlX) {
		int i = 0;
		int y = rowY(i++);
		actionButton(controlX, y, CONTROL_W,
			confirmClear ? "Click again to ERASE ALL" : "Erase all points (this world)",
			confirmClear ? ChatFormatting.RED : ChatFormatting.YELLOW,
			() -> {
				if (!confirmClear) {
					confirmClear = true;
					this.minecraft.gui.setScreen(new ConfigScreen(parent, page));
					return;
				}
				DeathWaypointClient.store().clear();
				Config cfg = cfg();
				cfg.pinnedId = 0L;
				cfg.validate();
				DeathWaypointClient.saveStore();
				DeathWaypointClient.saveConfig();
				this.minecraft.gui.setScreen(new ConfigScreen(parent, page));
			});
		label("Erase all points (this world)", y);

		int y2 = rowY(i++);
		actionButton(controlX, y2, CONTROL_W,
			confirmReset ? "Click again to RESET ALL" : "Reset all settings",
			confirmReset ? ChatFormatting.RED : ChatFormatting.YELLOW,
			() -> {
				if (!confirmReset) {
					confirmReset = true;
					this.minecraft.gui.setScreen(new ConfigScreen(parent, page));
					return;
				}
				cfg().resetToDefaults();
				DeathWaypointClient.saveConfig();
				this.minecraft.gui.setScreen(new ConfigScreen(parent, page));
			});
		label("Reset all settings", y2);

		int y3 = rowY(i++);
		actionButton(controlX, y3, CONTROL_W, "Reload from disk", ChatFormatting.AQUA,
			() -> {
				DeathWaypointClient.config = dev.fenruko.deathwaypoint.core.StoreIO.loadConfig(
					DeathWaypointClient.configFile);
				DeathWaypointClient.config.validate();
				DeathWaypointClient.store = dev.fenruko.deathwaypoint.core.StoreIO.loadDeaths(
					DeathWaypointClient.worldsFileFor(DeathWaypointClient.currentWorldKey),
					DeathWaypointClient.config());
				DeathWaypointClient.storeLoadedForCurrentWorld = true;
				this.minecraft.gui.setScreen(new ConfigScreen(parent, page));
			});
		label("Reload config + points from disk", y3);
	}

	// ------------------------------------------------------------------
	// Rendering
	// ------------------------------------------------------------------

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);

		graphics.centeredText(this.font, this.title, this.width / 2, 10, 0xFFFFFFFF);

		// Panel behind the rows.
		int panelX = this.width / 2 - CONTENT_HALF - 10;
		int panelW = CONTENT_HALF * 2 + 20;
		int rows = Math.max(rowLabels.size(), 1);
		int panelY = START_Y - 6;
		int panelH = rows * ROW_H + 12;
		graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0x66000000);

		int labelX = this.width / 2 - CONTENT_HALF;
		for (RowLabel row : rowLabels) {
			graphics.text(this.font, row.text(), labelX, row.y() + 6, 0xFFE0E0E0, true);
		}

		for (Preview p : previews) {
			graphics.fill(p.x - 1, p.y - 1, p.x + 15, p.y + 15, 0xFFFFFFFF);
			graphics.fill(p.x + 1, p.y + 1, p.x + 13, p.y + 13, p.color);
		}

		if (page == Page.COLORS) {
			drawHudPreview(graphics, panelY + panelH + 12);
		}
		if (page == Page.DATA) {
			drawDataInfo(graphics, panelY + panelH + 12);
		}

		String hint = switch (page) {
			case GENERAL -> "Shift+click a button to step backwards. Changes save automatically.";
			case HUD -> "The tracker hugs the chosen anchor; offsets nudge it. Try it in-game!";
			case COLORS -> "Click a color to cycle the palette (Shift+click goes backwards).";
			case DATA -> "Points and settings are stored per-world in config/deathwaypoint/.";
		};
		graphics.centeredText(this.font, hint, this.width / 2, this.height - 46, 0xFFAAAAAA);
	}

	private void drawHudPreview(GuiGraphicsExtractor graphics, int y) {
		Config cfg = cfg();
		int w = 190;
		int x = this.width / 2 - w / 2;
		int h = 52;
		if (cfg.showBackground) {
			graphics.fill(x, y, x + w, y + h, HudRenderer.withOpacity(cfg.bgColor, cfg.bgOpacity));
			graphics.fill(x, y, x + 2, y + h, cfg.accentColor);
		}
		int tx = x + 8;
		int ty = y + 6;
		graphics.text(this.font, "Last Death", tx, ty, cfg.accentColor, true);
		ty += 11;
		graphics.text(this.font, "^ 123 m", tx, ty, cfg.closeColor, true);
		ty += 11;
		graphics.text(this.font, "X 123 Y 64 Z -456", tx, ty, cfg.textColor, true);
		ty += 11;
		graphics.text(this.font, "Blown up by a creeper", tx, ty, cfg.dimColor, true);
		graphics.centeredText(this.font, "Live HUD preview (positions in-game use your anchor)", this.width / 2, y + h + 4, 0xFFAAAAAA);
	}

	private void drawDataInfo(GuiGraphicsExtractor graphics, int y) {
		Config cfg = cfg();
		int x = this.width / 2 - CONTENT_HALF;
		List<String> lines = new ArrayList<>();
		lines.add("Points in this world: " + DeathWaypointClient.store().size());
		DeathWaypointClient.store().latest().ifPresent(p -> {
			boolean isDeath = p.kind() == DeathPoint.Kind.DEATH;
			lines.add("Latest point: " + (isDeath ? "death" : "waypoint") + " at "
				+ Geo.formatCoords(p.x(), p.y(), p.z()) + " (" + Geo.prettyDimension(p.dimension()) + ")");
		});
		lines.add("HUD anchor: " + cfg.hudAnchor.displayName() + "  ·  mode: " + cfg.targetMode.displayName());
		if (DeathWaypointClient.configFile != null) {
			lines.add("Config file: " + DeathWaypointClient.configFile);
		}
		lines.add("World storage folder: ..." + "/deathwaypoint/worlds/");
		for (String line : lines) {
			graphics.text(this.font, line, x, y, 0xFFCFCFCF, true);
			y += 12;
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
