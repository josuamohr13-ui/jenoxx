package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

/**
 * Shiny Pots: Traenke glaenzen wie verzauberte Items und bekommen im Inventar, in Kisten und in der Hotbar einen
 * Hintergrund in ihrer Trankfarbe - so findet man den richtigen Trank sofort.
 */
public final class ShinyPots {
	private ShinyPots() {}

	/** Trankfarbe (RGB) oder -1, wenn das Item kein Trank ist. */
	public static int color(ItemStack s) {
		if (s == null || s.isEmpty()) {
			return -1;
		}
		boolean potion = s.is(Items.POTION) || s.is(Items.SPLASH_POTION) || s.is(Items.LINGERING_POTION);
		if (!potion && !(Settings.SHP_ARROWS.bool() && s.is(Items.TIPPED_ARROW))) {
			return -1;
		}
		PotionContents pc = s.get(DataComponents.POTION_CONTENTS);
		return pc == null ? -1 : pc.getColor() & 0xFFFFFF;
	}

	/** Vom Mixin (ItemStack.hasFoil): true = Glanz erzwingen, null = Minecraft entscheidet. */
	public static boolean foil(ItemStack s) {
		return Settings.SHINY_POTS.enabled && Settings.SHP_GLINT.bool() && color(s) >= 0;
	}

	private static int alpha() {
		return Math.round(Settings.SHP_ALPHA.get() * 2.2f);
	}

	/** Vom Mixin (vor dem Item eines Slots): farbiger Hintergrund mit hellerer Mitte. */
	public static void slot(GuiGraphicsExtractor g, Slot slot) {
		if (!Settings.SHINY_POTS.enabled || !Settings.SHP_SLOT.bool()) {
			return;
		}
		int c = color(slot.getItem());
		if (c < 0) {
			return;
		}
		int a = alpha();
		int x = slot.x;
		int y = slot.y;
		g.fill(x, y, x + 16, y + 16, (a / 2 << 24) | c);
		g.fill(x + 2, y + 2, x + 14, y + 14, (Math.min(255, a * 3 / 4) << 24) | c);
		g.fill(x, y + 15, x + 16, y + 16, (Math.min(255, a + 60) << 24) | c);
	}

	/** Hotbar: Leiste in Trankfarbe unter jedem Trank. */
	public static void hotbar(GuiGraphicsExtractor g, Minecraft mc) {
		if (!Settings.SHP_SLOT.bool() || !Settings.SHP_HOTBAR.bool() || mc.player == null || mc.player.isSpectator()) {
			return;
		}
		int x0 = g.guiWidth() / 2 - 90;
		int y = g.guiHeight() - 19;
		int a = Math.min(255, alpha() + 70);
		for (int i = 0; i < 9; i++) {
			int c = color(mc.player.getInventory().getItem(i));
			if (c < 0) {
				continue;
			}
			int x = x0 + i * 20 + 2;
			g.fill(x, y + 16, x + 16, y + 17, (a << 24) | c);
			g.fill(x + 3, y + 17, x + 13, y + 18, (a / 2 << 24) | c);
		}
		int c = color(mc.player.getOffhandItem());
		if (c >= 0) {
			boolean left = mc.options.mainHand().get() == net.minecraft.world.entity.HumanoidArm.RIGHT;
			int x = left ? x0 - 29 + 3 : x0 + 182 + 10;
			g.fill(x, y + 16, x + 16, y + 17, (a << 24) | c);
		}
	}
}
