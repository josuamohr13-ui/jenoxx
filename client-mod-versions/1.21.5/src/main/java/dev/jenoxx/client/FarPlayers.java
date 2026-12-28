package dev.jenoxx.client;

import net.minecraft.client.Minecraft;

import java.util.List;

/** Spieler ausserhalb der Sichtweite fuer die Locator Bar. Erst ab Minecraft 1.21.6 sagt der Server, wo sie sind. */
final class FarPlayers {
	private FarPlayers() {}

	static void add(Minecraft mc, List<LocatorBar.Target> out, int range) {
	}
}
