package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Horse Stats: Tempo, Sprunghoehe und Leben des Pferdes, das du ansiehst oder reitest - auch im Vergleich zu deinem. */
public final class HorseStats {
	/** Werte eines Tieres: Bloecke pro Sekunde, Sprunghoehe in Bloecken, Lebenspunkte; strength = Lama-Kisten (0 = kein Lama). */
	record Stats(int id, String name, double speed, double jump, double health, double max, int strength) {
		/** 0..1 je Wert, gemessen an dem, was ein Pferd haben kann. */
		double speedQ() {
			return q(speed, 4.74, 14.23);
		}

		double jumpQ() {
			return q(jump, 1.09, 5.29);
		}

		double healthQ() {
			return q(max, 15, 30);
		}

		double total() {
			return (speedQ() + jumpQ() + healthQ()) / 3;
		}
	}

	private record Row(String label, String value, double q, String diff, int diffColor) {}

	private static final int W = 118;
	private static Stats now, mine;
	private static boolean riding;
	private static long at;

	private HorseStats() {}

	private static double q(double v, double min, double max) {
		return Math.max(0, Math.min(1, (v - min) / (max - min)));
	}

	/** Sprungkraft -> Bloecke (Naeherung aus dem Minecraft-Wiki). */
	static double jumpBlocks(double s) {
		return Math.max(0, -0.1817584952 * s * s * s + 3.689713992 * s * s + 2.128599134 * s - 0.343930367);
	}

	private static Stats read(Entity e) {
		if (!(e instanceof LivingEntity l) || !(e instanceof PlayerRideableJumping) || l.getAttribute(Attributes.JUMP_STRENGTH) == null) {
			return null;
		}
		return new Stats(e.getId(), e.getName().getString(), l.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) * 42.16,
				jumpBlocks(l.getAttributeBaseValue(Attributes.JUMP_STRENGTH)), l.getHealth(), l.getMaxHealth(),
				e instanceof Llama a ? a.getStrength() : 0);
	}

	/** Zehnmal je Sekunde: welches Tier ist gemeint? */
	private static void update(Minecraft mc) {
		long t = System.currentTimeMillis();
		if (t - at < 100 && t >= at) {
			return;
		}
		at = t;
		int when = Settings.HS_WHEN.get();
		Stats ride = mc.player.getVehicle() == null ? null : read(mc.player.getVehicle());
		if (ride != null) {
			mine = ride;
		}
		now = when == 1 ? null : ride;
		riding = now != null;
		if (when == 2) {
			return;
		}
		Vec3 from = mc.player.getEyePosition(), to = from.add(mc.player.getViewVector(1f).scale(Settings.HS_RANGE.get()));
		double best = Double.MAX_VALUE;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof PlayerRideableJumping) || e == mc.player.getVehicle()) {
				continue;
			}
			var hit = e.getBoundingBox().inflate(0.2).clip(from, to);
			double d = hit.map(from::distanceToSqr).orElse(Double.MAX_VALUE);
			if (d < best && mc.player.hasLineOfSight(e)) {
				Stats s = read(e);
				if (s != null) {
					best = d;
					now = s;
					riding = false;
				}
			}
		}
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			return;
		}
		update(mc);
		Stats s = now;
		Stats own = riding ? null : mine;
		if (s == null) {
			if (!HudEditorScreen.active) {
				return;
			}
			s = new Stats(-1, "Horse", 11.86, 4.12, 26, 26, 0);
			own = new Stats(-2, "", 10.9, 4.4, 24, 24, 0);
		}
		if (!Settings.HS_COMPARE.bool() || own != null && own.id() == s.id()) {
			own = null;
		}
		draw(g, mc.font, s, own);
	}

	private static String num(double v, int dec) {
		return String.format(Locale.ROOT, "%." + dec + "f", v);
	}

	private static Row row(String label, String value, double q, double v, Double other, int dec) {
		String diff = "";
		int col = 0x9A9AA2;
		if (other != null) {
			double d = v - other;
			boolean same = Math.abs(d) < (dec == 0 ? 0.5 : 0.05);
			diff = same ? "=" : (d > 0 ? "+" : "-") + num(Math.abs(d), dec);
			col = same ? col : d > 0 ? 0x5BE37D : 0xFF6B6B;
		}
		return new Row(label, value, q, diff, col);
	}

	private static void draw(GuiGraphicsExtractor g, Font font, Stats s, Stats own) {
		boolean kmh = Settings.HS_UNIT.get() == 1, bars = Settings.HS_STYLE.get() == 0;
		double k = kmh ? 3.6 : 1;
		List<Row> rows = new ArrayList<>();
		if (Settings.HS_SPEED.bool()) {
			rows.add(row("Speed", num(s.speed() * k, 1) + (kmh ? " km/h" : " b/s"), s.speedQ(), s.speed() * k, own == null ? null : own.speed() * k, 1));
		}
		if (Settings.HS_JUMP.bool()) {
			rows.add(row("Jump", num(s.jump(), 1) + " blocks", s.jumpQ(), s.jump(), own == null ? null : own.jump(), 1));
		}
		if (Settings.HS_HEALTH.bool()) {
			String max = num(s.max() / 2, s.max() % 2 >= 1 ? 1 : 0);
			String hp = s.health() < s.max() - 0.5 ? num(s.health() / 2, 1) + "/" + max : max;
			rows.add(row("Health", hp + " \u2764", s.healthQ(), s.max() / 2, own == null ? null : own.max() / 2, 1));
		}
		if (s.strength() > 0) {
			rows.add(new Row("Chest", s.strength() * 3 + " slots", (s.strength() - 1) / 4.0, "", 0));
		}
		HudSettings h = Settings.HS_HUD;
		int diffW = 0, valW = 0;
		for (Row r : rows) {
			diffW = Math.max(diffW, r.diff().isEmpty() ? 0 : font.width(r.diff()) + 6);
			valW = Math.max(valW, font.width(r.value()));
		}
		int rh = bars ? 17 : 11;
		int w = Math.max(W, 6 + 40 + valW + 6) + diffW;
		int hgt = 18 + rows.size() * rh + (bars ? 2 : 3);
		int alpha = Math.round(h.textOpacity.get() * 2.55f) << 24, base = alpha | h.color.argb() & 0xFFFFFF;
		boolean shadow = h.shadow.bool();
		HudRenderer.begin(g, h, w, hgt);
		HudRenderer.background(g, h, w, hgt);
		String note = Settings.HS_RATING.bool() ? Math.round(s.total() * 100) + "%" : "";
		Gfx.text(g, font, font.plainSubstrByWidth(s.name(), w - 18 - font.width(note)), 6, 5, base, shadow);
		Gfx.text(g, font, note, w - 6 - font.width(note), 5, alpha | color(s.total()), shadow);
		int y = 18, right = w - 6 - diffW;
		for (Row r : rows) {
			Gfx.text(g, font, r.label(), 6, y, alpha | 0xB4B4BC, shadow);
			Gfx.text(g, font, r.value(), right - font.width(r.value()), y, bars ? base : alpha | color(r.q()), shadow);
			if (!r.diff().isEmpty()) {
				Gfx.text(g, font, r.diff(), w - 6 - font.width(r.diff()), y, alpha | r.diffColor(), shadow);
			}
			if (bars) {
				int bw = w - 12;
				Draw.roundedFill(g, 6, y + 10, bw, 3, 1, 0x40FFFFFF);
				Draw.roundedFill(g, 6, y + 10, Math.max(3, (int) Math.round(bw * r.q())), 3, 1, 0xFF000000 | color(r.q()));
			}
			y += rh;
		}
		HudRenderer.end(g);
	}

	/** Schwach = rot, mittel = gelb, stark = gruen. */
	private static int color(double q) {
		if (!Settings.HS_COLORS.bool()) {
			return Settings.HS_HUD.color.argb() & 0xFFFFFF;
		}
		return q < 0.5 ? Look.mix(0xFF6B6B, 0xFFD25E, q * 2) : Look.mix(0xFFD25E, 0x5BE37D, q * 2 - 1);
	}
}
