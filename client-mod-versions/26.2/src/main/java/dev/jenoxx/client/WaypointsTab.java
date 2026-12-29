package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Locale;

/**
 * Seite "Waypoints" im Mod-Menue. Dimensionen direkt waehlbar, jede Zeile hat eigene Knoepfe:
 * Anzeigen/Verstecken, Bearbeiten, im Chat teilen, Loeschen (zweimal klicken).
 */
public class WaypointsTab {
	private static final int ROW_H = 34;
	private static final int ROW_GAP = 5;
	private static final int BTN = 18;
	private static final String[] ACTIONS = {"eye", "pencil", "share", "trash"};
	private static final String[] TIPS = {"Show / hide", "Edit", "Share in chat", "Delete"};

	/** Gewaehlte Dimension (bleibt beim Wiederoeffnen erhalten, -1 = aktuelle). */
	private static int dim = -1;

	private final ModMenuScreen screen;
	private final Minecraft mc = Minecraft.getInstance();
	private int scroll = 0;
	private final Glide glide = new Glide();
	private boolean dragBar;
	private int dragGrab;
	private Waypoints.Waypoint armedDelete;
	private long armedUntil;

	private String status = "";
	private long statusUntil = 0;

	WaypointsTab(ModMenuScreen screen) {
		this.screen = screen;
		if (dim < 0) {
			dim = Waypoints.currentDim(mc);
		}
	}

	boolean blocksHover() {
		return false;
	}

	private String[] dimLabels() {
		String[] out = new String[3];
		for (int i = 0; i < 3; i++) {
			int n = Waypoints.inDim(i).size();
			out[i] = Waypoints.DIM_NAMES[i] + (n > 0 ? "  " + n : "");
		}
		return out;
	}

	private int segX() { return screen.listX; }
	private int segY() { return screen.f.cy + 34; }
	private int segW() { return Math.min(screen.listW - 4, Ui.segmentedWidth(mc.font, dimLabels()) + 18); }

	private int rowsTop() { return segY() + 26; }
	private int rowsHeight() { return screen.f.py + screen.f.ph - 26 - rowsTop(); }
	private int rowY(int i) { return rowsTop() + i * (ROW_H + ROW_GAP) - scroll; }
	private int contentH(int n) { return Math.max(0, n * (ROW_H + ROW_GAP) - ROW_GAP); }
	private int maxScroll(int n) { return Math.max(0, contentH(n) - rowsHeight()); }
	private int barX() { return screen.f.px + screen.f.pw - 10; }

	private int newW() { return Ui.width(mc.font, "New") + 30; }
	private int newX() { return screen.listX + screen.listW - newW(); }
	private int gearX() { return newX() - 26; }
	private int headY() { return screen.f.cy + 1; }

	private int actionX(int i) {
		return screen.listX + screen.listW - 10 - (ACTIONS.length - i) * (BTN + 4) + 4;
	}

	void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Font font = mc.font;
		Waypoints.ensureLoaded();
		int here = Waypoints.currentDim(mc);
		List<Waypoints.Waypoint> list = Waypoints.inDim(dim);

		boolean showStatus = System.currentTimeMillis() < statusUntil;
		screen.f.footer(g, font, showStatus ? status : "You are in the " + Waypoints.DIM_NAMES[here], showStatus ? Ui.BLUE_TEXT : Ui.MUTE);

		// + New und Einstellungen
		boolean nh = Ui.in(mouseX, mouseY, newX(), headY(), newW(), 20);
		Ui.fill(g, newX(), headY(), newW(), 20, 10, nh ? Ui.BLUE_HI : Ui.BLUE);
		Ui.icon(g, "plus", newX() + 9, headY() + 6, 8, Ui.ON_ACCENT);
		Ui.text(g, font, "New", newX() + 21, headY() + 6, Ui.ON_ACCENT);
		boolean gh = Ui.in(mouseX, mouseY, gearX(), headY() + 1, 18, 18);
		Ui.iconButton(g, "gear", gearX(), headY() + 1, 18, gh, Ui.TILE_HOVER, Ui.DIM);

		// Dimensionen: alle direkt waehlbar
		Ui.segmented(g, font, segX(), segY(), segW(), 18, dimLabels(), dim, mouseX, mouseY);

		scroll = glide.step(scroll, maxScroll(list.size()));
		if (list.isEmpty()) {
			int cy = rowsTop() + rowsHeight() / 2 - 14;
			Ui.icon(g, "pin", screen.listX + screen.listW / 2 - 8, cy - 18, 16, Ui.MUTE);
			Ui.center(g, font, "No waypoints in the " + Waypoints.DIM_NAMES[dim], screen.listX + screen.listW / 2, cy + 4, Ui.DIM);
			Ui.center(g, font, "Create one with \"New\" or a hotkey.", screen.listX + screen.listW / 2, cy + 16, Ui.MUTE);
		}

		String tip = null;
		g.enableScissor(screen.listX - 2, rowsTop(), screen.listX + screen.listW + 2, rowsTop() + rowsHeight());
		boolean inRows = Ui.in(mouseX, mouseY, screen.listX, rowsTop(), screen.listW, rowsHeight()) && !dragBar;
		for (int i = 0; i < list.size(); i++) {
			Waypoints.Waypoint w = list.get(i);
			int y = rowY(i);
			if (y + ROW_H < rowsTop() || y > rowsTop() + rowsHeight()) {
				continue;
			}
			int x = screen.listX;
			int rw = screen.listW - 8;
			boolean hover = inRows && Ui.in(mouseX, mouseY, x, y, rw, ROW_H);
			Ui.fill(g, x, y, rw, ROW_H, 10, hover ? Ui.TILE_HOVER : Ui.TILE);
			Ui.ring(g, x, y, rw, ROW_H, 10, Ui.LINE);

			float a = w.visible ? 1f : 0.45f;
			int rgb = 0xFF000000 | Waypoints.COLORS[w.color];
			String ab = Waypoints.abbrOf(w);
			int bw = Math.max(26, Ui.width(font, ab, Ui.BOLD) + 12);
			Ui.fill(g, x + 6, y + 6, bw, ROW_H - 12, 8, Draw.withAlpha(rgb, a));
			int lum = (((rgb >> 16) & 255) * 3 + ((rgb >> 8) & 255) * 6 + (rgb & 255)) / 10;
			Ui.text(g, font, ab, Ui.BOLD, x + 6 + (bw - Ui.width(font, ab, Ui.BOLD)) / 2, y + (ROW_H - 8) / 2,
					Draw.withAlpha(lum > 150 ? 0xFF101820 : 0xFFFFFFFF, a));

			int nx = x + 6 + bw + 10;
			int distRight = actionX(0) - 10;
			String dist = "";
			if (w.dim == here && mc.player != null) {
				double dx = mc.player.getX() - (w.x + 0.5);
				double dy = mc.player.getY() - w.y;
				double dz = mc.player.getZ() - (w.z + 0.5);
				int d = (int) Math.sqrt(dx * dx + dy * dy + dz * dz);
				dist = d >= 1000 ? String.format(Locale.ROOT, "%.1f km", d / 1000.0) : d + " m";
				Ui.right(g, font, dist, distRight, y + 13, Draw.withAlpha(Ui.BLUE_TEXT, a));
			}
			int nameW = distRight - nx - (dist.isEmpty() ? 0 : Ui.width(font, dist) + 10);
			Ui.text(g, font, Ui.fit(font, w.name, nameW), nx, y + 8, w.visible ? Ui.TEXT : Ui.DIM);
			Ui.textScaled(g, font, "X " + w.x + "   Y " + w.y + "   Z " + w.z, Ui.REG, nx, y + 20, Ui.MUTE, 0.8f);

			for (int k = 0; k < ACTIONS.length; k++) {
				int bx = actionX(k);
				int by = y + (ROW_H - BTN) / 2;
				boolean bh = inRows && Ui.in(mouseX, mouseY, bx, by, BTN, BTN);
				String icon = ACTIONS[k];
				int hoverFill = Ui.TILE_HOVER;
				int tint = Ui.DIM;
				if (k == 0) {
					icon = w.visible ? "eye" : "eye_off";
					tint = w.visible ? Ui.BLUE_TEXT : Ui.MUTE;
				}
				boolean armed = k == 3 && armedDelete == w && System.currentTimeMillis() < armedUntil;
				if (k == 3) {
					hoverFill = Look.alpha(Ui.RED, 0xD0);
					if (armed) {
						Ui.fill(g, bx, by, BTN, BTN, BTN / 2, Ui.RED);
					}
				}
				Ui.iconButton(g, icon, bx, by, BTN, bh || armed, hoverFill, tint);
				if (bh) {
					tip = armed ? "Click again to delete" : TIPS[k];
				}
			}
		}
		g.disableScissor();

		int max = maxScroll(list.size());
		if (max > 0) {
			Ui.scrollbar(g, barX(), rowsTop(), rowsHeight(), contentH(list.size()), rowsHeight(), scroll,
					dragBar || Ui.in(mouseX, mouseY, barX() - 3, rowsTop(), 10, rowsHeight()));
		}
		if (gh) {
			tip = "Waypoint settings";
		}
		if (tip != null) {
			tooltip(g, font, tip, mouseX, mouseY, screen.vw);
		}
	}

	static void tooltip(GuiGraphicsExtractor g, Font font, String tip, int mx, int my) {
		tooltip(g, font, tip, mx, my, g.guiWidth());
	}

	static void tooltip(GuiGraphicsExtractor g, Font font, String tip, int mx, int my, int maxW) {
		int tw = Ui.width(font, tip) + 12;
		int tx = Math.min(mx + 8, maxW - tw - 2);
		int ty = my + 12;
		g.pose().pushMatrix();
		g.nextStratum();
		Ui.box(g, tx, ty, tw, 16, 6, 0xFF000000 | Ui.PANEL, Ui.PANEL_RING);
		Ui.text(g, font, tip, tx + 6, ty + 4, Ui.TEXT);
		g.pose().popMatrix();
	}

	// ---- Eingabe ----

	boolean mouseClicked(double mx, double my, int button) {
		if (button != 0) {
			return false;
		}
		if (Ui.in(mx, my, newX(), headY(), newW(), 20)) {
			MenuFrame.click();
			mc.gui.setScreen(new WaypointEditScreen(screen, null, dim));
			return true;
		}
		if (Ui.in(mx, my, gearX(), headY(), 18, 20)) {
			MenuFrame.click();
			mc.gui.setScreen(new ModSettingsScreen(screen, Settings.WAYPOINTS));
			return true;
		}
		int seg = Ui.segmentAt(mc.font, segX(), segY(), segW(), 18, dimLabels(), mx, my);
		if (seg >= 0) {
			if (seg != dim) {
				dim = seg;
				scroll = 0;
				MenuFrame.click();
			}
			return true;
		}
		List<Waypoints.Waypoint> list = Waypoints.inDim(dim);
		if (maxScroll(list.size()) > 0 && Ui.in(mx, my, barX() - 3, rowsTop(), 10, rowsHeight())) {
			int content = contentH(list.size());
			int thumbH = Math.max(18, (int) ((long) rowsHeight() * rowsHeight() / Math.max(1, content)));
			int thumbY = rowsTop() + (int) ((rowsHeight() - thumbH) * (scroll / (double) Math.max(1, maxScroll(list.size()))));
			dragGrab = my >= thumbY && my < thumbY + thumbH ? (int) (my - thumbY) : thumbH / 2;
			scroll = Ui.scrollFromThumb(my, rowsTop(), rowsHeight(), content, rowsHeight(), dragGrab);
			dragBar = true;
			return true;
		}
		if (!Ui.in(mx, my, screen.listX, rowsTop(), screen.listW, rowsHeight())) {
			return false;
		}
		for (int i = 0; i < list.size(); i++) {
			Waypoints.Waypoint w = list.get(i);
			int y = rowY(i);
			for (int k = 0; k < ACTIONS.length; k++) {
				if (Ui.in(mx, my, actionX(k), y + (ROW_H - BTN) / 2, BTN, BTN)) {
					MenuFrame.click();
					runAction(k, w);
					return true;
				}
			}
			if (Ui.in(mx, my, screen.listX, y, screen.listW, ROW_H)) {
				return true;
			}
		}
		return false;
	}

	private void runAction(int k, Waypoints.Waypoint w) {
		switch (k) {
			case 0 -> {
				w.visible = !w.visible;
				Waypoints.save();
			}
			case 1 -> mc.gui.setScreen(new WaypointEditScreen(screen, w, w.dim));
			case 2 -> {
				if (mc.getConnection() == null || mc.player == null) {
					setStatus("You have to be in a world to share.");
				} else {
					Waypoints.share(w);
					setStatus("Shared \"" + w.name + "\" in chat.");
				}
			}
			default -> {
				if (armedDelete == w && System.currentTimeMillis() < armedUntil) {
					armedDelete = null;
					Waypoints.remove(w);
					setStatus("Deleted \"" + w.name + "\".");
				} else {
					armedDelete = w;
					armedUntil = System.currentTimeMillis() + 3000;
				}
			}
		}
	}

	private void setStatus(String text) {
		status = text;
		statusUntil = System.currentTimeMillis() + 2500;
	}

	boolean mouseDragged(double my) {
		if (!dragBar) {
			return false;
		}
		int n = Waypoints.inDim(dim).size();
		scroll = Ui.scrollFromThumb(my, rowsTop(), rowsHeight(), contentH(n), rowsHeight(), dragGrab);
		return true;
	}

	void mouseReleased() {
		dragBar = false;
	}

	boolean mouseScrolled(double dy) {
		glide.wheel(scroll, -dy * 40, maxScroll(Waypoints.inDim(dim).size()));
		return true;
	}

	boolean keyPressed(int keyCode) {
		return false;
	}
}
