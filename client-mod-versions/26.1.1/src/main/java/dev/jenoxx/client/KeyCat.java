package dev.jenoxx.client;

import net.minecraft.client.KeyMapping;

/** Name der Kategorie einer Minecraft-Taste, so wie er in den Steuerungs-Optionen steht (je nach Version anders). */
final class KeyCat {
	private KeyCat() {}

	static String of(KeyMapping km) {
		return km.getCategory().label().getString();
	}
}
