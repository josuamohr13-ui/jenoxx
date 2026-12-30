package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;

/** Klicks im Chat: Waypoint-Links ("Add") und das Rechtsklick-Menue der Chat-Utils. */
public final class ChatClicks {
	private ChatClicks() {}

	/** @return true = Klick wurde von uns verarbeitet (Vanilla soll nichts mehr damit tun). */
	public static boolean onClick(Screen screen, double mx, double my, int button) {
		if (!(screen instanceof ChatScreen)) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		if (ChatMenu.isOpen()) {
			return ChatMenu.click(mx, my, button);
		}
		if (ChatWindows.click(screen, mx, my, button)) {
			return true;
		}
		// in den allgemeinen Einstellungen ausschaltbar: dann gehen Klicks ganz normal an Minecraft (Links bleiben)
		boolean menu = Settings.FR_PICK.bool();
		if (button == 1) {
			return menu && (ChatMenu.tryOpen(mx, my) || ChatPick.click(mx, my));
		}
		if (button == 0) {
			var finder = new net.minecraft.client.gui.ActiveTextCollector.ClickableStyleFinder(mc.font, (int) mx, (int) my);
			mc.gui.hud.getChat().captureClickableText(finder, mc.getWindow().getGuiScaledHeight(), mc.gui.hud.getGuiTicks(), net.minecraft.client.gui.components.ChatComponent.DisplayMode.FOREGROUND);
			Style style = finder.result();
			if (style != null) {
				ClickEvent click = style.getClickEvent();
				if (click instanceof ClickEvent.RunCommand run && (Waypoints.handleCommand(run.command()) || McStory.handleCommand(run.command()) || Share.handleCommand(run.command()))) {
					Hooks.chatClick = true;
					return true;
				}
			}
			// Linksklick ohne Link: wie Rechtsklick das kleine Menue (Spieler hinzufuegen, schreiben ...)
			if (menu && (style == null || style.getClickEvent() == null)) {
				// sonst: Spieler in der Welt unter der Maus
				return ChatMenu.tryOpen(mx, my) || ChatPick.click(mx, my);
			}
		}
		return false;
	}
}
