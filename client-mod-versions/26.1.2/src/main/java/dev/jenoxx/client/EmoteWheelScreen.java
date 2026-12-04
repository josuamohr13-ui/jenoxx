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
		if (mc.player != null && mc.screen == null) {
			mc.setScreen(new EmoteWheelScreen());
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
		R = Math.max(50, Math.min(108, Math.round((height / 2f - 38) / 1.36f))); // passt auch in kleine Fenster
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
			Emotes.play(w.get(hovered).id());
		} else if (stopHovered) {
			Emotes.stop();
		}
		onClose();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		g.fillGradient(0, 0, width, height, 0xA0060810, 0xC0060810);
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
		Ui.fill(g, cx - plate, cy - plate, plate * 2, plate * 2, plate, 0x8C080A10);
		Ui.ring(g, cx - plate, cy - plate, plate * 2, plate * 2, plate, 0x1EFFFFFF);
		Ui.ring(g, cx - R, cy - R, R * 2, R * 2, R, 0x10FFFFFF);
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
			int fill = lerp(0xD0121722, 0xF01A2436, l);
			int ring = on ? Ui.blue(0xC0) : lerp(0x26FFFFFF, Ui.blue(0xFF), l);
			Ui.box(g, x0, y0, bw, bh, 10, fill, ring);
			if (l > 0.02f) {
				Ui.fill(g, x0 + 6, y0 + bh - 3, bw - 12, 2, 1, Ui.blue(Math.round(0xFF * l)));
			}
			EmotePreview.draw(g, i, e, x0 + 1, y0 + 1, x0 + bw - 1, y0 + bh - 12, Math.max(9, Math.round((bh - 14) / 2.5f)), 0.35f);
			Ui.center(g, font, Ui.fit(font, e.name(), bw - 6), x, y0 + bh - 11, l > 0.5f || on ? 0xFFFFFFFF : Ui.DIM);
		}
		// Mitte: grosse Vorschau des markierten Emotes, sonst Stop / Schliessen
		boolean big = hovered >= 0 && hovered < w.size();
		centerAnim += ((big ? 1 : 0) - centerAnim) * Math.min(1, k * 1.6f);
		Ui.fill(g, cx - ir, cy - ir, ir * 2, ir * 2, ir, stopHovered ? 0xE0B3383E : 0xE00D1119);
		Ui.ring(g, cx - ir, cy - ir, ir * 2, ir * 2, ir, stopHovered ? 0x80FFFFFF : 0x30FFFFFF);
		if (big) {
			int sc = Math.max(12, Math.round(ir * 2 / 3.0f * (0.85f + 0.15f * centerAnim)));
			EmotePreview.draw(g, 15, w.get(hovered), cx - ir, cy - ir + 2, cx + ir, cy + ir - 2, sc, 0.2f);
		} else {
			Ui.center(g, font, Emotes.current() != null ? "Stop" : "Close", cx, cy - 4, stopHovered ? 0xFFFFFFFF : Ui.DIM);
		}

		// Seiten
		int pages = Emotes.wheelPages().size();
		if (pages > 1) {
			Ui.box(g, cx - plateR() - 30, cy - 12, 24, 24, 12, arrowHovered == -1 ? Ui.blue(0xE0) : 0xC0101420, 0x50FFFFFF);
			Ui.center(g, font, "<", cx - plateR() - 18, cy - 4, 0xFFFFFFFF);
			Ui.box(g, cx + plateR() + 6, cy - 12, 24, 24, 12, arrowHovered == 1 ? Ui.blue(0xE0) : 0xC0101420, 0x50FFFFFF);
			Ui.center(g, font, ">", cx + plateR() + 18, cy - 4, 0xFFFFFFFF);
		}
		boolean fav = Emotes.hasFavourites() && page == 0;
		int allPage = Emotes.hasFavourites() ? page : page + 1;
		String title = fav ? "Favourites" : "All emotes " + allPage + "/" + (Emotes.hasFavourites() ? pages - 1 : pages);
		String hovName = hovered >= 0 && hovered < w.size() ? w.get(hovered).name() : "";
		Ui.center(g, font, hovName.isEmpty() ? title : hovName, cx, cy - plateR() - 22, Ui.TEXT);
		if (!hovName.isEmpty()) {
			Ui.center(g, font, title, cx, cy - plateR() - 11, Ui.MUTE);
		}
		// Punkte fuer die Seiten
		int dotsW = pages * 8;
		for (int i = 0; i < pages; i++) {
			Ui.fill(g, cx - dotsW / 2 + i * 8 + 1, cy + plateR() + 8, 5, 5, 2, i == page ? 0xFFFFFFFF : 0x60FFFFFF);
		}
		Ui.center(g, font, "Release the key to play  -  scroll, arrows or Q/E: next page", cx, cy + plateR() + 18, Ui.MUTE);
	}

	private int plateR() {
		return R + cardH() / 2 + 12;
	}

	private static int lerp(int a, int b, float t) {
		int out = 0;
		for (int sh = 0; sh < 32; sh += 8) {
			int x = (a >>> sh) & 0xFF, y = (b >>> sh) & 0xFF;
			out |= (Math.round(x + (y - x) * t) & 0xFF) << sh;
		}
		return out;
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
