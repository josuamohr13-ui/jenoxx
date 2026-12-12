package dev.jenoxx.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.InteractionResult;

/** beta.79: Locator Bar, Mini Map, Freecam, Voice Chat Overlay, Action Bar, Shiny Pots - Anmeldung an einer Stelle. */
public final class NewMods {
	private NewMods() {}

	private static void hideFor(String modId, ClientModule m) {
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(modId)) {
			m.menuHidden = true;
			m.enabled = false;
		}
	}

	public static void init() {
		Freecam.flying = false; // Freecam fliegt nie von selbst los (Taste F6)
		if (Settings.FREECAM.isBound() && Settings.FREECAM.key.getValue() == org.lwjgl.glfw.GLFW.GLFW_KEY_F6) {
			Settings.FREECAM.key = com.mojang.blaze3d.platform.InputConstants.UNKNOWN; // alte Belegung aus beta.81: F6 schaltet jetzt nur das Fliegen
		}
		// JenoXx Client Mods: wenn der Launcher die bessere Mod mitbringt, unsere Karte ausblenden (sonst doppelt)
		hideFor("ukus-armor-hud", Settings.ARMOR_HUD);
		hideFor("shulkerboxtooltip", Settings.SHULKER);
		ClientTickEvents.END_CLIENT_TICK.register(Freecam::tick);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (Settings.MINIMAP.enabled) {
				MiniMap.tick(mc);
			}
			VoiceHud.tick(mc);
			JxPauseMenu.tick(mc);
		});
		AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) ->
				world.isClientSide() && Freecam.blocksInteraction() ? InteractionResult.FAIL : InteractionResult.PASS);
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
				world.isClientSide() && Freecam.blocksInteraction() ? InteractionResult.FAIL : InteractionResult.PASS);
		UseBlockCallback.EVENT.register((player, world, hand, hit) ->
				world.isClientSide() && Freecam.blocksInteraction() ? InteractionResult.FAIL : InteractionResult.PASS);
		UseEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
				world.isClientSide() && Freecam.blocksInteraction() ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	/** Aus dem HUD (HudOverlay), nach den anderen Mods. */
	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (Settings.LOCATOR.enabled) {
			LocatorBar.render(g, mc);
		}
		if (Settings.MINIMAP.enabled) {
			MiniMap.render(g, mc);
		}
		if (Settings.VOICE.enabled) {
			VoiceHud.render(g, mc);
		}
		if (Settings.ACTION_BAR.enabled) {
			ActionBarHud.render(g, mc);
		}
		if (Settings.SHINY_POTS.enabled) {
			ShinyPots.hotbar(g, mc);
		}
		Freecam.renderHint(g, mc);
	}
}
