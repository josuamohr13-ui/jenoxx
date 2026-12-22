package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Armor Status: Ruestungsteile (und optional das Item in der Hand) mit Haltbarkeit. */
public final class ArmorStatusHud {
	private static final int ICON = 16;
	private static final int PAD = 3;

	private ArmorStatusHud() {}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (mc.player == null) {
			return;
		}
		boolean showEmpty = Settings.ARMOR_STATUS_EMPTY.bool();
		List<ItemStack> items = new ArrayList<>();
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			ItemStack s = mc.player.getItemBySlot(slot);
			if (!s.isEmpty() || showEmpty) {
				items.add(s);
			}
		}
		if (Settings.AS_REVERSE.bool()) {
			java.util.Collections.reverse(items);
		}
		if (Settings.AS_OFFHAND.bool() && (!mc.player.getOffhandItem().isEmpty() || showEmpty)) {
			items.add(mc.player.getOffhandItem());
		}
		if (Settings.ARMOR_STATUS_HELD.bool()) {
			ItemStack held = mc.player.getMainHandItem();
			if (!held.isEmpty() || showEmpty) {
				items.add(held);
			}
		}
		int below = Settings.AS_ONLY_LOW.get();
		if (below > 0 && !HudEditorScreen.active) {
			items.removeIf(s -> s.isEmpty() || !s.isDamageableItem() || percent(s) >= below);
			if (items.isEmpty()) {
				return;
			}
		}
		int gap = Settings.AS_GAP.get();
		boolean blinkOff = System.currentTimeMillis() / 350 % 2 == 0;
		boolean allEmpty = items.stream().allMatch(ItemStack::isEmpty);
		if (allEmpty) {
			if (!HudEditorScreen.active) {
				return;
			}
			// Beispiel-Ruestung fuer den HUD-Editor
			items.clear();
			ItemStack helmet = new ItemStack(Items.DIAMOND_HELMET);
			helmet.setDamageValue(40);
			ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
			chest.setDamageValue(120);
			items.add(helmet);
			items.add(chest);
			items.add(new ItemStack(Items.DIAMOND_LEGGINGS));
			items.add(new ItemStack(Items.DIAMOND_BOOTS));
		}

		Font font = mc.font;
		HudSettings hud = Settings.ARMOR_STATUS_HUD;
		boolean vertical = Settings.ARMOR_STATUS_LAYOUT.get() == 0;
		int mode = Settings.ARMOR_STATUS_DURABILITY.get(); // 0 aus, 1 Balken, 2 Zahl, 3 Prozent
		boolean colored = Settings.ARMOR_STATUS_COLOR.bool();

		// Groesse berechnen
		int textW = 0;
		for (ItemStack s : items) {
			textW = Math.max(textW, font.width(durabilityText(s, mode)));
		}
		int w;
		int h;
		if (vertical) {
			w = PAD * 2 + ICON + (textW > 0 ? 4 + textW : 0);
			h = PAD * 2 + items.size() * (ICON + gap) - gap;
		} else {
			int cell = Math.max(ICON, textW) + 2 + gap;
			w = PAD * 2 + items.size() * cell - 2 - gap;
			h = PAD * 2 + ICON + (textW > 0 ? 11 : 0);
		}

		HudRenderer.begin(g, hud, w, h);
		HudRenderer.background(g, hud, w, h);

		int base = hud.color.argb();
		boolean shadow = hud.shadow.bool();
		int x = PAD;
		int y = PAD;
		int cell = Math.max(ICON, textW) + 2 + gap;
		for (ItemStack s : items) {
			int ix = vertical ? x : x + (cell - 2 - gap - ICON) / 2;
			boolean blink = blinkOff && !s.isEmpty() && s.isDamageableItem() && percent(s) < Settings.AS_BLINK.get();
			if (!s.isEmpty() && !blink) {
				g.item(s, ix, y);
				if (mode == 1 || s.getCount() > 1) {
					g.itemDecorations(font, s, ix, y);
				}
			}
			String t = durabilityText(s, mode);
			if (!t.isEmpty()) {
				int color = colored ? durabilityColor(s) : base;
				if (vertical) {
					Txt.drawString(g, font, t, x + ICON + 4, y + 4, color, shadow);
				} else {
					Txt.drawString(g, font, t, x + (cell - 2 - gap - font.width(t)) / 2, y + ICON + 2, color, shadow);
				}
			}
			if (vertical) {
				y += ICON + gap;
			} else {
				x += cell;
			}
		}
		HudRenderer.end(g);
	}

	private static int percent(ItemStack s) {
		return (s.getMaxDamage() - s.getDamageValue()) * 100 / Math.max(1, s.getMaxDamage());
	}

	private static String durabilityText(ItemStack s, int mode) {
		if (s.isEmpty() || !s.isDamageableItem() || mode < 2) {
			return "";
		}
		int left = s.getMaxDamage() - s.getDamageValue();
		if (mode == 2) {
			return String.valueOf(left);
		}
		return Math.round(left * 100f / s.getMaxDamage()) + "%";
	}

	private static int durabilityColor(ItemStack s) {
		if (s.isEmpty() || !s.isDamageableItem()) {
			return 0xFFFFFFFF;
		}
		float f = (s.getMaxDamage() - s.getDamageValue()) / (float) s.getMaxDamage();
		return f > 0.6f ? 0xFF55FF55 : f > 0.3f ? 0xFFFFAA00 : 0xFFFF5555;
	}
}
