package dev.jenoxx.client;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

/** Die Register von Minecraft lassen sich fuer Hotwire kurz oeffnen (HotRegistryMixin). */
public interface HotRegistry {
	void jenoxx$open();

	void jenoxx$close();

	/** Erst alle oeffnen, dann die Mod starten, dann alle wieder schliessen (auch ganz neue Register der Mod). */
	static void all(boolean open) {
		one(BuiltInRegistries.REGISTRY, open);
		for (Registry<?> r : BuiltInRegistries.REGISTRY) {
			one(r, open);
		}
	}

	private static void one(Registry<?> r, boolean open) {
		if (r instanceof HotRegistry h) {
			if (open) {
				h.jenoxx$open();
			} else {
				h.jenoxx$close();
			}
		}
	}
}
