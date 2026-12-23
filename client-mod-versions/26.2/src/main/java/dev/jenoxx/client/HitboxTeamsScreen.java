package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Editor fuer Hitbox-Teams: Teams anlegen, Farbe waehlen, Spieler per Name hinzufuegen. */
public class HitboxTeamsScreen extends Screen {
	private static final int ROW_H = 24;
	private static final int TOP = 140; // Beginn der Spielerliste (relativ zu py)

	private final Screen parent;
	private int team;
	private int offset;
	private int rows = 5;
	private int px, py, pw, ph;

	public HitboxTeamsScreen(Screen parent) {
		super(Component.literal("Hitbox Teams"));
		this.parent = parent;
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new HitboxTeamsScreen(mc.gui.screen()));
	}

	private List<HitboxTeams.Team> teams() {
		return HitboxTeams.teams();
	}

	private HitboxTeams.Team current() {
		List<HitboxTeams.Team> t = teams();
		if (t.isEmpty()) {
			return null;
		}
		team = Math.max(0, Math.min(team, t.size() - 1));
		return t.get(team);
	}

	@Override
	protected void init() {
		rows = Math.max(2, Math.min(6, (height - 20 - TOP - 44) / ROW_H));
		pw = Math.min(width - 40, 440);
		ph = TOP + rows * ROW_H + 44;
		px = (width - pw) / 2;
		py = Math.max(10, (height - ph) / 2);
		int by = py + ph - 32;

		HitboxTeams.Team t = current();
		// Team-Auswahl
		int ny = py + 46;
		if (t != null) {
			addRenderableWidget(new GlassButton(px + 14, ny, 20, 20, "<", 0, b -> {
				team = (team - 1 + teams().size()) % teams().size();
				offset = 0;
				rebuildWidgets();
			}));
			addRenderableWidget(new GlassButton(px + 140, ny, 20, 20, ">", 0, b -> {
				team = (team + 1) % teams().size();
				offset = 0;
				rebuildWidgets();
			}));
			addRenderableWidget(new GlassButton(px + pw - 14 - 70, ny, 70, 20, "Delete", 3, b -> {
				teams().remove(team);
				team = Math.max(0, team - 1);
				offset = 0;
				rebuildWidgets();
			}));
		}
		addRenderableWidget(new GlassButton(px + pw - 14 - 70 - 6 - 100, ny, 100, 20, "+ New team", 2, b -> {
			List<HitboxTeams.Team> all = teams();
			all.add(new HitboxTeams.Team("Team " + (all.size() + 1),
					HitboxTeams.PALETTE[all.size() % HitboxTeams.PALETTE.length], true));
			team = all.size() - 1;
			offset = 0;
			rebuildWidgets();
		}));
		if (t == null) {
			addRenderableWidget(new GlassButton(px + pw - 14 - 90, by, 90, 20, "Done", 1, b -> onClose()));
			return;
		}

		// Name + an/aus
		FlatEditBox name = new FlatEditBox(font, px + 80, py + 74, 160, 20, Component.literal("Team name"));
		name.setMaxLength(24);
		name.setValue(t.name);
		name.setResponder(v -> t.name = v);
		addRenderableWidget(name);
		addRenderableWidget(new GlassButton(px + 248, py + 74, 70, 20, t.on ? "On" : "Off", t.on ? 2 : 0, b -> {
			t.on = !t.on;
			rebuildWidgets();
		}));

		// Farbe: Palette + Hex
		int sx = px + 80;
		for (int i = 0; i < HitboxTeams.PALETTE.length; i++) {
			int rgb = HitboxTeams.PALETTE[i];
			addRenderableWidget(new GlassButton(sx + i * 20, py + 102, 16, 16, "", 0, b -> {
				t.rgb = rgb;
				rebuildWidgets();
			}));
		}
		FlatEditBox hex = new FlatEditBox(font, sx + HitboxTeams.PALETTE.length * 20 + 6, py + 100, 70, 20,
				Component.literal("Colour"));
		hex.setMaxLength(7);
		hex.setValue(String.format("#%06X", t.rgb));
		hex.setResponder(v -> {
			String h = v.startsWith("#") ? v.substring(1) : v;
			if (h.length() == 6) {
				try {
					t.rgb = Integer.parseInt(h, 16);
				} catch (NumberFormatException ignored) {
					// ungueltig: alte Farbe behalten
				}
			}
		});
		addRenderableWidget(hex);

		// Spielerliste
		int max = Math.max(0, t.players.size() - rows);
		offset = Math.max(0, Math.min(offset, max));
		for (int i = 0; i < rows; i++) {
			int idx = offset + i;
			if (idx >= t.players.size()) {
				break;
			}
			int y = py + TOP + i * ROW_H;
			FlatEditBox p = new FlatEditBox(font, px + 14, y, pw - 28 - 26, 20, Component.literal("Player"));
			p.setMaxLength(16);
			p.setValue(t.players.get(idx));
			p.setHint(Component.literal("player name").withStyle(s -> s.withColor(0x5F7090)));
			p.setResponder(v -> t.players.set(idx, HitboxTeams.cleanPlayer(v)));
			addRenderableWidget(p);
			addRenderableWidget(new GlassButton(px + pw - 14 - 20, y, 20, 20, "x", 3, b -> {
				t.players.remove(idx);
				rebuildWidgets();
			}));
		}
		addRenderableWidget(new GlassButton(px + 14, by, 100, 20, "+ Add player", 2, b -> {
			t.players.add("");
			offset = Math.max(0, t.players.size() - rows);
			rebuildWidgets();
		}));
		String looked = HitboxTeams.lookedAtPlayer();
		GlassButton aim = new GlassButton(px + 120, by, 150, 20,
				looked == null ? "+ Player you look at" : "+ " + looked, 0, b -> {
			if (looked != null && t.players.stream().noneMatch(looked::equalsIgnoreCase)) {
				t.players.add(looked);
				offset = Math.max(0, t.players.size() - rows);
				rebuildWidgets();
			}
		});
		aim.active = looked != null;
		addRenderableWidget(aim);
		addRenderableWidget(new GlassButton(px + pw - 14 - 90, by, 90, 20, "Done", 1, b -> onClose()));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Txt.drawString(g, font, "HITBOX TEAMS", px + 16, py + 14, Theme.TEXT, false);
		Txt.drawString(g, font, "Players in a team get the team colour as their hitbox colour.",
				px + 16, py + 28, Theme.TEXT_MUTE, false);
		HitboxTeams.Team t = current();
		if (t == null) {
			Txt.drawCenteredString(g, font, "No teams yet. Click \"+ New team\".", px + pw / 2, py + 100, Theme.TEXT_MUTE);
			return;
		}
		Txt.drawCenteredString(g, font, "Team " + (team + 1) + " / " + teams().size(), px + 87, py + 52, Theme.TEXT);
		Txt.drawString(g, font, "NAME", px + 16, py + 80, Theme.ACCENT, false);
		Txt.drawString(g, font, "COLOUR", px + 16, py + 106, Theme.ACCENT, false);
		int sx = px + 80;
		for (int i = 0; i < HitboxTeams.PALETTE.length; i++) {
			int rgb = HitboxTeams.PALETTE[i];
			int x = sx + i * 20;
			if (rgb == t.rgb) {
				Ui.fill(g, x - 2, py + 100, 20, 20, 5, 0xFFFFFFFF);
			}
			Ui.fill(g, x, py + 102, 16, 16, 4, 0xFF000000 | rgb);
		}
		Txt.drawString(g, font, "PLAYERS (" + t.players.size() + ")", px + 16, py + TOP - 14, Theme.ACCENT, false);
		if (t.players.isEmpty()) {
			Txt.drawCenteredString(g, font, "No players yet. Click \"+ Add player\".", px + pw / 2, py + TOP + 6, Theme.TEXT_MUTE);
		} else if (t.players.size() > rows) {
			Txt.drawString(g, font, (offset + 1) + "-" + Math.min(t.players.size(), offset + rows) + " of " + t.players.size()
					+ "  (scroll)", px + 120, py + TOP - 14, Theme.TEXT_MUTE, false);
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		HitboxTeams.Team t = current();
		if (t == null) {
			return true;
		}
		int max = Math.max(0, t.players.size() - rows);
		int next = Math.max(0, Math.min(max, offset - (int) Math.signum(scrollY)));
		if (next != offset) {
			offset = next;
			rebuildWidgets();
		}
		return true;
	}

	@Override
	public void onClose() {
		for (HitboxTeams.Team t : teams()) {
			t.players.removeIf(String::isEmpty);
		}
		HitboxTeams.save();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
