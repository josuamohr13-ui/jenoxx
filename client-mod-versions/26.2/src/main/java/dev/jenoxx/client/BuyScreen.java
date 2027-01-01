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

	BuyScreen gift(String to) {
		gift = to == null ? "" : to;
		return this;
	}

	private int seen = -1;

	private static int state() {
		return Plus.credit() * 4 + (Plus.topUp() ? 1 : 0) + (FriendClient.connected() ? 2 : 0);
	}

	/** Kommt gerade Guthaben an, gelten sofort die richtigen Knoepfe. */
	@Override
	public void tick() {
		if (seen != state()) {
			rebuildWidgets();
		}
	}

	@Override
	protected void init() {
		seen = state();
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
		boolean enough = Plus.credit() >= Plus.myPrice(key);
		int right = px + pw - 16, by = py + ph - 30;
		GlassButton buy = new GlassButton(right - 118, by, 118, 20, enough ? "Pay with credit" : Plus.viaKofi() ? "Add credit" : "Buy for " + Plus.euro(Plus.myPrice(key)), 1, b -> {
			if (enough) {
				Plus.payCredit(key, gift);
			} else if (Plus.viaKofi()) {
				CreditScreen.open(this);
				return;
			} else {
				Plus.buy(key, gift);
			}
			onClose();
		});
		buy.active = (enough || Plus.topUp()) && FriendClient.connected();
		addRenderableWidget(buy);
		// zweiter Weg: direkt im Browser bezahlen, oder erst Guthaben aufladen
		GlassButton other = new GlassButton(right - 118 - 92, by, 86, 20, enough ? "In browser" : "Add credit", 0, b -> {
			if (enough) {
				Plus.buy(key, gift);
				onClose();
			} else {
				minecraft.gui.setScreen(new CreditScreen(this));
			}
		});
		other.active = Plus.shopReady() && FriendClient.connected();
		if (!Plus.viaKofi()) addRenderableWidget(other);
		addRenderableWidget(new GlassButton(px + 16, by, 72, 20, "Cancel", 0, b -> onClose()));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Ui.icon(g, "star", px + 16, py + 14, 12, Ui.pick(0xFFFFC24D, 0xFFB47A00));
		Ui.text(g, font, Ui.fit(font, name, pw - 60), Ui.BOLD, px + 34, py + 15, Ui.TEXT);
		Ui.text(g, font, Ui.fit(font, desc, pw - 32), px + 16, py + 32, Ui.DIM);
		Ui.text(g, font, Plus.euro(Plus.myPrice(key)) + (key.startsWith("set:") ? " - the whole set" : key.startsWith("plus_") ? "" : " - yours forever")
				+ (Plus.discount() > 0 && !key.startsWith("plus_") ? "  (-" + Plus.discount() + "% JenoXx+)" : ""), Ui.BOLD,
				px + 16, py + 50, Ui.pick(0xFFFFC24D, 0xFFB47A00));
		String note = !FriendClient.connected() ? "Connect to the JenoXx friends server first."
				: "Your credit: " + Plus.euro(Plus.credit()) + (Plus.credit() >= Plus.myPrice(key) ? " - enough for this" : !Plus.topUp() ? ". Payments are still being set up." : Plus.viaKofi() ? ". Add credit first, then you can buy it here." : ". Or pay in your browser.");
		Ui.text(g, font, Ui.fit(font, note, pw - 32), px + 16, py + 66, Plus.topUp() || Plus.credit() >= Plus.myPrice(key) ? Ui.MUTE : Ui.pick(0xFFFFB84D, 0xFFA86400));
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
