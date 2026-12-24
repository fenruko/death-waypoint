package dev.fenruko.deathwaypoint.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

import dev.fenruko.deathwaypoint.DeathWaypointMod;
import dev.fenruko.deathwaypoint.core.Config;
import dev.fenruko.deathwaypoint.core.DeathPoint;
import dev.fenruko.deathwaypoint.core.Geo;

/**
 * The on-screen death tracker: title, an arrow + live distance, coordinates,
 * dimension and (optionally) the death cause — anchored anywhere on screen
 * with configurable colors, margins, background and scale.
 */
final class HudRenderer {

	record Line(String text, int color) {
	}

	static void register() {
		HudElementRegistry.addLast(DeathWaypointMod.id("hud_main"), HudRenderer::extract);
	}

	private HudRenderer() {
	}

	static void extract(GuiGraphicsExtractor graphics, net.minecraft.client.DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		Config cfg = DeathWaypointClient.config();
		if (!cfg.enabled || !cfg.hudEnabled || mc.player == null || mc.level == null) {
			return;
		}
		String dimension = mc.level.dimension().identifier().toString();
		double px = mc.player.getX();
		double py = mc.player.getY();
		double pz = mc.player.getZ();

		Optional<DeathPoint> target = DeathWaypointClient.store().resolveTarget(cfg, px, py, pz, dimension);
		if (target.isEmpty()) {
			return;
		}
		DeathPoint point = target.get();
		List<Line> lines = buildLines(cfg, point, px, py, pz, dimension, mc.player.getYRot());
		if (lines.isEmpty()) {
			return;
		}

		Font font = mc.font;
		int lineHeight = font.lineHeight + 2;
		int padding = cfg.bgPadding;
		int accentBar = cfg.showBackground ? 2 : 0;
		int contentWidth = 0;
		for (Line line : lines) {
			contentWidth = Math.max(contentWidth, font.width(line.text()));
		}
		int totalW = contentWidth + padding * 2 + accentBar;
		int totalH = lines.size() * lineHeight + padding * 2 - 2;

		int guiW = graphics.guiWidth();
		int guiH = graphics.guiHeight();
		int x0 = switch (cfg.hudAnchor) {
			case TOP_LEFT, MIDDLE_LEFT, BOTTOM_LEFT -> cfg.hudOffsetX;
			case TOP_CENTER, CENTER, BOTTOM_CENTER -> (guiW - totalW) / 2 + cfg.hudOffsetX;
			case TOP_RIGHT, MIDDLE_RIGHT, BOTTOM_RIGHT -> guiW - totalW - cfg.hudOffsetX;
		};
		int y0 = switch (cfg.hudAnchor) {
			case TOP_LEFT, TOP_CENTER, TOP_RIGHT -> cfg.hudOffsetY;
			case MIDDLE_LEFT, CENTER, MIDDLE_RIGHT -> (guiH - totalH) / 2 + cfg.hudOffsetY;
			case BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT -> guiH - totalH - cfg.hudOffsetY;
		};
		x0 = Math.max(0, Math.min(x0, guiW - 8));
		y0 = Math.max(0, Math.min(y0, guiH - 8));

		boolean scaled = Double.compare(cfg.hudScale, 1.0) != 0;
		if (scaled) {
			graphics.pose().pushMatrix();
			graphics.pose().translate((float) x0, (float) y0);
			graphics.pose().scale((float) cfg.hudScale);
			graphics.pose().translate((float) -x0, (float) -y0);
		}
		try {
			if (cfg.showBackground) {
				int bg = withOpacity(cfg.bgColor, cfg.bgOpacity);
				graphics.fill(x0, y0, x0 + totalW, y0 + totalH, bg);
				graphics.fill(x0, y0, x0 + accentBar, y0 + totalH, cfg.accentColor);
			}
			int textX = x0 + padding + accentBar;
			int textY = y0 + padding;
			for (Line line : lines) {
				graphics.text(font, line.text(), textX, textY, line.color(), true);
				textY += lineHeight;
			}
		} finally {
			if (scaled) {
				graphics.pose().popMatrix();
			}
		}
	}

	static int withOpacity(int argb, double opacity) {
		double o = Config.clampDouble(opacity, 0.0, 1.0);
		int alpha = (int) Math.round(o * 255.0);
		return (alpha << 24) | (argb & 0x00FFFFFF);
	}

	static List<Line> buildLines(Config cfg, DeathPoint point, double px, double py, double pz,
								 String playerDimension, double playerYaw) {
		List<Line> lines = new ArrayList<>(4);
		boolean sameDimension = point.dimension().equals(playerDimension);
		double dist = point.distanceTo(px, py, pz);

		String title = point.title();
		if (cfg.targetMode == Config.TargetMode.PINNED && cfg.pinnedId == point.id()) {
			title = title + " (pinned)";
		}
		lines.add(new Line(title, cfg.accentColor));

		StringBuilder distText = new StringBuilder();
		if (cfg.showArrow) {
			double rel = Geo.relativeYaw(Geo.yawTo(px, pz, point.x(), point.z()), playerYaw);
			distText.append(Geo.arrowForRelativeYaw(rel)).append(' ');
		}
		distText.append(Geo.formatDistance(dist, cfg.distanceFormat));
		if (!sameDimension) {
			distText.append(" · ").append(Geo.prettyDimension(point.dimension()));
			if (cfg.showNetherHint) {
				double equiv = Geo.equivalentDistance(dist, point.dimension(), playerDimension);
				if (Math.abs(equiv - dist) > 0.5) {
					distText.append(" (~").append(Geo.formatDistance(equiv, cfg.distanceFormat)).append(" equiv)");
				}
			}
		}
		int distColor;
		if (!sameDimension) {
			distColor = cfg.dimColor;
		} else if (dist <= cfg.closeThreshold) {
			distColor = cfg.closeColor;
		} else {
			distColor = cfg.textColor;
		}
		lines.add(new Line(distText.toString(), distColor));

		if (cfg.showCoords) {
			lines.add(new Line(Geo.formatCoords(point.x(), point.y(), point.z()), cfg.textColor));
		}
		if (cfg.showDimension && !sameDimension) {
			lines.add(new Line("Dimension: " + Geo.prettyDimension(point.dimension()), cfg.dimColor));
		}
		if (cfg.showCause && !point.cause().isBlank()) {
			String cause = point.cause();
			if (cause.length() > 48) {
				cause = cause.substring(0, 45) + "...";
			}
			lines.add(new Line(cause, cfg.dimColor));
		}
		return lines;
	}
}
