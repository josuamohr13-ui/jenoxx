package dev.jenoxx.client;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Chat Utils: Rechtsklick auf eine Chat-Nachricht oeffnet ein kleines Menue. */
public final class ChatMenu {
	private record Entry(String label, Runnable action) {}

	private static final int W = 128;
	private static final int ROW = 16;

	private static boolean open;
	private static int mx;
	private static int my;
	private static List<Entry> entries = new ArrayList<>();
	private static String title = "";

	private ChatMenu() {}

	public static boolean isOpen() {
		return open;
	}

	public static void close() {
		open = false;
	}

	/** Rechtsklick: Menue fuer die Nachricht unter der Maus oeffnen. true = Menue wurde geoeffnet. */
	public static boolean tryOpen(double x, double y) {
		if (!Settings.CHAT_UTILS.bool()) { // geht auch, wenn das Chat-Mod selbst aus ist
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		ChatAccess access = (ChatAccess) mc.gui.hud.getChat();
		int idx = access.jenoxx$lineAt(x, y);
		List<GuiMessage.Line> lines = access.jenoxx$lines();
		if (idx < 0 || idx >= lines.size()) {
			return false;
		}
		// Zeile -> Nachricht: jede Nachricht endet mit genau einer Zeile "endOfEntry" (neueste zuerst)
		ChatFeatures.Info info = null;
		ChatFeatures.LineInfo li = ChatFeatures.LINES.get(lines.get(idx).content());
		if (li != null) {
			info = li.info();
		} else {
			int msg = -1;
			for (int i = 0; i <= idx; i++) {
				if (lines.get(i).endOfEntry()) {
					msg++;
				}
			}
			List<GuiMessage> all = access.jenoxx$messages();
			if (msg >= 0 && msg < all.size()) {
				info = ChatFeatures.infoFor(all.get(msg).content());
			}
		}
		return info != null && open(info, x, y);
	}

	/** Menue zu einer bekannten Nachricht (auch aus den Chat-Fenstern). */
	static boolean open(ChatFeatures.Info info, double x, double y) {
		if (!Settings.CHAT_UTILS.bool()) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		final ChatFeatures.Info fInfo = info;
		entries = new ArrayList<>();
		String sender = Nick.realName(info.sender);
		title = sender != null ? sender : "Message";
		if (sender != null && Settings.CHAT_UTILS_MSG.bool()) {
			entries.add(new Entry("Message " + shorten(sender), () -> {
				String cmd = Settings.CHAT_UTILS_CMD.getText().trim();
				if (cmd.isEmpty()) {
					cmd = "/msg";
				}
				if (!cmd.startsWith("/")) {
					cmd = "/" + cmd;
				}
				mc.gui.setScreen(new ChatScreen(cmd + " " + sender + " ", false));
			}));
		}
		// JenoXx-Freunde: Anfrage schicken oder ueber den Freunde-Server schreiben
		if (sender != null && Settings.FR_ON.bool() && FriendClient.connected() && mc.player != null
				&& !sender.equalsIgnoreCase(mc.player.getName().getString())) {
			if (!FriendClient.isFriend(sender)) {
				entries.add(new Entry("Add friend", () -> {
					FriendClient.addFriend(sender);
					FriendClient.notify(Component.literal("Friend request sent to " + sender + "."), true);
				}));
			}
			entries.add(new Entry("JenoXx message", () -> mc.gui.setScreen(new ChatScreen("/jxmsg " + sender + " ", false))));
		}
		if (sender != null && mc.player != null && !sender.equalsIgnoreCase(mc.player.getName().getString())) {
			share(mc, sender);
		}
		if (Settings.CHAT_UTILS_COPY.bool()) {
			entries.add(new Entry("Copy message", () -> copy(mc, fInfo.text, "Message copied.")));
		}
		if (sender != null && Settings.CHAT_UTILS_NAME.bool()) {
			entries.add(new Entry("Copy name", () -> copy(mc, sender, "Name copied.")));
		}
		if (sender != null && Settings.CHAT_WINDOWS.bool()) {
			entries.add(new Entry("New tab for " + shorten(sender), () -> ChatWindows.tabFor(sender)));
		}
		if (entries.isEmpty()) {
			return false;
		}
		mx = (int) x;
		my = (int) y;
		open = true;
		return true;
	}

	/** Menue fuer einen Spieler in der Welt (Chat offen, Klick auf den Spieler). */
	public static boolean openPlayer(String name, double x, double y) {
		Minecraft mc = Minecraft.getInstance();
		entries = new ArrayList<>();
		title = name;
		if (Settings.FR_ON.bool() && FriendClient.connected()) {
			if (!FriendClient.isFriend(name)) {
				entries.add(new Entry("Add friend", () -> {
					FriendClient.addFriend(name);
					FriendClient.notify(Component.literal("Friend request sent to " + name + "."), true);
				}));
			}
			// Ob er Nachrichten annimmt (nur Freunde / alle), entscheidet der Freunde-Server
			entries.add(new Entry("JenoXx message", () -> mc.gui.setScreen(new ChatScreen("/jxmsg " + name + " ", false))));
		}
		share(mc, name);
		entries.add(new Entry("Message " + shorten(name), () -> {
			String cmd = Settings.CHAT_UTILS_CMD.getText().trim();
			if (cmd.isEmpty()) {
				cmd = "/msg";
			}
			if (!cmd.startsWith("/")) {
				cmd = "/" + cmd;
			}
			mc.gui.setScreen(new ChatScreen(cmd + " " + name + " ", false));
		}));
		entries.add(new Entry("Copy name", () -> copy(mc, name, "Name copied.")));
		mx = (int) x + 6;
		my = (int) y;
		open = true;
		return true;
	}

	/** Hotkeys oder das ganze Pack an diesen Spieler schicken: eigene Seite bei den Freunden. */
	private static void share(Minecraft mc, String to) {
		if (!TvRoom.who().contains(to)) {
			entries.add(new Entry("Watch together ...", online(() -> TvScreen.with(to))));
		}
		if (Settings.GAMES.enabled) {
			entries.add(new Entry("Games ...", online(() -> mc.gui.setScreen(new GamePickScreen(null, to)))));
		}
		entries.add(new Entry("Share ...", online(() -> mc.gui.setScreen(FriendsScreen.share(null, to)))));
	}

	/** Diese Eintraege brauchen den JenoXx-Server: ohne Verbindung sagen sie, woran es liegt, statt einfach zu fehlen. */
	private static Runnable online(Runnable r) {
		return () -> {
			if (!Settings.FR_ON.bool()) {
				FriendClient.notify(Component.literal("Turn on Friends in the JenoXx settings first."), false);
			} else if (!FriendClient.connected()) {
				FriendClient.notify(Component.literal("Not connected to the JenoXx server yet. Try again in a moment."), false);
			} else {
				r.run();
			}
		};
	}

	private static String shorten(String s) {
		return s.length() > 12 ? s.substring(0, 11) + "." : s;
	}

	private static void copy(Minecraft mc, String text, String done) {
		mc.keyboardHandler.setClipboard(text);
		if (mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal(done));
		}
	}

	private static int height() {
		return entries.size() * ROW + 6;
	}

	private static int left(int screenW) {
		return Math.max(2, Math.min(mx, screenW - W - 2));
	}

	private static int top(int screenH) {
		return Math.max(2, Math.min(my, screenH - height() - 2));
	}

	public static void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (!open) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		int x = left(g.guiWidth());
		int y = top(g.guiHeight());
		g.pose().pushMatrix();
		g.nextStratum();
		Ui.shadow(g, x, y, W, height(), 8);
		Ui.box(g, x, y, W, height(), 10, Ui.PANEL, Ui.PANEL_RING);
		for (int i = 0; i < entries.size(); i++) {
			int ry = y + 3 + i * ROW;
			boolean hover = mouseX >= x + 3 && mouseX < x + W - 3 && mouseY >= ry && mouseY < ry + ROW;
			if (hover) {
				Ui.fill(g, x + 3, ry, W - 6, ROW, 6, Ui.BLUE);
			}
			Ui.text(g, mc.font, entries.get(i).label(), x + 10, ry + 4, hover ? Ui.ON_ACCENT : Ui.TEXT);
		}
		g.pose().popMatrix();
	}

	/** Klick bei offenem Menue: Eintrag ausfuehren oder schliessen. Verbraucht immer den Klick. */
	public static boolean click(double x, double y, int button) {
		if (!open) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		int gw = mc.getWindow().getGuiScaledWidth();
		int gh = mc.getWindow().getGuiScaledHeight();
		int left = left(gw);
		int top = top(gh);
		open = false;
		if (button == 0 && x >= left + 3 && x < left + W - 3) {
			int i = (int) ((y - (top + 3)) / ROW);
			if (i >= 0 && i < entries.size() && y >= top + 3) {
				Runnable action = entries.get(i).action();
				mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
						net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
				action.run();
			}
		}
		return true;
	}
}
