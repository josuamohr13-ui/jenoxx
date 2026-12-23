package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Emote-Rad: Taste gedrueckt halten, Maus auf ein Emote bewegen, loslassen = abspielen (Klick geht auch).
 * Mehrere Seiten: zuerst die Favoriten (im Cosmetics-Menue mit Stern), danach alle Emotes.
 * Seite wechseln: Mausrad, Pfeile links/rechts am Rad oder Q / E.
 */
public final class EmoteWheelScreen extends Screen {
	private int R = 78;
	private static int page = 0;
	private int hovered = -1;
	private boolean stopHovered;
	private int arrowHovered; // -1 links, 1 rechts, 0 keiner
	private final long opened = System.currentTimeMillis();
	private boolean qDown, eDown;
	/** Hover-Animation je Platz (0..1). */
	private final float[] lift = new float[16];
	private float centerAnim;
	private long lastFrame = System.currentTimeMillis();

	private EmoteWheelScreen() {
		super(Component.literal("Emotes"));
	}

	/** Taste aus den Client-Einstellungen. */
	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.gui.screen() == null) {
			mc.gui.setScreen(new EmoteWheelScreen());
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private boolean keyHeld() {
		var k = Settings.CL_EMOTE_KEY.getKey();
		return Settings.CL_EMOTE_KEY.isKeyBound() && ClientModule.isDown(minecraft.getWindow().handle(), k);
	}

	private void turn(int dir) {
		int n = Emotes.wheelPages().size();
		page = Math.floorMod(page + dir, Math.max(1, n));
	}

	@Override
	protected void init() {
		R = Math.max(50, Math.min(108, Math.round((height / 2f - 46) / 1.36f))); // passt auch in kleine Fenster
	}

	@Override
	public void tick() {
		// Q / E blaettern (per Abfrage, damit es in jeder Minecraft-Version gleich funktioniert)
		long win = minecraft.getWindow().handle();
		boolean q = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_Q) == GLFW.GLFW_PRESS;
		boolean e = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_E) == GLFW.GLFW_PRESS;
		if (q && !qDown) {
			turn(-1);
		}
		if (e && !eDown) {
			turn(1);
		}
		qDown = q;
		eDown = e;
		// Losgelassen: markiertes Emote abspielen
		if (!keyHeld() && System.currentTimeMillis() - opened > 120) {
			select();
		}
	}

	/** Kartengroesse je nach Radgroesse. */
	private int cardW() {
		return Math.max(34, Math.min(58, Math.round(R * 0.54f)));
	}

	private int cardH() {
		return Math.round(cardW() * 1.3f);
	}

	/** Radius der Mitte (Stop / grosse Vorschau). */
	private int innerR() {
		return Math.max(24, R - cardH() / 2 - 10);
	}

	@Override
	public void removed() {
		EmotePreview.clear();
		super.removed();
	}

	private List<Emotes.Emote> current() {
		List<List<Emotes.Emote>> pages = Emotes.wheelPages();
		page = Math.floorMod(page, Math.max(1, pages.size()));
		return pages.isEmpty() ? List.of() : pages.get(page);
	}

	private void select() {
		List<Emotes.Emote> w = current();
		if (hovered >= 0 && hovered < w.size()) {
			Emotes.Emote e = w.get(hovered);
			if (!Plus.ownsEmote(e.id())) {
				minecraft.gui.setScreen(new BuyScreen(null, "emote:" + e.id(), e.name(), "Emote with its own effects - other JenoXx players see it too"));
				return;
			}
			Emotes.play(e.id());
		} else if (stopHovered) {
			Emotes.stop();
		}
		onClose();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Look.update();
		g.fillGradient(0, 0, width, height, Look.dark() ? 0x70000000 : 0x40FFFFFF, Look.dark() ? 0x98000000 : 0x66F2F2F6);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		int cx = width / 2;
		int cy = height / 2;
		List<Emotes.Emote> w = current();
		int n = Math.max(1, w.size());
		double dx = mouseX - cx;
		double dy = mouseY - cy;
		double dist = Math.sqrt(dx * dx + dy * dy);
		hovered = -1;
		stopHovered = dist < innerR();
		arrowHovered = Ui.in(mouseX, mouseY, cx - plateR() - 30, cy - 12, 24, 24) ? -1 : Ui.in(mouseX, mouseY, cx + plateR() + 6, cy - 12, 24, 24) ? 1 : 0;
		if (dist >= innerR() && dist < plateR() + 8 && arrowHovered == 0 && !w.isEmpty()) {
			double ang = Math.toDegrees(Math.atan2(dy, dx)) + 90 + 180.0 / n;
			hovered = (int) Math.floor(((ang % 360) + 360) % 360 / (360.0 / n));
		}
		var font = minecraft.font;
		int cw = cardW(), ch = cardH(), ir = innerR();
		long now = System.currentTimeMillis();
		float k = 1 - (float) Math.pow(0.0001, Math.min(100, now - lastFrame) / 1000.0); // ~ gleich schnell bei jeder FPS
		lastFrame = now;
		// Teller hinter dem Rad
		int plate = R + ch / 2 + 12;
		Ui.iosGlass(g, cx - plate, cy - plate, plate * 2, plate * 2, plate);
		// Plaetze: kleine Figur, die das Emote vorfuehrt, Name darunter
		Emotes.Emote playing = Emotes.current();
		for (int i = 0; i < w.size() && i < lift.length; i++) {
			lift[i] += ((i == hovered ? 1 : 0) - lift[i]) * k * 1.6f;
			lift[i] = Math.max(0, Math.min(1, lift[i]));
			float l = lift[i];
			double a = Math.toRadians(i * 360.0 / n - 90);
			float rr = R + 4 * l; // markierter Platz rueckt etwas nach aussen
			int x = cx + (int) Math.round(Math.cos(a) * rr);
			int y = cy + (int) Math.round(Math.sin(a) * rr);
			int bw = cw + Math.round(6 * l), bh = ch + Math.round(6 * l);
			int x0 = x - bw / 2, y0 = y - bh / 2;
			Emotes.Emote e = w.get(i);
			boolean on = e == playing;
			Ui.iosTile(g, x0, y0, bw, bh, 14, l, Math.max(l, on ? 0.7f : 0f));
			EmotePreview.draw(g, i, e, x0 + 1, y0 + 1, x0 + bw - 1, y0 + bh - 12, Math.max(9, Math.round((bh - 14) / 2.5f)), 0.35f);
			Ui.center(g, font, Ui.fit(font, e.name(), bw - 6), x, y0 + bh - 12, l > 0.5f || on ? Ui.TEXT : Ui.DIM);
			if (!Plus.ownsEmote(e.id())) {
				Ui.icon(g, "star", x0 + bw - 13, y0 + 5, 8, Ui.pick(0xFFFFC24D, 0xFFB47A00)); // im Shop
			}
		}
		// Mitte: grosse Vorschau des markierten Emotes, sonst Stop / Schliessen
		boolean big = hovered >= 0 && hovered < w.size();
		centerAnim += ((big ? 1 : 0) - centerAnim) * Math.min(1, k * 1.6f);
		Ui.fill(g, cx - ir, cy - ir, ir * 2, ir * 2, ir, stopHovered ? Look.alpha(Ui.BLUE, 0xE6) : Look.alpha(Ui.PANEL, 0xC0));
		Ui.edge(g, cx - ir, cy - ir, ir * 2, ir * 2, ir, Look.dark() ? 0x48FFFFFF : 0xE0FFFFFF, Ui.LINE);
		if (big) {
			int sc = Math.max(12, Math.round(ir * 2 / 3.0f * (0.85f + 0.15f * centerAnim)));
			EmotePreview.draw(g, 15, w.get(hovered), cx - ir, cy - ir + 2, cx + ir, cy + ir - 2, sc, 0.2f);
		} else {
			Ui.center(g, font, Emotes.current() != null ? "Stop" : "Close", cx, cy - 4, stopHovered ? Ui.ON_ACCENT : Ui.DIM);
		}

		// Seiten
		int pages = Emotes.wheelPages().size();
		if (pages > 1) {
			Ui.box(g, cx - plateR() - 30, cy - 12, 24, 24, 12, arrowHovered == -1 ? Ui.BLUE : Look.alpha(Ui.PANEL, 0xC0), Ui.LINE);
			Ui.icon(g, "chevron_left", cx - plateR() - 23, cy - 5, 10, arrowHovered == -1 ? Ui.ON_ACCENT : Ui.TEXT);
			Ui.box(g, cx + plateR() + 6, cy - 12, 24, 24, 12, arrowHovered == 1 ? Ui.BLUE : Look.alpha(Ui.PANEL, 0xC0), Ui.LINE);
			Ui.icon(g, "chevron_right", cx + plateR() + 13, cy - 5, 10, arrowHovered == 1 ? Ui.ON_ACCENT : Ui.TEXT);
		}
		boolean fav = Emotes.hasFavourites() && page == 0;
		int allPage = Emotes.hasFavourites() ? page : page + 1;
		String title = fav ? "Favourites" : "All emotes " + allPage + "/" + (Emotes.hasFavourites() ? pages - 1 : pages);
		int tw = font.width(title) + 20;
		Ui.box(g, cx - tw / 2, cy - plateR() - 21, tw, 16, 8, Look.alpha(Ui.PANEL, 0xC0), Ui.LINE);
		Ui.center(g, font, title, cx, cy - plateR() - 17, Ui.TEXT);
		boolean locked = big && !Plus.ownsEmote(w.get(hovered).id());
		String hint = locked ? "Release to buy  -  " + Plus.euro(Plus.myPrice("emote:" + w.get(hovered).id())) : "Release to play  -  scroll or Q/E: next page";
		int hw = font.width(hint) + 20;
		Ui.box(g, cx - hw / 2, cy + plateR() + 4, hw, 27, 10, Look.alpha(Ui.PANEL, 0xC0), Ui.LINE);
		// Punkte fuer die Seiten
		int dotsW = pages * 8;
		for (int i = 0; i < pages; i++) {
			Ui.fill(g, cx - dotsW / 2 + i * 8 + 1, cy + plateR() + 8, 5, 5, 2, i == page ? Ui.TEXT : Ui.fade(Ui.TEXT, 0.35f));
		}
		Ui.center(g, font, hint, cx, cy + plateR() + 19, Ui.MUTE);
	}

	private int plateR() {
		return R + cardH() / 2 + 12;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY != 0) {
			turn(scrollY > 0 ? -1 : 1);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (button == 0) {
			if (arrowHovered != 0) {
				turn(arrowHovered);
				return true;
			}
			select();
			return true;
		}
		return super.mouseClicked(In.mb(mx, my, button), In.dbl);
	}
}
