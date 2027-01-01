package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Tab Editor: wer hervorgehoben wird (du, JenoXx-Freunde, selbst ausgesuchte Leute) und wie Feld und Zeilen aussehen. */
final class TabMarks {
	private static final Map<String, Integer> COLORS = new HashMap<>();

	private TabMarks() {}

	static boolean vanilla() {
		return Settings.TB_DESIGN.get() == 1;
	}

	/** 0 Zahl, 1 Balken, 2 keiner. */
	static int ping() {
		return vanilla() ? 1 : Settings.TB_PING.get();
	}

	// ---------- Ausgesuchte Leute ----------

	/** Name wie geschrieben -> Farbe (-1 = wie Freunde), in der Reihenfolge, in der sie dazukamen. */
	static Map<String, Integer> people() {
		Map<String, Integer> out = new LinkedHashMap<>();
		for (String s : Settings.TB_FRIENDS.getText().split("[,;\\s]+")) {
			int c = s.indexOf(':');
			String name = HitboxTeams.cleanPlayer(c < 0 ? s : s.substring(0, c));
			if (name.isEmpty()) {
				continue;
			}
			int rgb = -1;
			try {
				rgb = c < 0 ? -1 : Integer.parseInt(s.substring(c + 1), 16) & 0xFFFFFF;
			} catch (NumberFormatException e) {
				// kaputte Farbe: wie Freunde
			}
			out.put(name, rgb);
		}
		return out;
	}

	static void store(Map<String, Integer> people) {
		StringBuilder b = new StringBuilder();
		people.forEach((n, c) -> b.append(b.length() > 0 ? "," : "").append(n).append(c < 0 ? "" : String.format(":%06X", c)));
		Settings.TB_FRIENDS.setText(b.toString());
		Settings.save();
	}

	/** Einmal je Bild: wer hat welche Farbe. */
	static void update() {
		COLORS.clear();
		int friend = Settings.TB_FRIEND_COLOR.argb() & 0xFFFFFF;
		if (Settings.TB_JENO.bool()) {
			for (FriendClient.Friend f : FriendClient.state().friends) {
				COLORS.put(f.name.toLowerCase(Locale.ROOT), friend);
			}
		}
		people().forEach((n, c) -> COLORS.put(n.toLowerCase(Locale.ROOT), c < 0 ? friend : c));
	}

	/** Farbe (RGB) fuer diesen Spieler oder -1. */
	static int of(String name, String me) {
		if (name.equals(me)) {
			return Settings.TB_SELF.bool() ? Settings.TB_SELF_COLOR.argb() & 0xFFFFFF : -1;
		}
		Integer c = COLORS.get(name.toLowerCase(Locale.ROOT));
		return c == null ? -1 : c;
	}

	static void example(String name) {
		COLORS.putIfAbsent(name.toLowerCase(Locale.ROOT), Settings.TB_FRIEND_COLOR.argb() & 0xFFFFFF);
	}

	// ---------- Zeichnen ----------

	static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int header, int list, int footer) {
		if (vanilla()) { // wie Minecraft: drei dunkle Felder untereinander
			int dark = 0x80000000, top = y + 4;
			if (header > 0) {
				g.fill(x + 3, top - 1, x + w - 3, top + header * 9, dark);
				top += header * 9 + 3;
			}
			g.fill(x + 3, top - 1, x + w - 3, top + list, dark);
			if (footer > 0) {
				g.fill(x + 3, top + list + 2, x + w - 3, top + list + 3 + footer * 9, dark);
			}
			return;
		}
		int alpha = Math.round(Settings.TB_BG.get() * 2.55f);
		if (alpha > 0) {
			Ui.box(g, x, y, w, h, Settings.TB_ROUND.get(), alpha << 24 | Settings.TB_BG_COLOR.argb() & 0xFFFFFF, alpha / 4 << 24 | 0xFFFFFF);
		}
	}

	static void row(GuiGraphicsExtractor g, int x, int y, int w, int h, int rgb) {
		int base = vanilla() ? Minecraft.getInstance().options.getBackgroundColor(0x20FFFFFF) : Math.round(Settings.TB_ROW.get() * 2.55f) << 24 | 0xFFFFFF;
		int a = Math.round(Settings.TB_MARK_ALPHA.get() * 2.55f), full = a << 24 | rgb & 0xFFFFFF, style = Settings.TB_MARK.get();
		if (rgb < 0 || style > 0) {
			g.fill(x, y, x + w, y + h, base);
		}
		if (rgb < 0) {
			return;
		}
		switch (style) {
			case 1 -> {
				int n = 16;
				for (int i = 0; i < n; i++) {
					int p = Math.round(a * (1 - i / (float) n));
					g.fill(x + w * i / n, y, x + w * (i + 1) / n, y + h, p << 24 | rgb);
				}
			}
			case 2 -> {
				g.fill(x, y, x + w, y + h, a / 4 << 24 | rgb);
				g.fill(x - 1, y, x + 1, y + h, 0xFF000000 | rgb);
			}
			case 3 -> {
				g.fill(x, y, x + w, y + 1, full);
				g.fill(x, y + h - 1, x + w, y + h, full);
				g.fill(x, y + 1, x + 1, y + h - 1, full);
				g.fill(x + w - 1, y + 1, x + w, y + h - 1, full);
			}
			default -> g.fill(x, y, x + w, y + h, full);
		}
	}
}
