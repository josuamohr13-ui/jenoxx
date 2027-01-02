package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.server.LanServer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Ein Server oder eine Welt, wo gerade Freunde spielen: ein normaler Eintrag in der Server-Liste, gezeichnet wie die anderen. */
public final class FriendEntry extends ServerSelectionList.NetworkServerEntry {
	private static final Identifier UNKNOWN = Identifier.withDefaultNamespace("textures/misc/unknown_server.png");
	private static final int GREY = 0xFF808080;
	final JoinMultiplayerScreen on;
	FriendGames.Game game;
	private int left;

	FriendEntry(JoinMultiplayerScreen on, FriendGames.Game game) {
		super(on, new LanServer(game.title(), FriendGames.MARK + game.key()));
		this.on = on;
		this.game = game;
	}

	@Override
	public void extractContent(GuiGraphicsExtractor g, int mx, int my, boolean hover, float delta) {
		draw(g, getContentX(), getContentY(), getContentWidth(), hover);
	}

	/** Ein Klick auf das Bild tritt sofort bei, wie bei den normalen Servern. */
	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (e.x() - left >= 0 && e.x() - left < 32) {
			FriendGames.join(game);
			return true;
		}
		return super.mouseClicked(e, twice);
	}

	@Override
	public Component getServerNarration() {
		return Component.literal(game.title() + ", " + String.join(", ", game.who()));
	}

	private void draw(GuiGraphicsExtractor g, int x, int y, int w, boolean hover) {
		Font font = Minecraft.getInstance().font;
		left = x;
		FriendGames.Info i = game.world() ? null : FriendGames.info(game.address());
		ServerPreview.Result r = i == null ? null : i.result;
		Identifier head = game.world() ? Heads.get(game.who().get(0)) : i.icon;
		Gfx.blit(g, head != null ? head : UNKNOWN, x, y, 32, 32);
		int right = x + w - 4;
		if (!game.world()) {
			bars(g, right - 10, y, r);
			right -= 15;
			if (r != null && r.error().isEmpty()) {
				int pw = font.width(r.players());
				Gfx.text(g, font, r.players(), right - pw, y + 1, GREY, true);
				right -= pw + 4;
			}
		}
		Ui.icon(g, "star", x + 35, y, 9, 0xFFFFFFFF);
		Gfx.text(g, font, font.plainSubstrByWidth(game.title(), right - x - 47), x + 46, y + 1, 0xFFFFFFFF, true);
		if (game.world()) {
			String t = !game.locked() ? "Open world of your friend" : FriendGames.action(game).equals("Asked") ? "Asked, waiting for an answer ..." : "Only with an invite, click the picture to ask";
			Gfx.text(g, font, font.plainSubstrByWidth(t, w - 38), x + 35, y + 12, GREY, true);
		} else if (r == null || !r.error().isEmpty() || r.motd().isEmpty()) {
			Gfx.text(g, font, r == null ? "Pinging..." : r.error().isEmpty() ? "" : "Can't connect to server", x + 35, y + 12, r == null || r.error().isEmpty() ? GREY : 0xFFFF5555, true);
		} else {
			var line = font.split(r.motd().get(0), w - 38);
			if (!line.isEmpty()) {
				g.text(font, line.get(0), x + 35, y + 12, GREY, true);
			}
		}
		int n = 0;
		for (String who : game.who()) {
			var face = n < 5 ? Heads.get(who) : null;
			if (face != null) {
				Gfx.blit(g, face, x + 35 + n++ * 10, y + 22, 8, 8);
			}
		}
		int tx = x + 35 + n * 10 + (n > 0 ? 1 : 0);
		Gfx.text(g, font, font.plainSubstrByWidth(String.join(", ", game.who()) + (game.who().size() == 1 ? " plays here" : " play here"), x + w - 4 - tx), tx, y + 23, 0xFF55FF55, true);
		if (hover) {
			g.fill(x, y, x + 32, y + 32, 0xA0909090);
			for (int k = 0; k < 9; k++) { // Pfeil wie bei den normalen Servern
				g.fill(x + 11 + k, y + 7 + k, x + 13 + k, y + 25 - k, 0xFFFFFFFF);
			}
		}
	}

	private static void bars(GuiGraphicsExtractor g, int x, int y, ServerPreview.Result r) {
		int good = r == null ? (int) (System.currentTimeMillis() / 130 % 8) : !r.error().isEmpty() ? 0 : r.ping() < 150 ? 5 : r.ping() < 300 ? 4 : r.ping() < 600 ? 3 : r.ping() < 1000 ? 2 : 1;
		for (int k = 0; k < 5; k++) {
			boolean on = r == null ? k == (good > 4 ? 8 - good : good) : k < good;
			g.fill(x + k * 2, y + 6 - k, x + k * 2 + 1, y + 8, on ? 0xFF00FF21 : r != null && good == 0 ? 0xFFC02020 : 0xFF5A5A5A);
		}
	}
}
