package dev.jenoxx.client;

import com.google.common.collect.Ordering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.Collection;

/** Vanilla Potion Status: an den normalen Effekt-Symbolen oben rechts klein die Stufe (roemisch) und die Restzeit. */
public final class VanillaPotions {
	private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

	private VanillaPotions() {}

	public static String roman(int level) {
		return level >= 1 && level <= ROMAN.length ? ROMAN[level - 1] : String.valueOf(level);
	}

	public static String time(MobEffectInstance e) {
		if (e.isInfiniteDuration()) {
			return "∞";
		}
		int s = Math.max(0, e.getDuration() / 20);
		return s >= 3600 ? (s / 3600) + "h" : String.format("%d:%02d", s / 60, s % 60);
	}

	/** Am Ende von Gui.renderEffects: gleiche Positionen wie Vanilla. */
	public static void render(GuiGraphics g) {
		Hooks.vanillaEffects = true;
		if (!Settings.VANILLA_POTIONS.enabled) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		Collection<MobEffectInstance> effects = mc.player.getActiveEffects();
		if (effects.isEmpty() || (mc.screen != null && mc.screen instanceof net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen<?> eff && eff.canSeeEffects())) {
			return;
		}
		Font font = mc.font;
		int color = Settings.VP_COLOR.argb();
		int good = 0;
		int bad = 0;
		g.pose().pushPose();
		g.pose().translate(0, 0, 200);
		for (MobEffectInstance e : Ordering.natural().reverse().sortedCopy(effects)) {
			if (!e.showIcon()) {
				continue;
			}
			int x = g.guiWidth();
			int y = 1;
			if (mc.isDemo()) {
				y += 15;
			}
			if (e.getEffect().value().isBeneficial()) {
				good++;
				x -= 25 * good;
			} else {
				bad++;
				x -= 25 * bad;
				y += 26;
			}
			int level = e.getAmplifier() + 1;
			if (Settings.VP_LEVEL.bool() && (level > 1 || Settings.VP_LEVEL_ONE.bool())) {
				small(g, font, roman(level), x + 23, y + 2, color, true);
			}
			if (Settings.VP_TIME.bool()) {
				small(g, font, time(e), x + 12, y + 18, color, false);
			}
		}
		g.pose().popPose();
	}

	/** Kleine Schrift (halbe Groesse); right = rechtsbuendig an x, sonst zentriert. */
	private static void small(GuiGraphics g, Font font, String s, int x, int y, int color, boolean right) {
		float sc = 0.5f;
		float w = font.width(s) * sc;
		float tx = right ? x - w : x - w / 2f;
		g.pose().pushPose();
		g.pose().translate(tx, y, 0);
		g.pose().scale(sc, sc, 1f);
		g.drawString(font, s, 0, 0, color, true);
		g.pose().popPose();
	}
}
