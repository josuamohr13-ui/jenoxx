package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Tab Editor: Leute aussuchen, die in der Tab-Liste eine eigene Farbe bekommen. */
final class TabPeopleScreen extends PanelScreen {
	private static final int ROW = 24;
	private FlatEditBox field;
	private String typed = "";

	private TabPeopleScreen(Screen parent) {
		super(parent, "Highlighted people", 380, 280);
	}

	static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new TabPeopleScreen(mc.gui.screen()));
	}

	@Override
	protected void build() {
		listY = py + 72;
		listH = ph - 72 - 36;
		field = new FlatEditBox(font, px + 16, py + 46, pw - 32 - 62, 18, Component.literal("Player name")).icon("search");
		field.setMaxLength(16);
		field.setHint(Component.literal("Player name"));
		field.setValue(typed);
		field.setResponder(v -> {
			typed = v;
			scrollTop();
		});
		addRenderableWidget(field);
		button(px + pw - 72, py + 45, 56, "+ Add", 1, () -> {
			add(typed);
			typed = "";
			rebuild();
		});
		button(px + pw - 86, py + ph - 28, 70, "Done", 1, this::onClose);
	}

	private void add(String name) {
		String n = HitboxTeams.cleanPlayer(name);
		Map<String, Integer> all = TabMarks.people();
		if (!n.isEmpty() && all.keySet().stream().noneMatch(n::equalsIgnoreCase)) {
			all.put(n, HitboxTeams.PALETTE[(all.size() + 1) % HitboxTeams.PALETTE.length]);
			TabMarks.store(all);
		}
	}

	private static void paint(String name, int rgb) {
		Map<String, Integer> all = TabMarks.people();
		all.put(name, rgb);
		TabMarks.store(all);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		small(g, "These players get their own colour in the tab list.", px + 18, py + 29, Ui.DIM, pw - 36);
		Map<String, Integer> all = TabMarks.people();
		if (!listed(mx, my)) {
			mx = my = -1;
		}
		beginList(g);
		int y = listY - scroll(), from = y, r = px + pw - 16;
		for (Map.Entry<String, Integer> e : all.entrySet()) {
			String name = e.getKey();
			int rgb = e.getValue() < 0 ? Settings.TB_FRIEND_COLOR.argb() & 0xFFFFFF : e.getValue();
			if (shown(y, ROW)) {
				Ui.fill(g, px + 14, y, pw - 30, ROW - 3, 8, Look.alpha(0xFF000000 | rgb, 0x40));
				head(g, name, px + 20, y + 4, 13);
				Ui.text(g, font, Ui.fit(font, name, pw - 220), px + 40, y + 7, Ui.TEXT);
				int x = r - 24 - HitboxTeams.PALETTE.length * 13;
				for (int c : HitboxTeams.PALETTE) {
					boolean on = c == rgb, h = Ui.in(mx, my, x, y + 5, 12, 12);
					if (on || h) {
						Ui.fill(g, x, y + 5, 12, 12, 6, on ? Ui.TEXT : Ui.DIM);
					}
					Ui.fill(g, x + 1, y + 6, 10, 10, 5, 0xFF000000 | c);
					listHit(x, y + 5, 12, 12, () -> paint(name, c));
					x += 13;
				}
				Ui.iconButton(g, "close", r - 19, y + 3, 15, Ui.in(mx, my, r - 19, y + 3, 15, 15), Ui.RED, Ui.DIM);
				listHit(r - 19, y + 3, 15, 15, () -> {
					Map<String, Integer> now = TabMarks.people();
					now.remove(name);
					TabMarks.store(now);
				});
			}
			y += ROW;
		}
		List<String> near = online(all);
		if (!near.isEmpty()) {
			Ui.textScaled(g, font, "On this server", Ui.BOLD, px + 18, y + 5, Ui.DIM, 0.85f);
			y += 18;
			int x = px + 14;
			for (String n : near) {
				int w = Math.round(Ui.width(font, "+ " + n) * 0.85f) + 14;
				if (x + w > r) {
					x = px + 14;
					y += 18;
				}
				boolean h = Ui.in(mx, my, x, y, w, 15);
				Ui.box(g, x, y, w, 15, 7, h ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
				Ui.textScaled(g, font, "+ " + n, Ui.REG, x + 7, y + 4.2f, h ? Ui.TEXT : Ui.DIM, 0.85f);
				listHit(x, y, w, 15, () -> add(n));
				x += w + 4;
			}
			y += 20;
		} else if (all.isEmpty()) {
			Ui.center(g, font, "Nobody yet", px + pw / 2, y + 36, Ui.TEXT);
			Ui.textScaled(g, font, "Type a name above and press \"+ Add\".", Ui.REG, px + pw / 2f - Ui.width(font, "Type a name above and press \"+ Add\".") * 0.425f, y + 52, Ui.MUTE, 0.85f);
			y += 70;
		}
		content = y - from;
		endList(g);
	}

	private boolean listed(int mx, int my) {
		return Ui.in(mx, my, px, listY, pw, listH);
	}

	/** Spieler auf dem Server, die noch nicht dabei sind und zum getippten Anfang passen. */
	private List<String> online(Map<String, Integer> all) {
		List<String> out = new ArrayList<>();
		var net = minecraft.getConnection();
		if (net == null || minecraft.player == null) {
			return out;
		}
		String me = minecraft.getUser().getName(), q = typed.trim().toLowerCase(Locale.ROOT);
		for (var p : net.getListedOnlinePlayers()) {
			String n = NameIcon.profileName(p);
			if (n.matches("\\w{2,16}") && !n.equalsIgnoreCase(me) && n.toLowerCase(Locale.ROOT).contains(q) && all.keySet().stream().noneMatch(n::equalsIgnoreCase)) {
				out.add(n);
			}
		}
		out.sort(String.CASE_INSENSITIVE_ORDER);
		return out.size() > 120 ? out.subList(0, 120) : out;
	}

	private static void head(GuiGraphicsExtractor g, String name, int x, int y, int s) {
		var id = Heads.get(name);
		if (id != null) {
			Gfx.blit(g, id, x, y, s, s);
		} else {
			Ui.fill(g, x, y, s, s, 4, Ui.SURFACE);
		}
	}
}
