package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Armor HUD: deine Ruestung in Slots im Hotbar-Stil direkt neben der Hotbar (oder frei im HUD-Editor).
 * Die Slots nutzen die Hotbar-Grafik von Minecraft - mit einem Texture Pack sehen sie also aus wie dessen Hotbar.
 * Haltbarkeit als Minecraft-Balken, Prozent oder Zahl; Warnung (Wackeln, rot, Ton) bei wenig Haltbarkeit;
 * kleine "Plopp"-Animation, wenn sich ein Teil aendert.
 */
public final class ArmorHud {
	/** Einzelner Slot-Rahmen der Hotbar (wie der Zweithand-Slot), 29x24 - kommt aus dem aktiven Texture Pack. */
	private static final ResourceLocation SLOT = ResourceLocation.withDefaultNamespace("hud/hotbar_offhand_left");
	private static final int STEP = 22;   // Abstand der Slots
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private static final ItemStack[] last = new ItemStack[6];
	private static final long[] plopAt = new long[6];
	private static final boolean[] warned = new boolean[6];

	private ArmorHud() {}

	private record Entry(int key, ItemStack stack) {}

	private static List<Entry> entries(Minecraft mc) {
		List<Entry> out = new ArrayList<>();
		for (int i = 0; i < ARMOR.length; i++) {
			out.add(new Entry(i, mc.player.getItemBySlot(ARMOR[i])));
		}
		if (Settings.AH_OFFHAND.bool()) {
			out.add(new Entry(4, mc.player.getOffhandItem()));
		}
		if (Settings.AH_MAINHAND.bool()) {
			out.add(new Entry(5, mc.player.getMainHandItem()));
		}
		if (Settings.AH_REVERSED.bool()) {
			java.util.Collections.reverse(out);
		}
		if (Settings.AH_SHOW.get() == 0) { // nur belegte Slots
			out.removeIf(e -> e.stack().isEmpty());
		}
		return out;
	}

	/** Restliche Haltbarkeit 0..1 (1 = neu, -1 = keine Haltbarkeit). */
	private static float durability(ItemStack s) {
		if (s.isEmpty() || !s.isDamageableItem() || s.getMaxDamage() <= 0) {
			return -1;
		}
		return 1f - s.getDamageValue() / (float) s.getMaxDamage();
	}

	private static boolean low(ItemStack s) {
		float d = durability(s);
		return d >= 0 && Settings.AH_WARN.bool() && d * 100f <= Settings.AH_WARN_PCT.get();
	}

	public static void render(GuiGraphics g, Minecraft mc) {
		if (mc.player == null) {
			return;
		}
		List<Entry> list = entries(mc);
		boolean preview = false;
		if (list.isEmpty()) {
			if (!HudEditorScreen.active) {
				return;
			}
			preview = true; // Beispiel fuer den HUD-Editor
			ItemStack h = new ItemStack(Items.DIAMOND_HELMET);
			h.setDamageValue(300);
			list = List.of(new Entry(0, h), new Entry(1, new ItemStack(Items.DIAMOND_CHESTPLATE)),
					new Entry(2, new ItemStack(Items.DIAMOND_LEGGINGS)), new Entry(3, new ItemStack(Items.DIAMOND_BOOTS)));
		}
		long now = System.currentTimeMillis();
		if (!preview) {
			for (Entry e : list) {
				ItemStack prev = last[e.key()];
				if (prev == null || !ItemStack.isSameItem(prev, e.stack())) {
					if (prev != null && !e.stack().isEmpty() && Settings.AH_PLOP.bool()) {
						plopAt[e.key()] = now;
					}
					warned[e.key()] = false;
				}
				last[e.key()] = e.stack().copy();
				// Warnton einmal, wenn ein Teil unter die Grenze faellt
				if (low(e.stack()) && !warned[e.key()]) {
					warned[e.key()] = true;
					if (Settings.AH_SOUND.bool()) {
						mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_BREAK, 1.4f));
					}
				} else if (!low(e.stack())) {
					warned[e.key()] = false;
				}
			}
		}

		boolean vertical = Settings.AH_ORIENT.get() == 1;
		int n = list.size();
		int textMode = Settings.AH_DURABILITY.get(); // 0 Balken, 1 Prozent, 2 Zahl, 3 aus
		boolean text = textMode == 1 || textMode == 2;
		Font font = mc.font;
		// waagerecht mit Zahlen: Slots so weit auseinander, dass die Texte nicht ueberlappen
		int step = STEP;
		if (text && !vertical) {
			for (Entry e : list) {
				step = Math.max(step, font.width(label(e.stack(), textMode)) + 3);
			}
		}
		int boxW = vertical ? 22 + (text ? 28 : 0) : (n - 1) * step + 29;
		int boxH = vertical ? n * STEP + 2 : 24 + (text ? 9 : 0);

		int pos = Settings.AH_POS.get(); // 0 links neben der Hotbar, 1 rechts, 2 frei
		int ox, oy;
		if (pos == 2) {
			HudRenderer.begin(g, Settings.AH_HUD, boxW, boxH);
			ox = 0;
			oy = 0;
		} else {
			int cx = g.guiWidth() / 2;
			int bottom = g.guiHeight();
			// Platz fuer den Zweithand-Slot lassen, wenn er auf dieser Seite gezeichnet wird
			boolean offLeft = mc.player.getMainArm() == HumanoidArm.RIGHT;
			boolean offhandHere = !mc.player.getOffhandItem().isEmpty() && (pos == 0) == offLeft;
			int gap = offhandHere ? 29 + 4 : 4;
			if (pos == 0) {
				ox = cx - 91 - gap - (vertical ? (text ? 50 : 22) : (n - 1) * step + 22);
			} else {
				ox = cx + 91 + gap;
			}
			oy = vertical ? bottom - 23 - (n - 1) * STEP - (text ? 0 : 0) : bottom - 23 - (text ? 9 : 0);
		}

		for (int i = 0; i < n; i++) {
			Entry e = list.get(i);
			ItemStack s = e.stack();
			int sx = ox + (vertical ? 0 : i * step);
			int sy = oy + (vertical ? i * STEP : (text ? 9 : 0));
			// Animationen: Plopp beim Anlegen, Wackeln bei wenig Haltbarkeit
			float plop = Math.max(0, 1 - (now - plopAt[e.key()]) / 250f);
			int dy = -Math.round((float) Math.sin(plop * Math.PI) * 4);
			boolean lowNow = low(s);
			if (lowNow) {
				dy += Math.round((float) Math.sin(now / 1000.0 * Math.PI * 2 * 1.5) * Settings.AH_BOB.get() * 0.5f);
			}
			drawSlot(g, sx, sy + dy);
			if (lowNow) {
				float pulse = 0.25f + 0.2f * (float) Math.sin(now / 150.0);
				g.fill(sx + 3, sy + dy + 4, sx + 19, sy + dy + 20, Draw.withAlpha(0xFFFF3030, pulse));
			}
			if (!s.isEmpty()) {
				g.renderItem(s, sx + 3, sy + dy + 4);
				if (textMode == 0) {
					g.renderItemDecorations(font, s, sx + 3, sy + dy + 4); // Minecraft-Haltbarkeitsbalken
				}
			}
			float d = durability(s);
			if (text && d >= 0) {
				String t = label(s, textMode);
				int col = 0xFF000000 | (Settings.AH_COLOR.bool()
						? (d > 0.6f ? 0x55FF55 : d > 0.3f ? 0xFFD54A : 0xFF5555) : 0xFFFFFF);
				int tw = font.width(t);
				if (vertical) {
					g.drawString(font, t, pos == 0 ? sx + 26 : sx + 26, sy + dy + 8, col, true);
				} else {
					g.drawString(font, t, sx + 11 - tw / 2, sy + dy - 9, col, true);
				}
			}
		}
		if (pos == 2) {
			HudRenderer.end(g);
		}
	}

	private static String label(ItemStack s, int textMode) {
		float d = durability(s);
		if (d < 0) {
			return "";
		}
		return textMode == 1 ? Math.round(d * 100) + "%" : String.valueOf(s.getMaxDamage() - s.getDamageValue());
	}

	/** Slot-Rahmen aus der Hotbar-Grafik (Texture-Pack-faehig). */
	private static void drawSlot(GuiGraphics g, int x, int y) {
		g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, SLOT, x, y, 29, 24);
	}
}
