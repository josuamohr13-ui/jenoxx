package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Map;

/**
 * Pausenmenue im JenoXx-Design: eine Milchglas-Scheibe ueber dem weichgezeichneten Spiel. Zurueck ins Spiel in der
 * Akzentfarbe, darunter die Bereiche als Glas-Knoepfe und unten "Verlassen".
 */
public class JenoPauseScreen extends Screen {
	private static final int W = 236;
	private static final int BH = 22;
	private static final int GAP = 6;

	private final Screen vanilla;
	private Map<String, AbstractWidget> v;
	private int px, py, ph;

	public JenoPauseScreen(Screen vanilla) {
		super(Component.literal("Game Menu"));
		this.vanilla = vanilla;
	}

	@Override
	protected void init() {
		Look.update();
		v = JenoMenus.buttons(vanilla);
		ph = 44 + 6 * (BH + GAP) + 10;
		px = width / 2 - W / 2;
		py = Math.max(6, height / 2 - ph / 2);
		int x = px + 14;
		int w = W - 28;
		int half = (w - GAP) / 2;
		int y = py + 44;

		addRenderableWidget(new GlassButton(x, y, w, BH, "Back to Game", 6, b -> onClose()));
		y += BH + GAP;
		addRenderableWidget(button(x, y, half, "Advancements", "gui.advancements"));
		addRenderableWidget(button(x + half + GAP, y, half, "Statistics", "gui.stats"));
		y += BH + GAP;
		addRenderableWidget(new GlassButton(x, y, w, BH, "Multiplayer", 0, b -> ServerButton.open(minecraft, this)));
		y += BH + GAP;
		addRenderableWidget(button(x, y, half, "Options", "menu.options"));
		addRenderableWidget(new GlassButton(x + half + GAP, y, half, BH, "JenoXx Mods", 0,
				b -> minecraft.gui.setScreen(new ModMenuScreen(this))));
		y += BH + GAP;
		addRenderableWidget(new GlassButton(x, y, half, BH, "Friends", 0, b -> minecraft.gui.setScreen(new FriendsScreen(this))));
		if (minecraft.hasSingleplayerServer()) {
			addRenderableWidget(new GlassButton(x + half + GAP, y, half, BH, HostWorld.active() ? "World Online" : "Host World", 0,
					b -> minecraft.gui.setScreen(new HostWorldScreen(this))));
		} else if (v.containsKey("menu.playerReporting")) {
			addRenderableWidget(button(x + half + GAP, y, half, "Report", "menu.playerReporting"));
		} else {
			addRenderableWidget(button(x + half + GAP, y, half, "Server Links", "menu.server_links"));
		}
		y += BH + GAP;
		String quitKey = v.containsKey("menu.returnToMenu") ? "menu.returnToMenu" : "menu.disconnect";
		String quitLabel = minecraft.hasSingleplayerServer() ? "Save and Quit" : "Disconnect";
		addRenderableWidget(new GlassButton(x, y, w, BH, quitLabel, 3, b -> {
			if (!action(quitKey)) {
				action("menu.disconnect");
			}
		}));
	}

	private GlassButton button(int x, int y, int w, String label, String key) {
		GlassButton b = new GlassButton(x, y, w, BH, label, 0, btn -> action(key));
		AbstractWidget vw = v.get(key);
		b.active = vw != null && vw.active;
		return b;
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
		g.fill(0, 0, width, height, Look.dark() ? 0x30000000 : 0x40FFFFFF);
		Ui.glass(g, px, py, W, ph, 18, Ui.BG);
		ModIcons.draw(g, "logo", px + 14, py + 13, 16, Ui.TEXT);
		Ui.textScaled(g, font, "Paused", Ui.BOLD, px + 36, py + 12, Ui.TEXT, 1.3f);
		String where = where();
		if (!where.isEmpty()) {
			Ui.textScaled(g, font, Ui.fit(font, where, (int) ((W - 50) / 0.8f)), Ui.REG, px + 36, py + 26, Ui.MUTE, 0.8f);
		}
	}

	private String where() {
		try {
			if (minecraft.hasSingleplayerServer() && minecraft.getSingleplayerServer() != null) {
				return "Singleplayer · " + minecraft.getSingleplayerServer().getWorldData().getLevelName();
			}
			if (minecraft.getCurrentServer() != null) {
				return minecraft.getCurrentServer().ip;
			}
		} catch (RuntimeException ignored) {
			// nur Anzeige
		}
		return "";
	}
}
