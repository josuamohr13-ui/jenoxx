package dev.jenoxx.client;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** Diagnose: Ist die Mixin-Konfiguration vorhanden und sind die Eingriffe schon gelaufen? */
public final class Hooks {
	/** Wann der F3-Bildschirm zuletzt gezeichnet wurde. */
	public static long f3At;
	public static boolean fov;
	public static boolean sky;
	public static boolean cosmetics;
	public static boolean emotes;
	public static boolean hitColor;
	public static boolean pings;
	public static boolean dayTime;
	public static boolean rain;
	public static boolean nametag;
	public static boolean armor;
	public static boolean fire;
	public static boolean effects;
	public static boolean freelook;
	public static boolean shield;
	public static boolean scroll;
	public static boolean chatClick;
	public static boolean motionBlur;
	public static boolean itemPhysics;
	public static boolean hitbox;
	public static boolean chat;
	public static boolean hurtcam;
	public static boolean saturation;
	public static boolean blockOverlay;
	public static boolean scoreboard;
	public static boolean clicks;
	public static boolean fog;
	public static boolean fluids;
	public static boolean crosshair;
	public static boolean glint;
	public static boolean particles;
	public static boolean shulker;
	public static boolean cape;
	public static boolean skinLayers;
	public static boolean inventory;
	public static boolean clearBg;
	public static boolean f3;
	public static boolean friends;
	public static boolean itemModel;
	public static boolean tab;
	public static boolean vanillaEffects;

	/** false = jenoxxclient.mixins.json bzw. der "mixins"-Eintrag in fabric.mod.json fehlt. */
	public static boolean configOk = true;

	private Hooks() {}

	public static void check() {
		boolean fileThere = false;
		boolean declared = false;
		try {
			Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(JenoXxClient.MOD_ID);
			if (container.isPresent()) {
				ModContainer c = container.get();
				fileThere = c.findPath("jenoxxclient.mixins.json").isPresent();
				Optional<Path> modJson = c.findPath("fabric.mod.json");
				if (modJson.isPresent()) {
					declared = Files.readString(modJson.get(), StandardCharsets.UTF_8).contains("jenoxxclient.mixins.json");
				}
			}
		} catch (Exception e) {
			JenoXxClient.LOGGER.warn("Mixin-Diagnose konnte nicht ausgefuehrt werden", e);
			return; // im Zweifel keinen falschen Alarm ausloesen
		}
		configOk = fileThere && declared;
		if (!configOk) {
			JenoXxClient.LOGGER.error("MIXIN-KONFIGURATION FEHLT (jenoxxclient.mixins.json vorhanden: {}, in fabric.mod.json eingetragen: {}). "
					+ "Zoom, Low Fire, Low Shield, Freelook, Hide Armor, Time/Weather Changer und Nametags funktionieren so nicht. "
					+ "Bitte src/main/resources komplett aus dem Update uebernehmen.", fileThere, declared);
		}
	}
}
