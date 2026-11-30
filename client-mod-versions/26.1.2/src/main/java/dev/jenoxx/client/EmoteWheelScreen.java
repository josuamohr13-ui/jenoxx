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
		R = Math.max(52, Math.min(78, (height - 120) / 2)); // passt auch in kleine Fenster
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
		g.fill(0, 0, width, height, 0x66000000);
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
		stopHovered = dist < 24;
		arrowHovered = Ui.in(mouseX, mouseY, cx - R - 66, cy - 12, 24, 24) ? -1 : Ui.in(mouseX, mouseY, cx + R + 42, cy - 12, 24, 24) ? 1 : 0;
		if (dist >= 24 && dist < R + 40 && arrowHovered == 0 && !w.isEmpty()) {
			double ang = Math.toDegrees(Math.atan2(dy, dx)) + 90 + 180.0 / n;
			hovered = (int) Math.floor(((ang % 360) + 360) % 360 / (360.0 / n));
		}
		var font = minecraft.font;
		Ui.shadow(g, cx - R - 44, cy - R - 20, 2 * R + 88, 2 * R + 40, 30);
		for (int i = 0; i < w.size(); i++) {
			double a = Math.toRadians(i * 360.0 / n - 90);
			int x = cx + (int) Math.round(Math.cos(a) * R);
			int y = cy + (int) Math.round(Math.sin(a) * R);
			boolean hov = i == hovered;
			String name = w.get(i).name();
			int bw = Math.max(64, Ui.width(font, name) + 16);
			Ui.box(g, x - bw / 2, y - 12, bw, 24, 12, hov ? Ui.blue(0xE0) : 0xC0101420, hov ? 0xB0FFFFFF : 0x40FFFFFF);
			Ui.center(g, font, name, x, y - 4, 0xFFFFFFFF);
		}
		Ui.box(g, cx - 22, cy - 22, 44, 44, 22, stopHovered ? 0xE0D2494F : 0xC0101420, 0x50FFFFFF);
		Ui.center(g, font, Emotes.current() != null ? "Stop" : "Close", cx, cy - 4, 0xFFFFFFFF);

		// Seiten
		int pages = Emotes.wheelPages().size();
		if (pages > 1) {
			Ui.box(g, cx - R - 66, cy - 12, 24, 24, 12, arrowHovered == -1 ? Ui.blue(0xE0) : 0xC0101420, 0x50FFFFFF);
			Ui.center(g, font, "<", cx - R - 54, cy - 4, 0xFFFFFFFF);
			Ui.box(g, cx + R + 42, cy - 12, 24, 24, 12, arrowHovered == 1 ? Ui.blue(0xE0) : 0xC0101420, 0x50FFFFFF);
			Ui.center(g, font, ">", cx + R + 54, cy - 4, 0xFFFFFFFF);
		}
		boolean fav = Emotes.hasFavourites() && page == 0;
		int allPage = Emotes.hasFavourites() ? page : page + 1;
		String title = fav ? "Favourites" : "All emotes " + allPage + "/" + (Emotes.hasFavourites() ? pages - 1 : pages);
		Ui.center(g, font, title, cx, cy - R - 34, Ui.TEXT);
		// Punkte fuer die Seiten
		int dotsW = pages * 8;
		for (int i = 0; i < pages; i++) {
			Ui.fill(g, cx - dotsW / 2 + i * 8 + 1, cy + R + 22, 5, 5, 2, i == page ? 0xFFFFFFFF : 0x60FFFFFF);
		}
		Ui.center(g, font, "Release the key to play  -  scroll, arrows or Q/E: next page", cx, cy + R + 34, Ui.DIM);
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
