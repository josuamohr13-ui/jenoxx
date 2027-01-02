package dev.jenoxx.client;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/** Icons der Module (assets/jenoxxclient/textures/gui/mods/&lt;id&gt;.png, 128x128) und Kategorien fuer das Mod-Menue. */
public final class ModIcons {
	public static final String[] CATEGORIES = {"ALL", "HUD", "CAMERA", "VISUAL", "GAMEPLAY", "CHAT", "PERFORMANCE"};
	public static final int CAT_ALL = 0;
	public static final int CAT_HUD = 1;
	public static final int CAT_CAMERA = 2;
	public static final int CAT_VISUAL = 3;
	public static final int CAT_GAMEPLAY = 4;
	public static final int CAT_CHAT = 5;
	public static final int CAT_PERFORMANCE = 6;

	private static final Map<String, Identifier> CACHE = new HashMap<>();

	private ModIcons() {}

	/** Kategorie eines Moduls (Index in CATEGORIES). */
	public static int categoryOf(String id) {
		return switch (id) {
			case "no_clouds", "fps", "memory", "ping" -> CAT_PERFORMANCE;
			case "coordinates", "durability_alert", "combo", "direction", "clock", "timer", "stopwatch", "potion_status", "keystrokes",
				 "armor_status", "server_ip", "music_overlay", "item_counter", "day_counter", "afk_timer", "height_limit", "saturation", "scoreboard", "cps", "uptime", "lyrics", "vanilla_potions", "speed", "better_f3",
				 "shield_status", "streamer", "armor_hud", "player_preview", "item_tracker", "reach", "shader_hud", "pack_hud",
				 "locator_bar", "horse_stats", "smooth_hotbar", "text_box", "watch_together", "voice_overlay", "action_bar", "mouse_tracker" -> CAT_HUD;
			case "chat", "nick", "tab_editor", "pings" -> CAT_CHAT;
			case "zoom", "freelook", "fullbright", "motion_blur", "low_fire", "low_shield", "time_changer",
				 "weather_changer", "no_hurtcam", "fov_changer" -> CAT_CAMERA;
			case "toggle_sneak", "low_health", "host_world", "inventory", "shulker_tooltip", "drop_stack", "todo", "borderless", "confirm_disconnect", "chest_search", "sound_muffler", "kill_sound", "calculator", "skill_trainer", "mini_games", "hotwire" -> CAT_GAMEPLAY;
			default -> CAT_VISUAL;
		};
	}

	/** Icon des Moduls oder null, wenn die Datei fehlt. */
	public static Identifier get(String id) {
		if (CACHE.containsKey(id)) {
			return CACHE.get(id);
		}
		Identifier loc = Identifier.fromNamespaceAndPath("jenoxxclient", "textures/gui/mods/" + id + ".png");
		boolean ok;
		try {
			ok = Minecraft.getInstance().getResourceManager().getResource(loc).isPresent();
		} catch (RuntimeException e) {
			ok = false;
		}
		Identifier res = ok ? loc : null;
		CACHE.put(id, res);
		return res;
	}

	/** Zeichnet das Icon quadratisch mit Kantenlaenge size; tint = ARGB-Multiplikator (0xFFFFFFFF = unveraendert). */
	public static boolean draw(GuiGraphicsExtractor g, String id, int x, int y, int size, int tint) {
		Identifier loc = get(id);
		if (loc == null) {
			// Icon-Datei fehlt: Anfangsbuchstabe als Ersatz, damit nie ein leeres Feld erscheint
			var font = Minecraft.getInstance().font;
			String letter = id.isEmpty() ? "?" : id.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
			float sc = size / 10f;
			float w = Ui.width(font, letter, Ui.BOLD) * sc;
			Ui.textScaled(g, font, letter, Ui.BOLD, x + (size - w) / 2f, y + size * 0.12f, tint, sc);
			return true;
		}
		g.blit(RenderPipelines.GUI_TEXTURED, loc, x, y, 0f, 0f, size, size, 128, 128, 128, 128, Ui.tone(tint));
		return true;
	}
}
