package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Welches Spiel? Gegen einen Spieler (Name) oder gegen den Computer. */
final class GamePickScreen extends PanelScreen {
	private final String to;

	GamePickScreen(Screen parent, String to) {
		super(parent, to == null ? "Mini Games" : "Play with " + to, 480, 318);
		this.to = to;
	}

	static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(Games.running() ? new GameScreen(mc.gui.screen()) : new GamePickScreen(mc.gui.screen(), null));
	}

	@Override
	protected void build() {}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		small(g, to == null ? "Against the computer. With friends: click on a name in the chat." : "Pick a game. " + to + " gets an invitation.", px + 18, py + 31, Ui.DIM, pw - 36);
		if (to == null) {
			String[] l = {"Easy", "Normal", "Hard"};
			int x = px + pw - 16;
			for (int i = 2; i >= 0; i--) {
				int n = i, cw = Ui.width(font, l[i]) + 16;
				x -= cw;
				boolean sel = Settings.MG_LEVEL.get() == i, h = Ui.in(mx, my, x, py + 12, cw, 18);
				Ui.box(g, x, py + 12, cw, 18, 9, sel ? Ui.BLUE : h ? Ui.TILE_HOVER : Ui.TILE, sel ? Ui.BLUE : Ui.LINE);
				Ui.center(g, font, l[i], x + cw / 2, py + 17, sel ? Ui.ON_ACCENT : Ui.TEXT);
				hit(x, py + 12, cw, 18, () -> Settings.MG_LEVEL.set(n));
				x -= 4;
			}
		}
		int w = (pw - 36 - 24) / 4, h = (ph - 60 - 16) / 3;
		for (int i = 0; i < GameRules.KINDS.length; i++) {
			String k = GameRules.KINDS[i];
			int x = px + 18 + i % 4 * (w + 8), y = py + 46 + i / 4 * (h + 8);
			boolean on = Ui.in(mx, my, x, y, w, h);
			Ui.box(g, x, y, w, h, 12, on ? Ui.TILE_HOVER : Ui.TILE, on ? Look.alpha(Ui.TEXT, 0x70) : Ui.LINE);
			icon(g, k, x + w / 2, y + h / 2 - 8, on ? 1.1f : 1);
			Ui.center(g, font, Ui.fit(font, GameRules.title(k), w - 6), x + w / 2, y + h - 17, Ui.TEXT);
			hit(x, y, w, h, () -> {
				if (to == null) {
					Games.solo(k);
				} else {
					Games.invite(to, k);
					onClose();
				}
			});
		}
	}

	/** Kleines Bild vom Spiel, Mitte bei (cx, cy). */
	private void icon(GuiGraphicsExtractor g, String kind, int cx, int cy, float k) {
		Gfx.push(g);
		Gfx.translate(g, cx, cy);
		Gfx.scale(g, k);
		switch (kind) {
			case "ttt" -> {
				for (int i = -1; i < 2; i += 2) {
					Ui.fill(g, i * 7 - 1, -19, 2, 38, 1, Ui.DIM);
					Ui.fill(g, -19, i * 7 - 1, 38, 2, 1, Ui.DIM);
				}
				GameScreen.mark(g, 0, -13, -13, 10);
				GameScreen.mark(g, 1, 0, 0, 10);
				GameScreen.mark(g, 0, 13, 13, 10);
			}
			case "four" -> {
				Ui.fill(g, -24, -19, 48, 38, 7, 0xFF2F6BFF);
				String b = "...1." + ".010." + "10011";
				for (int i = 0; i < 15; i++) {
					int c = b.charAt(i) == '.' ? 0xFF12204A : GameScreen.COLOR[b.charAt(i) - '0'];
					Ui.fill(g, -21 + i % 5 * 9, -15 + i / 5 * 11, 7, 7, 3, c);
				}
			}
			case "chess" -> {
				for (int i = 0; i < 16; i++) {
					Ui.fill(g, -20 + i % 4 * 10, -20 + i / 4 * 10, 10, 10, 0, (i + i / 4) % 2 == 0 ? GameScreen.LIGHT : GameScreen.DARK);
				}
				GameScreen.piece(g, 'N', -1, 1, 34);
			}
			case "memory" -> {
				Ui.box(g, -25, -17, 23, 32, 5, Ui.BLUE, Ui.BLUE);
				Ui.center(g, font, "?", -13, -5, Ui.ON_ACCENT);
				Ui.box(g, 2, -17, 23, 32, 5, 0xFFF4F4F8, 0xFFFFFFFF);
				Gfx.item(g, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND), 6, -9);
			}
			case "rps" -> {
				GameScreen.hand(g, "r", -21, 0, 1);
				GameScreen.hand(g, "p", 0, 0, 1);
				GameScreen.hand(g, "s", 21, 0, 1);
			}
			case "quick" -> {
				Ui.fill(g, -19, -19, 38, 38, 19, OK);
				Ui.center(g, font, "GO!", 0, -4, 0xFFFFFFFF);
			}
			default -> GameBoards.icon(g, kind);
		}
		Gfx.pop(g);
	}
}
