package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** Alle Welten und Server, auf denen Freunde gerade spielen, zum direkten Beitreten. */
final class FriendGamesScreen extends PanelScreen {
	FriendGamesScreen(Screen parent) {
		super(parent, "Friend Worlds", 360, 270);
	}

	static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new FriendGamesScreen(mc.gui.screen()));
	}

	@Override
	protected void build() {
		listY = py + 46;
		listH = ph - 46 - 36;
		button(px + 16, py + ph - 28, 96, "My friends", 0, () -> minecraft.gui.setScreen(new FriendsScreen(this)));
		button(px + pw - 86, py + ph - 28, 70, "Done", 1, this::onClose);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		small(g, "Worlds and servers your JenoXx friends are on right now.", px + 18, py + 29, Ui.DIM, pw - 36);
		List<FriendGames.Game> all = FriendGames.list();
		List<String> rest = new ArrayList<>();
		for (FriendClient.Friend f : FriendClient.state().friends) {
			if (f.online && all.stream().noneMatch(a -> a.who().contains(f.name))) {
				rest.add(f.where.isEmpty() ? f.name : f.name + " (" + f.where + ")");
			}
		}
		boolean in = Ui.in(mx, my, px, listY, pw, listH);
		beginList(g);
		int y = listY - scroll(), from = y;
		if (all.isEmpty()) {
			String a = !FriendClient.connected() ? "Not connected to the JenoXx server" : FriendClient.state().friends.isEmpty() ? "No friends yet" : "No open world right now";
			String b = FriendClient.state().friends.isEmpty() ? "Add friends with \"My friends\", then you see here where they play." : "When a friend opens a world or joins a server, it shows up here.";
			Ui.center(g, font, a, px + pw / 2, y + 34, Ui.TEXT);
			Ui.textScaled(g, font, Ui.fit(font, b, (int) ((pw - 40) / 0.85f)), Ui.REG, px + pw / 2f - Math.min(pw - 40, Ui.width(font, b) * 0.85f) / 2, y + 50, Ui.MUTE, 0.85f);
			y += 76;
		}
		for (int kind = 0; kind < 2; kind++) {
			boolean head = false;
			for (FriendGames.Game a : all) {
				if (a.world() != (kind == 0)) {
					continue;
				}
				if (!head) {
					head = true;
					Ui.textScaled(g, font, kind == 0 ? "Worlds" : "Servers", Ui.BOLD, px + 18, y + 3, Ui.DIM, 0.85f);
					y += 15;
				}
				int[] b = FriendGames.row(g, font, a, px + 14, y, pw - 30, in ? mx : -1, in ? my : -1);
				listHit(b[0], b[1], b[2], b[3], () -> FriendGames.join(a));
				y += FriendGames.ROW;
			}
			y += head ? 4 : 0;
		}
		if (!rest.isEmpty()) {
			y = para(g, "Also online: " + String.join(", ", rest), px + 18, y + 4, pw - 40, Ui.MUTE) + 4;
		}
		content = y - from;
		endList(g);
	}
}
