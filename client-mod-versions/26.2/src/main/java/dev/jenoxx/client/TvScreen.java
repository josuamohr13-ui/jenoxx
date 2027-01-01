package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Watch Together bedienen: Seite aussuchen, im Bild klicken und tippen, aufstellen, Freunde einladen. */
public class TvScreen extends Screen {
	/** Name, Adresse, Farbe, Symbol. */
	private record Site(String name, String url, int color, String icon) {}

	private static final List<Site> SITES = List.of(
			new Site("YouTube", "https://www.youtube.com/", 0xFFFF0033, "youtube"),
			new Site("YouTube Music", "https://music.youtube.com/", 0xFFFF0033, "ytmusic"),
			new Site("Twitch", "https://www.twitch.tv/", 0xFF9146FF, "twitch"),
			new Site("Spotify", "https://open.spotify.com/", 0xFF1ED760, "spotify"),
			new Site("SoundCloud", "https://soundcloud.com/", 0xFFFF6A13, "soundcloud"),
			new Site("Kick", "https://kick.com/", 0xFF53FC18, "kick"),
			new Site("TikTok", "https://www.tiktok.com/", 0xFF25F4EE, "tiktok"),
			new Site("Vimeo", "https://vimeo.com/watch", 0xFF1AB7EA, "vimeo"));
	private static final Map<Integer, String> KEYS = Map.ofEntries(Map.entry(GLFW.GLFW_KEY_ENTER, "Enter:13"), Map.entry(GLFW.GLFW_KEY_KP_ENTER, "Enter:13"), Map.entry(GLFW.GLFW_KEY_BACKSPACE, "Backspace:8"),
			Map.entry(GLFW.GLFW_KEY_DELETE, "Delete:46"), Map.entry(GLFW.GLFW_KEY_TAB, "Tab:9"), Map.entry(GLFW.GLFW_KEY_LEFT, "ArrowLeft:37"), Map.entry(GLFW.GLFW_KEY_UP, "ArrowUp:38"),
			Map.entry(GLFW.GLFW_KEY_RIGHT, "ArrowRight:39"), Map.entry(GLFW.GLFW_KEY_DOWN, "ArrowDown:40"), Map.entry(GLFW.GLFW_KEY_HOME, "Home:36"), Map.entry(GLFW.GLFW_KEY_END, "End:35"),
			Map.entry(GLFW.GLFW_KEY_PAGE_UP, "PageUp:33"), Map.entry(GLFW.GLFW_KEY_PAGE_DOWN, "PageDown:34"));

	private record Hit(int x, int y, int w, int h, Runnable action) {}

	private final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private FlatEditBox address;
	/** Flaeche des Bildes. */
	private int vx, vy, vw, vh, px, py, pw, ph;
	private boolean home, people, inPage, down, volume;
	private long movedAt;
	/** Vollbild: das Video fuellt das ganze Spiel. */
	private boolean big;
	private long mouseAt;
	private int lastX, lastY;
	private String shownUrl = "", inviteTo = "";
	private int peopleScroll;
	/** Maus auf dem Bildschirm in der Welt: kein Fenster, Klicks und Tasten gehen auf die Seite. */
	final boolean inWorld;

	public TvScreen(Screen parent) {
		this(parent, false);
	}

	TvScreen(Screen parent, boolean inWorld) {
		super(Component.literal("Watch Together"));
		this.parent = parent;
		this.inWorld = inWorld;
		inPage = inWorld;
		home = !Tv.running();
	}

	/** Aus dem Chat-Menue: gleich mit einer Einladung. */
	static void with(String name) {
		Minecraft mc = Minecraft.getInstance();
		Settings.TV.enabled = true;
		TvScreen s = new TvScreen(null);
		if (Tv.running() && !TvRoom.clean(Tv.now().url()).isEmpty()) {
			TvRoom.invite(name);
			s.people = true;
		} else {
			s.inviteTo = name;
		}
		mc.gui.setScreen(s);
	}

	/** Einladung angenommen: gleich das Bild zeigen. */
	static TvScreen joined() {
		TvScreen s = new TvScreen(null);
		s.home = false;
		return s;
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		Settings.TV.enabled = true;
		mc.gui.setScreen(new TvScreen(mc.gui.screen()));
	}

	@Override
	protected void init() {
		int side = people ? 132 : 0;
		pw = Math.min(width - 12, 760);
		vw = pw - 20 - side;
		vh = vw * 9 / 16;
		int most = Math.min(height - 12, 520) - 82;
		if (vh > most) {
			vh = most;
			vw = vh * 16 / 9;
			pw = vw + 20 + side;
		}
		ph = vh + 82;
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		vx = px + 10;
		vy = py + 38;
		String old = address == null ? "" : address.getValue();
		boolean focus = address != null && address.isFocused();
		address = new FlatEditBox(font, px + 64, py + 10, Math.max(60, pw - 64 - 98), 20, Component.literal("Address"));
		address.setMaxLength(500);
		address.setHint(Component.literal("Paste a link or search on YouTube"));
		address.setValue(old);
		if (inWorld) {
			return;
		}
		big = wantBig();
		if (big) {
			vw = Math.min(width, height * 16 / 9);
			vh = Math.min(height, (vw * 9 + 15) / 16);
			vx = (width - vw) / 2;
			vy = (height - vh) / 2;
			address.setFocused(false);
			inPage = true;
			return;
		}
		addRenderableWidget(address);
		if (focus || home) {
			setInitialFocus(address);
		}
	}

	private boolean wantBig() {
		return !inWorld && !home && Tv.full();
	}

	private void again() {
		clearWidgets();
		init();
	}

	private void go(String url) {
		if (!TvRoom.steer()) {
			return;
		}
		if (TvRoom.open() && !TvRoom.mine()) {
			TvRoom.ask(url, 0, true);
		} else {
			Tv.open(url);
		}
		home = false;
		inPage = true;
		address.setFocused(false);
		setFocused(null);
	}

	private void typed() {
		String s = address.getValue().trim();
		if (s.isEmpty()) {
			return;
		}
		if (s.matches("(?i)(https?://)?[a-z0-9-]+(\\.[a-z0-9-]+)+(/\\S*)?")) {
			go("https://" + s.replaceFirst("(?i)^https?://", ""));
		} else {
			go("https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8));
		}
	}

	// ---------- zeichnen ----------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		hits.clear();
		if (inWorld) {
			Tv.hint(g, !Tv.status.isEmpty() ? Tv.status : ask() ? COOKIES : Tv.now().password() ? "To sign in, a normal browser window opens in a moment." : "Click next to the screen or press Esc to leave", width / 2, height - 46);
			return;
		}
		if (big) {
			g.fill(0, 0, width, height, 0xFF000000);
			video(g, mx, my);
			if (mx != lastX || my != lastY) {
				lastX = mx;
				lastY = my;
				mouseAt = System.currentTimeMillis();
			}
			if (System.currentTimeMillis() - mouseAt < 2000) { // Knopf nur, wenn man die Maus bewegt
				Ui.fill(g, width - 32, 8, 24, 24, 12, 0xB0101013);
				Ui.icon(g, "shrink", width - 26, 14, 12, 0xFFFFFFFF);
				hits.add(new Hit(width - 32, 8, 24, 24, () -> Tv.full(false)));
			}
			return;
		}
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Ui.fill(g, px, py, pw, ph, 16, Ui.pick(0x70101014, 0x70F4F4F8));
		round(g, "home", px + 10, py + 10, home, mx, my, () -> {
			home = !home || !Tv.running();
			again();
		});
		round(g, "arrow_left", px + 34, py + 10, false, mx, my, () -> {
			if (Tv.browser() != null && TvRoom.steer()) {
				Tv.browser().back(() -> minecraft.execute(() -> {
					home = true;
					again();
				}));
			}
		});
		int r = px + pw - 10;
		round(g, "close", r - 20, py + 10, false, mx, my, this::onClose);
		round(g, "users", r - 44, py + 10, people, mx, my, () -> {
			people = !people;
			again();
		});
		round(g, "user", r - 68, py + 10, false, mx, my, Tv::signIn);
		tip(g, r - 68, Tv.signingIn ? "Show the sign-in window" : "Sign in: opens a normal browser window. Your password never goes through the game.", mx, my);
		String u = Tv.now().url();
		if (!u.equals(shownUrl) && !address.isFocused()) {
			shownUrl = u;
			address.setValue(u.startsWith("https://") ? u.replaceFirst("^https://(www\\.)?", "") : "");
			address.moveCursorToStart(false);
		}
		if (Tv.signingIn) {
			signing(g, mx, my);
		} else if (home || !Tv.running()) {
			sites(g, mx, my);
		} else {
			video(g, mx, my);
		}
		if (people) {
			people(g, mx, my);
		}
		controls(g, mx, my);
	}

	private void round(GuiGraphicsExtractor g, String icon, int x, int y, boolean on, int mx, int my, Runnable r) {
		boolean h = Ui.in(mx, my, x, y, 20, 20);
		Ui.box(g, x, y, 20, 20, 10, on ? Ui.BLUE : h ? Ui.TILE_HOVER : Ui.TILE, on ? Ui.BLUE : Ui.LINE);
		int c = on ? Ui.ON_ACCENT : h ? Ui.TEXT : Ui.DIM;
		if (icon.isEmpty()) { // Pause
			Ui.fill(g, x + 7, y + 6, 2, 8, 1, c);
			Ui.fill(g, x + 11, y + 6, 2, 8, 1, c);
		} else {
			Ui.icon(g, icon, x + 5, y + 5, 10, c);
		}
		hits.add(new Hit(x, y, 20, 20, r));
	}

	private void tip(GuiGraphicsExtractor g, int x, String s, int mx, int my) {
		if (Ui.in(mx, my, x, py + 10, 20, 20)) {
			late = () -> {
				int w = Math.min(width - 12, Math.round(Ui.width(font, s) * 0.85f) + 16), at = Math.max(6, Math.min(width - w - 6, x + 10 - w / 2));
				Gfx.push(g);
				Gfx.raise(g);
				Ui.popup(g, at, py + 34, w, 18, 8);
				Ui.textScaled(g, font, Ui.fit(font, s, (int) ((w - 16) / 0.85f)), Ui.REG, at + 8, py + 39.5f, Ui.TEXT, 0.85f);
				Gfx.pop(g);
			};
		}
	}

	private Runnable late;

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		late = null;
		super.extractRenderState(g, mx, my, partialTick);
		if (late != null) {
			late.run();
		}
	}

	private void sites(GuiGraphicsExtractor g, int mx, int my) {
		Ui.fill(g, vx, vy, vw, vh, 10, Ui.pick(0x40000000, 0x18000000));
		String t = !inviteTo.isEmpty() ? "What do you want to watch with " + inviteTo + "?" : "What do you want to watch?";
		boolean may = TvRoom.steer();
		Ui.center(g, font, may ? t : TvRoom.host() + " chooses what is on", vx + vw / 2, vy + Math.max(8, vh / 10), Ui.TEXT);
		int cols = 4, gap = 8, w = Math.min(120, (vw - 32 - gap * (cols - 1)) / cols), h = Math.min(62, (vh - vh / 10 - 50 - gap) / 2), x0 = vx + (vw - cols * w - gap * (cols - 1)) / 2, y0 = vy + vh / 10 + 22;
		for (int i = 0; i < SITES.size(); i++) {
			Site s = SITES.get(i);
			int x = x0 + i % cols * (w + gap), y = y0 + i / cols * (h + gap);
			boolean hov = may && Ui.in(mx, my, x, y, w, h);
			Ui.box(g, x, y, w, h, 12, hov ? Ui.TILE_HOVER : Ui.TILE, hov ? s.color : Ui.LINE);
			int b = Math.min(36, h - 20);
			Ui.icon(g, "app_" + s.icon, x + (w - b) / 2, y + (h - 12 - b) / 2, b, may ? 0xFFFFFFFF : 0x80FFFFFF);
			float k = Math.min(0.85f, (w - 8f) / Ui.width(font, s.name));
			Ui.textScaled(g, font, s.name, Ui.REG, x + (w - Ui.width(font, s.name) * k) / 2, y + h - 12, may ? Ui.TEXT : Ui.MUTE, k);
			if (may) {
				hits.add(new Hit(x, y, w, h, () -> go(s.url)));
			}
		}
		String m = !Tv.status.isEmpty() ? Tv.status : "Runs in your own browser, right inside the game.";
		float k = Math.min(0.85f, (vw - 16f) / Ui.width(font, m));
		Ui.textScaled(g, font, m, Ui.REG, vx + (vw - Ui.width(font, m) * k) / 2, vy + vh - 13, Tv.status.isEmpty() ? Ui.MUTE : PanelScreen.RED, k);
	}

	/** Muss ich als Gast erst die Cookie-Frage der Seite beantworten? */
	private static boolean ask() {
		return Tv.question() && TvRoom.open() && !TvRoom.mine();
	}

	private static final String COOKIES = "Answer the question of the page below, then it starts";

	/** Das Anmelde-Fenster ist offen: sagen, was zu tun ist, und von hier aus fertig sein koennen. */
	private void signing(GuiGraphicsExtractor g, int mx, int my) {
		Ui.fill(g, vx, vy, vw, vh, 10, Ui.pick(0x40000000, 0x18000000));
		int c = vx + vw / 2, y = vy + vh / 2 - 46;
		Ui.icon(g, "user", c - 12, y, 24, Ui.TEXT);
		Ui.center(g, font, "Use the browser window to sign in", c, y + 32, Ui.TEXT);
		String s = "Your password never goes through the game.";
		Ui.textScaled(g, font, s, Ui.REG, c - Ui.width(font, s) * 0.85f / 2, y + 45, Ui.DIM, 0.85f);
		String a = "Show the window", b = "I'm signed in";
		int wa = Ui.width(font, a) + 16, wb = Ui.width(font, b) + 16, right = c + (wa + wb + 6) / 2;
		pill(g, right, y + 62, b, true, mx, my, TvBrowser::signDone);
		pill(g, right - wb - 6, y + 62, a, false, mx, my, TvBrowser::signFront);
	}

	private void video(GuiGraphicsExtractor g, int mx, int my) {
		if (!big) {
			Ui.fill(g, vx - 1, vy - 1, vw + 2, vh + 2, 4, 0xFF000000);
		}
		if (Tv.loading() || !Tv.draw(g, vx, vy, vw, vh)) {
			int a = (int) (System.currentTimeMillis() / 160 % 8);
			for (int i = 0; i < 8; i++) {
				double t = i * Math.PI / 4;
				Ui.fill(g, vx + vw / 2 + (int) Math.round(Math.cos(t) * 12) - 2, vy + vh / 2 + (int) Math.round(Math.sin(t) * 12) - 2, 4, 4, 2, i == a ? 0xFFFFFFFF : 0x50FFFFFF);
			}
		}
		if (!Tv.status.isEmpty()) {
			note(g, Tv.status);
			if (Tv.status.equals(Tv.STOPPED)) {
				String s = "Sign in";
				pill(g, vx + vw / 2 + (Ui.width(font, s) + 16) / 2, vy + 32, s, true, mx, my, Tv::signIn);
			}
		} else if (ask()) {
			note(g, COOKIES);
		} else if (Tv.now().password()) {
			note(g, "To sign in, a normal browser window opens in a moment.");
		} else if (!TvRoom.steer()) {
			note(g, TvRoom.host() + " controls the video");
		}
	}

	private void note(GuiGraphicsExtractor g, String s) {
		int w = Ui.width(font, s) + 18;
		Ui.fill(g, vx + (vw - w) / 2, vy + 8, w, 18, 9, 0xD0101013);
		Ui.center(g, font, s, vx + vw / 2, vy + 13, 0xFFFFFFFF);
	}

	private void controls(GuiGraphicsExtractor g, int mx, int my) {
		Tv.Now n = Tv.now();
		int y = vy + vh + 9, x = vx, r = px + pw - 10;
		boolean may = TvRoom.steer(), run = Tv.running();
		round(g, n.on() ? "" : "play", x, y, false, mx, my, () -> {
			if (TvRoom.open() && !TvRoom.mine()) {
				TvRoom.ask(Tv.now().url(), Tv.position(), !Tv.now().on());
			} else {
				Tv.pause();
			}
		});
		int right = r;
		if (run) {
			right = pill(g, right, y, "Stop", false, mx, my, () -> {
				Tv.close();
				home = true;
				again();
			}) - 6;
		}
		if (run && !home) {
			round(g, "expand", right - 20, y, false, mx, my, () -> Tv.full(true));
			right -= 26;
		}
		boolean world = Settings.TV_WHERE.get() == 1;
		if (minecraft.level != null) {
			right = pill(g, right, y, "Put it here", world && Tv.placed(minecraft), mx, my, () -> {
				Settings.TV_WHERE.set(1);
				Tv.put(minecraft);
				Settings.save();
				minecraft.gui.setScreen(null);
			}) - 4;
			right = pill(g, right, y, "HUD", !world, mx, my, () -> {
				Settings.TV_WHERE.set(0);
				Settings.save();
			}) - 8;
		}
		// Lautstaerke
		int vwid = 54, vx0 = right - vwid;
		Ui.icon(g, "speaker_off", vx0 - 14, y + 5, 10, Settings.TV_VOLUME.get() == 0 ? Ui.TEXT : Ui.MUTE);
		Ui.fill(g, vx0, y + 8, vwid, 4, 2, Ui.TRACK);
		Ui.fill(g, vx0, y + 8, Math.max(4, vwid * Settings.TV_VOLUME.get() / 100), 4, 2, Ui.BLUE);
		Ui.fill(g, vx0 + vwid * Settings.TV_VOLUME.get() / 100 - 4, y + 6, 8, 8, 4, 0xFFFFFFFF);
		volX = vx0;
		volY = y;
		if (volume) {
			setVolume(mx);
		}
		// Titel und Stelle
		int tx = x + 28, tw = vx0 - 22 - tx;
		if (tw > 30 && run) {
			Ui.text(g, font, Ui.fit(font, Tv.title(), tw), tx, y + 2, Ui.TEXT);
			if (n.dur() > 0) {
				String at = clock(Tv.position()) + " / " + clock(n.dur());
				int aw = Math.round(Ui.width(font, at) * 0.75f);
				Ui.textScaled(g, font, at, Ui.REG, tx, y + 13, Ui.MUTE, 0.75f);
				int bx = tx + aw + 6, bw = tw - aw - 6;
				if (bw > 20) {
					Ui.fill(g, bx, y + 14, bw, 4, 2, Ui.TRACK);
					Ui.fill(g, bx, y + 14, Math.max(4, (int) (bw * Math.min(1, Tv.position() / n.dur()))), 4, 2, may ? Ui.BLUE : Ui.MUTE);
					if (may) {
						hits.add(new Hit(bx, y + 11, bw, 10, () -> {
							double to = Math.max(0, Math.min(1, (clickX - bx) / bw)) * n.dur();
							if (TvRoom.open() && !TvRoom.mine()) {
								TvRoom.ask(Tv.now().url(), to, Tv.now().on());
							} else {
								Tv.skip(to - Tv.position());
							}
						}));
					}
				}
			} else if (n.media()) {
				Ui.textScaled(g, font, "LIVE", Ui.BOLD, tx, y + 13, PanelScreen.RED, 0.75f);
			}
		}
	}

	private int volX, volY;
	private double clickX;

	private void setVolume(double mx) {
		Settings.TV_VOLUME.set((int) Math.round(Math.max(0, Math.min(1, (mx - volX) / 54)) * 100));
	}

	static String clock(double s) {
		int t = (int) Math.max(0, s);
		return t >= 3600 ? String.format("%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60) : String.format("%d:%02d", t / 60, t % 60);
	}

	/** Knopf, der rechts an x endet; gibt seine linke Kante zurueck. */
	private int pill(GuiGraphicsExtractor g, int right, int y, String s, boolean on, int mx, int my, Runnable r) {
		int w = Ui.width(font, s) + 16, x = right - w;
		boolean h = Ui.in(mx, my, x, y, w, 20);
		Ui.box(g, x, y, w, 20, 10, on ? Ui.BLUE : h ? Ui.TILE_HOVER : Ui.TILE, on ? Ui.BLUE : Ui.LINE);
		Ui.text(g, font, s, x + 8, y + 6, on ? Ui.ON_ACCENT : Ui.TEXT);
		hits.add(new Hit(x, y, w, 20, r));
		return x;
	}

	private void people(GuiGraphicsExtractor g, int mx, int my) {
		int x = vx + vw + 8, w = px + pw - 10 - x, y = vy, end = vy + vh;
		Ui.fill(g, x, y, w, vh, 10, Ui.pick(0x40000000, 0x18000000));
		y += 8;
		String say = !TvRoom.answer().isEmpty() ? TvRoom.answer() : TvRoom.testServer() ? "Test version: you only find friends who use the test version too." : "";
		if (!say.isEmpty()) { // unten: was der Server zu meiner Einladung sagt
			var lines = font.split(Ui.c(say, Ui.REG), Math.round((w - 16) / 0.85f));
			end -= lines.size() * 9 + 8;
			for (int i = 0; i < lines.size(); i++) {
				Gfx.push(g);
				Gfx.translate(g, x + 8, end + 4 + i * 9);
				Gfx.scale(g, 0.85f);
				Txt.drawString(g, font, lines.get(i), 0, 0, !TvRoom.answer().isEmpty() && TvRoom.bad() ? PanelScreen.RED : Ui.DIM, false);
				Gfx.pop(g);
			}
		}
		if (!FriendClient.connected()) {
			for (var l : font.split(Ui.c("Turn on JenoXx Friends to watch with others.", Ui.REG), w - 16)) {
				Txt.drawString(g, font, l, x + 8, y, Ui.DIM, false);
				y += 11;
			}
			return;
		}
		if (TvRoom.open()) {
			Ui.text(g, font, "Watching", Ui.BOLD, x + 8, y, Ui.TEXT);
			y += 13;
			for (String n : TvRoom.who()) {
				if (y + 16 > end) {
					return;
				}
				boolean h = Ui.in(mx, my, x + 4, y, w - 8, 16), host = n.equals(TvRoom.host());
				face(g, n, x + 8, y + 2);
				Ui.text(g, font, Ui.fit(font, n, w - 54), x + 25, y + 4, Ui.TEXT);
				if (host) {
					Ui.icon(g, "star", x + w - 17, y + 3, 9, Ui.TEXT);
				} else if (TvRoom.mine() && h) {
					Ui.icon(g, "star", x + w - 29, y + 3, 9, Ui.DIM);
					Ui.icon(g, "close", x + w - 16, y + 4, 8, PanelScreen.RED);
					hits.add(new Hit(x + w - 32, y, 14, 16, () -> TvRoom.makeHost(n)));
					hits.add(new Hit(x + w - 18, y, 14, 16, () -> TvRoom.kick(n)));
				}
				y += 17;
			}
			if (TvRoom.mine() && y + 16 < end) {
				boolean h = Ui.in(mx, my, x + 4, y, w - 8, 16);
				Ui.box(g, x + 8, y + 2, 11, 11, 4, TvRoom.free() ? Ui.BLUE : h ? Ui.TILE_HOVER : Ui.TILE, TvRoom.free() ? Ui.BLUE : Look.alpha(Ui.TEXT, 0x60));
				if (TvRoom.free()) {
					Ui.icon(g, "check", x + 10, y + 4, 7, Ui.ON_ACCENT);
				}
				Ui.textScaled(g, font, Ui.fit(font, "Everyone can control", (int) ((w - 32) / 0.85f)), Ui.REG, x + 25, y + 4.5f, Ui.DIM, 0.85f);
				hits.add(new Hit(x + 4, y, w - 8, 16, () -> TvRoom.setFree(!TvRoom.free())));
				y += 18;
			} else if (!TvRoom.mine() && y + 16 < end) {
				pill(g, x + 8 + Ui.width(font, "Leave") + 16, y, "Leave", false, mx, my, Tv::close);
				return;
			}
			y += 4;
		}
		if (y + 14 > end) {
			return;
		}
		Ui.text(g, font, "Invite", Ui.BOLD, x + 8, y, Ui.TEXT);
		y += 13;
		boolean ready = Tv.running() && !TvRoom.clean(Tv.now().url()).isEmpty();
		if (!ready) {
			for (var l : font.split(Ui.c("Open a video or song first.", Ui.REG), w - 16)) {
				Txt.drawString(g, font, l, x + 8, y, Ui.MUTE, false);
				y += 11;
			}
			return;
		}
		List<String> l = new ArrayList<>();
		for (var f : FriendClient.state().friends) {
			if (f.online && !TvRoom.who().contains(f.name)) {
				l.add(f.name);
			}
		}
		if (minecraft.level != null) {
			for (var p : minecraft.level.players()) {
				String n = p.getName().getString();
				if (p != minecraft.player && !l.contains(n) && !TvRoom.who().contains(n) && FriendClient.usesJenoXx(n)) {
					l.add(n);
				}
			}
		}
		if (l.isEmpty()) {
			Ui.text(g, font, Ui.fit(font, "Nobody is online", w - 16), x + 8, y, Ui.MUTE);
			return;
		}
		peopleScroll = Math.max(0, Math.min(l.size() - 1, peopleScroll));
		for (int i = peopleScroll; i < l.size() && y + 17 <= end; i++) {
			String n = l.get(i);
			boolean h = Ui.in(mx, my, x + 4, y, w - 8, 16);
			Ui.fill(g, x + 4, y, w - 8, 16, 6, h ? Ui.TILE_HOVER : 0);
			face(g, n, x + 8, y + 2);
			Ui.text(g, font, Ui.fit(font, n, w - 46), x + 25, y + 4, Ui.TEXT);
			Ui.icon(g, TvRoom.ASKED.contains(n) ? "check" : "plus", x + w - 17, y + 4, 9, h ? Ui.TEXT : Ui.DIM);
			hits.add(new Hit(x + 4, y, w - 8, 16, () -> {
				TvRoom.invite(n);
			}));
			y += 17;
		}
	}

	private static void face(GuiGraphicsExtractor g, String name, int x, int y) {
		var head = Heads.get(name);
		if (head != null) {
			Gfx.blit(g, head, x, y, 12, 12);
		} else {
			Ui.fill(g, x, y, 12, 12, 4, Ui.TILE_HOVER);
		}
	}

	@Override
	public void tick() {
		if (big != wantBig()) {
			again();
		}
		if (inWorld && (!Tv.running() || !Tv.placed(minecraft))) {
			onClose();
			return;
		}
		// Aus dem Chat eingeladen: sobald ein Video offen ist, geht die Einladung raus
		if (!inviteTo.isEmpty() && Tv.running() && Tv.now().media() && !TvRoom.clean(Tv.now().url()).isEmpty()) {
			TvRoom.invite(inviteTo);
			inviteTo = "";
		}
	}

	// ---------- Maus und Tasten ----------

	private boolean page(double mx, double my) {
		if (inWorld) {
			double[] p = Tv.browser() == null ? null : Tv.at(minecraft, mx, my, width, height);
			if (p != null) {
				spot = p;
			}
			return p != null;
		}
		return !home && Tv.browser() != null && Ui.in(mx, my, vx, vy, vw, vh); // auch als Gast: Cookie-Frage, Werbung, Anmelden
	}

	/** Zuletzt getroffene Stelle der Seite in der Welt. */
	private double[] spot = {0.5, 0.5};

	private double x(double mx) {
		return inWorld ? spot[0] * Tv.PAGE_W : (mx - vx) * Tv.PAGE_W / vw;
	}

	private double y(double my) {
		return inWorld ? spot[1] * Tv.PAGE_H : (my - vy) * Tv.PAGE_H / vh;
	}

	@Override
	public void mouseMoved(double mx, double my) {
		long t = System.nanoTime();
		if (!TvWindow.dragging() && page(mx, my) && t - movedAt > 25_000_000L) {
			movedAt = t;
			Tv.browser().mouse("mouseMoved", x(mx), y(my), down ? 0 : -1, down ? 1 : 0);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		double mx = mouseX, my = mouseY;
		clickX = mx;
		if (inWorld && !page(mx, my)) {
			if (!TvWindow.grab(minecraft, mx / width, my / height, null, false)) {
				onClose();
			}
			return true;
		}
		if (button == 0) {
			if (!inWorld && !big && Ui.in(mx, my, volX - 4, volY, 62, 20)) {
				volume = true;
				setVolume(mx);
				return true;
			}
			for (int i = hits.size() - 1; i >= 0; i--) {
				Hit h = hits.get(i);
				if (Ui.in(mx, my, h.x, h.y, h.w, h.h)) {
					MenuFrame.click();
					h.action.run();
					return true;
				}
			}
			if (page(mx, my)) {
				inPage = true;
				address.setFocused(false);
				setFocused(null);
				down = true;
				Tv.browser().mouse("mousePressed", x(mx), y(my), 0, 1);
				return true;
			}
		}
		inPage = false;
		return super.mouseClicked(In.mb(mouseX, mouseY, button), In.dbl);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		double mx = mouseX, my = mouseY;
		if (TvWindow.drop()) {
			return true;
		}
		if (volume) {
			volume = false;
			Settings.save();
		}
		if (down && button == 0) {
			down = false;
			if (Tv.browser() != null) {
				Tv.browser().mouse("mouseReleased", x(mx), y(my), 0, 1);
			}
		}
		return super.mouseReleased(In.mb(mouseX, mouseY, button));
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (TvWindow.wheel(dy)) {
			return true;
		}
		if (page(mx, my)) {
			Tv.browser().wheel(x(mx), y(my), -dy * 100);
		} else if (people && mx > vx + vw) {
			peopleScroll -= (int) Math.signum(dy);
		}
		return true;
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent jxChar) {
		char codePoint = (char) jxChar.codepoint();
		if (inPage && Tv.browser() != null) {
			if (!Tv.now().password()) {
				Tv.browser().type(String.valueOf(codePoint));
			}
			return true;
		}
		return super.charTyped(jxChar);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int keyCode = jxKey.key(), scanCode = jxKey.scancode(), modifiers = jxKey.modifiers();
		if (keyCode == GLFW.GLFW_KEY_ESCAPE && big) {
			Tv.full(false);
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
			onClose();
			return true;
		}
		if (address.isFocused() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
			typed();
			return true;
		}
		if (inPage && Tv.browser() != null) {
			String k = KEYS.get(keyCode);
			if (k != null) {
				Tv.browser().key(k.substring(0, k.indexOf(':')), Integer.parseInt(k.substring(k.indexOf(':') + 1)));
			} else if (keyCode == GLFW.GLFW_KEY_V && (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0 && !Tv.now().password()) {
				Tv.browser().type(minecraft.keyboardHandler.getClipboard());
			}
			return true;
		}
		return super.keyPressed(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, modifiers));
	}

	@Override
	public void removed() {
		TvWindow.drop();
		TvWindow.cursor(minecraft, 0);
	}

	@Override
	public void onClose() {
		Settings.save();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
