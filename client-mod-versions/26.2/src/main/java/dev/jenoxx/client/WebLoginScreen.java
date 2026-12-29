package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** "Bist du das?" - Anmeldung auf der Website mit einem Klick auf den richtigen Code bestaetigen. */
public class WebLoginScreen extends Screen {
	private final Screen parent;
	private final WebLogin.Ask ask;
	private int px, py, pw, ph;

	WebLoginScreen(Screen parent, WebLogin.Ask ask) {
		super(Component.literal("Website sign-in"));
		this.parent = parent;
		this.ask = ask;
	}

	@Override
	protected void init() {
		pw = Math.min(width - 24, 290);
		ph = 150;
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		int bw = (pw - 32 - 12) / 3;
		for (int i = 0; i < 3; i++) {
			String code = ask.codes().get(i);
			addRenderableWidget(new GlassButton(px + 16 + i * (bw + 6), py + 68, bw, 30, code, 1, b -> done(code)));
		}
		addRenderableWidget(new GlassButton(px + 16, py + ph - 34, pw - 32, 20, "That's not me", 0, b -> done("")));
	}

	private void done(String code) {
		WebLogin.answer(ask, code);
		onClose();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		ModIcons.draw(g, "logo", px + 16, py + 14, 14, Ui.TEXT);
		Ui.text(g, font, "Sign in on the website?", Ui.BOLD, px + 36, py + 17, Ui.TEXT);
		line(g, "Click the code you see on the JenoXx website.", 38);
		line(g, "You signed in nowhere? Then click \"That's not me\".", 50);
	}

	private void line(GuiGraphicsExtractor g, String s, int y) {
		Ui.textScaled(g, font, Ui.fit(font, s, (int) ((pw - 32) / 0.85f)), Ui.REG, px + 16, py + y, Ui.DIM, 0.85f);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return parent != null && parent.isPauseScreen();
	}
}
