package dev.jenoxx.client;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.HashMap;
import java.util.Map;

/**
 * Eigenes Titel- und Pausenmenue im JenoXx-Design. Die Vanilla-Bildschirme werden nach dem Aufbau unsichtbar
 * ersetzt; ihre Knoepfe bleiben im Hintergrund erhalten und werden fuer die eigentlichen Aktionen benutzt
 * (Welt verlassen, Optionen ...). So verhalten sich alle Aktionen genau wie im normalen Spiel.
 */
public final class JenoMenus {
	private JenoMenus() {}

	/** Von ScreenEvents.AFTER_INIT: Vanilla-Titel/Pause durch die JenoXx-Variante ersetzen. */
	public static void onInit(Minecraft mc, Screen screen) {
		if (!Settings.TH_MENUS.bool()) {
			return;
		}
		if (screen instanceof TitleScreen) {
			mc.gui.setScreen(new JenoTitleScreen(screen));
		} else if (screen instanceof PauseScreen p && p.showsPauseMenu()) {
			mc.gui.setScreen(new JenoPauseScreen(screen));
		}
	}

	/** Knoepfe eines (fertig aufgebauten) Vanilla-Bildschirms nach Uebersetzungsschluessel. */
	static Map<String, AbstractWidget> buttons(Screen vanilla) {
		Map<String, AbstractWidget> out = new HashMap<>();
		try {
			for (AbstractWidget w : Screens.getWidgets(vanilla)) {
				if (w.getMessage().getContents() instanceof TranslatableContents tc) {
					out.putIfAbsent(tc.getKey(), w);
				}
			}
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Vanilla-Knoepfe nicht lesbar", e);
		}
		return out;
	}

	/** Einen Vanilla-Knopf ausloesen (wie ein Klick). */
	static boolean press(AbstractWidget w) {
		if (w instanceof AbstractButton b && b.active) {
			b.onPress(new net.minecraft.client.input.KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0));
			return true;
		}
		return false;
	}

	/** Minecraft-Version fuer die Anzeige. */
	static String mcVersion() {
		return FabricLoader.getInstance().getModContainer("minecraft")
				.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
	}

	/** Version des JenoXx Clients. */
	static String clientVersion() {
		return FabricLoader.getInstance().getModContainer("jenoxxclient")
				.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
	}
}
