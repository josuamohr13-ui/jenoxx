package dev.jenoxx.client;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.List;

/**
 * Ersetzt im Pause-Menue "Open to LAN" durch "Host World". Ist die eigene Welt schon geoeffnet, zeigt
 * Minecraft an dieser Stelle "Player Reporting" - dann steht dort ebenfalls "Host World", damit man das
 * Hosting jederzeit verwalten oder beenden kann.
 */
public final class HostButton {
	private HostButton() {}

	public static void onInit(Minecraft mc, Screen screen) {
		if (!(screen instanceof PauseScreen)) {
			return;
		}
		boolean ownWorld = mc.hasSingleplayerServer();
		List<AbstractWidget> buttons = Screens.getWidgets(screen);
		for (int i = 0; i < buttons.size(); i++) {
			AbstractWidget w = buttons.get(i);
			if (w.getMessage().getContents() instanceof TranslatableContents tc
					&& (tc.getKey().equals("menu.shareToLan") || (ownWorld && tc.getKey().equals("menu.playerReporting")))) {
				Button host = Button.builder(Component.literal(HostWorld.active() ? "World Online" : "Host World"),
								b -> mc.gui.setScreen(new HostWorldScreen(screen)))
						.bounds(w.getX(), w.getY(), w.getWidth(), w.getHeight()).build();
				host.active = mc.hasSingleplayerServer();
				buttons.remove(i);
				buttons.add(host);
				return;
			}
		}
	}
}
