package dev.jenoxx.client;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * Saturation (AppleSkin-Stil): goldener Umriss um die Hungerkeulen zeigt die Saettigung,
 * beim Halten von Essen blinkt eine Vorschau, wie viel Hunger und Saettigung du bekommst.
 */
public final class SaturationOverlay {
	private static final Identifier OUTLINE =
			Identifier.fromNamespaceAndPath("jenoxxclient", "textures/gui/saturation_outline.png");
	private static final Identifier FOOD_FULL = Identifier.withDefaultNamespace("hud/food_full");
	private static final Identifier FOOD_HALF = Identifier.withDefaultNamespace("hud/food_half");

	private SaturationOverlay() {}

	/** @param y obere Kante der Leiste, right rechte Kante (wie Vanilla renderFood). */
	public static void render(GuiGraphicsExtractor g, Player player, int y, int right) {
		if (!Settings.SATURATION.enabled) {
			return;
		}
		FoodData fd = player.getFoodData();
		float sat = fd.getSaturationLevel();
		if (PartnerMods.APPLESKIN) { // AppleSkin zeichnet, von uns kommt nur die Zahl daneben
			if (Settings.SAT_VALUE.bool()) {
				value(g, sat, right, y, 0xFFFFC433);
			}
			return;
		}
		int food = fd.getFoodLevel();
		int color = Settings.SAT_COLOR.argb();
		float opacity = Settings.SAT_OPACITY.get() / 100f;
		float flash = 0.35f + 0.35f * (float) Math.sin(System.currentTimeMillis() / 160.0);

		// Vorschau beim Halten von Essen
		FoodProperties fp = null;
		if (Settings.SAT_PREVIEW.bool()) {
			fp = foodOf(player.getMainHandItem());
			if (fp == null) {
				fp = foodOf(player.getOffhandItem());
			}
			if (fp != null && !player.canEat(fp.canAlwaysEat())) {
				fp = null;
			}
		}
		if (fp != null) {
			int newFood = Math.min(20, food + fp.nutrition());
			for (int i = 0; i < 10; i++) {
				int pts = i * 2;
				if (pts + 1 > newFood || pts + 2 <= food) {
					continue;
				}
				Identifier spr = pts + 2 <= newFood ? FOOD_FULL : FOOD_HALF;
				g.blitSprite(RenderPipelines.GUI_TEXTURED, spr, right - i * 8 - 9, y, 9, 9, Draw.withAlpha(0xFFFFFFFF, flash));
			}
		}

		if (sat > 0f || !Settings.SAT_HIDE_ZERO.bool()) {
			if (Settings.SAT_STYLE.get() == 0) {
				outlines(g, y, right, 0f, sat, Draw.withAlpha(color, opacity));
			} else {
				bar(g, y, right, sat, Draw.withAlpha(color, opacity));
			}
		}
		if (fp != null) {
			int newFood = Math.min(20, food + fp.nutrition());
			float newSat = Math.min(newFood, sat + fp.saturation());
			if (newSat > sat) {
				if (Settings.SAT_STYLE.get() == 0) {
					outlines(g, y, right, sat, newSat, Draw.withAlpha(color, flash * opacity + 0.2f));
				} else {
					bar(g, y, right, newSat, Draw.withAlpha(color, flash * opacity));
				}
			}
		}

		if (Settings.SAT_VALUE.bool()) {
			value(g, sat, right, y, Draw.withAlpha(color, Math.max(0.6f, opacity)));
		}
	}

	private static void value(GuiGraphicsExtractor g, float sat, int right, int y, int argb) {
		g.text(Minecraft.getInstance().font, String.format(Locale.ROOT, "%.1f", sat), right + 3, y + 1, argb, true);
	}

	private static FoodProperties foodOf(ItemStack stack) {
		return stack == null || stack.isEmpty() ? null : stack.get(DataComponents.FOOD);
	}

	/** Goldene Umrisse fuer die Saettigungs-Punkte von 'from' bis 'to' (2 Punkte = eine Keule, von rechts gefuellt). */
	private static void outlines(GuiGraphicsExtractor g, int y, int right, float from, float to, int argb) {
		for (int i = 0; i < 10; i++) {
			float a = Math.max(0f, Math.min(1f, (to - i * 2f) / 2f));
			float b = Math.max(0f, Math.min(1f, (from - i * 2f) / 2f));
			if (a <= b) {
				continue;
			}
			// in Vierteln, wie bei der Hungerleiste ueblich
			int wa = Math.round(a * 4) * 9 / 4;
			int wb = Math.round(b * 4) * 9 / 4;
			if (wa <= wb) {
				continue;
			}
			int ix = right - i * 8 - 9;
			int u0 = 9 - wa;
			int w = wa - wb;
			g.blit(RenderPipelines.GUI_TEXTURED, OUTLINE, ix + u0, y, u0, 0f, w, 9, w, 9, 9, 9, argb);
		}
	}

	/** Duenne Leiste direkt ueber den Keulen (rechts beginnend). */
	private static void bar(GuiGraphicsExtractor g, int y, int right, float sat, int argb) {
		int len = Math.round(80 * Math.min(20f, sat) / 20f);
		if (len <= 0) {
			return;
		}
		g.fill(right - 80, y - 2, right, y - 1, 0x30000000);
		g.fill(right - len, y - 2, right, y - 1, argb);
	}
}
