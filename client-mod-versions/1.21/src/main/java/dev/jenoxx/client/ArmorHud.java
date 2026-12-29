package dev.jenoxx.client;

import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Armor HUD: deine Ruestung in einer Leiste wie die Hotbar, direkt daneben (oder frei im HUD-Editor). Der Rahmen wird aus
 * der Hotbar-Grafik des aktiven Texture Packs zusammengesetzt und als ein einziges Bild gezeichnet (schnell).
 * Leere Plaetze zeigen den Umriss des Teils, bei wenig Haltbarkeit huepft ein rotes Warnzeichen darueber.
 */
public final class ArmorHud {
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final String[] OUTLINES = {"helmet", "chestplate", "leggings", "boots", "shield"};
	private static final int STEP = 20;

	private static final Item[] last = new Item[6];
	private static final long[] plopAt = new long[6];
	private static final boolean[] warned = new boolean[6];

	private ArmorHud() {}

	private record Entry(int key, ItemStack stack) {}

	private static List<Entry> entries(Minecraft mc) {
		List<Entry> out = new ArrayList<>(6);
		boolean worn = false;
		for (int i = 0; i < ARMOR.length; i++) {
			ItemStack s = mc.player.getItemBySlot(ARMOR[i]);
			worn |= !s.isEmpty();
			out.add(new Entry(i, s));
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
		int show = Settings.AH_SHOW.get(); // 0 nur belegte Plaetze, 1 immer alle, 2 alle, sobald man etwas traegt
		if (show == 0 || show == 2 && !worn) {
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

	private static ItemStack used(Item item, float left) {
		ItemStack s = new ItemStack(item);
		s.setDamageValue(Math.round(s.getMaxDamage() * (1 - left)));
		return s;
	}

	/** Beispiel fuer Vorschau und HUD-Editor, wenn man gerade nichts traegt. */
	private static List<Entry> example;

	public static void render(GuiGraphics g, Minecraft mc) {
		if (mc.player == null || Preview.hud != null && Preview.hud != Settings.AH_HUD) {
			return;
		}
		boolean live = Preview.hud != null;
		List<Entry> list = entries(mc);
		boolean empty = true;
		for (Entry e : list) {
			empty &= e.stack().isEmpty();
		}
		boolean sample = empty && (HudEditorScreen.active || live);
		if (sample) {
			if (example == null) {
				example = List.of(new Entry(0, used(Items.TURTLE_HELMET, 0.08f)), new Entry(1, ItemStack.EMPTY),
						new Entry(2, new ItemStack(Items.NETHERITE_LEGGINGS)), new Entry(3, used(Items.GOLDEN_BOOTS, 0.7f)));
			}
			list = new ArrayList<>(example);
			if (Settings.AH_SHOW.get() == 0) {
				list.removeIf(e -> e.stack().isEmpty());
			}
			if (Settings.AH_REVERSED.bool()) {
				java.util.Collections.reverse(list);
			}
		}
		if (list.isEmpty()) {
			return;
		}
		long now = System.currentTimeMillis();
		if (!sample) {
			watch(mc, list, now);
		}
		boolean vertical = Settings.AH_ORIENT.get() == 1;
		int n = list.size(), style = Settings.AH_FRAME.get(); // 0 eine Leiste, 1 einzelne Plaetze, 2 ohne Rahmen
		int textMode = Settings.AH_DURABILITY.get(); // 0 Balken, 1 Prozent, 2 Zahl, 3 aus
		boolean text = textMode == 1 || textMode == 2;
		int step = STEP + (style == 1 ? 4 : 0), length = (n - 1) * step + 22;
		int head = text && !vertical ? 8 : 0, side = text && vertical ? 24 : 0;

		int pos = Settings.AH_POS.get(); // 0 links neben der Hotbar, 1 rechts, 2 frei
		boolean free = pos == 2 || live;
		int ox = 0, oy = head;
		if (free) {
			HudRenderer.begin(g, Settings.AH_HUD, (vertical ? 22 : length) + side, (vertical ? length : 22) + head);
		} else {
			int cx = g.guiWidth() / 2, bottom = g.guiHeight();
			// Platz lassen fuer die Zweithand und die Angriffs-Anzeige, wenn sie auf dieser Seite stehen
			boolean right = mc.player.getMainArm() == HumanoidArm.RIGHT;
			int gap = 6;
			if (!mc.player.getOffhandItem().isEmpty() && (pos == 0) == right) {
				gap += 29;
			}
			if (mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR && (pos == 1) == right) {
				gap += 22;
			}
			ox = pos == 0 ? cx - 91 - gap - (vertical ? 22 + side : length) : cx + 91 + gap;
			oy = bottom - (vertical ? length : 22);
		}
		if (style < 2) {
			int parts = style == 0 ? 1 : n;
			ResourceLocation frame = frame(style == 0 ? n : 1, vertical);
			for (int i = 0; i < parts; i++) {
				int fx = ox + (vertical ? 0 : i * step), fy = oy + (vertical ? i * step : 0), fl = style == 0 ? length : 22;
				if (frame != null) {
					Gfx.blit(g, frame, fx, fy, vertical ? 22 : fl, vertical ? fl : 22);
				}
			}
		}
		Font font = mc.font;
		int look = Settings.AH_WARN_LOOK.get(); // 0 Zeichen, 1 roter Platz, 2 beides
		for (int i = 0; i < n; i++) {
			Entry e = list.get(i);
			ItemStack s = e.stack();
			int sx = ox + 3 + (vertical ? 0 : i * step), sy = oy + 3 + (vertical ? i * step : 0);
			boolean lowNow = low(s);
			if (lowNow && look > 0) {
				g.fill(sx - 1, sy - 1, sx + 17, sy + 17, Draw.withAlpha(0xFFFF3030, 0.28f + 0.2f * (float) Math.sin(now / 150.0)));
			}
			if (s.isEmpty()) {
				ResourceLocation shape = e.key() < OUTLINES.length ? outline(e.key()) : null;
				if (shape != null) {
					Gfx.blit(g, shape, sx, sy, 16, 16);
				}
			} else {
				float plop = Math.max(0, 1 - (now - plopAt[e.key()]) / 250f);
				int iy = sy - Math.round((float) Math.sin(plop * Math.PI) * 4);
				g.renderItem(s, sx, iy);
				if (textMode == 0) {
					g.renderItemDecorations(font, s, sx, iy); // Minecraft-Haltbarkeitsbalken
				}
			}
			float d = durability(s);
			if (text && d >= 0) {
				String t = textMode == 1 ? Math.round(d * 100) + "%" : String.valueOf(s.getMaxDamage() - s.getDamageValue());
				int col = 0xFF000000 | (Settings.AH_COLOR.bool() ? (d > 0.6f ? 0x55FF55 : d > 0.3f ? 0xFFD54A : 0xFF5555) : 0xFFFFFF);
				float k = Math.min(1, (step - 1) / (float) Math.max(1, font.width(t)));
				Gfx.push(g);
				if (vertical) {
					Gfx.translate(g, sx + 21, sy + 4);
				} else {
					Gfx.translate(g, sx + 8 - font.width(t) * k / 2, sy - 4 - 8 * k);
					Gfx.scale(g, k);
				}
				g.drawString(font, t, 0, 0, col, true);
				Gfx.pop(g);
			}
			if (lowNow && look != 1) {
				int bob = Math.round((float) Math.sin(now / 1000.0 * Math.PI * 2 * 1.5 + i) * Settings.AH_BOB.get() * 0.5f);
				if (vertical) {
					sign(g, pos == 1 && !free ? sx + 26 + side : sx - 14, sy + 4 + bob);
				} else {
					sign(g, sx + 3, sy - 16 - head + bob);
				}
			}
		}
		if (free) {
			HudRenderer.end(g);
		}
	}

	/** Neue Teile merken (Plopp) und einmal warnen, wenn ein Teil unter die Grenze faellt. */
	private static void watch(Minecraft mc, List<Entry> list, long now) {
		for (Entry e : list) {
			int k = e.key();
			Item item = e.stack().getItem();
			if (last[k] != item) {
				if (last[k] != null && !e.stack().isEmpty() && Settings.AH_PLOP.bool()) {
					plopAt[k] = now;
				}
				last[k] = item;
				warned[k] = false;
			}
			boolean low = low(e.stack());
			if (low && !warned[k] && Settings.AH_SOUND.bool()) {
				mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_BREAK, 1.4f));
			}
			warned[k] = low;
		}
	}

	/** Rotes Warnzeichen, 9x9 Pixel. */
	private static void sign(GuiGraphics g, int x, int y) {
		int[] half = {1, 3, 3, 4, 4, 4, 3, 3, 1};
		for (int i = 0; i < 9; i++) {
			int a = x + 4 - half[i], b = x + 5 + half[i];
			g.fill(a, y + i, b, y + i + 1, 0xFF6E0A12);
			if (i > 0 && i < 8) {
				g.fill(a + 1, y + i, b - 1, y + i + 1, i < 3 ? 0xFFF2404A : 0xFFD41E2A);
			}
		}
		g.fill(x + 4, y + 2, x + 5, y + 5, 0xFFFFFFFF);
		g.fill(x + 4, y + 6, x + 5, y + 7, 0xFFFFFFFF);
	}

	// ---- Grafiken aus dem Texture Pack ----

	private static String packs;
	private static long looked;
	private static BufferedImage hotbar;
	private static final ResourceLocation[] FRAMES = new ResourceLocation[14];
	private static final ResourceLocation[] SHAPES = new ResourceLocation[OUTLINES.length];
	private static final boolean[] SHAPE_KNOWN = new boolean[OUTLINES.length];
	private static int made;

	/** Einmal je Sekunde nachsehen, ob andere Texture Packs an sind - dann alles neu holen. */
	private static void refresh() {
		long now = System.currentTimeMillis();
		if (now - looked < 1000) {
			return;
		}
		looked = now;
		Minecraft mc = Minecraft.getInstance();
		if (mc.getOverlay() != null) {
			return; // laedt gerade
		}
		String have = String.valueOf(mc.getResourcePackRepository().getSelectedIds());
		if (have.equals(packs)) {
			return;
		}
		packs = have;
		for (ResourceLocation f : FRAMES) {
			if (f != null) {
				mc.getTextureManager().release(f);
			}
		}
		java.util.Arrays.fill(FRAMES, null);
		java.util.Arrays.fill(SHAPE_KNOWN, false);
		try (var in = mc.getResourceManager().open(ResourceLocation.withDefaultNamespace("textures/gui/sprites/hud/hotbar.png"))) {
			hotbar = ImageIO.read(in);
		} catch (Exception | LinkageError e) {
			hotbar = null;
		}
	}

	/** Umriss fuer einen leeren Platz (der Ort haengt von der Minecraft-Version ab). */
	private static ResourceLocation outline(int i) {
		refresh();
		if (!SHAPE_KNOWN[i]) {
			SHAPE_KNOWN[i] = true;
			SHAPES[i] = null;
			for (String path : new String[]{"textures/gui/sprites/container/slot/" + OUTLINES[i] + ".png", "textures/item/empty_armor_slot_" + OUTLINES[i] + ".png"}) {
				ResourceLocation id = ResourceLocation.withDefaultNamespace(path);
				if (SHAPES[i] == null && Minecraft.getInstance().getResourceManager().getResource(id).isPresent()) {
					SHAPES[i] = id;
				}
			}
		}
		return SHAPES[i];
	}

	/** Hotbar-Rahmen mit n Plaetzen (1 bis 6), nebeneinander oder untereinander. */
	private static ResourceLocation frame(int n, boolean vertical) {
		refresh();
		int slot = n + (vertical ? 7 : 0);
		if (FRAMES[slot] != null || hotbar == null || hotbar.getWidth() < 182 || hotbar.getHeight() < 22) {
			return FRAMES[slot];
		}
		int s = Math.max(1, hotbar.getWidth() / 182), w = vertical ? 22 : n * 20 + 2, h = vertical ? n * 20 + 2 : 22;
		DynamicTexture t = Gfx.texture(w * s, h * s);
		var img = t.getPixels();
		for (int y = 0; y < h * s; y++) {
			for (int x = 0; x < w * s; x++) {
				// Rand links/oben, dann immer wieder ein Platz, Rand rechts/unten
				int u = x / s >= w - 1 ? x - (w - 182) * s : x, v = y / s >= h - 1 ? y - (h - 22) * s : y / s == 0 ? y : ((y / s - 1) % 20 + 1) * s + y % s;
				Gfx.pixel(img, x, y, hotbar.getRGB(Math.min(u, hotbar.getWidth() - 1), Math.min(v, hotbar.getHeight() - 1)));
			}
		}
		t.upload();
		ResourceLocation id = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "dynamic/armor_frame_" + made++);
		Minecraft.getInstance().getTextureManager().register(id, t);
		return FRAMES[slot] = id;
	}
}
