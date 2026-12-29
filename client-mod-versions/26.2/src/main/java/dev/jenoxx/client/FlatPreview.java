package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Live-Vorschau fuer alles, was flach auf dem Schirm liegt: Tab-Liste, Chat, Inventar, F3, Hunger-Leiste ... */
final class FlatPreview {
	static final Set<String> IDS = Set.of("tab_editor", "inventory", "chat", "nick", "shulker_tooltip", "custom_inventory", "better_f3", "shiny_pots", "saturation");
	/** Beispiel-Spieler: Name, Ping, Zuschauer. */
	private record Guest(String name, int ping, boolean spectator) {}

	private static final Guest[] GUESTS = {new Guest("Notch", 24, false), new Guest("jeb_", 61, false), new Guest("Dinnerbone", 188, false),
			new Guest("Grumm", 43, true), new Guest("Technoblade", 97, false), new Guest("deadmau5", 412, false)};

	private FlatPreview() {}

	static void draw(GuiGraphicsExtractor g, Font font, ClientModule m, int x, int y, int w, int h) {
		long now = System.currentTimeMillis();
		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		try {
			switch (m.id) {
				case "tab_editor" -> tab(g, font, x, y, w, h);
				case "chat" -> chat(g, font, x, y, w, h, now);
				case "nick" -> nick(g, font, x, y, w, h);
				case "shulker_tooltip" -> shulker(g, font, x, y, w, h);
				case "custom_inventory" -> EyeView.inventory(g, x + w / 2, y + h / 2, Math.min(1.1f, Math.min((w - 12) / 176f, (h - 12) / 92f)),
						java.util.Objects.requireNonNullElse(CustomInventory.look(), CustomInventory.MINECRAFT));
				case "inventory" -> {
					boolean search = Settings.INV_SEARCH.bool();
					float s = Math.min(1.05f, Math.min((w - 12) / 176f, (h - 34) / 92f));
					EyeView.inventory(g, x + w / 2, y + h / 2 - (search ? 10 : 0), s, CustomInventory.MINECRAFT, search ? Settings.INV_DIM.get() / 100f : 0, Settings.INV_LOCK.bool());
					if (search) {
						int sw = Math.round(120 * s), sx = x + (w - sw) / 2, sy = y + h / 2 + Math.round(46 * s) - 4;
						Ui.fill(g, sx, sy, sw, 15, 7, 0xE0101318);
						Ui.icon(g, "search", sx + 7, sy + 4, 8, 0xFFB8C0CC);
						Ui.text(g, font, "golden apple", Ui.REG, sx + 18, sy + 4, 0xFFFFFFFF);
					}
				}
				case "better_f3" -> f3(g, font, x, y, w, h);
				case "shiny_pots" -> pots(g, x, y, w, h);
				default -> food(g, font, x, y, w, h, now);
			}
		} finally {
			g.disableScissor();
		}
	}

	private static String me() {
		return Minecraft.getInstance().getUser().getName();
	}

	/** Zeichnet in eigenen Punkten (tw x th), so gross wie es in die Flaeche passt; oben oder mittig. */
	private static void fit(GuiGraphicsExtractor g, int x, int y, int w, int h, int tw, int th, float most, Runnable r) {
		float s = Math.min(most, Math.min((w - 8f) / tw, (h - 8f) / th));
		Gfx.push(g);
		Gfx.translate(g, x + (w - tw * s) / 2, y + (h - th * s) / 2);
		Gfx.scale(g, s);
		r.run();
		Gfx.pop(g);
	}

	private static void head(GuiGraphicsExtractor g, String name, int x, int y, int s) {
		Identifier id = Heads.get(name);
		if (id != null) {
			Gfx.blit(g, id, x, y, s, s);
		} else {
			g.fill(x, y, x + s, y + s, 0xFF8A6A55);
		}
	}

	private static void tab(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h) {
		List<Guest> list = new ArrayList<>(List.of(GUESTS));
		list.add(2, new Guest(me(), 32, false));
		Comparator<Guest> byName = Comparator.comparing(Guest::name, String.CASE_INSENSITIVE_ORDER);
		if (Settings.TB_SORT.get() == 1) {
			list.sort(byName);
		} else if (Settings.TB_SORT.get() == 2) {
			list.sort(Comparator.comparingInt(Guest::ping).thenComparing(byName));
		}
		Set<String> friends = new java.util.HashSet<>();
		for (String s : Settings.TB_FRIENDS.getText().toLowerCase(Locale.ROOT).split("[,;\\s]+")) {
			friends.add(s);
		}
		boolean known = list.stream().anyMatch(p -> friends.contains(p.name().toLowerCase(Locale.ROOT)));
		if (!known) {
			friends.add("notch"); // damit man die Farbe der Freunde sieht
		}
		int per = Math.max(5, Settings.TB_ROWS.get()), cols = (list.size() + per - 1) / per, rows = (list.size() + cols - 1) / cols;
		boolean heads = Settings.TB_HEADS.bool(), hf = Settings.TB_HEADER.bool();
		int mode = Settings.TB_PING.get(), pingW = mode == 0 ? font.width("9999") + 2 : mode == 1 ? 12 : 0, nameW = 0;
		for (Guest p : list) {
			nameW = Math.max(nameW, font.width(p.name()));
		}
		String top = "JenoXx Server", low = "7 players online";
		int colW = (heads ? 10 : 1) + nameW + pingW + 6, listW = cols * colW + (cols - 1) * 2;
		int tw = Math.max(listW, hf ? font.width(low) : 0) + 8, th = 7 + rows * 10 + (hf ? 24 : 0), cw = colW, alpha = Math.round(Settings.TB_BG.get() * 2.55f);
		fit(g, x, y, w, h, tw, th, 1.5f, () -> {
			if (alpha > 0) {
				Ui.box(g, 0, 0, tw, th, 6, alpha << 24 | 0x0A0D14, alpha / 4 << 24 | 0xFFFFFF);
			}
			int ty = 4;
			if (hf) {
				Gfx.text(g, font, top, (tw - font.width(top)) / 2, ty, 0xFF7CC4FF, true);
				Gfx.text(g, font, low, (tw - font.width(low)) / 2, th - 11, 0xFFB8C0CC, true);
				ty += 12;
			}
			for (int i = 0; i < list.size(); i++) {
				Guest p = list.get(i);
				int px = (tw - listW) / 2 + i / rows * (cw + 2), py = ty + i % rows * 10, bg = 0x20FFFFFF;
				if (Settings.TB_SELF.bool() && p.name().equals(me())) {
					bg = 0x70 << 24 | Settings.TB_SELF_COLOR.argb() & 0xFFFFFF;
				} else if (friends.contains(p.name().toLowerCase(Locale.ROOT))) {
					bg = 0x60 << 24 | Settings.TB_FRIEND_COLOR.argb() & 0xFFFFFF;
				}
				g.fill(px, py, px + cw, py + 9, bg);
				if (heads) {
					head(g, p.name(), px + 1, py, 8);
				}
				Gfx.text(g, font, p.name(), px + (heads ? 10 : 1), py + 1, p.spectator() && Settings.TB_SPECTATORS.bool() ? 0x90FFFFFF : 0xFFFFFFFF, true);
				int right = px + cw - 1;
				if (mode == 0) {
					String t = String.valueOf(p.ping());
					Gfx.text(g, font, t, right - font.width(t), py + 1, Settings.TB_PING_COLOR.bool() ? InfoHuds.pingColor(p.ping()) : 0xFFAAAAAA, true);
				} else if (mode == 1) {
					int full = p.ping() < 150 ? 5 : p.ping() < 300 ? 4 : 3;
					for (int b = 0; b < 5; b++) {
						g.fill(right - 10 + b * 2, py + 6 - b, right - 9 + b * 2, py + 8, b < full ? 0xFF3DFF5A : 0xFF555555);
					}
				}
			}
		});
	}

	private static void chat(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, long now) {
		record Line(String who, String text, int color, int count) {}
		boolean stack = Settings.CHAT_STACK.bool();
		List<Line> lines = new ArrayList<>(List.of(new Line("Notch", "hello!", 0xFFFFFFFF, 1), new Line("jeb_", "who wants to trade?", 0xFFFFFFFF, 1)));
		for (int i = 0; i < (stack ? 1 : 3); i++) {
			lines.add(new Line(null, "[Server] Restart in 5 minutes", 0xFFFFD35A, stack ? 3 : 1));
		}
		lines.add(new Line(me(), "let's go", 0xFFFFFFFF, 1));
		int time = Settings.CHAT_TIME.get();
		boolean heads = Settings.CHAT_HEADS.bool(), windows = Settings.CHAT_WINDOWS.bool();
		String stamp = time == 1 ? "[12:34] " : time == 2 ? "[12:34:56] " : "";
		// alle vier Sekunden kommt die letzte Nachricht neu
		float in = Settings.CHAT_SMOOTH.bool() ? Math.min(1, now % 4000 / (float) Settings.CHAT_SMOOTH_MS.get()) : 1;
		int bar = windows ? 14 : 0, tw = 220, th = bar + lines.size() * 11 + 6;
		fit(g, x, y, w, h, tw, th, 1.3f, () -> {
			if (windows) {
				Ui.fill(g, 0, 0, tw, th, 8, 0xA0101318);
				Ui.fill(g, 3, 2, 32, 11, 5, 0xE6FFFFFF);
				Ui.center(g, font, "All", 19, 4, 0xFF101014);
				Ui.fill(g, 38, 2, 40, 11, 5, 0x30FFFFFF);
				Ui.center(g, font, "TPA", 58, 4, 0xFFFFFFFF);
			} else {
				g.fill(0, 0, tw, th, 0x80000000);
			}
			for (int i = 0; i < lines.size(); i++) {
				Line l = lines.get(i);
				boolean last = i == lines.size() - 1;
				float e = last ? 1 - (1 - in) * (1 - in) : 1;
				int ly = bar + 4 + i * 11 + Math.round((1 - e) * 9), a = Math.max(5, Math.round(255 * e)) << 24, lx = 4;
				if (!stamp.isEmpty()) {
					Gfx.text(g, font, stamp, lx, ly, a | 0x9AA3B0, true);
					lx += font.width(stamp);
				}
				if (l.who() != null) {
					if (heads) {
						head(g, l.who(), lx, ly, 8);
						lx += 10;
					}
					String n = "<" + l.who() + "> ";
					Gfx.text(g, font, n, lx, ly, a | 0xFFFFFF, true);
					lx += font.width(n);
				}
				Gfx.text(g, font, l.text(), lx, ly, a | l.color() & 0xFFFFFF, true);
				if (l.count() > 1) {
					Gfx.text(g, font, switch (Settings.CHAT_STACK_STYLE.get()) {
						case 1 -> " (x" + l.count() + ")";
						case 2 -> " [" + l.count() + "]";
						default -> " x" + l.count();
					}, lx + font.width(l.text()), ly, a | Settings.CHAT_STACK_COLOR.argb() & 0xFFFFFF, true);
				}
			}
		});
	}

	private static void nick(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h) {
		Map<String, String> map = Nick.parse(Settings.NK_OTHERS.getText(), me(), Settings.NK_SELF.getText().trim());
		String self = map.getOrDefault(me(), me());
		boolean example = self.equals(me());
		String show = example ? "Your nick" : self;
		String[][] rows = {{"Nametag", Settings.NK_TAGS.bool() ? show : me()}, {"Tab list", Settings.NK_TAB.bool() ? show : me()},
				{"Chat", "<" + (Settings.NK_CHAT.bool() ? show : me()) + "> hi"}, {"Scoreboard", Settings.NK_SCOREBOARD.bool() ? show : me()}};
		boolean[] on = {Settings.NK_TAGS.bool(), Settings.NK_TAB.bool(), Settings.NK_CHAT.bool(), Settings.NK_SCOREBOARD.bool()};
		int tw = 190;
		for (String[] r : rows) {
			tw = Math.max(tw, 86 + font.width(r[1]));
		}
		int fw = tw;
		fit(g, x, y, w, h, fw, 74, 1.3f, () -> {
			for (int i = 0; i < rows.length; i++) {
				Ui.fill(g, 0, i * 19, fw, 16, 7, 0x90101318);
				Gfx.text(g, font, rows[i][0], 6, i * 19 + 4, 0xFFAEB6C2, false);
				Gfx.text(g, font, rows[i][1], 80, i * 19 + 4, on[i] ? 0xFF7CE0A0 : 0xFFFFFFFF, true);
			}
		});
	}

	private static ItemStack[] loot;

	private static void shulker(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h) {
		if (loot == null) {
			loot = new ItemStack[] {new ItemStack(Items.DIAMOND, 32), new ItemStack(Items.GOLDEN_APPLE, 12), new ItemStack(Items.ENDER_PEARL, 16), new ItemStack(Items.DIAMOND, 20), new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.ELYTRA)};
		}
		List<ItemStack> items = new ArrayList<>();
		if (Settings.SH_COMPACT.bool()) {
			for (int i = 0; i < loot.length; i++) {
				if (i != 3) {
					items.add(i == 0 ? new ItemStack(Items.DIAMOND, 52) : loot[i]);
				}
			}
		} else {
			for (int i = 0; i < 27; i++) {
				items.add(i % 5 == 0 ? loot[i / 5] : ItemStack.EMPTY);
			}
		}
		ShulkerPreview.Client c = new ShulkerPreview.Client(new ShulkerPreview.Data(items, 0xFF8E6A9E, 9));
		boolean text = !Settings.SH_HIDE_TEXT.bool();
		int tw = Math.max(c.getWidth(font), 100), ty = 13 + (text ? 22 : 0), th = ty + c.getHeight(font);
		fit(g, x, y, w, h, tw + 10, th + 8, 1.4f, () -> {
			Ui.box(g, 0, 0, tw + 10, th + 8, 4, 0xF0100010, 0x905000FF);
			Gfx.text(g, font, "Shulker Box", 5, 5, 0xFFFFFFFF, true);
			if (text) {
				Gfx.text(g, font, "Diamond x32", 5, 17, 0xFFFFFFFF, true);
				Gfx.text(g, font, "Golden Apple x12", 5, 27, 0xFFFFFFFF, true);
			}
			Gfx.push(g);
			Gfx.translate(g, 5, 4 + ty);
			c.extractImage(font, 0, 0, tw, c.getHeight(font), g);
			Gfx.pop(g);
		});
	}

	private static void f3(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h) {
		List<String> game = BetterF3.lastGame.isEmpty() ? List.of("Minecraft", "240 fps T: 260", "", "XYZ: 12.500 / 64.00000 / -8.300", "Block: 12 64 -9", "Facing: north (Towards negative Z)", "Biome: minecraft:plains") : BetterF3.lastGame;
		List<String> lines = BetterF3.filter(game, true);
		int a = Math.round(Settings.BF_BG.get() * 2.55f), n = Math.min(13, lines.size()), color = Settings.BF_COLOR.argb();
		Gfx.push(g);
		Gfx.translate(g, x + 7, y + 7);
		int wide = 1;
		for (int i = 0; i < n; i++) {
			wide = Math.max(wide, font.width(lines.get(i)));
		}
		Gfx.scale(g, Math.max(0.5f, Math.min((w - 14f) / wide, Math.min(1, (h - 12) / (13 * 9f)))));
		for (int i = 0; i < n; i++) {
			String s = lines.get(i);
			if (s.isEmpty()) {
				continue;
			}
			int tw = font.width(s);
			if (a > 0) {
				if (Settings.BF_ROUND.bool()) {
					Ui.fill(g, -2, i * 9 - 1, tw + 4, 9, 3, a << 24 | 0x101318);
				} else {
					g.fill(-1, i * 9 - 1, tw + 1, i * 9 + 8, a << 24 | 0x101318);
				}
			}
			Gfx.text(g, font, s, 0, i * 9, color, Settings.BF_SHADOW.bool());
		}
		Gfx.pop(g);
	}

	private static ItemStack[] brews;

	private static void pots(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (brews == null) {
			brews = new ItemStack[] {brew(Items.POTION, net.minecraft.world.item.alchemy.Potions.HEALING), brew(Items.SPLASH_POTION, net.minecraft.world.item.alchemy.Potions.SWIFTNESS),
					brew(Items.LINGERING_POTION, net.minecraft.world.item.alchemy.Potions.POISON), brew(Items.POTION, net.minecraft.world.item.alchemy.Potions.FIRE_RESISTANCE), brew(Items.TIPPED_ARROW, net.minecraft.world.item.alchemy.Potions.REGENERATION)};
		}
		int a = Math.round(Settings.SHP_ALPHA.get() * 2.2f);
		fit(g, x, y, w, h, 5 * 20 + 2, 22, 2.2f, () -> {
			g.fill(0, 0, 102, 22, 0xFF000000);
			for (int i = 0; i < brews.length; i++) {
				int sx = 1 + i * 20, c = ShinyPots.color(brews[i]);
				g.fill(sx, 1, sx + 20, 21, 0xFF8B8B8B);
				g.fill(sx + 1, 2, sx + 19, 20, 0xFF3A3D45);
				if (Settings.SHP_SLOT.bool() && c >= 0) {
					g.fill(sx + 2, 3, sx + 18, 19, a / 2 << 24 | c);
					g.fill(sx + 4, 5, sx + 16, 17, Math.min(255, a * 3 / 4) << 24 | c);
					g.fill(sx + 2, 18, sx + 18, 19, Math.min(255, a + 60) << 24 | c);
				}
				Gfx.item(g, brews[i], sx + 2, 3);
			}
		});
	}

	private static ItemStack brew(net.minecraft.world.item.Item item, net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion> p) {
		return net.minecraft.world.item.alchemy.PotionContents.createItemStack(item, p);
	}

	private static Identifier hud(String name) {
		return Identifier.withDefaultNamespace("textures/gui/sprites/hud/" + name + ".png");
	}

	private static void food(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, long now) {
		float sat = 13, eat = Settings.SAT_PREVIEW.bool() ? 0.35f + 0.35f * (float) Math.sin(now / 260.0) : 0;
		int argb = Settings.SAT_COLOR.argb() & 0xFFFFFF | Math.round(255 * Settings.SAT_OPACITY.get() / 100f) << 24;
		fit(g, x, y, w, h, 116, 14, 2.4f, () -> {
			for (int i = 0; i < 10; i++) {
				int sx = 84 - i * 8 - 9 + 6;
				Gfx.blit(g, hud("food_empty"), sx, 2, 9, 9);
				if (i < 8) {
					Gfx.blit(g, hud("food_full"), sx, 2, 9, 9);
				} else if (eat > 0.35f) { // das bringt das Essen in der Hand
					Gfx.blit(g, hud("food_full"), sx, 2, 9, 9);
				}
			}
			if (Settings.SAT_STYLE.get() == 0) {
				SaturationOverlay.outlines(g, 2, 81, 0, sat, argb);
			} else {
				SaturationOverlay.bar(g, 2, 81, sat, argb);
			}
			if (Settings.SAT_VALUE.bool()) {
				Gfx.text(g, font, "13.0", 86, 3, 0xFF000000 | argb, true);
			}
		});
	}
}
