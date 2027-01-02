package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Hotwire: suchen, auf "Add" klicken, weiterspielen. */
final class HotwireScreen extends PanelScreen {
	private static final String[] TABS = {"Mods", "Resource Packs", "Shaders", "My files"};
	private static final int ROW = 38;
	private static int tab;
	private static String query = "";

	private List<Hotwire.Found> list = List.of();
	private Map<Path, String> files = Map.of();
	private Set<String> owned = Set.of();
	private final List<Path> dropped = new ArrayList<>();
	private FlatEditBox find;
	private String error = "";
	private boolean loading, more, sure;
	private int run, waiting = count();
	private long typed;

	private HotwireScreen(Screen parent) {
		super(parent, "Hotwire", 440, 320);
	}

	static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new HotwireScreen(mc.gui.screen()));
	}

	@Override
	protected void build() {
		listY = py + 64;
		listH = ph - 64 - 38;
		if (tab != Hotwire.FILES) {
			find = new FlatEditBox(font, px + pw - 152, py + 12, 136, 18, Component.literal("Search")).icon("search");
			find.setValue(query);
			find.setResponder(v -> {
				if (!v.equals(query)) {
					query = v;
					typed = System.currentTimeMillis();
				}
			});
			addRenderableWidget(find);
			setInitialFocus(find);
		} else {
			button(px + pw - 116, py + 11, 100, "Open folder", 0, () -> net.minecraft.util.Util.getPlatform().openFile(Hotwire.game().resolve("mods").toFile()));
		}
		button(px + pw - 76, py + ph - 28, 60, "Done", 0, this::onClose);
		if (minecraft.level != null && (Hotwire.rejoin() > 0 || Hotwire.again && Hotwire.WAITING.isEmpty())) {
			button(px + pw - 76 - 88, py + ph - 28, 82, "Rejoin", 1, () -> {
				Hotwire.again = false;
				AccountSwitch.rejoin(minecraft);
			});
		} else if (Hotwire.canRestart() && (!Hotwire.WAITING.isEmpty() || !HotwireLive.ready())) {
			button(px + pw - 76 - 124, py + ph - 28, 118, sure ? "Restart now?" : "Quick restart", !Hotwire.WAITING.isEmpty() ? 1 : 0, () -> {
				if (sure) {
					Hotwire.restart();
				} else {
					sure = true;
					rebuild();
				}
			});
		}
		if (list.isEmpty() && files.isEmpty() && !loading) {
			load(false);
		}
	}

	private void load(boolean next) {
		int me = ++run, t = tab;
		loading = true;
		error = "";
		if (!next) {
			list = List.of();
			scrollTop();
		}
		if (t == Hotwire.FILES) {
			Hotwire.idle().thenAccept(m -> minecraft.execute(() -> {
				if (me == run) {
					files = m;
					loading = false;
				}
			}));
			return;
		}
		if (!next) {
			Hotwire.owned(t).thenAccept(s -> minecraft.execute(() -> {
				if (t == tab) {
					owned = s;
				}
			}));
		}
		Hotwire.search(t, query, next ? list.size() : 0).whenComplete((l, e) -> minecraft.execute(() -> {
			if (me != run) {
				return;
			}
			loading = false;
			if (e != null) {
				error = e.getCause() instanceof Hotwire.Problem p ? p.getMessage() : "No connection to Modrinth.";
				return;
			}
			List<Hotwire.Found> all = new ArrayList<>(next ? list : List.of());
			all.addAll(l);
			more = l.size() == 20 && all.size() < 200;
			list = all;
		}));
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		if (typed != 0 && System.currentTimeMillis() - typed > 350) {
			typed = 0;
			load(false);
		}
		if (waiting != count()) { // Knopf unten hervorheben
			waiting = count();
			minecraft.execute(this::rebuild);
		}
		int x = px + 16;
		for (int i = 0; i < TABS.length; i++) {
			int n = i;
			x += chip(g, x, py + 38, TABS[i], tab == i, mx, my, () -> {
				if (tab != n) {
					tab = n;
					list = List.of();
					files = Map.of();
					owned = Set.of();
					more = false;
					run++;
					loading = false;
					rebuild();
				}
			}) + 5;
		}
		int cx = mx, cy = my;
		if (!Ui.in(mx, my, px, listY, pw, listH)) {
			cx = cy = -1;
		}
		beginList(g);
		int y = listY - scroll(), from = y;
		y = tab == Hotwire.FILES ? files(g, y, cx, cy) : found(g, y, cx, cy);
		content = y - from;
		endList(g);
		int w = Hotwire.WAITING.size();
		String foot = w > 0 ? w + (w == 1 ? " mod starts" : " mods start") + " after a restart" : Hotwire.rejoin() > 0 ? Hotwire.rejoin() + (Hotwire.rejoin() == 1 ? " mod is" : " mods are") + " ready" : tab == Hotwire.MODS ? HotwireLive.ready() ? "New mods start when you rejoin your world" : "Most mods need one quick restart" : tab == Hotwire.FILES ? "Only add files you trust" : "From Modrinth, on right away";
		small(g, foot, px + 18, py + ph - 26, w > 0 ? Ui.TEXT : Ui.DIM, pw - 220);
		small(g, Hotwire.rejoin() > 0 ? "Rejoin your world to start " + (Hotwire.rejoin() == 1 ? "it" : "them") + ", Minecraft stays open" : Hotwire.again && w == 0 && minecraft.level != null ? "Rejoin loads your world again with the new mod" : w == 0 && HotwireLive.ready() ? "Minecraft stays open" : Hotwire.canRestart() ? "Brings you back to the same server or world" : w > 0 ? "Close and start Minecraft once" : "", px + 18, py + ph - 16, Ui.MUTE, pw - 220);
	}

	private int found(GuiGraphicsExtractor g, int y, int mx, int my) {
		if (list.isEmpty()) {
			Ui.center(g, font, loading || typed != 0 ? "Searching..." : error.isEmpty() ? "Nothing found" : error, px + pw / 2, listY + listH / 2 - 8, Ui.DIM);
			return y;
		}
		for (Hotwire.Found f : list) {
			if (shown(y, ROW)) {
				boolean has = owned.contains(f.id());
				row(g, y, mx, my, f.name(), f.text(), count(f.downloads()) + " downloads  by " + f.author(), HotwireIcons.get(f.id()), 0xFF000000 | f.color(), Hotwire.item(f.id()), has, () -> Hotwire.add(tab, f.id()));
			}
			y += ROW;
		}
		if (more && !loading && scroll() + listH > list.size() * ROW - 420) {
			load(true);
		}
		return y;
	}

	private int files(GuiGraphicsExtractor g, int y, int mx, int my) {
		for (Path p : List.copyOf(dropped)) {
			if (shown(y, ROW)) {
				row(g, y, mx, my, p.getFileName().toString(), "Dropped here. Click Add only if you trust this file.", "", null, 0xFF5A6270, Hotwire.item(p.toString()), false, () -> Hotwire.addFile(p));
			}
			y += ROW;
		}
		for (Map.Entry<Path, String> e : files.entrySet()) {
			if (shown(y, ROW)) {
				row(g, y, mx, my, e.getValue(), e.getKey().getFileName().toString(), "", null, 0xFF5A6270, Hotwire.item(e.getKey().toString()), false, () -> Hotwire.addFile(e.getKey()));
			}
			y += ROW;
		}
		if (files.isEmpty() && dropped.isEmpty()) {
			int c = px + pw / 2, m = listY + listH / 2 - 26;
			Ui.icon(g, "folder", c - 10, m, 20, Ui.MUTE);
			Ui.center(g, font, loading ? "Looking..." : "Drop a mod file (.jar) into this window", c, m + 28, Ui.TEXT);
			Ui.center(g, font, "or put it into your mods folder", c, m + 41, Ui.DIM);
		}
		return y;
	}

	private void row(GuiGraphicsExtractor g, int y, int mx, int my, String name, String text, String sub, net.minecraft.resources.Identifier icon, int color, Hotwire.Item it, boolean has, Runnable add) {
		int x = px + 14, w = pw - 32, h = ROW - 4;
		boolean over = Ui.in(mx, my, x, y, w, h);
		Ui.box(g, x, y, w, h, 9, over ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
		if (icon != null) {
			Gfx.blit(g, icon, x + 6, y + 6, 22, 22);
		} else {
			letter(g, x, y, name, color);
		}
		// rechts: Knopf oder Stand
		int state = it.state, bw = 46, bx = x + w - bw - 7, tw = w - 46;
		boolean again = state == Hotwire.NONE || state == Hotwire.FAILED;
		if (again && !has) {
			boolean b = Ui.in(mx, my, bx, y + 8, bw, 18);
			Ui.box(g, bx, y + 8, bw, 18, 9, b ? Look.alpha(Ui.BLUE, 0xD8) : Ui.BLUE, Ui.BLUE);
			String s = state == Hotwire.FAILED ? "Retry" : "Add";
			Ui.text(g, font, s, bx + (bw - Ui.width(font, s)) / 2, y + 13, Ui.ON_ACCENT);
			listHit(bx, y + 8, bw, 18, add);
			tw -= bw;
		} else {
			String s = has && again ? "Installed" : state == Hotwire.LIVE ? "Live" : state == Hotwire.RESTART ? "Restart" : state == Hotwire.REJOIN ? "Rejoin" : state == Hotwire.WORKING ? "..." : "Saved";
			int c = state == Hotwire.LIVE || state == Hotwire.REJOIN ? OK : state == Hotwire.RESTART ? 0xFFFFB340 : Ui.DIM, sw = Math.round(Ui.width(font, s) * 0.85f) + 14;
			int at = x + w - sw - 7;
			if (!it.added.isEmpty() && state != Hotwire.WORKING) {
				at -= 16;
				boolean b = Ui.in(mx, my, x + w - 21, y + 9, 15, 15);
				Ui.icon(g, "close", x + w - 18, y + 12, 9, b ? RED : Ui.MUTE);
				listHit(x + w - 21, y + 9, 15, 15, () -> Hotwire.undo(it));
			}
			Ui.box(g, at, y + 9, sw, 15, 7, Look.alpha(c, 0x28), Look.alpha(c, 0x80));
			Ui.textScaled(g, font, s, Ui.REG, at + 7, y + 13.2f, c == Ui.DIM ? Ui.TEXT : c, 0.85f);
			tw -= sw + (it.added.isEmpty() ? 0 : 16);
		}
		String title = Ui.fit(font, name, tw);
		Ui.text(g, font, title, x + 35, y + 6, Ui.TEXT);
		int left = tw - Ui.width(font, title) - 10;
		if (left > 70 && !sub.isEmpty()) {
			small(g, sub, x + 41 + Ui.width(font, title), y + 7, Ui.MUTE, left);
		}
		small(g, it.text.isEmpty() ? text : it.text, x + 35, y + 20, state == Hotwire.FAILED ? RED : it.text.isEmpty() ? Ui.DIM : Ui.TEXT, tw);
	}

	private static int count() {
		return Hotwire.WAITING.size() + Hotwire.STARTED.size() * 1000 + Hotwire.rejoin() * 1000000;
	}

	private void letter(GuiGraphicsExtractor g, int x, int y, String name, int color) {
		Ui.fill(g, x + 6, y + 6, 22, 22, 7, color);
		String l = name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
		int lum = ((color >> 16 & 255) * 3 + (color >> 8 & 255) * 6 + (color & 255)) / 10;
		Ui.text(g, font, l, Ui.BOLD, x + 17 - Ui.width(font, l, Ui.BOLD) / 2, y + 13, lum > 150 ? 0xFF15171C : 0xFFFFFFFF);
	}

	private static String count(long n) {
		return n >= 1_000_000 ? String.format(Locale.ROOT, "%.1fM", n / 1e6) : n >= 1000 ? n / 1000 + "k" : String.valueOf(n);
	}

	@Override
	public void onFilesDrop(List<Path> l) {
		for (Path p : l) {
			String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
			if (Files.isRegularFile(p) && n.endsWith(".jar") && !dropped.contains(p)) {
				dropped.add(p);
			}
		}
		if (tab != Hotwire.FILES && !dropped.isEmpty()) {
			tab = Hotwire.FILES;
			list = List.of();
			run++;
			loading = false;
			rebuild();
		}
	}
}
