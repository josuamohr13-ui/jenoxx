package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * Eigene Chat-Fenster neben dem normalen Chat. Jedes Fenster hat Tabs, jeder Tab zeigt nur Nachrichten, die zu seinen
 * Filtern passen ({@link ChatFilter}). Ist der Chat offen, haben sie eine Leiste mit Tabs, Stift (Filter), Zahnrad
 * (Einstellungen) und Schloss und lassen sich verschieben und in der Groesse ziehen. Bearbeitet werden sie im {@link ChatWindowScreen}.
 */
public final class ChatWindows {
	static final int BAR = 15, MAX = 6, MAX_TABS = 8;
	private static final int KEEP = 200, LINE = 9, PAD = 4;
	private static final int INK = 0xFFF5F5F7, SOFT = 0xFFB4B4BC;

	static final class Msg {
		Component text;
		final String plain;
		final Component original;
		long at;
		int count = 1;
		private int width;
		private List<FormattedCharSequence> lines;

		Msg(Component c, String plain, long at) {
			this.original = c;
			this.text = at > 0 ? ChatFeatures.stamp(c) : c;
			this.plain = plain;
			this.at = at;
		}

		List<FormattedCharSequence> lines(Font f, int w) {
			if (lines == null || width != w) {
				lines = f.split(text, w);
				width = w;
			}
			return lines;
		}
	}

	static final class Tab {
		String name = "Chat";
		final List<ChatFilter> filters = new ArrayList<>();
		/** Passende Nachrichten nicht mehr im normalen Chat zeigen. */
		boolean hide;
		/** Ton bei neuen Nachrichten (0 = aus, sonst {@link #SOUNDS}) und Meldung oben rechts. */
		int sound;
		boolean popup;
		private long popped;
		/** Neueste zuerst. */
		final List<Msg> messages = new ArrayList<>();
		int unread;
		int scroll;

		boolean wants(Component c, String text) {
			boolean hit = false, show = false;
			for (ChatFilter f : filters) {
				if (f.hide) {
					if (f.test(c, text)) {
						return false;
					}
				} else {
					show = true;
					hit = hit || f.test(c, text);
				}
			}
			return show ? hit : !filters.isEmpty(); // nur Ausblende-Filter: alles andere zeigen
		}

		/** 0 = aus, 1 = zeigen, 2 = ausblenden. */
		int state(String preset) {
			for (ChatFilter f : filters) {
				if (f.type.equals(preset)) {
					return f.hide ? 2 : 1;
				}
			}
			return 0;
		}

		/** Naechster Zustand einer Vorlage: aus - zeigen - ausblenden - aus. */
		void cycle(String preset) {
			int s = state(preset);
			filters.removeIf(f -> f.type.equals(preset));
			if (s < 2) {
				filters.add(new ChatFilter(preset, "", s == 1));
			}
		}

		void add(ChatFilter n) {
			filters.removeIf(f -> f.type.equals(n.type) && f.value.equalsIgnoreCase(n.value));
			filters.add(n);
		}
	}

	static final class Win {
		/** Lage als Anteil des freien Platzes (0..1) - passt so bei jeder Fenstergroesse. */
		double fx = 1, fy = 0.35;
		int w = 210, h = 110, opacity = 45, scale = 100;
		boolean locked, always;
		int active;
		final List<Tab> tabs = new ArrayList<>();

		Tab tab() {
			active = Math.max(0, Math.min(active, tabs.size() - 1));
			return tabs.get(active);
		}

		int width(int gw) {
			return Math.min(w, gw - 4);
		}

		int height(int gh) {
			return Math.min(h, gh - 20);
		}

		int x(int gw) {
			return 2 + (int) Math.round(fx * Math.max(0, gw - 4 - width(gw)));
		}

		int y(int gh) {
			return 2 + (int) Math.round(fy * Math.max(0, gh - 18 - height(gh)));
		}

		void moveTo(int x, int y, int gw, int gh) {
			fx = clamp((x - 2) / (double) Math.max(1, gw - 4 - width(gw)));
			fy = clamp((y - 2) / (double) Math.max(1, gh - 18 - height(gh)));
		}
	}

	private static double clamp(double v) {
		return Math.max(0, Math.min(1, v));
	}

	static final String[] SOUNDS = {"Off", "Ding", "Bell", "Pling", "Chime"};

	/** Ton eines Tabs abspielen. */
	static void play(int sound) {
		var ev = switch (sound) {
			case 2 -> SoundEvents.NOTE_BLOCK_BELL.value();
			case 3 -> SoundEvents.NOTE_BLOCK_PLING.value();
			case 4 -> SoundEvents.AMETHYST_BLOCK_CHIME;
			default -> SoundEvents.EXPERIENCE_ORB_PICKUP;
		};
		if (sound > 0) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ev, sound == 1 ? 1.4f : 1.1f, 0.5f));
		}
	}

	/** Die letzten Nachrichten, neueste zuerst (fuer die Vorschau beim Einrichten). */
	static final List<Msg> RECENT = new ArrayList<>();

	private static List<Win> wins;
	private static String loadedFrom;

	// Ziehen: 1 = verschieben, 2 = Groesse
	private static Win drag;
	private static int dragMode, dragX, dragY;

	private ChatWindows() {}

	static boolean on() {
		return Settings.CHAT.enabled && Settings.CHAT_WINDOWS.bool();
	}

	// ---------- Speichern ----------

	static List<Win> all() {
		String data = Settings.CHAT_WINDOW_DATA.getText();
		if (wins == null || !data.equals(loadedFrom)) { // beim Start oder nach einem Profil-Wechsel
			loadedFrom = data;
			wins = parse(data);
		}
		return wins;
	}

	private static List<Win> parse(String data) {
		List<Win> out = new ArrayList<>();
		if (data.isBlank()) {
			return out;
		}
		try {
			for (JsonElement e : JsonParser.parseString(data).getAsJsonArray()) {
				JsonObject o = e.getAsJsonObject();
				Win w = new Win();
				w.fx = clamp(o.get("x").getAsDouble());
				w.fy = clamp(o.get("y").getAsDouble());
				w.w = Math.max(110, Math.min(600, o.get("w").getAsInt()));
				w.h = Math.max(45, Math.min(500, o.get("h").getAsInt()));
				w.opacity = Math.max(0, Math.min(100, o.get("o").getAsInt()));
				w.scale = Math.max(50, Math.min(150, o.get("s").getAsInt()));
				w.locked = o.has("l");
				w.always = o.has("a");
				w.active = o.has("t") ? o.get("t").getAsInt() : 0;
				for (JsonElement te : o.getAsJsonArray("tabs")) {
					JsonObject to = te.getAsJsonObject();
					Tab t = new Tab();
					t.name = to.get("n").getAsString();
					t.hide = to.has("h");
					t.sound = to.has("s") ? Math.max(0, Math.min(SOUNDS.length - 1, to.get("s").getAsInt())) : 0;
					t.popup = to.has("p");
					for (JsonElement fe : to.getAsJsonArray("f")) {
						t.filters.add(ChatFilter.read(fe.getAsString()));
					}
					if (w.tabs.size() < MAX_TABS) {
						w.tabs.add(t);
					}
				}
				if (!w.tabs.isEmpty() && out.size() < MAX) {
					out.add(w);
				}
			}
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Chat windows could not be read", e);
		}
		return out;
	}

	static void save() {
		JsonArray list = new JsonArray();
		for (Win w : all()) {
			JsonObject o = new JsonObject();
			o.addProperty("x", Math.round(w.fx * 1000) / 1000.0);
			o.addProperty("y", Math.round(w.fy * 1000) / 1000.0);
			o.addProperty("w", w.w);
			o.addProperty("h", w.h);
			o.addProperty("o", w.opacity);
			o.addProperty("s", w.scale);
			if (w.locked) {
				o.addProperty("l", 1);
			}
			if (w.always) {
				o.addProperty("a", 1);
			}
			if (w.active > 0) {
				o.addProperty("t", w.active);
			}
			JsonArray tabs = new JsonArray();
			for (Tab t : w.tabs) {
				JsonObject to = new JsonObject();
				to.addProperty("n", t.name);
				if (t.hide) {
					to.addProperty("h", 1);
				}
				if (t.sound > 0) {
					to.addProperty("s", t.sound);
				}
				if (t.popup) {
					to.addProperty("p", 1);
				}
				JsonArray fs = new JsonArray();
				for (ChatFilter f : t.filters) {
					fs.add(f.write());
				}
				to.add("f", fs);
				tabs.add(to);
			}
			o.add("tabs", tabs);
			list.add(o);
		}
		loadedFrom = list.isEmpty() ? "" : list.toString();
		Settings.CHAT_WINDOW_DATA.setText(loadedFrom);
		Settings.save();
	}

	/** Neues Fenster mit einem Tab (leer = noch ohne Filter); null, wenn schon alle Plaetze belegt sind. */
	static Win create() {
		if (all().size() >= MAX) {
			return null;
		}
		Win w = new Win();
		w.fy = Math.min(1, 0.15 + 0.17 * all().size());
		Tab t = new Tab();
		t.name = "New tab";
		w.tabs.add(t);
		all().add(w);
		save();
		return w;
	}

	/** Eigener Tab fuer einen Spieler (aus dem Chat-Menue): im ersten Fenster mit Platz, sonst in einem neuen. */
	static void tabFor(String player) {
		Settings.CHAT_WINDOWS.set(1);
		Win w = null;
		for (Win o : all()) {
			for (int i = 0; i < o.tabs.size(); i++) {
				Tab t = o.tabs.get(i);
				if (t.filters.stream().anyMatch(f -> f.type.equals(ChatFilter.PLAYER) && !f.hide && f.value.equalsIgnoreCase(player))) {
					o.active = i; // gibt es schon
					save();
					return;
				}
			}
			w = w == null && o.tabs.size() < MAX_TABS ? o : w;
		}
		if (w == null) {
			w = create();
			if (w == null) {
				return;
			}
			w.tabs.clear();
		}
		Tab t = new Tab();
		t.name = player;
		t.filters.add(new ChatFilter(ChatFilter.PLAYER, player, false));
		for (int i = RECENT.size() - 1; i >= 0; i--) { // was schon da steht, gleich mitnehmen
			Msg m = RECENT.get(i);
			if (t.wants(m.original, m.plain)) {
				t.messages.add(0, new Msg(m.original, m.plain, m.at));
			}
		}
		w.tabs.add(t);
		w.active = w.tabs.size() - 1;
		save();
	}

	/** Filter geaendert: den Tab aus den letzten Nachrichten neu fuellen. */
	static void refill(Tab t) {
		t.messages.clear();
		t.scroll = t.unread = 0;
		for (Msg m : RECENT) {
			if (t.wants(m.original, m.plain)) {
				t.messages.add(new Msg(m.original, m.plain, m.at));
			}
		}
	}

	// ---------- Nachrichten ----------

	/** Jede neue Chat-Nachricht. @return true = nicht mehr im normalen Chat zeigen. */
	public static boolean onMessage(Component c) {
		String text = c.getString();
		boolean hide = false, old = ChatHistory.restoring;
		if (!text.isBlank()) {
			RECENT.add(0, new Msg(c, text, old ? 0 : System.currentTimeMillis()));
			if (RECENT.size() > 150) {
				RECENT.remove(RECENT.size() - 1);
			}
		}
		if (!on() || all().isEmpty()) {
			return false;
		}
		int ping = 0;
		for (Win w : all()) {
			for (int i = 0; i < w.tabs.size(); i++) {
				Tab t = w.tabs.get(i);
				if (!t.wants(c, text)) {
					continue;
				}
				hide |= t.hide;
				if (old && t.messages.stream().anyMatch(m -> m.plain.equals(text))) {
					continue; // aus dem gespeicherten Verlauf, steht hier noch
				}
				Msg first = t.messages.isEmpty() ? null : t.messages.get(0);
				if (Settings.CHAT_STACK.bool() && first != null && first.plain.equals(text) && !text.isBlank()) {
					first.count++;
					first.text = ChatFeatures.stamp(first.original).copy().append(Component.literal(" x" + first.count).withStyle(Style.EMPTY.withColor(0xAAAAAA)));
					first.lines = null;
					first.at = System.currentTimeMillis();
				} else {
					t.messages.add(0, new Msg(c, text, old ? 0 : System.currentTimeMillis()));
					if (t.messages.size() > KEEP) {
						t.messages.remove(t.messages.size() - 1);
					}
					if (t.scroll > 0) {
						t.scroll++; // wer gerade weiter oben liest, bleibt dort
					}
				}
				if (!old) {
					ping = Math.max(ping, t.sound);
					if (t.popup && System.currentTimeMillis() - t.popped > 1500) {
						t.popped = System.currentTimeMillis();
						String who = ChatFeatures.senderOf(text);
						FriendToasts.show(t.name, text, who == null ? t.name : Nick.realName(who), FriendToasts.BLUE);
					}
					if (i != w.active) {
						t.unread++;
					}
				}
			}
		}
		play(ping);
		return hide;
	}

	// ---------- Zeichnen ----------

	/** Im Spiel (Chat zu): nur die Nachrichten, die wie im normalen Chat nach einer Weile verblassen. */
	static void renderHud(GuiGraphicsExtractor g, Minecraft mc) {
		if (!on() || mc.gui.screen() instanceof ChatScreen) {
			return;
		}
		release(0); // Chat beim Ziehen geschlossen
		if (mc.gui.hud.isHidden()) {
			return;
		}
		List<Win> list = all();
		for (int i = 0; i < list.size(); i++) {
			Win w = list.get(i);
			int x = w.x(g.guiWidth()), y = w.y(g.guiHeight());
			lines(g, mc, w, x, y + BAR, w.width(g.guiWidth()), w.height(g.guiHeight()) - BAR, false);
		}
	}

	/** Chat offen: Fenster mit Leiste, Maus und Ziehen. */
	static void renderOpen(GuiGraphicsExtractor g, int mx, int my) {
		if (!on()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		int gw = g.guiWidth(), gh = g.guiHeight();
		if (drag != null) {
			if (dragMode == 1) {
				drag.moveTo(mx - dragX, my - dragY, gw, gh);
			} else {
				int x = drag.x(gw), y = drag.y(gh);
				drag.w = Math.max(110, Math.min(gw - 2 - x, mx - x + dragX));
				drag.h = Math.max(45, Math.min(gh - 16 - y, my - y + dragY));
				drag.moveTo(x, y, gw, gh); // linke obere Ecke bleibt stehen
			}
		}
		Gfx.push(g);
		Gfx.raise(g);
		boolean before = Ui.hud;
		Ui.hud = true; // immer dunkel, wie der Chat selbst
		Style hover = null;
		for (Win w : all()) {
			int x = w.x(gw), y = w.y(gh), ww = w.width(gw), wh = w.height(gh);
			int a = Math.max(60, Math.round(w.opacity * 2.55f));
			Ui.fill(g, x, y, ww, wh, 8, a << 24 | 0x0C0C0E);
			Ui.ring(g, x, y, ww, wh, 8, drag == w ? 0x90FFFFFF : 0x38FFFFFF);
			g.fill(x + 1, y + BAR, x + ww - 1, y + BAR + 1, 0x22FFFFFF);
			bar(g, mc, w, x, y, ww, mx, my);
			lines(g, mc, w, x, y + BAR, ww, wh - BAR, true);
			if (!w.locked) {
				boolean h = Ui.in(mx, my, x + ww - 9, y + wh - 9, 10, 10);
				for (int i = 0; i < 3; i++) { // Griff zum Ziehen der Groesse
					g.fill(x + ww - 3 - 2 * i, y + wh - 4, x + ww - 2 - 2 * i, y + wh - 3, h ? INK : 0x70FFFFFF);
					g.fill(x + ww - 3, y + wh - 4 - 2 * i, x + ww - 2, y + wh - 3 - 2 * i, h ? INK : 0x70FFFFFF);
				}
			}
			if (hit(w, gw, gh, mx, my)) {
				hover = styleAt(mc, w, x, y + BAR, ww, wh - BAR, mx, my);
			}
		}
		if (all().size() < MAX) { // unten rechts: neues Fenster
			int bw = addW(mc.font), bx = gw - bw - 3, by = gh - 30;
			boolean h = Ui.in(mx, my, bx, by, bw, 13);
			Ui.fill(g, bx, by, bw, 13, 6, h ? 0xD0303036 : 0x90101014);
			Ui.icon(g, "plus", bx + 4, by + 3, 7, h ? INK : SOFT);
			Ui.textScaled(g, mc.font, "Chat window", Ui.REG, bx + 14, by + 3.4f, h ? INK : SOFT, 0.75f);
		}
		Ui.hud = before;
		Gfx.pop(g);
		if (hover != null) {
			Gfx.hoverStyle(g, mc.font, hover, mx, my);
		}
	}

	private static int addW(Font f) {
		return 20 + Math.round(Ui.width(f, "Chat window") * 0.75f);
	}

	private static int tabW(Font f, Tab t) {
		return Math.round(Ui.width(f, Ui.fit(f, t.name, 90)) * 0.8f) + 10 + (t.unread > 0 ? 6 : 0);
	}

	/** Breite, die alle Tabs zusammen haben duerfen (rechts stehen drei Symbole). */
	private static int tabRoom(int ww) {
		return ww - 6 - 3 * 13;
	}

	/** Linke Kante jedes Tabs (letzter Wert = Ende). Zu viele Tabs: gleichmaessig schmaler. */
	private static int[] tabEdges(Font f, Win w, int x, int ww) {
		int n = w.tabs.size(), sum = 0;
		int[] out = new int[n + 1];
		for (Tab t : w.tabs) {
			sum += tabW(f, t);
		}
		double k = Math.min(1, tabRoom(ww) / (double) Math.max(1, sum)), at = x + 3;
		for (int i = 0; i < n; i++) {
			out[i] = (int) at;
			at += tabW(f, w.tabs.get(i)) * k;
		}
		out[n] = (int) at;
		return out;
	}

	private static void bar(GuiGraphicsExtractor g, Minecraft mc, Win w, int x, int y, int ww, int mx, int my) {
		int[] e = tabEdges(mc.font, w, x, ww);
		for (int i = 0; i < w.tabs.size(); i++) {
			Tab t = w.tabs.get(i);
			int tw = e[i + 1] - e[i];
			boolean act = i == w.active, h = Ui.in(mx, my, e[i], y + 1, tw, BAR - 2);
			if (act || h) {
				Ui.fill(g, e[i] + 1, y + 2, tw - 2, BAR - 4, 5, act ? 0x38FFFFFF : 0x18FFFFFF);
			}
			int dot = t.unread > 0 ? 6 : 0;
			String name = Ui.fit(mc.font, t.name, Math.max(4, (int) ((tw - 8 - dot) / 0.8f)));
			Ui.textScaled(g, mc.font, name, act ? Ui.BOLD : Ui.REG, e[i] + 5, y + 4.4f, act ? INK : SOFT, 0.8f);
			if (dot > 0) {
				Ui.fill(g, e[i] + tw - 8, y + 6, 4, 4, 2, 0xFFFFC24D);
			}
		}
		String[] icons = {"pencil", "gear", "lock"};
		for (int i = 0; i < 3; i++) {
			int ix = iconX(x, ww, i);
			boolean h = Ui.in(mx, my, ix, y + 1, 13, 13);
			boolean lit = i == 2 && w.locked;
			if (h || lit) {
				Ui.fill(g, ix + 1, y + 2, 11, 11, 5, lit ? 0xF0F5F5F7 : 0x28FFFFFF);
			}
			Ui.icon(g, icons[i], ix + 3, y + 4, 7, lit ? 0xFF111113 : h ? INK : SOFT);
		}
	}

	private static int iconX(int x, int ww, int i) {
		return x + ww - 3 - 13 * (3 - i);
	}

	/** Nachrichten von unten nach oben. open = Chat offen (alles lesbar, mit Rollen). */
	private static void lines(GuiGraphicsExtractor g, Minecraft mc, Win w, int x, int y, int ww, int hh, boolean open) {
		Tab t = w.tab();
		if (open) {
			t.unread = 0;
		}
		float s = w.scale / 100f;
		int room = rows(hh, s);
		if (t.messages.isEmpty() || room <= 0) {
			if (open) {
				String hint = t.filters.isEmpty() ? "No filter yet - click the pencil" : "No messages yet";
				Ui.textScaled(g, mc.font, Ui.fit(mc.font, hint, (int) ((ww - 12) / 0.8f)), Ui.REG, x + 6, y + 6, 0xFF9A9AA2, 0.8f);
			}
			return;
		}
		long now = System.currentTimeMillis();
		int textW = textW(ww, s);
		if (open) {
			t.scroll = Math.max(0, Math.min(t.scroll, count(mc.font, t, textW) - room));
		} else {
			t.scroll = 0;
		}
		Gfx.push(g);
		Gfx.translate(g, x + PAD, y + hh - 3);
		Gfx.scale(g, s);
		int skip = t.scroll, row = 0;
		outer:
		for (Msg m : t.messages) {
			int alpha = 255;
			if (!open && !w.always) {
				long age = now - m.at;
				if (age > 10_000) {
					break; // alle weiteren sind noch aelter
				}
				double k = Math.min(1, (10_000 - age) / 1000.0);
				alpha = (int) (255 * k * k);
				if (alpha < 8) {
					break;
				}
			}
			List<FormattedCharSequence> ls = m.lines(mc.font, textW);
			for (int i = ls.size() - 1; i >= 0; i--) {
				if (skip > 0) {
					skip--;
					continue;
				}
				if (row >= room) {
					break outer;
				}
				int ly = -(row + 1) * LINE;
				if (!open) {
					g.fill(-2, ly, textW + 2, ly + LINE, Math.round(w.opacity * 2.55f * alpha / 255f) << 24);
				}
				g.text(mc.font, ls.get(i), 0, ly + 1, alpha << 24 | 0xFFFFFF);
				row++;
			}
		}
		Gfx.pop(g);
		if (open && t.scroll > 0) {
			int total = count(mc.font, t, textW), bh = Math.max(8, (hh - 6) * room / Math.max(1, total));
			int by = y + 3 + (int) ((hh - 6 - bh) * (1 - t.scroll / (double) Math.max(1, total - room)));
			Ui.fill(g, x + ww - 4, by, 2, bh, 1, 0x80FFFFFF);
		}
	}

	private static int rows(int hh, float s) {
		return (int) ((hh - 5) / (LINE * s));
	}

	private static int textW(int ww, float s) {
		return Math.max(20, (int) ((ww - 2 * PAD - 2) / s));
	}

	private static int count(Font f, Tab t, int w) {
		int n = 0;
		for (Msg m : t.messages) {
			n += m.lines(f, w).size();
		}
		return n;
	}

	/** Nachricht und Zeile unter der Maus: {Msg, Zeile} oder null. */
	private static Object[] lineAt(Minecraft mc, Win w, int x, int y, int ww, int hh, double mx, double my) {
		float s = w.scale / 100f;
		int row = (int) Math.floor((y + hh - 3 - my) / (LINE * s));
		if (row < 0 || row >= rows(hh, s) || mx < x + PAD || mx > x + ww - PAD) {
			return null;
		}
		Tab t = w.tab();
		row += t.scroll;
		for (Msg m : t.messages) {
			List<FormattedCharSequence> ls = m.lines(mc.font, textW(ww, s));
			if (row < ls.size()) {
				return new Object[]{m, ls.get(ls.size() - 1 - row)};
			}
			row -= ls.size();
		}
		return null;
	}

	/** Stil (Link, Tooltip) des Buchstabens unter der Maus. */
	private static Style styleAt(Minecraft mc, Win w, int x, int y, int ww, int hh, double mx, double my) {
		Object[] at = lineAt(mc, w, x, y, ww, hh, mx, my);
		if (at == null) {
			return null;
		}
		double want = (mx - x - PAD) / (w.scale / 100f);
		Style[] found = {null};
		float[] pos = {0};
		((FormattedCharSequence) at[1]).accept((i, style, cp) -> {
			pos[0] += mc.font.width(FormattedCharSequence.codepoint(cp, style));
			if (want < pos[0]) {
				found[0] = style;
				return false;
			}
			return true;
		});
		return found[0];
	}

	// ---------- Maus ----------

	private static boolean hit(Win w, int gw, int gh, double mx, double my) {
		return Ui.in(mx, my, w.x(gw), w.y(gh), w.width(gw), w.height(gh));
	}

	private static Win at(double mx, double my) {
		Minecraft mc = Minecraft.getInstance();
		int gw = mc.getWindow().getGuiScaledWidth(), gh = mc.getWindow().getGuiScaledHeight();
		List<Win> l = all();
		for (int i = l.size() - 1; i >= 0; i--) { // das oberste zuerst
			if (hit(l.get(i), gw, gh, mx, my)) {
				return l.get(i);
			}
		}
		return null;
	}

	/** Klick bei offenem Chat. @return true = gehoert einem Fenster. */
	static boolean click(Screen screen, double mx, double my, int button) {
		if (!on()) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		int gw = mc.getWindow().getGuiScaledWidth(), gh = mc.getWindow().getGuiScaledHeight();
		Win w = at(mx, my);
		if (w == null) {
			int bw = addW(mc.font);
			if (button == 0 && all().size() < MAX && Ui.in(mx, my, gw - bw - 3, gh - 30, bw, 13)) {
				MenuFrame.click();
				Win n = create();
				if (n != null) {
					mc.gui.setScreen(new ChatWindowScreen(screen, n, ChatWindowScreen.FILTERS));
				}
				return true;
			}
			return false;
		}
		int x = w.x(gw), y = w.y(gh), ww = w.width(gw), wh = w.height(gh);
		if (my < y + BAR) {
			for (int i = 0; i < 3; i++) {
				if (button == 0 && Ui.in(mx, my, iconX(x, ww, i), y, 13, BAR)) {
					MenuFrame.click();
					if (i == 2) {
						w.locked = !w.locked;
						save();
					} else {
						mc.gui.setScreen(new ChatWindowScreen(screen, w, i == 0 ? ChatWindowScreen.FILTERS : ChatWindowScreen.WINDOW));
					}
					return true;
				}
			}
			int[] e = tabEdges(mc.font, w, x, ww);
			for (int i = 0; i < w.tabs.size(); i++) {
				if (mx >= e[i] && mx < e[i + 1]) {
					if (w.active != i) {
						w.active = i;
						MenuFrame.click();
						save();
					}
					if (button == 1) {
						mc.gui.setScreen(new ChatWindowScreen(screen, w, ChatWindowScreen.FILTERS));
						return true;
					}
					break;
				}
			}
			startDrag(w, 1, (int) mx - x, (int) my - y, button);
			return true;
		}
		if (Ui.in(mx, my, x + ww - 9, y + wh - 9, 10, 10) && !w.locked) {
			startDrag(w, 2, x + ww - (int) mx, y + wh - (int) my, button);
			return true;
		}
		Object[] line = lineAt(mc, w, x, y + BAR, ww, wh - BAR, mx, my);
		if (button == 0) {
			Style st = styleAt(mc, w, x, y + BAR, ww, wh - BAR, mx, my);
			if (st != null && st.getClickEvent() != null) {
				Gfx.clickStyle(screen, st);
				return true;
			}
			startDrag(w, 1, (int) mx - x, (int) my - y, button); // auch an der freien Flaeche laesst sich das Fenster ziehen
		} else if (line != null) {
			ChatMenu.open(ChatFeatures.infoFor(((Msg) line[0]).original), mx, my);
		}
		return true;
	}

	/** Maustaste losgelassen: Ziehen beenden. (Minecraft merkt sich die Taste bei offenem Chat selbst nicht.) */
	static boolean release(int button) {
		if (drag == null || button != 0) {
			return false;
		}
		drag = null;
		save();
		return true;
	}

	private static void startDrag(Win w, int mode, int dx, int dy, int button) {
		if (button == 0 && !w.locked) {
			drag = w;
			dragMode = mode;
			dragX = dx;
			dragY = dy;
			all().remove(w); // nach vorn holen
			all().add(w);
		}
	}

	static boolean scroll(double mx, double my, double amount) {
		Win w = on() ? at(mx, my) : null;
		if (w == null) {
			return false;
		}
		w.tab().scroll = Math.max(0, w.tab().scroll + (int) Math.signum(amount) * 3);
		return true;
	}
}
