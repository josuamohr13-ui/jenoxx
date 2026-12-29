package dev.jenoxx.client;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Hat jemand die Mod "uku's Armor HUD" selbst installiert, waere die Ruestung doppelt zu sehen. Solange unser Armor HUD an
 * ist, bleibt ihre Anzeige deshalb aus; schaltet man unseres aus, kommt ihre zurueck. Ihre Einstellungen bleiben gespeichert.
 */
final class UkuHud {
	private static final boolean THERE = FabricLoader.getInstance().isModLoaded("ukus-armor-hud");
	private static boolean broken, off, hadHud, hadSound;
	private static int wait;

	private UkuHud() {}

	static void tick() {
		if (!THERE || broken || ++wait % 10 != 0 || !Settings.ARMOR_HUD.enabled && !off) {
			return;
		}
		try {
			Object manager = Class.forName("ru.berdinskiybear.armorhud.ArmorHudMod").getMethod("getManager").invoke(null);
			Object config = manager.getClass().getMethod("getConfig").invoke(manager);
			boolean on = (boolean) config.getClass().getMethod("isEnabled").invoke(config);
			if (Settings.ARMOR_HUD.enabled) {
				if (on) {
					hadHud = true;
					put(config, "setEnabled", false);
				}
				if ((boolean) config.getClass().getMethod("isPlayBreakSound").invoke(config)) {
					hadSound = true;
					put(config, "setPlayBreakSound", false);
				}
				off = true;
			} else {
				if (hadHud) {
					put(config, "setEnabled", true);
				}
				if (hadSound) {
					put(config, "setPlayBreakSound", true);
				}
				off = hadHud = hadSound = false;
			}
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			broken = true; // andere Version der Mod: dann bleibt sie, wie sie ist
			JenoXxClient.LOGGER.warn("uku's Armor HUD could not be hidden", e);
		}
	}

	private static void put(Object config, String method, boolean v) throws ReflectiveOperationException {
		config.getClass().getMethod(method, boolean.class).invoke(config, v);
	}
}
