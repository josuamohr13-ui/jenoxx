package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Kaufen eines Cosmetics oder Sets (oder als Geschenk fuer einen Freund). Bezahlt wird im Browser. */
public class BuyScreen extends Screen {
	private final Screen parent;
	private final String key;
	private final String name;
	private final String desc;
	private String gift = "";
	private int px, py, pw, ph;

	public BuyScreen(Screen parent, String key, String name, String desc) {
		super(Component.literal("Buy " + name));
		this.parent = parent;
		this.key = key;
		this.name = name;
		this.desc = desc;
	}

	@Override
	protected void init() {
		pw = Math.min(width - 20, 320);
		ph = 150;
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		FlatEditBox box = new FlatEditBox(font, px + 16, py + 84, pw - 32, 18, Component.literal("Gift"));
		box.setMaxLength(16);
		box.setHint(Component.literal("Gift for (player name, optional)"));
		box.setValue(gift);
		box.setResponder(v -> gift = v.replaceAll("[^A-Za-z0-9_]", ""));
		addRenderableWidget(box);
		GlassButton buy = new GlassButton(px + pw - 16 - 120, py + ph - 30, 120, 20,
				"Buy for " + Plus.euro(Plus.myPrice(key)), 1, b -> {
			Plus.buy(key, gift);
			onClose();
		});
		buy.active = Plus.shopReady() && FriendClient.connected();
		addRenderableWidget(buy);
		addRenderableWidget(new GlassButton(px + pw - 16 - 120 - 86, py + ph - 30, 80, 20, "Cancel", 0, b -> onClose()));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Ui.icon(g, "star", px + 16, py + 14, 12, Ui.pick(0xFFFFC24D, 0xFFB47A00));
		Ui.text(g, font, Ui.fit(font, name, pw - 60), Ui.BOLD, px + 34, py + 15, Ui.TEXT);
		Ui.text(g, font, Ui.fit(font, desc, pw - 32), px + 16, py + 32, Ui.DIM);
		Ui.text(g, font, Plus.euro(Plus.myPrice(key)) + (key.startsWith("set:") ? " - the whole set" : " - yours forever")
				+ (Plus.discount() > 0 ? "  (-" + Plus.discount() + "% JenoXx+)" : ""), Ui.BOLD,
				px + 16, py + 50, Ui.pick(0xFFFFC24D, 0xFFB47A00));
		String note = !FriendClient.connected() ? "Connect to the JenoXx friends server first."
				: !Plus.shopReady() ? "Buying opens soon - payments are being set up." : "Opens the payment page in your browser.";
		Ui.text(g, font, Ui.fit(font, note, pw - 32), px + 16, py + 66, Plus.shopReady() ? Ui.MUTE : Ui.pick(0xFFFFB84D, 0xFFA86400));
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
