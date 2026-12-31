package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Einen Fehler mit Log und Mods melden, die Frage nach einem Absturz und einmal beim Start die Frage, ob das von selbst gehen darf. */
public class BugScreen extends PanelScreen {
	private static final int WRITE = 0, CRASH = 1, ASK = 2;
	private final int mode;
	private final Path crash;
	private FlatEditBox text;
	private String typed = "";
	private boolean log = true, mods = true, sent;

	/** crash = null: selbst etwas schreiben. */
	static void open() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		mc.gui.setScreen(new BugScreen(mc.gui.screen(), null));
	}

	static BugScreen ask(Screen parent) {
		return new BugScreen(parent, null, ASK);
	}

	public BugScreen(Screen parent, Path crash) {
		this(parent, crash, crash == null ? WRITE : CRASH);
	}

	private BugScreen(Screen parent, Path crash, int mode) {
		super(parent, mode == WRITE ? "Report a bug" : mode == CRASH ? "Minecraft crashed last time" : "Help us fix bugs", 370, mode == WRITE ? 252 : 226);
		this.crash = crash;
		this.mode = mode;
	}

	private void done() {
		sent = true;
		rebuild();
	}

	@Override
	protected void build() {
		int right = px + pw - 16, by = py + ph - 30;
		text = null;
		if (sent) {
			button(right - 80, by, 80, "Done", 1, this::onClose);
			return;
		}
		if (mode == ASK) {
			button(right - 150, by, 150, "Send automatically", 1, () -> {
				BugReport.answer(true);
				onClose();
			});
			button(right - 250, by, 94, "Ask me first", 0, () -> {
				BugReport.answer(false);
				onClose();
			});
			return;
		}
		if (mode == CRASH) {
			button(right - 116, by, 116, "Always send", 1, () -> {
				BugReport.answer(true);
				BugReport.send(crash);
				done();
			});
			button(right - 214, by, 92, "Only this one", 0, () -> {
				BugReport.answer(false);
				BugReport.send(crash);
				done();
			});
			button(right - 294, by, 74, "Don't send", 0, () -> {
				BugReport.answer(false);
				onClose();
			});
			return;
		}
		text = new FlatEditBox(font, px + 16, py + 56, pw - 32, 20, Component.literal("What is broken?"));
		text.setMaxLength(400);
		text.setHint(Component.literal("e.g. The mini player is black after a restart"));
		text.setValue(typed);
		text.setResponder(s -> typed = s);
		addRenderableWidget(text);
		setInitialFocus(text);
		button(right - 100, by, 100, "Send", 1, () -> {
			if (typed.trim().length() >= 5) {
				BugReport.post("report", BugReport.clean(typed), log, mods, null);
				done();
			}
		});
		button(right - 176, by, 70, "Cancel", 0, this::onClose);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		int w = pw - 36;
		if (sent) {
			Ui.icon(g, "check", px + pw / 2 - 10, py + ph / 2 - 38, 20, OK);
			Ui.center(g, font, FriendClient.connected() ? "Thank you! We take a look at it." : "Thank you! It is sent when you are connected.", px + pw / 2, py + ph / 2 - 6, Ui.TEXT);
			return;
		}
		if (mode == ASK) {
			int y = para(g, "When something in the JenoXx Client breaks, it can tell the JenoXx team by itself. Then we can fix it faster.", px + 18, py + 38, w, Ui.TEXT);
			y = para(g, "We get the error, the game log, the list of your mods and which system you use, together with your player name.", px + 18, y + 6, w, Ui.DIM);
			para(g, "Chat, servers, folder names and passwords are taken out first. You can change this any time in the settings.", px + 18, y + 6, w, Ui.DIM);
			extras(g, py + ph - 92, mx, my);
			look(g, px + 18, py + ph - 48, mx, my);
			return;
		}
		if (mode == CRASH) {
			int y = para(g, "Do you want to send the crash to the JenoXx team, so we can fix it?", px + 18, py + 38, w, Ui.TEXT);
			para(g, "We get the crash report, the game log, the list of your mods and which system you use, together with your player name. Chat, servers, folder names and passwords are taken out first.", px + 18, y + 6, w, Ui.DIM);
			extras(g, py + ph - 92, mx, my);
			look(g, px + 18, py + ph - 48, mx, my);
			return;
		}
		para(g, "Tell the JenoXx team what is broken.", px + 18, py + 38, w, Ui.DIM);
		row(g, py + 86, "Game log", "What the game wrote since the start", log, mx, my, () -> log = !log);
		row(g, py + 110, "Mod list", LogBundle.mods().size() + " mods with their versions", mods, mx, my, () -> mods = !mods);
		extras(g, py + 136, mx, my);
		small(g, "Chat, servers, folder names and passwords are taken out first.", px + 18, py + 177, Ui.MUTE, w);
		look(g, px + 18, py + 191, mx, my);
		int n = ErrorWatch.count();
		if (n > 0) {
			small(g, n == 1 ? "1 error since the start" : n + " errors since the start", px + 18, py + ph - 23, RED, pw - 210);
		} else if (!typed.isEmpty() && typed.trim().length() < 5) {
			small(g, "Write a little more.", px + 18, py + ph - 23, Ui.MUTE, pw - 210);
		}
	}

	private void row(GuiGraphicsExtractor g, int y, String name, String what, boolean on, int mx, int my, Runnable r) {
		boolean hov = Ui.in(mx, my, px + 16, y, pw - 32, 21);
		Ui.box(g, px + 16, y, pw - 32, 21, 8, hov ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
		check(g, px + 22, y + 5, on ? 1 : 0, hov);
		Ui.text(g, font, name, Ui.BOLD, px + 40, y + 7, Ui.TEXT);
		int nx = px + 48 + Ui.width(font, name, Ui.BOLD);
		small(g, what, nx, y + 7, Ui.DIM, px + pw - 24 - nx);
		hit(px + 16, y, pw - 32, 21, r);
	}

	/** Freiwillige Extras (ReportExtra): alles aus, bis man es antippt. Gilt auch fuer spaetere Berichte. */
	private void extras(GuiGraphicsExtractor g, int y, int mx, int my) {
		small(g, "Also send, if you like:", px + 18, y, Ui.DIM, pw - 36);
		int n = ReportExtra.ALL.length, x = px + 16;
		float room = pw - 32 - 5 * (n - 1);
		for (String s : ReportExtra.NAMES) {
			room -= Ui.width(font, s) * 0.85f + 25;
		}
		for (int i = 0; i < n; i++) {
			int w = (int) (Ui.width(font, ReportExtra.NAMES[i]) * 0.85f + 25 + Math.max(0, room / n));
			Setting s = ReportExtra.ALL[i];
			boolean hov = Ui.in(mx, my, x, y + 12, w, 19);
			Ui.box(g, x, y + 12, w, 19, 8, hov ? Ui.TILE_HOVER : Ui.TILE, s.bool() ? OK : Ui.LINE);
			check(g, x + 5, y + 16, s.bool() ? 1 : 0, hov);
			small(g, ReportExtra.NAMES[i], x + 19, y + 18, s.bool() ? Ui.TEXT : Ui.DIM, w - 19);
			hit(x, y + 12, w, 19, () -> {
				s.set(s.bool() ? 0 : 1);
				Settings.save();
			});
			x += w + 5;
		}
	}

	/** Zeigt den ganzen Bericht als Textdatei, bevor er weggeht. */
	private void look(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
		String s = "See what is sent";
		int w = Math.round(Ui.width(font, s) * 0.85f);
		boolean hov = Ui.in(mx, my, x - 2, y - 3, w + 4, 14);
		small(g, s, x, y, hov ? Ui.TEXT : Ui.BLUE_TEXT, 300);
		g.fill(x, y + 9, x + w, y + 10, Look.alpha(hov ? Ui.TEXT : Ui.BLUE_TEXT, 0x70));
		hit(x - 2, y - 3, w + 4, 14, () -> {
			boolean all = mode != WRITE;
			try {
				Path p = minecraft.gameDirectory.toPath().resolve("jenoxx-report.txt");
				Files.writeString(p, LogBundle.readable(LogBundle.collect(all || log, all || mods, crash)));
				net.minecraft.util.Util.getPlatform().openFile(p.toFile());
			} catch (IOException e) {
				JenoXxClient.LOGGER.warn("Could not write the preview", e);
			}
		});
	}
}
