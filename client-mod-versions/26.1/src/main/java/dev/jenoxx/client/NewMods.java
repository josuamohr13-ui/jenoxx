package dev.jenoxx.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** beta.79: Locator Bar, Voice Chat Overlay, Action Bar, Shiny Pots - Anmeldung an einer Stelle. */
public final class NewMods {
	private NewMods() {}

	private static void hideFor(String modId, ClientModule m) {
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(modId)) {
			m.menuHidden = true;
			m.enabled = false;
		}
	}

	public static void init() {
		// JenoXx Client Mods: wenn der Launcher die bessere Mod mitbringt, unsere Karte ausblenden (sonst doppelt)
		hideFor("ukus-armor-hud", Settings.ARMOR_HUD); // nur noch, wenn sie jemand selbst installiert hat
		if (!Settings.ARMOR_HUD.menuHidden && Settings.AH_SEEN.getText().isEmpty()) {
			Settings.AH_SEEN.setText("1");
			Settings.ARMOR_HUD.enabled = true;
			Settings.AH_SHOW.set(2);
		}
		PartnerMods.init(); // AppleSkin und Shulker Box Tooltip werden ueber unsere Karten gesteuert
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			VoiceHud.tick(mc);
			PartnerMods.tick();
			CommunityCapes.tick(mc);
		});
	}

	/** Aus dem HUD (HudOverlay), nach den anderen Mods. */
	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (Settings.LOCATOR.enabled) {
			LocatorBar.render(g, mc);
		}
		if (Settings.TIER_TAGGER.enabled) {
			TierTagger.render(g, mc);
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
	}
}
