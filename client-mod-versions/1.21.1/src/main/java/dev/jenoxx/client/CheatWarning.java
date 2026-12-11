package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Hinweis vor dem ersten Einschalten von Mods, die auf manchen Servern als Cheat gelten (Mini Map, Freecam).
 * Erst nach "Turn on" wird das Modul eingeschaltet; danach wird nicht mehr gefragt.
 */
public final class CheatWarning {
	private CheatWarning() {}

	public static void ask(ClientModule m) {
		Minecraft mc = Minecraft.getInstance();
		Screen back = mc.screen;
		mc.setScreen(new ConfirmScreen(yes -> {
			if (yes) {
				m.warned.setText("1");
				m.enabled = true;
				Settings.save();
			}
			mc.setScreen(back);
		}, Component.literal(m.name + " - read this first"),
				Component.literal(m.warning + "\n\nDo you want to turn it on?"),
				Component.literal("Turn on"), Component.literal("Cancel")));
	}
}
