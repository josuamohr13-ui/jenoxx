package dev.jenoxx.client;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;

/**
 * Saturation und Shulker Preview benutzen AppleSkin bzw. Shulker Box Tooltip, wenn der Launcher sie mitbringt:
 * die JenoXx-Karten schalten und stellen dann diese Mods ein. Ohne sie zeichnet JenoXx selbst.
 * Zugriff nur ueber Reflection - fehlt ein Feld in einer anderen Version, passiert einfach nichts.
 */
public final class PartnerMods {
	public static final boolean APPLESKIN = has("appleskin", "squeek.appleskin.ModConfig");
	public static final boolean SHULKERBOX = has("shulkerboxtooltip", "com.misterpemodder.shulkerboxtooltip.ShulkerBoxTooltip");

	private static int wait;

	private PartnerMods() {}

	private static boolean has(String id, String cls) {
		if (!FabricLoader.getInstance().isModLoaded(id)) {
			return false;
		}
		try {
			Class.forName(cls, false, PartnerMods.class.getClassLoader());
			return true;
		} catch (Throwable t) {
			return false;
		}
	}

	/** Beim ersten Mal einschalten: die Mods waren vorher auch ohne Karte aktiv. */
	public static void init() {
		boolean changed = false;
		if (APPLESKIN && Settings.SAT_LINKED.getText().isEmpty()) {
			Settings.SAT_LINKED.setText("1");
			Settings.SATURATION.enabled = true;
			changed = true;
		}
		if (SHULKERBOX && Settings.SH_LINKED.getText().isEmpty()) {
			Settings.SH_LINKED.setText("1");
			Settings.SHULKER.enabled = true;
			changed = true;
		}
		if (changed) {
			Settings.save();
		}
	}

	public static void tick() {
		if (++wait < 10) {
			return;
		}
		wait = 0;
		if (APPLESKIN) {
			appleSkin();
		}
		if (SHULKERBOX) {
			shulkerBox();
		}
	}

	private static void appleSkin() {
		Object c = get("squeek.appleskin.ModConfig", "INSTANCE");
		if (c == null) {
			return;
		}
		boolean on = Settings.SATURATION.enabled;
		int tip = Settings.SAT_TOOLTIP.get();
		set(c, "showSaturationHudOverlay", on);
		set(c, "showFoodValuesHudOverlay", on && Settings.SAT_PREVIEW.bool());
		set(c, "showFoodValuesHudOverlayWhenOffhand", on && Settings.SAT_PREVIEW.bool() && Settings.SAT_OFFHAND.bool());
		set(c, "showFoodHealthHudOverlay", on && Settings.SAT_HEALTH.bool());
		set(c, "showFoodExhaustionHudUnderlay", on && Settings.SAT_EXHAUSTION.bool());
		set(c, "showFoodValuesInTooltip", on && tip > 0);
		set(c, "showFoodValuesInTooltipAlways", on && tip == 1);
		set(c, "maxHudOverlayFlashAlpha", Settings.SAT_FLASH.get() / 100f);
	}

	private static void shulkerBox() {
		String main = "com.misterpemodder.shulkerboxtooltip.ShulkerBoxTooltip";
		// "config" gilt gerade, "savedConfig" ist die Grundlage beim Betreten eines Servers
		for (String name : new String[] {"config", "savedConfig"}) {
			Object c = get(main, name);
			if (c == null) {
				continue;
			}
			boolean on = Settings.SHULKER.enabled;
			Object preview = get(c, "preview"), tooltip = get(c, "tooltip"), colors = get(c, "colors");
			set(preview, "enable", on);
			set(preview, "alwaysOn", Settings.SH_MODE.get() == 0);
			set(preview, "swapModes", !Settings.SH_COMPACT.bool());
			set(preview, "shortItemCounts", Settings.SH_SHORT.bool());
			setEnum(preview, "theme", Settings.SH_THEME.get() == 1 ? "VANILLA" : "SHULKERBOXTOOLTIP");
			setEnum(preview, "position", new String[] {"INSIDE", "OUTSIDE", "OUTSIDE_TOP", "OUTSIDE_BOTTOM"}[Settings.SH_POSITION.get()]);
			set(colors, "coloredPreview", Settings.SH_COLOR.bool());
			setEnum(tooltip, "type", on ? Settings.SH_HIDE_TEXT.bool() ? "NONE" : "MOD" : "VANILLA");
			set(tooltip, "showKeyHints", Settings.SH_HINTS.bool());
		}
	}

	// ---- Reflection ----

	private static Object get(String cls, String field) {
		try {
			return Class.forName(cls).getField(field).get(null);
		} catch (Throwable t) {
			return null;
		}
	}

	private static Object get(Object o, String field) {
		try {
			return o == null ? null : o.getClass().getField(field).get(o);
		} catch (Throwable t) {
			return null;
		}
	}

	private static void set(Object o, String field, Object value) {
		if (o == null) {
			return;
		}
		try {
			Field f = o.getClass().getField(field);
			if (!value.equals(f.get(o))) {
				f.set(o, value);
			}
		} catch (Throwable ignored) {
			// Feld gibt es in dieser Version nicht
		}
	}

	private static void setEnum(Object o, String field, String name) {
		if (o == null) {
			return;
		}
		try {
			Field f = o.getClass().getField(field);
			for (Object e : f.getType().getEnumConstants()) {
				if (((Enum<?>) e).name().equals(name)) {
					set(o, field, e);
					return;
				}
			}
		} catch (Throwable ignored) {
			// Feld gibt es in dieser Version nicht
		}
	}
}
