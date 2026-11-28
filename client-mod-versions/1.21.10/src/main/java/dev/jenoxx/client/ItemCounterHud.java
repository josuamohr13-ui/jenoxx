package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Item Counter: zeigt ein Item mit der Anzahl, die du davon im Inventar hast. */
public final class ItemCounterHud {
	private static final int PAD = 3;

	private ItemCounterHud() {}

	/** Item aus "diamond" oder "minecraft:diamond"; null = unbekannt. */
	static Item resolve(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}
		ResourceLocation id = ResourceLocation.tryParse(text.trim().toLowerCase(java.util.Locale.ROOT).replace(' ', '_'));
		if (id == null) {
			return null;
		}
		return BuiltInRegistries.ITEM.getOptional(id).filter(i -> i != Items.AIR).orElse(null);
	}

	static int count(Minecraft mc, ItemStack like) {
		Inventory inv = mc.player.getInventory();
		int total = 0;
		int size = inv.getContainerSize();
		for (int i = 0; i < size; i++) {
			boolean armor = i >= 36 && i < 40;
			boolean off = i >= 40;
			if ((armor && !Settings.IC_ARMOR.bool()) || (off && !Settings.IC_OFFHAND.bool())) {
				continue;
			}
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty() && ItemStack.isSameItem(s, like)) {
				total += s.getCount();
			}
		}
		return total;
	}

	static String formatCount(int count, int stackSize) {
		switch (Settings.IC_FORMAT.get()) {
			case 1:
				return "x" + count;
			case 2:
				if (stackSize > 1 && count >= stackSize) {
					int stacks = count / stackSize;
					int rest = count % stackSize;
					return stacks + (stacks == 1 ? " stack" : " stacks") + (rest > 0 ? " + " + rest : "");
				}
				return String.valueOf(count);
			default:
				return String.valueOf(count);
		}
	}

	public static void render(GuiGraphics g, Minecraft mc) {
		boolean editor = HudEditorScreen.active;
		ItemStack shown = ItemStack.EMPTY;
		if (Settings.IC_MODE.get() == 0) {
			shown = mc.player.getMainHandItem();
		} else {
			Item it = resolve(Settings.IC_ITEM.getText());
			if (it != null) {
				shown = new ItemStack(it);
			}
		}
		boolean sample = false;
		if (shown.isEmpty()) {
			if (!editor) {
				return;
			}
			shown = new ItemStack(Items.DIAMOND);
			sample = true;
		}
		int count = sample ? 64 : count(mc, shown);
		if (count == 0 && Settings.IC_HIDE_ZERO.bool() && !editor) {
			return;
		}
		boolean low = Settings.IC_LOW.bool() && !sample && count <= Settings.IC_LOW_AT.get();
		int color = low ? 0xFF5555 : -1;

		List<HudRenderer.Line> lines = new ArrayList<>();
		if (Settings.IC_NAME.bool()) {
			lines.add(new HudRenderer.Line(shown.getHoverName().getString(), 0xAAAAAA));
		}
		lines.add(new HudRenderer.Line(formatCount(count, shown.getMaxStackSize()), color));

		HudSettings h = Settings.IC_HUD;
		var font = mc.font;
		int textW = 0;
		for (HudRenderer.Line l : lines) {
			textW = Math.max(textW, font.width(l.text()));
		}
		int w = PAD * 2 + 16 + 5 + textW + 1;
		int textH = lines.size() * 10;
		int hgt = PAD * 2 + Math.max(16, textH);

		HudRenderer.begin(g, h, w, hgt);
		HudRenderer.background(g, h, w, hgt);
		g.renderItem(shown, PAD, (hgt - 16) / 2);
		int base = h.color.argb();
		boolean shadow = h.shadow.bool();
		int ty = (hgt - textH) / 2 + 1;
		for (HudRenderer.Line l : lines) {
			Txt.drawString(g, font, l.text(), PAD + 16 + 5, ty, l.color() >= 0 ? (0xFF000000 | l.color()) : base, shadow);
			ty += 10;
		}
		HudRenderer.end(g);
	}
}
