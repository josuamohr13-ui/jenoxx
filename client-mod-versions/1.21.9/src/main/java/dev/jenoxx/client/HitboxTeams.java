package dev.jenoxx.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Hitbox-Teams: beliebig viele Teams mit eigener Farbe. Spieler (per Name) in einem Team bekommen die Team-Farbe
 * als Hitbox-Farbe. Gespeichert in Settings.HB_TEAMS als Text: je Zeile "Name|RRGGBB|an|spieler1,spieler2".
 */
public final class HitboxTeams {
	/** Farbauswahl im Editor. */
	public static final int[] PALETTE = {
			0x3D8BFF, 0x35C46A, 0xE5534B, 0xFFC857, 0xB36BFF, 0xFF7AC8, 0x2ED3D3, 0xFF8A3D, 0xFFFFFF, 0x8A93A6};

	public static final class Team {
		public String name;
		public int rgb;
		public boolean on;
		public final List<String> players = new ArrayList<>();

		public Team(String name, int rgb, boolean on) {
			this.name = name;
			this.rgb = rgb & 0xFFFFFF;
			this.on = on;
		}
	}

	private static final List<Team> TEAMS = new ArrayList<>();
	private static final Map<String, Integer> COLORS = new HashMap<>();
	private static String parsedFrom;

	private HitboxTeams() {}

	/** Alle Teams (zum Bearbeiten; danach save() aufrufen). */
	public static List<Team> teams() {
		sync();
		return TEAMS;
	}

	/** Team-Farbe (RGB) eines Spielers oder -1, wenn er in keinem aktiven Team ist. Erstes passendes Team gewinnt. */
	public static int colorOf(String player) {
		sync();
		if (player == null || COLORS.isEmpty()) {
			return -1;
		}
		Integer c = COLORS.get(player.toLowerCase(Locale.ROOT));
		return c == null ? -1 : c;
	}

	public static void save() {
		StringBuilder sb = new StringBuilder();
		for (Team t : TEAMS) {
			if (sb.length() > 0) {
				sb.append('\n');
			}
			sb.append(clean(t.name)).append('|').append(String.format("%06X", t.rgb & 0xFFFFFF)).append('|')
					.append(t.on ? '1' : '0').append('|');
			boolean first = true;
			for (String p : t.players) {
				String n = cleanPlayer(p);
				if (n.isEmpty()) {
					continue;
				}
				if (!first) {
					sb.append(',');
				}
				sb.append(n);
				first = false;
			}
		}
		Settings.HB_TEAMS.setText(sb.toString());
		parsedFrom = Settings.HB_TEAMS.getText();
		rebuildColors();
		Settings.save();
	}

	/** Spielernamen: nur Buchstaben, Ziffern und _ (wie bei Minecraft). */
	public static String cleanPlayer(String s) {
		return s == null ? "" : s.replaceAll("[^A-Za-z0-9_]", "");
	}

	private static String clean(String s) {
		String c = s == null ? "" : s.replaceAll("[|\\n\\r,]", " ").trim();
		return c.isEmpty() ? "Team" : c;
	}

	/** Liest die Teams neu, wenn sich der gespeicherte Text geaendert hat. */
	private static void sync() {
		String data = Settings.HB_TEAMS.getText();
		if (data.equals(parsedFrom)) {
			return;
		}
		TEAMS.clear();
		for (String line : data.split("\n")) {
			String[] f = line.split("\\|", -1);
			if (f.length < 3 || f[0].isBlank()) {
				continue;
			}
			int rgb;
			try {
				rgb = Integer.parseInt(f[1].trim(), 16);
			} catch (NumberFormatException e) {
				rgb = PALETTE[0];
			}
			Team t = new Team(f[0].trim(), rgb, !"0".equals(f[2].trim()));
			if (f.length > 3) {
				for (String p : f[3].split(",")) {
					String n = cleanPlayer(p);
					if (!n.isEmpty()) {
						t.players.add(n);
					}
				}
			}
			TEAMS.add(t);
		}
		parsedFrom = data;
		rebuildColors();
	}

	private static void rebuildColors() {
		COLORS.clear();
		for (Team t : TEAMS) {
			if (!t.on) {
				continue;
			}
			for (String p : t.players) {
				COLORS.putIfAbsent(p.toLowerCase(Locale.ROOT), t.rgb);
			}
		}
	}

	/** Name des Spielers, auf den man gerade zielt (oder null). */
	public static String lookedAtPlayer() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.crosshairPickEntity instanceof net.minecraft.world.entity.player.Player p && p != mc.player) {
			return p.getName().getString();
		}
		return null;
	}
}
