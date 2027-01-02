package dev.jenoxx.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** beta.79: Locator Bar, Voice Chat Overlay, Action Bar, Shiny Pots - Anmeldung an einer Stelle. */
public final class NewMods {
	private NewMods() {}

	public static void init() {
		if (Settings.AH_SEEN.getText().isEmpty()) { // einmal einschalten, danach entscheidet der Spieler
			Settings.AH_SEEN.setText("1");
			Settings.ARMOR_HUD.enabled = true;
			Settings.AH_SHOW.set(2);
		}
		ConnectedModel.init();
		PartnerMods.init(); // AppleSkin und Shulker Box Tooltip werden ueber unsere Karten gesteuert
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			VoiceHud.tick(mc);
			SkillPractice.tick(mc);
			Games.tick();
			Hotwire.tick(net.minecraft.client.Minecraft.getInstance());
			ConnectedTextures.tick(mc);
			PartnerMods.tick();
			UkuHud.tick();
			CommunityCapes.tick(mc);
		});
	}

	/** Aus dem HUD (HudOverlay), nach den anderen Mods. */
	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		SkillPractice.render(g, mc);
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
