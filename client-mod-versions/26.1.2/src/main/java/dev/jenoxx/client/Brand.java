package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Unten rechts in jedem Menue: Stern + "JenoXx" (fett) + "Client" (duenn), wie bei anderen Clients. */
public final class Brand {
	private Brand() {}

	public static void render(Screen screen, GuiGraphicsExtractor g) {
		if (!Settings.CL_SHOW_ICON.bool() || !Settings.CL_BRAND.bool() || screen instanceof HudEditorScreen || screen instanceof TextureStudioScreen || screen instanceof JenoTitleScreen) {
			return;
		}
		var font = Minecraft.getInstance().font;
		int wBold = Ui.width(font, "JenoXx", Ui.BOLD);
		int wLight = Ui.width(font, "Client", Ui.LIGHT);
		int total = 11 + 4 + wBold + 3 + wLight;
		int x = g.guiWidth() - 6 - total;
		// Titelbild: unten rechts steht schon der Copyright-Text
		int y = g.guiHeight() - (screen instanceof net.minecraft.client.gui.screens.TitleScreen ? 26 : 14);
		ModIcons.draw(g, "logo", x, y - 1, 11, 0xFFFFFFFF);
		Ui.text(g, font, "JenoXx", Ui.BOLD, x + 15, y, 0xFFFFFFFF);
		Ui.text(g, font, "Client", Ui.LIGHT, x + 15 + wBold + 3, y, 0xFFE8ECF4);
	}
}
