package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Guthaben aufladen: Betrag waehlen, bezahlt wird im Browser. */
final class CreditScreen extends Screen {
	private static final int[] AMOUNTS = {500, 1000, 2000, 5000};
	private final Screen parent;
	private int px, py, pw, ph;
	private boolean opened;

	CreditScreen(Screen parent) {
		super(Component.literal("Add credit"));
		this.parent = parent;
	}

	static void open(Screen parent) {
		net.minecraft.client.Minecraft.getInstance().gui.setScreen(new CreditScreen(parent));
	}

	@Override
	protected void init() {
		pw = Math.min(width - 20, 320);
		ph = Plus.viaKofi() ? 176 : 150;
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		if (Plus.viaKofi()) {
			GlassButton go = new GlassButton(px + 16, py + 116, pw - 32, 24, opened ? "Open Ko-fi again" : "Copy my name and open Ko-fi", 1, b -> {
				Plus.openKofi();
				opened = true;
				rebuildWidgets();
			});
			go.active = FriendClient.connected();
			addRenderableWidget(go);
			addRenderableWidget(new GlassButton(px + pw - 16 - 80, py + ph - 30, 80, 20, "Close", 0, b -> onClose()));
			return;
		}
		int w = (pw - 32 - 18) / 4;
		for (int i = 0; i < AMOUNTS.length; i++) {
			String key = "credit:" + AMOUNTS[i];
			GlassButton b = new GlassButton(px + 16 + i * (w + 6), py + 72, w, 24, AMOUNTS[i] / 100 + " \u20AC", 1, x -> {
				Plus.buy(key, "");
				onClose();
			});
			b.active = Plus.shopReady() && FriendClient.connected();
			addRenderableWidget(b);
		}
		addRenderableWidget(new GlassButton(px + pw - 16 - 80, py + ph - 30, 80, 20, "Close", 0, b -> onClose()));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		GiftPage.coin(g, px + 16, py + 12, 16);
		Ui.text(g, font, "Your credit: " + Plus.euro(Plus.credit()), Ui.BOLD, px + 38, py + 16, Ui.TEXT);
		Ui.text(g, font, Ui.fit(font, "Use it for cosmetics, emotes, sets and JenoXx+.", pw - 32), px + 16, py + 36, Ui.DIM);
		if (Plus.viaKofi()) {
			String[] steps = {"Open Ko-fi and choose an amount.", "Paste (Ctrl+V) this as the message:", "Your credit shows up here by itself."};
			for (int i = 0; i < steps.length; i++) {
				int y = py + 52 + i * 14 + (i == 2 ? 14 : 0);
				Ui.text(g, font, (i + 1) + ".", Ui.BOLD, px + 16, y, Ui.TEXT);
				Ui.text(g, font, Ui.fit(font, steps[i], pw - 48), px + 30, y, Ui.DIM);
			}
			Ui.text(g, font, Ui.fit(font, Plus.kofiNote(), pw - 48), Ui.BOLD, px + 30, py + 80, Ui.TEXT);
			Ui.textScaled(g, font, opened ? "Copied. Paste it into the message on Ko-fi!" : "Under 18? Ask your parents first.", Ui.REG, px + 16, py + ph - 23, Ui.MUTE, 0.8f);
			return;
		}
		String note = !FriendClient.connected() ? "Connect to the JenoXx friends server first."
				: Plus.shopReady() ? "How much do you want to add? You pay in your browser." : "Adding credit opens soon - payments are being set up.";
		Ui.text(g, font, Ui.fit(font, note, pw - 32), px + 16, py + 52, Plus.shopReady() ? Ui.MUTE : Ui.pick(0xFFFFB84D, 0xFFA86400));
		Ui.textScaled(g, font, "Under 18? Ask your parents first.", Ui.REG, px + 16, py + ph - 23, Ui.MUTE, 0.8f);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
