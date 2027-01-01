package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Kleines Glas-Fenster in der Mitte mit Titel, Klickflaechen und Liste zum Scrollen (Teilen, Fehler melden ...). */
abstract class PanelScreen extends Screen {
	static final int RED = 0xFFFF6B63, OK = 0xFF34C759;

	protected final Screen parent;
	private final int wantW, wantH;
	protected int px, py, pw, ph;
	/** Liste: Flaeche, Inhalt und Stand. */
	protected int listY, listH, content;
	private float scroll, target;
	private long last;

	private record Hit(int x, int y, int w, int h, Runnable action) {}

	private final List<Hit> hits = new ArrayList<>();

	PanelScreen(Screen parent, String title, int w, int h) {
		super(Component.literal(title));
		this.parent = parent;
		wantW = w;
		wantH = h;
	}

	@Override
	protected void init() {
		pw = Math.min(width - 12, wantW);
		ph = Math.min(height - 12, wantH);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		build();
	}

	/** Knoepfe und Felder anlegen. */
	protected abstract void build();

	protected abstract void draw(GuiGraphicsExtractor g, int mx, int my);

	protected void rebuild() {
		clearWidgets();
		init();
	}

	protected GlassButton button(int x, int y, int w, String label, int kind, Runnable r) {
		return addRenderableWidget(new GlassButton(x, y, w, 20, label, kind, b -> r.run()));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		hits.clear();
		long now = System.nanoTime();
		float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
		last = now;
		target = Math.max(0, Math.min(Math.max(0, content - listH), target));
		scroll += (target - scroll) * (1 - (float) Math.exp(-dt * 16));
		if (Math.abs(target - scroll) < 0.4f) {
			scroll = target;
		}
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Ui.fill(g, px, py, pw, ph, 16, Ui.pick(0x70101014, 0x70F4F4F8));
		Ui.text(g, font, Ui.fit(font, title.getString(), pw - 36), Ui.BOLD, px + 18, py + 15, Ui.TEXT);
		draw(g, mx, my);
	}

	protected void scrollTop() {
		scroll = target = 0;
	}

	protected int scroll() {
		return Math.round(scroll);
	}

	protected void beginList(GuiGraphicsExtractor g) {
		g.enableScissor(px + 6, listY, px + pw - 6, listY + listH);
	}

	protected void endList(GuiGraphicsExtractor g) {
		g.disableScissor();
		if (content > listH) {
			int h = Math.max(16, listH * listH / content), y = listY + Math.round((listH - h) * scroll / (content - listH));
			Ui.fill(g, px + pw - 9, y, 3, h, 1, Look.alpha(Ui.TEXT, 0x50));
		}
	}

	protected boolean shown(int y, int h) {
		return y + h > listY && y < listY + listH;
	}

	protected void hit(int x, int y, int w, int h, Runnable r) {
		hits.add(new Hit(x, y, w, h, r));
	}

	/** Klickflaeche in der Liste (nur der sichtbare Teil). */
	protected void listHit(int x, int y, int w, int h, Runnable r) {
		int a = Math.max(y, listY), b = Math.min(y + h, listY + listH);
		if (b > a) {
			hits.add(new Hit(x, a, w, b - a, r));
		}
	}

	protected void small(GuiGraphicsExtractor g, String s, int x, int y, int color, int maxW) {
		Ui.textScaled(g, font, Ui.fit(font, s, (int) (maxW / 0.85f)), Ui.REG, x, y, color, 0.85f);
	}

	/** Haekchen-Feld: 0 = aus, 1 = an, 2 = teilweise. */
	protected void check(GuiGraphicsExtractor g, int x, int y, int state, boolean hover) {
		Ui.box(g, x, y, 11, 11, 4, state > 0 ? Ui.BLUE : hover ? Ui.TILE_HOVER : Ui.TILE, state > 0 ? Ui.BLUE : Look.alpha(Ui.TEXT, 0x60));
		if (state == 1) {
			Ui.icon(g, "check", x + 2, y + 2, 7, Ui.ON_ACCENT);
		} else if (state == 2) {
			Ui.fill(g, x + 3, y + 5, 5, 1, 0, Ui.ON_ACCENT);
		}
	}

	protected int chip(GuiGraphicsExtractor g, int x, int y, String label, boolean on, int mx, int my, Runnable r) {
		int w = Math.round(Ui.width(font, label) * 0.85f) + 14;
		boolean h = Ui.in(mx, my, x, y, w, 15);
		Ui.box(g, x, y, w, 15, 7, on ? Ui.BLUE : h ? Ui.TILE_HOVER : Ui.TILE, on ? Ui.BLUE : Ui.LINE);
		Ui.textScaled(g, font, label, Ui.REG, x + 7, y + 4.2f, on ? Ui.ON_ACCENT : h ? Ui.TEXT : Ui.DIM, 0.85f);
		hit(x, y, w, 15, r);
		return w;
	}

	protected void bar(GuiGraphicsExtractor g, int x, int y, int w, double k) {
		Ui.fill(g, x, y, w, 6, 3, Ui.TRACK);
		Ui.fill(g, x, y, Math.max(6, (int) (w * Math.max(0, Math.min(1, k)))), 6, 3, Ui.BLUE);
	}

	/** Text mit Umbruch; gibt die Y-Stelle darunter zurueck. */
	protected int para(GuiGraphicsExtractor g, String s, int x, int y, int w, int color) {
		for (var line : font.split(Ui.c(s, Ui.REG), (int) (w / 0.85f))) {
			Gfx.push(g);
			Gfx.translate(g, x, y);
			Gfx.scale(g, 0.85f);
			Txt.drawString(g, font, line, 0, 0, color, false);
			Gfx.pop(g);
			y += 10;
		}
		return y;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		target -= (float) dy * 34;
		return true;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (button == 0) {
			for (Hit h : List.copyOf(hits)) {
				if (Ui.in(mx, my, h.x, h.y, h.w, h.h)) {
					MenuFrame.click();
					h.action.run();
					return true;
				}
			}
		}
		return super.mouseClicked(In.mb(mx, my, button), In.dbl);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
