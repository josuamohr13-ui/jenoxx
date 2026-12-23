package dev.jenoxx.client;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Potion Status: Effekt-Icon, dahinter der Name (leicht oben) und darunter die Restzeit. */
public final class PotionHud {
	private static final int ICON = 18;
	private static final int PAD = 3;
	private static final int ENTRY_H = 20;
	private static final int GAP = 2;
	private static final String[] ROMAN = {"", "", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

	private PotionHud() {}

	private static long remaining(MobEffectInstance e) {
		return e.isInfiniteDuration() ? Long.MAX_VALUE : e.getDuration();
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (mc.player == null) {
			return;
		}
		List<MobEffectInstance> effects = new ArrayList<>(mc.player.getActiveEffects());
		int which = Settings.POTION_WHICH.get();
		effects.removeIf(e -> which != 0 && e.getEffect().value().isBeneficial() != (which == 1)
				|| Settings.POTION_ENDLESS.bool() && e.isInfiniteDuration() || Settings.POTION_BEACON.bool() && e.isAmbient());
		if (effects.isEmpty()) {
			if (!HudEditorScreen.active) {
				return;
			}
			// Beispieleffekte fuer den HUD-Editor
			effects.add(new MobEffectInstance(MobEffects.SPEED, 20 * 95, 1));
			effects.add(new MobEffectInstance(MobEffects.REGENERATION, 20 * 8, 0));
		}
		switch (Settings.POTION_SORT.get()) {
			case 1 -> effects.sort(Comparator.comparingLong(PotionHud::remaining).reversed());
			case 2 -> effects.sort(Comparator.comparingLong(PotionHud::remaining));
			default -> { }
		}
		if (effects.size() > Settings.POTION_MAX.get()) {
			effects = new ArrayList<>(effects.subList(0, Settings.POTION_MAX.get()));
		}

		Font font = mc.font;
		boolean showName = Settings.POTION_NAME.bool();
		boolean showTimer = Settings.POTION_TIMER.bool();
		boolean text = showName || showTimer;

		// Breite des Textbereichs bestimmen
		int textW = 0;
		for (MobEffectInstance e : effects) {
			textW = Math.max(textW, font.width(nameOf(e)));
			textW = Math.max(textW, font.width(timerOf(e)));
		}
		int w = PAD * 2 + ICON + (text ? 4 + textW : 0);
		int h = PAD * 2 + effects.size() * ENTRY_H - GAP;

		HudSettings hud = Settings.POTION_HUD;
		HudRenderer.begin(g, hud, w, h);
		HudRenderer.background(g, hud, w, h);

		int baseColor = hud.color.argb();
		boolean shadow = hud.shadow.bool();
		long now = System.currentTimeMillis();
		int y = PAD;
		for (MobEffectInstance e : effects) {
			boolean low = Settings.POTION_BLINK.bool() && !e.isInfiniteDuration()
					&& e.getDuration() <= Settings.POTION_BLINK_SEC.get() * 20;
			float alpha = low ? 0.35f + 0.65f * (0.5f + 0.5f * Mth.sin(now * 0.012f)) : 1f;

			Identifier sprite = net.minecraft.client.gui.Hud.getMobEffectSprite(e.getEffect());
			g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, PAD, y, ICON, ICON, ARGB.white(alpha));

			if (text) {
				int tx = PAD + ICON + 4;
				int nameColor = baseColor;
				if (Settings.POTION_TYPE_COLOR.bool()) {
					nameColor = e.getEffect().value().isBeneficial() ? 0xFF8CFF8C : 0xFFFF7A7A;
				}
				nameColor = Draw.withAlpha(nameColor, alpha);
				int timerColor = Draw.withAlpha(low ? 0xFFFF5555 : 0xFFBBBBBB, alpha);
				if (showName && showTimer) {
					Txt.drawString(g, font, nameOf(e), tx, y + 1, nameColor, shadow);
					Txt.drawString(g, font, timerOf(e), tx, y + 10, timerColor, shadow);
				} else if (showName) {
					Txt.drawString(g, font, nameOf(e), tx, y + 5, nameColor, shadow);
				} else {
					Txt.drawString(g, font, timerOf(e), tx, y + 5, timerColor, shadow);
				}
			}
			y += ENTRY_H;
		}
		HudRenderer.end(g);
	}

	private static String nameOf(MobEffectInstance e) {
		if (!Settings.POTION_NAME.bool()) {
			return "";
		}
		String name = e.getEffect().value().getDisplayName().getString();
		int level = e.getAmplifier() + 1;
		if (Settings.POTION_LEVEL.bool() && level > 1) {
			name += " " + (level < ROMAN.length ? ROMAN[level] : String.valueOf(level));
		}
		return name;
	}

	private static String timerOf(MobEffectInstance e) {
		if (!Settings.POTION_TIMER.bool()) {
			return "";
		}
		if (e.isInfiniteDuration()) {
			return "**:**";
		}
		int total = (e.getDuration() + 19) / 20;
		int h = total / 3600;
		int m = (total % 3600) / 60;
		int s = total % 60;
		return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
	}
}
