package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/** Watch Together: welcher Browser auf diesem PC benutzt wird. */
final class TvBrowserScreen extends PanelScreen {
	private static final int ROW = 27;
	private List<TvBrowsers.Browser> all = List.of();
	private TvBrowsers.Browser auto;

	private TvBrowserScreen(Screen parent) {
		super(parent, "Browser for Watch Together", 340, 290);
	}

	static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new TvBrowserScreen(mc.gui.screen()));
	}

	/** Steht neben dem Knopf in den Einstellungen. */
	static String current() {
		TvBrowsers.Browser b = TvBrowsers.chosen();
		return b == null ? "None found" : b.name();
	}

	@Override
	protected void build() {
		all = TvBrowsers.all().stream().sorted(java.util.Comparator.comparing(b -> b.exe() == null)).toList();
		auto = TvBrowsers.automatic();
		listY = py + 46;
		listH = ph - 46 - 36;
		button(px + pw - 86, py + ph - 28, 70, "Done", 1, this::onClose);
	}

	private void pick(String id) {
		if (!Settings.TV_BROWSER.getText().equals(id)) {
			Settings.TV_BROWSER.setText(id);
			Settings.save();
			Tv.switched();
		}
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		small(g, "Every browser has its own sign-ins here.", px + 18, py + 29, Ui.DIM, pw - 36);
		if (!Ui.in(mx, my, px, listY, pw, listH)) {
			mx = my = -1;
		}
		beginList(g);
		int y = listY - scroll(), from = y;
		String now = Settings.TV_BROWSER.getText();
		boolean any = all.stream().anyMatch(b -> b.exe() != null && b.id().equals(now));
		y = row(g, y, mx, my, "Automatic", auto == null ? "No browser found" : auto.name(), !any, auto != null, "");
		for (TvBrowsers.Browser b : all) {
			y = row(g, y, mx, my, b.name(), b.exe() == null ? "Not installed" : b.fox() ? "Uses a bit more power than the others" : "", any && b.id().equals(now), b.exe() != null, b.id());
		}
		content = y - from;
		endList(g);
	}

	private int row(GuiGraphicsExtractor g, int y, int mx, int my, String name, String sub, boolean on, boolean there, String id) {
		if (shown(y, ROW)) {
			int w = pw - 30;
			boolean h = there && Ui.in(mx, my, px + 14, y, w, ROW - 3);
			Ui.box(g, px + 14, y, w, ROW - 3, 8, on || h ? Ui.TILE_HOVER : Ui.TILE, on ? Ui.TEXT : Ui.LINE);
			Ui.text(g, font, name, px + 24, y + 8, there ? Ui.TEXT : Ui.MUTE);
			float sw = Ui.width(font, sub) * 0.85f;
			Ui.textScaled(g, font, sub, Ui.REG, px + 14 + w - 10 - sw - (on ? 16 : 0), y + 9, there ? Ui.DIM : Ui.MUTE, 0.85f);
			if (on) {
				Ui.icon(g, "check", px + 14 + w - 20, y + 7, 10, Ui.GREEN);
			}
			if (there) {
				listHit(px + 14, y, w, ROW - 3, () -> pick(id));
			}
		}
		return y + ROW;
	}
}
