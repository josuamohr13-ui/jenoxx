package dev.jenoxx.client;

import com.google.common.collect.Ordering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffectInstance;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import java.util.ArrayList;
import java.util.List;
import java.util.Collection;

/** Vanilla Potion Status: Effekte im Vanilla-Stil mit Stufe (roemisch) und Restzeit, frei verschiebbar. */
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

	/** Nur noch Markierung (die Anzeige zeichnet JenoXx jetzt selbst, siehe renderHud). */
	public static void render(GuiGraphicsExtractor g) {
		Hooks.vanillaEffects = true;
	}

	private static final Identifier BG = Identifier.withDefaultNamespace("hud/effect_background");
	private static final Identifier BG_AMBIENT = Identifier.withDefaultNamespace("hud/effect_background_ambient");

	/**
	 * Effekte im Vanilla-Stil (Rahmen, Symbol, Blinken kurz vor Ende) plus Stufe und Restzeit, an der Position aus dem
	 * HUD-Editor. JenoXx zeichnet das selbst, damit andere Mods, die die Vanilla-Anzeige ersetzen, es nicht verhindern.
	 */
	public static void renderHud(GuiGraphicsExtractor g, Minecraft mc) {
		if (mc.player == null || (mc.gui.screen() != null && mc.gui.screen().showsActiveEffects() && !HudEditorScreen.active)) {
			return;
		}
		List<MobEffectInstance> effects = new ArrayList<>();
		for (MobEffectInstance e : Ordering.natural().reverse().sortedCopy(mc.player.getActiveEffects())) {
			if (e.showIcon()) {
				effects.add(e);
			}
		}
		if (effects.isEmpty()) {
			if (!HudEditorScreen.active) {
				return;
			}
			effects.add(new MobEffectInstance(MobEffects.SPEED, 20 * 95, 1));
			effects.add(new MobEffectInstance(MobEffects.REGENERATION, 20 * 8, 0));
		}
		int good = 0;
		int bad = 0;
		for (MobEffectInstance e : effects) {
			if (e.getEffect().value().isBeneficial()) {
				good++;
			} else {
				bad++;
			}
		}
		int w = Math.max(1, Math.max(good, bad)) * 25 - 1;
		int h = good > 0 && bad > 0 ? 50 : 24;
		HudSettings hud = Settings.VP_HUD;
		HudRenderer.begin(g, hud, w, h);
		HudRenderer.background(g, hud, w, h);
		Font font = mc.font;
		int color = Settings.VP_COLOR.argb();
		int gi = 0;
		int bi = 0;
		for (MobEffectInstance e : effects) {
			int x;
			int y;
			if (e.getEffect().value().isBeneficial()) {
				gi++;
				x = w - 25 * gi + 1;
				y = 0;
			} else {
				bi++;
				x = w - 25 * bi + 1;
				y = good > 0 ? 26 : 0;
			}
			g.blitSprite(RenderPipelines.GUI_TEXTURED, e.isAmbient() ? BG_AMBIENT : BG, x, y, 24, 24);
			// Blinken wie Vanilla in den letzten 10 Sekunden
			float alpha = 1f;
			if (!e.isInfiniteDuration() && e.getDuration() <= 200) {
				int m = e.getDuration();
				int n = 10 - m / 20;
				alpha = net.minecraft.util.Mth.clamp(m / 10f / 5f * 0.5f, 0f, 0.5f)
						+ net.minecraft.util.Mth.cos(m * (float) Math.PI / 5f) * net.minecraft.util.Mth.clamp(n / 10f * 0.25f, 0f, 0.25f);
				alpha = net.minecraft.util.Mth.clamp(alpha, 0f, 1f);
			}
			Identifier sprite = net.minecraft.client.gui.Hud.getMobEffectSprite(e.getEffect());
			g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x + 3, y + 3, 18, 18, ARGB.white(alpha));
			int level = e.getAmplifier() + 1;
			if (Settings.VP_LEVEL.bool() && (level > 1 || Settings.VP_LEVEL_ONE.bool())) {
				small(g, font, roman(level), x + 23, y + 2, color, true);
			}
			if (Settings.VP_TIME.bool()) {
				small(g, font, time(e), x + 12, y + 18, color, false);
			}
		}
		HudRenderer.end(g);
	}

	/** Kleine Schrift (halbe Groesse); right = rechtsbuendig an x, sonst zentriert. */
	private static void small(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color, boolean right) {
		float sc = 0.5f;
		float w = font.width(s) * sc;
		float tx = right ? x - w : x - w / 2f;
		g.pose().pushMatrix();
		g.pose().translate(tx, y);
		g.pose().scale(sc, sc);
		Txt.drawString(g, font, s, 0, 0, color, true);
		g.pose().popMatrix();
	}
}
