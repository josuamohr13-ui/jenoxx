package dev.jenoxx.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.resources.language.I18n;

/** Name der Kategorie einer Minecraft-Taste, so wie er in den Steuerungs-Optionen steht (je nach Version anders). */
final class KeyCat {
	private KeyCat() {}

	static String of(KeyMapping km) {
		return I18n.get(km.getCategory());
	}
}
