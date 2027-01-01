package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Map;

/**
 * Titelbildschirm im JenoXx-Design: weichgezeichnetes Panorama, in der Mitte Logo und Schriftzug,
 * darunter Knoepfe aus Milchglas und eine Reihe runder Symbol-Knoepfe. Keine Vanilla-Knoepfe mehr.
 */
public class JenoTitleScreen extends Screen {
	private final Screen vanilla;
	private Map<String, AbstractWidget> v;

	public JenoTitleScreen(Screen vanilla) {
		super(Component.literal("JenoXx"));
		this.vanilla = vanilla;
	}

	@Override
	protected void init() {
		Look.update();
		v = JenoMenus.buttons(vanilla);
		int bw = 204;
		int bh = 22;
		int cx = width / 2;
		int top = Math.max(height / 2 - 18, 96);
		int y = Math.min(top, height - 4 * (bh + 6) - 38);

		addRenderableWidget(new GlassButton(cx - bw / 2, y, bw, bh, "Singleplayer", 6, b -> action("menu.singleplayer")));
		y += bh + 6;
		int half = (bw - 6) / 2;
		boolean friends = Settings.CL_FRIEND_GAMES.bool();
		addRenderableWidget(new GlassButton(cx - bw / 2, y, friends ? half : bw, bh, "Multiplayer", 4, b -> action("menu.multiplayer")));
		if (friends) {
			addRenderableWidget(new GlassButton(cx - bw / 2 + half + 6, y, half, bh, FriendGames.label(), 4, b -> FriendGames.open(this)));
		}
		y += bh + 6;
		GlassButton realms = new GlassButton(cx - bw / 2, y, half, bh, "Realms", 4, b -> action("menu.online"));
		realms.active = v.containsKey("menu.online") && v.get("menu.online").active;
		addRenderableWidget(realms);
		addRenderableWidget(new GlassButton(cx - bw / 2 + half + 6, y, half, bh, "JenoXx Mods", 4,
				b -> minecraft.gui.setScreen(new ModMenuScreen(this))));
		y += bh + 12;

		// Runde Symbol-Knoepfe
		String[][] icons = {{"gear", "options"}, {"friends", "friends"}, {"palette", "design"}, {"globe", "language"},
				{"eye", "accessibility"}, {"power", "quit"}};
		int s = 26;
		int gap = 10;
		int total = icons.length * s + (icons.length - 1) * gap;
		int x = cx - total / 2;
		for (String[] ic : icons) {
			String what = ic[1];
			addRenderableWidget(new GlassButton(x, y, s, s, ic[0], 5, b -> icon(what)));
			x += s + gap;
		}
	}

	private void icon(String what) {
		switch (what) {
			case "options" -> action("menu.options");
			case "friends" -> minecraft.gui.setScreen(new FriendsScreen(this));
			case "design" -> minecraft.gui.setScreen(new ModSettingsScreen(new ModMenuScreen(this), Settings.DESIGN));
			case "language" -> action("options.language");
			case "accessibility" -> action("options.accessibility");
			case "quit" -> {
				if (!action("menu.quit")) {
					minecraft.stop();
				}
			}
			default -> { }
		}
	}

	private boolean action(String key) {
		AbstractWidget w = v.get(key);
		if (w == null) {
			JenoXxClient.LOGGER.warn("Vanilla-Knopf {} nicht gefunden (vorhanden: {})", key, v.keySet());
			return false;
		}
		boolean ok = JenoMenus.press(w);
		if (!ok) {
			JenoXxClient.LOGGER.warn("Vanilla-Knopf {} ist gerade nicht aktiv", key);
		}
		return ok;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		Look.update();
		// milchiger Schleier ueber dem Panorama
		g.fillGradient(0, 0, width, height, Look.dark() ? 0x50000000 : 0x60FFFFFF, Look.dark() ? 0x90000000 : 0x90F2F2F4);

		// Logo + Schriftzug
		int cx = width / 2;
		int btnTop = Math.min(Math.max(height / 2 - 18, 96), height - 4 * 28 - 38);
		float sc = 2.6f;
		int tw = (int) (Ui.width(font, "JenoXx", Ui.BOLD) * sc);
		int logo = 30;
		int y = btnTop - 54;
		int x = cx - (logo + 8 + tw) / 2;
		ModIcons.draw(g, "logo", x, y, logo, Ui.TEXT);
		Ui.textScaled(g, font, "JenoXx", Ui.BOLD, x + logo + 8, y + 4, Ui.TEXT, sc);
		String sub = "Minecraft " + JenoMenus.mcVersion();
		Ui.center(g, font, sub, cx, y + logo + 8, Ui.DIM);

		// Konto oben rechts
		String name = minecraft.getUser().getName();
		int nw = Ui.width(font, name) + 30;
		Ui.box(g, width - nw - 8, 8, nw, 20, 10, Ui.PANEL, Ui.PANEL_RING);
		Ui.icon(g, "user", width - nw + 1, 13, 10, Ui.DIM);
		Ui.text(g, font, name, width - nw + 16, 14, Ui.TEXT);

		// Fusszeile
		Ui.textScaled(g, font, "JenoXx " + JenoMenus.clientVersion(), Ui.REG, 8, height - 12, Ui.MUTE, 0.8f);
		String copy = "Copyright Mojang AB. Do not distribute!";
		Ui.textScaled(g, font, copy, Ui.REG, width - 8 - Ui.width(font, copy) * 0.8f, height - 12, Ui.MUTE, 0.8f);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
