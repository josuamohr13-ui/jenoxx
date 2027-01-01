package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;

import net.fabricmc.fabric.api.client.screen.v1.Screens;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Wo spielen meine Freunde gerade? Offene Welten und Server von JenoXx-Freunden mit einem Knopf zum Beitreten: rechts in der
 * Server-Liste, als eigene Seite und ueber den Knopf "Friend Worlds" im Hauptmenue. Zeigt nur, was ein Freund teilt.
 */
final class FriendGames {
	/** locked = Welt nur mit Einladung (die Adresse kennt dann nur, wer eingeladen ist). */
	record Game(String title, String address, boolean world, boolean locked, List<String> who) {}

	private static final class Info {
		volatile ServerPreview.Result result;
		volatile long at;
		ServerPreview.Result shown;
		Identifier icon;
	}

	private record Hit(int x, int y, int w, int h, Runnable action) {}

	static final int ROW = 34;
	private static final Map<String, Info> INFO = new HashMap<>();
	private static final Map<String, Long> ASKED = new HashMap<>();
	private static final List<Hit> HITS = new ArrayList<>();
	private static Button title;
	private static Screen titleOf;

	private FriendGames() {}

	// ---------- Was gibt es gerade ----------

	static List<Game> list() {
		List<Game> out = new ArrayList<>();
		Map<String, Game> servers = new java.util.TreeMap<>();
		for (FriendClient.Friend f : FriendClient.state().friends) {
			if (!f.online) {
				continue;
			}
			if (!f.host.isEmpty() || f.hostMode == 2) {
				out.add(new Game(f.name + "'s world", f.host, true, f.host.isEmpty(), List.of(f.name)));
			} else if (joinable(f.where)) {
				String a = clean(f.where);
				servers.computeIfAbsent(a, k -> new Game(k, k, false, false, new ArrayList<>())).who().add(f.name);
			}
		}
		List<Game> s = new ArrayList<>(servers.values());
		s.sort((a, b) -> b.who().size() - a.who().size());
		out.addAll(s);
		return out;
	}

	private static String clean(String a) {
		String s = a.trim().toLowerCase(Locale.ROOT);
		return s.endsWith(":25565") ? s.substring(0, s.length() - 6) : s;
	}

	/** Ist das die Adresse eines Servers, auf den man auch selbst kommt (kein Text wie "Singleplayer", kein Heimnetz)? */
	static boolean joinable(String where) {
		String a = where == null ? "" : clean(where);
		if (!a.matches("[a-z0-9_.-]+\\.[a-z0-9-]+(:\\d{1,5})?|\\[[0-9a-f:]+](:\\d{1,5})?")) {
			return false;
		}
		return !a.matches("(127|10)\\..*|192\\.168\\..*|172\\.(1[6-9]|2\\d|3[01])\\..*|169\\.254\\..*|0\\..*|.*\\.local(:\\d+)?|\\[(::1|fe80|f[cd]).*");
	}

	/** Spiele ich schon dort? */
	private static boolean here(Game g) {
		var s = Minecraft.getInstance().getCurrentServer();
		return !g.world() && Minecraft.getInstance().level != null && s != null && clean(s.ip).equals(g.address());
	}

	static void join(Game g) {
		if (g.locked()) {
			String who = g.who().get(0);
			if (asked(who) == 0) {
				ASKED.put(who, System.currentTimeMillis());
				FriendClient.message(who, "Can I join your world?");
			}
			return;
		}
		if (g.world()) {
			HostWorld.join(g.address());
		} else {
			HostWorld.joinServer(g.address());
		}
	}

	private static long asked(String who) {
		Long t = ASKED.get(who);
		return t == null || System.currentTimeMillis() - t > 60_000 ? 0 : t;
	}

	private static Info info(String address) {
		Info i = INFO.computeIfAbsent(address, k -> new Info());
		if (System.currentTimeMillis() - i.at > 45_000) {
			i.at = System.currentTimeMillis();
			Thread t = new Thread(() -> i.result = ServerPreview.ask(address), "JenoXx-FriendServer");
			t.setDaemon(true);
			t.start();
		}
		if (i.shown != i.result) {
			i.shown = i.result;
			if (i.shown.icon() != null && i.icon == null) {
				i.icon = ServerPreview.texture(i.shown.icon());
			}
		}
		return i;
	}

	// ---------- Eine Zeile ----------

	static String action(Game g) {
		return here(g) ? "Here" : !g.locked() ? "Join" : asked(g.who().get(0)) != 0 ? "Asked" : "Ask";
	}

	/** Zeichnet die Zeile; gibt die Flaeche des Knopfes zurueck {x, y, w, h}. */
	static int[] row(GuiGraphicsExtractor g, Font font, Game a, int x, int y, int w, int mx, int my) {
		boolean hov = Ui.in(mx, my, x, y, w, ROW - 4);
		Ui.fill(g, x, y, w, ROW - 4, 9, hov ? Ui.TILE_HOVER : Ui.TILE);
		String sub;
		if (a.world()) {
			var head = Heads.get(a.who().get(0));
			if (head != null) {
				Gfx.blit(g, head, x + 5, y + 5, 20, 20);
			} else {
				Ui.icon(g, "user", x + 8, y + 8, 14, Ui.DIM);
			}
			sub = a.locked() ? "Only with an invite" : "Open world";
		} else {
			Info i = info(a.address());
			if (i.icon != null) {
				Gfx.blit(g, i.icon, x + 5, y + 5, 20, 20);
			} else {
				Ui.icon(g, "server", x + 8, y + 8, 14, Ui.DIM);
			}
			var r = i.result;
			sub = r == null ? "" : !r.error().isEmpty() ? "Not reachable" : r.ping() + " ms";
		}
		String b = action(a);
		boolean can = b.equals("Join") || b.equals("Ask");
		int bw = Ui.width(font, b) + 16, bx = x + w - bw - 6, by = y + 7;
		boolean bh = can && Ui.in(mx, my, bx, by, bw, 16);
		Ui.fill(g, bx, by, bw, 16, 8, b.equals("Join") ? (bh ? Ui.BLUE_HI : Ui.BLUE) : bh ? Ui.TILE_HOVER : Ui.FIELD);
		Ui.center(g, font, b, bx + bw / 2, by + 4, b.equals("Join") ? Ui.ON_ACCENT : can ? Ui.TEXT : Ui.MUTE);
		int tx = x + 30, room = bx - 6 - tx;
		Ui.text(g, font, Ui.fit(font, a.title(), room), tx, y + 5, Ui.TEXT);
		if (!a.world()) { // wer ist dort: kleine Koepfe, dahinter die Namen
			int n = 0;
			for (String who : a.who()) {
				if (n >= 4) {
					break;
				}
				var head = Heads.get(who);
				if (head != null) {
					Gfx.blit(g, head, tx + n * 10, y + 17, 8, 8);
					n++;
				}
			}
			String names = String.join(", ", a.who()) + (sub.isEmpty() ? "" : "  \u00b7  " + sub);
			Ui.textScaled(g, font, Ui.fit(font, names, (int) ((room - n * 10 - 2) / 0.8f)), Ui.REG, tx + n * 10 + (n > 0 ? 2 : 0), y + 18, Ui.DIM, 0.8f);
		} else {
			Ui.textScaled(g, font, Ui.fit(font, sub, (int) (room / 0.8f)), Ui.REG, tx, y + 18, a.locked() ? Ui.MUTE : Ui.GREEN_HI, 0.8f);
		}
		return new int[] {bx, by, bw, 16};
	}

	// ---------- Rechts in der Server-Liste ----------

	private static boolean panel(Screen s) {
		return Settings.CL_FRIEND_GAMES.bool() && s instanceof JoinMultiplayerScreen && room(s) >= 128;
	}

	private static int room(Screen s) {
		return Math.min(190, s.width / 2 - 156 - 12);
	}

	static void render(Screen s, GuiGraphicsExtractor g, int mx, int my) {
		if (title != null && titleOf == s) {
			title.setMessage(Component.literal(label()));
		}
		HITS.clear();
		if (!panel(s)) {
			return;
		}
		Look.update();
		Font font = Minecraft.getInstance().font;
		List<Game> all = list();
		int w = room(s), x = s.width - w - 6, y = 38, most = Math.max(1, (s.height - 66 - y - 30) / ROW), n = Math.min(most, all.size());
		int h = 28 + (n == 0 ? 30 : n * ROW + 2);
		Ui.box(g, x, y, w, h, 14, Look.dark() ? 0xD0141416 : 0xE8F4F4F6, Ui.PANEL_RING);
		Ui.text(g, font, Ui.fit(font, "Friends playing", w - 46), Ui.BOLD, x + 10, y + 10, Ui.TEXT);
		boolean more = Ui.in(mx, my, x + w - 24, y + 5, 18, 18);
		Ui.iconButton(g, "friends", x + w - 24, y + 5, 18, more, Ui.TILE_HOVER, Ui.DIM);
		HITS.add(new Hit(x + w - 24, y + 5, 18, 18, () -> open(s)));
		if (n == 0) {
			String t = !FriendClient.connected() ? "Not connected to JenoXx" : "No friend is on a server";
			Ui.textScaled(g, font, Ui.fit(font, t, (int) ((w - 20) / 0.85f)), Ui.REG, x + 10, y + 32, Ui.MUTE, 0.85f);
		}
		for (int i = 0; i < n; i++) {
			Game a = all.get(i);
			int[] b = row(g, font, a, x + 5, y + 26 + i * ROW, w - 10, mx, my);
			HITS.add(new Hit(b[0], b[1], b[2], b[3], () -> join(a)));
		}
		if (all.size() > n) {
			Ui.textScaled(g, font, "+" + (all.size() - n), Ui.REG, x + w - 40, y + 11, Ui.DIM, 0.85f);
		}
	}

	static boolean click(Screen s, double mx, double my, int button) {
		if (button != 0 || !panel(s)) {
			return false;
		}
		for (Hit h : List.copyOf(HITS)) {
			if (Ui.in(mx, my, h.x, h.y, h.w, h.h)) {
				MenuFrame.click();
				h.action.run();
				return true;
			}
		}
		return false;
	}

	// ---------- Hauptmenue ----------

	static String label() {
		int n = 0;
		for (Game g : list()) {
			n += g.world() ? 1 : 0;
		}
		return n == 0 ? "Friend Worlds" : "Friend Worlds (" + n + ")";
	}

	/** "Multiplayer" teilt sich die Zeile mit "Friend Worlds"; in einer schmalen Server-Liste steht oben rechts ein Knopf. */
	static void onInit(Minecraft mc, Screen s) {
		title = null;
		if (!Settings.CL_FRIEND_GAMES.bool()) {
			return;
		}
		List<AbstractWidget> all = Screens.getWidgets(s);
		if (s instanceof JoinMultiplayerScreen && !panel(s)) {
			all.add(Button.builder(Component.literal("Friends"), b -> open(s)).bounds(s.width - 66, 6, 60, 20).build());
		}
		if (!(s instanceof TitleScreen)) {
			return;
		}
		for (AbstractWidget w : all) {
			if (w.getMessage().getContents() instanceof TranslatableContents tc && tc.getKey().equals("menu.multiplayer") && w.getWidth() >= 150) {
				int half = (w.getWidth() - 4) / 2;
				Button b = Button.builder(Component.literal(label()), q -> open(s)).bounds(w.getX() + w.getWidth() - half, w.getY(), half, w.getHeight()).build();
				w.setWidth(half);
				all.add(b);
				title = b;
				titleOf = s;
				return;
			}
		}
	}

	static void open(Screen parent) {
		Minecraft.getInstance().gui.setScreen(new FriendGamesScreen(parent));
	}
}
