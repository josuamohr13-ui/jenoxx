package dev.jenoxx.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;

/**
 * HD Screenshots: F2 rendert die Welt einmal in 2- bis 4-facher Aufloesung (wie das Panorama von Vanilla:
 * Fenstergroesse und Bildpuffer kurz vergroessern, Welt zeichnen, speichern, zuruecksetzen).
 * Klappt etwas nicht (z. B. Shader-Mods), wird ganz normal ein Screenshot gemacht.
 */
public final class HdScreenshot {
	private HdScreenshot() {}

	/** @return true = HD-Bild wurde gemacht (sonst normalen Screenshot machen). */
	public static boolean grab(Runnable shoot) {
		Minecraft mc = Minecraft.getInstance();
		if (!Settings.HD_SHOTS.enabled || mc.level == null || mc.player == null) {
			return false;
		}
		long id = mc.getWindow().handle();
		if (Settings.HD_SHIFT.bool() && !ClientModule.isDown(id, ClientModule.keyboard(org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT))
				&& !ClientModule.isDown(id, ClientModule.keyboard(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT))) {
			return false;
		}
		var win = mc.getWindow();
		int w0 = win.getWidth(), h0 = win.getHeight();
		int k = Settings.HD_SCALE.get();
		while (k > 1 && Math.max(w0, h0) * k > 15360) {
			k--; // groesste Texturgroesse der Grafikkarte nicht ueberschreiten
		}
		if (k <= 1 || w0 <= 0 || h0 <= 0) {
			return false;
		}
		RenderTarget rt = mc.gameRenderer.mainRenderTarget();
		boolean hideGui = mc.gui.hud.isHidden();
		try {
			win.setWidth(w0 * k);
			win.setHeight(h0 * k);
			rt.resize(w0 * k, h0 * k);
			if (!hideGui) {
				mc.gui.hud.toggle();
			} // nur die Welt (HUD und Hand passen nicht zur hohen Aufloesung)
			// die Welt wird beim Zeichnen verbraucht: fuer das grosse Bild noch einmal einsammeln
			mc.gameRenderer.extract(DeltaTracker.ONE, true);
			mc.gameRenderer.renderLevel(DeltaTracker.ONE);
			shoot.run();
			if (Settings.HD_SOUND.bool()) {
				mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.SPYGLASS_USE, 1.4F));
			}
			return true;
		} catch (Throwable t) {
			JenoXxClient.LOGGER.warn("HD screenshot failed, taking a normal one", t);
			return false;
		} finally {
			if (mc.gui.hud.isHidden() != hideGui) {
				mc.gui.hud.toggle();
			}
			win.setWidth(w0);
			win.setHeight(h0);
			rt.resize(w0, h0);
		}
	}
}
