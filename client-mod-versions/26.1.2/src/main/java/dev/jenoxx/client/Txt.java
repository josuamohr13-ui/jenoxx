package dev.jenoxx.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

/**
 * Text zeichnen wie bis 1.21.5: Farben ohne Alpha-Anteil gelten als deckend.
 * (Ab 1.21.6 zeichnet GuiGraphicsExtractor Text mit Alpha 0 gar nicht mehr.)
 */
public final class Txt {
	private Txt() {}

	public static int color(int c) {
		return (c & 0xFC000000) == 0 ? c | 0xFF000000 : c;
	}

	public static int drawString(GuiGraphicsExtractor g, Font font, @Nullable String s, int x, int y, int c) {
		return drawString(g, font, s, x, y, c, true);
	}

	public static int drawString(GuiGraphicsExtractor g, Font font, @Nullable String s, int x, int y, int c, boolean shadow) {
		if (s == null) {
			return 0;
		}
		g.text(font, s, x, y, color(c), shadow);
		return x + font.width(s) + (shadow ? 1 : 0);
	}

	public static int drawString(GuiGraphicsExtractor g, Font font, FormattedCharSequence s, int x, int y, int c) {
		return drawString(g, font, s, x, y, c, true);
	}

	public static int drawString(GuiGraphicsExtractor g, Font font, FormattedCharSequence s, int x, int y, int c, boolean shadow) {
		g.text(font, s, x, y, color(c), shadow);
		return x + font.width(s) + (shadow ? 1 : 0);
	}

	public static int drawString(GuiGraphicsExtractor g, Font font, Component s, int x, int y, int c) {
		return drawString(g, font, s, x, y, c, true);
	}

	public static int drawString(GuiGraphicsExtractor g, Font font, Component s, int x, int y, int c, boolean shadow) {
		g.text(font, s, x, y, color(c), shadow);
		return x + font.width(s) + (shadow ? 1 : 0);
	}

	public static void drawCenteredString(GuiGraphicsExtractor g, Font font, String s, int x, int y, int c) {
		g.centeredText(font, s, x, y, color(c));
	}

	public static void drawCenteredString(GuiGraphicsExtractor g, Font font, Component s, int x, int y, int c) {
		g.centeredText(font, s, x, y, color(c));
	}
}
