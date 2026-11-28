package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Emote-Rad: Taste gedrueckt halten, Maus auf ein Emote bewegen, loslassen = abspielen (Klick geht auch).
 * Welche 8 Emotes im Rad liegen, stellt man im Cosmetics-Menue (Reiter Emotes) ein.
 */
public final class EmoteWheelScreen extends Screen {
	private static final int R = 78;
	private int hovered = -1;
	private boolean stopHovered;
	private final long opened = System.currentTimeMillis();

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

	@Override
	public void tick() {
		// Losgelassen: markiertes Emote abspielen
		if (!keyHeld() && System.currentTimeMillis() - opened > 120) {
			select();
		}
	}

	private void select() {
		List<Emotes.Emote> w = Emotes.wheel();
		if (hovered >= 0 && hovered < w.size()) {
			Emotes.play(w.get(hovered).id());
		} else if (stopHovered) {
			Emotes.stop();
		}
		onClose();
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		g.fill(0, 0, width, height, 0x66000000);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		super.render(g, mouseX, mouseY, partialTick);
		int cx = width / 2;
		int cy = height / 2;
		List<Emotes.Emote> w = Emotes.wheel();
		int n = Math.max(1, w.size());
		double dx = mouseX - cx;
		double dy = mouseY - cy;
		double dist = Math.sqrt(dx * dx + dy * dy);
		hovered = -1;
		stopHovered = dist < 24;
		if (dist >= 24 && !w.isEmpty()) {
			double ang = Math.toDegrees(Math.atan2(dy, dx)) + 90 + 180.0 / n;
			hovered = (int) Math.floor(((ang % 360) + 360) % 360 / (360.0 / n));
		}
		Ui.shadow(g, cx - R - 44, cy - R - 20, 2 * R + 88, 2 * R + 40, 30);
		var font = minecraft.font;
		for (int i = 0; i < w.size(); i++) {
			double a = Math.toRadians(i * 360.0 / n - 90);
			int x = cx + (int) Math.round(Math.cos(a) * R);
			int y = cy + (int) Math.round(Math.sin(a) * R);
			boolean hov = i == hovered;
			String name = w.get(i).name();
			int bw = Math.max(64, Ui.width(font, name) + 16);
			Ui.box(g, x - bw / 2, y - 12, bw, 24, 12, hov ? 0xE03D8BFF : 0xC0101420, hov ? 0xB0FFFFFF : 0x40FFFFFF);
			Ui.center(g, font, name, x, y - 4, 0xFFFFFFFF);
		}
		Ui.box(g, cx - 22, cy - 22, 44, 44, 22, stopHovered ? 0xE0D2494F : 0xC0101420, 0x50FFFFFF);
		Ui.center(g, font, Emotes.current() != null ? "Stop" : "Close", cx, cy - 4, 0xFFFFFFFF);
		if (w.isEmpty()) {
			Ui.center(g, font, "No emotes on the wheel - add some in Cosmetics > Emotes", cx, cy + R + 30, Ui.DIM);
		} else {
			Ui.center(g, font, "Release the key to play", cx, cy + R + 30, Ui.DIM);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (button == 0) {
			select();
			return true;
		}
		return super.mouseClicked(In.mb(mx, my, button), In.dbl);
	}
}
