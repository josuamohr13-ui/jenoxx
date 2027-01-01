package dev.jenoxx.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Freunde-Menue im JenoXx-Stil: Freunde / Gruppen, je mit Gesendet / Anfragen, Filter Online / Offline,
 * Klick = Chat, Rechtsklick oder "..." = Aktionen (Welt beitreten, einladen, Gruppe, entfernen, Einstellungen).
 */
public class FriendsScreen extends Screen {
	private static final int ROW_H = 30;
	private static String[] modes() {
		int n = Share.offers().size();
		return new String[] {"Friends", "Groups", n > 0 ? "Share  " + n : "Share"};
	}

	/** Dieser Spieler steht beim Teilen ganz oben. */
	private static String shareWith = "";
	private static final String[] FILTERS = {"All", "On", "Off"};

	/** Breite des einzelnen Filter-Knopfs (breit genug fuer jedes Label, damit er nicht springt). */
	private int compactFilterWidth() {
		int m = 0;
		for (String f : FILTERS) {
			m = Math.max(m, Ui.segmentedWidth(font, new String[] {f}));
		}
		return m + 10;
	}

	/** Passen die Filter All/On/Off rechts neben die Reiter? */
	private boolean filterFits(int tabsWidth) {
		return tabsWidth + 8 + Ui.segmentedWidth(font, FILTERS) + 6 <= w();
	}

	private static int mode = 0;

	boolean sharing() {
		return mode == 2;
	}
	private static int sub = 0;
	private static int filter = 0;

	private final Screen parent;
	float uiScale = 1f;
	int vw, vh;
	private MenuFrame f;
	private int scroll = 0;
	private final Glide glide = new Glide(), chatGlide = new Glide();
	private String addText = "";
	private boolean addFocus;

	// Chat
	private String conv;
	private String chatTarget;
	private boolean chatGroup;
	private String chatText = "";
	private int chatScroll = 0, chatMax, listMax;

	// Aktions-Menue
	private record Action(String label, Runnable run, boolean danger) {}

	private List<Action> popup;
	private int popX, popY;

	private String flash = "";
	private long flashUntil;

	/** Gleich beim Teilen oeffnen; who (oder null) steht oben. */
	public static FriendsScreen share(Screen parent, String who) {
		mode = 2;
		sub = 0;
		shareWith = who == null ? "" : who;
		return new FriendsScreen(parent);
	}

	public FriendsScreen(Screen parent) {
		super(Component.literal("Friends"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		uiScale = MenuFrame.scale();
		vw = (int) (width / uiScale);
		vh = (int) (height / uiScale);
		f = MenuFrame.layout(vw, vh);
	}

	// ---------------- Layout ----------------

	private int listTop() { return f.cy + (mode == 2 ? 50 : 88); }
	private int listBottom() { return f.py + f.ph - 12; }
	private int x() { return f.cx; }
	private int w() { return f.cw - 8; }

	private String[] subs() {
		if (mode == 2) {
			return new String[0];
		}
		FriendClient.State s = FriendClient.state();
		int inv;
		synchronized (FriendClient.INVITES) {
			inv = FriendClient.INVITES.size();
		}
		if (mode == 0) {
			int req = s.requests.size() + inv;
			return new String[]{"Friends", "Sent", req > 0 ? "Requests  " + req : "Requests"};
		}
		int gi = s.groupInvites.size();
		return new String[]{"Groups", gi > 0 ? "Invites  " + gi : "Invites"};
	}

	private int modeW() { return Ui.segmentedWidth(font, modes()) + 10; }
	private int modeX() { return x() + w() - modeW(); }

	// ---------------- Zeichnen ----------------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level != null) {
			if (!Liquid.on()) {
				extractBlurredBackground(g);
			}
			Ui.iosBackdrop(g, width, height);
		} else {
			super.extractBackground(g, mouseX, mouseY, partialTick);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		g.pose().pushMatrix();
		g.pose().scale(uiScale, uiScale);
		renderScaled(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale));
		f.drawOverlay(g, font);
		g.pose().popMatrix();
	}

	private void renderScaled(GuiGraphicsExtractor g, int mx, int my) {
		int hmx = popup != null ? -1 : mx;
		int hmy = popup != null ? -1 : my;
		f.drawPanel(g);
		f.drawSidebar(g, font, MenuFrame.NAV_FRIENDS, -1, hmx, hmy);
		if (conv != null) {
			renderChat(g, hmx, hmy);
		} else {
			renderList(g, hmx, hmy);
		}
		if (popup != null) {
			renderPopup(g, mx, my);
		}
	}

	private void renderList(GuiGraphicsExtractor g, int mx, int my) {
		FriendClient.State s = FriendClient.state();
		int online = 0;
		for (FriendClient.Friend fr : s.friends) {
			if (fr.online) {
				online++;
			}
		}
		String subtitle = System.currentTimeMillis() < flashUntil ? flash
				: !FriendClient.connected() ? FriendClient.status()
				: mode == 0 ? online + " of " + s.friends.size() + " online" : mode == 2 ? "Hotkeys and packs" : s.groups.size() + " groups";
		f.title(g, font, mode == 0 ? "Friends" : mode == 2 ? "Share" : "Groups", subtitle, x(),
				System.currentTimeMillis() < flashUntil ? Ui.BLUE_TEXT : (FriendClient.connected() ? Ui.MUTE : 0xFFFF9F0A));
		Ui.segmented(g, font, modeX(), f.cy + 3, modeW(), 18, modes(), mode, mx, my);

		if (!FriendClient.connected()) {
			int cy = (listTop() + listBottom()) / 2 - 30;
			Ui.icon(g, "friends", x() + w() / 2 - 10, cy - 24, 20, Ui.MUTE);
			Ui.center(g, font, "Not connected to a friend server", x() + w() / 2, cy, Ui.TEXT);
			Ui.center(g, font, "Server: " + FriendClient.serverLabel(), x() + w() / 2, cy + 14, Ui.MUTE);
			int bw = 120;
			int bx = x() + w() / 2 - bw / 2;
			boolean h = Ui.in(mx, my, bx, cy + 32, bw, 20);
			Ui.fill(g, bx, cy + 32, bw, 20, 10, h ? Ui.BLUE_HI : Ui.BLUE);
			Ui.center(g, font, "Open settings", bx + bw / 2, cy + 38, Ui.ON_ACCENT);
			return;
		}

		if (mode == 2) {
			Ui.textScaled(g, font, Ui.fit(font, "Choose who gets something. They see what is in it and take only what they want.", (int) (w() / 0.85f)), Ui.REG, x(), f.cy + 34, Ui.DIM, 0.85f);
		} else {
			String[] subs = subs();
			int sw = Ui.segmentedWidth(font, subs) + 8;
			Ui.segmented(g, font, x(), f.cy + 32, sw, 18, subs, Math.min(sub, subs.length - 1), mx, my);
			if (mode == 0 && sub == 0 && filterFits(sw)) {
				int fw = Ui.segmentedWidth(font, FILTERS) + 6;
				Ui.segmented(g, font, x() + w() - fw, f.cy + 32, fw, 18, FILTERS, filter, mx, my);
			} else if (mode == 0 && sub == 0) {
				// Zu wenig Platz neben den Reitern: ein einzelner Knopf, der All -> On -> Off durchschaltet.
				int fw = compactFilterWidth();
				Ui.segmented(g, font, x() + w() - fw, f.cy + 32, fw, 18, new String[] {FILTERS[filter]}, 0, mx, my);
			}

			// Hinzufuegen / Gruppe erstellen
			int fy = f.cy + 58;
			int bw = Ui.width(font, mode == 0 ? "Add" : "Create") + 24;
			int fw = w() - bw - 6;
			Ui.box(g, x(), fy, fw, 20, 10, Ui.FIELD, addFocus ? Look.alpha(Ui.BLUE, 0xB0) : Ui.LINE);
			Ui.icon(g, mode == 0 ? "plus" : "friends", x() + 8, fy + 5, 10, Ui.MUTE);
			String hint = mode == 0 ? "Add a friend by Minecraft name" : "Name of a new group";
			String shown = addText.isEmpty() && !addFocus ? hint : addText + (addFocus && (System.currentTimeMillis() / 450) % 2 == 0 ? "|" : "");
			Ui.text(g, font, Ui.fit(font, shown, fw - 32), x() + 24, fy + 6, addText.isEmpty() ? Ui.MUTE : Ui.TEXT);
			boolean bh = Ui.in(mx, my, x() + fw + 6, fy, bw, 20);
			Ui.fill(g, x() + fw + 6, fy, bw, 20, 10, bh ? Ui.BLUE_HI : Ui.BLUE);
			Ui.center(g, font, mode == 0 ? "Add" : "Create", x() + fw + 6 + bw / 2, fy + 6, Ui.ON_ACCENT);
		}

		List<Row> rows = rows();
		int contentH = rows.size() * (ROW_H + 4);
		int viewH = listBottom() - listTop();
		listMax = Math.max(0, contentH - viewH);
		scroll = glide.step(scroll, listMax);
		g.enableScissor(x() - 2, listTop(), x() + w() + 2, listBottom());
		for (int i = 0; i < rows.size(); i++) {
			int y = listTop() + i * (ROW_H + 4) - scroll;
			if (y + ROW_H < listTop() || y > listBottom()) {
				continue;
			}
			drawRow(g, rows.get(i), y, mx, my);
		}
		g.disableScissor();
		if (rows.isEmpty()) {
			String empty = switch (mode * 10 + sub) {
				case 0 -> s.friends.isEmpty() ? "No friends yet - add one above." : "Nobody here right now.";
				case 1 -> "You have no open friend requests.";
				case 2 -> "No requests or world invites.";
				case 20 -> "Nobody here right now. Friends who play and JenoXx players near you show up here.";
				case 10 -> "No groups yet - create one above.";
				default -> "No group invites.";
			};
			Ui.center(g, font, empty, x() + w() / 2, listTop() + 30, Ui.DIM);
		}
	}

	// ---------------- Zeilen ----------------

	/** Eine Listenzeile mit ihren Knoepfen. */
	private static final class Row {
		String title, subtitle;
		int dot;           // 0 kein Punkt, 1 online, 2 offline
		String unreadConv;
		List<String> buttons = new ArrayList<>();
		List<Runnable> actions = new ArrayList<>();
		Runnable open;     // Klick auf die Zeile
		java.util.function.Supplier<List<Action>> menu;
		int blueButton = -1;
	}

	private List<Row> rows() {
		FriendClient.State s = FriendClient.state();
		List<Row> out = new ArrayList<>();
		if (mode == 0 && sub == 0) {
			List<FriendClient.Friend> list = new ArrayList<>(s.friends);
			list.sort((a, b) -> a.online != b.online ? (a.online ? -1 : 1) : a.name.compareToIgnoreCase(b.name));
			for (FriendClient.Friend fr : list) {
				if ((filter == 1 && !fr.online) || (filter == 2 && fr.online)) {
					continue;
				}
				Row r = new Row();
				r.title = fr.name;
				r.dot = fr.online ? 1 : 2;
				r.subtitle = !fr.online ? "Offline" : !fr.host.isEmpty() ? "Hosting a world - you can join"
						: fr.where.isEmpty() ? "Online" : fr.where;
				r.unreadConv = FriendClient.friendConv(fr.name);
				if (!fr.host.isEmpty()) {
					r.buttons.add("Join");
					r.actions.add(() -> HostWorld.join(fr.host));
					r.blueButton = 0;
				} else if (fr.online && FriendGames.joinable(fr.where)) {
					r.buttons.add("Join");
					r.actions.add(() -> HostWorld.joinServer(fr.where));
					r.blueButton = 0;
				}
				r.open = () -> openChat(fr.name, false);
				r.menu = () -> friendActions(fr);
				out.add(r);
			}
		} else if (mode == 0 && sub == 1) {
			for (String n : s.sent) {
				Row r = new Row();
				r.title = n;
				r.subtitle = "Friend request sent";
				r.buttons.add("Cancel");
				r.actions.add(() -> FriendClient.cancel(n));
				out.add(r);
			}
		} else if (mode == 0) {
			synchronized (FriendClient.INVITES) {
				for (FriendClient.WorldInvite inv : new ArrayList<>(FriendClient.INVITES)) {
					Row r = new Row();
					r.title = inv.from();
					r.subtitle = "Invited you to their world";
					r.buttons.add("Join");
					r.actions.add(() -> {
						synchronized (FriendClient.INVITES) {
							FriendClient.INVITES.remove(inv);
						}
						HostWorld.join(inv.address());
					});
					r.blueButton = 0;
					r.buttons.add("Ignore");
					r.actions.add(() -> {
						synchronized (FriendClient.INVITES) {
							FriendClient.INVITES.remove(inv);
						}
					});
					out.add(r);
				}
			}
			for (String n : s.requests) {
				Row r = new Row();
				r.title = n;
				r.subtitle = "Wants to be your friend";
				r.buttons.add("Accept");
				r.actions.add(() -> FriendClient.accept(n));
				r.blueButton = 0;
				r.buttons.add("Deny");
				r.actions.add(() -> FriendClient.deny(n));
				out.add(r);
			}
		} else if (mode == 2) {
			shareRows(out);
		} else if (sub == 0) {
			for (FriendClient.Group gr : s.groups) {
				Row r = new Row();
				r.title = gr.name;
				int on = 0;
				for (FriendClient.Member m : gr.members) {
					if (m.online) {
						on++;
					}
				}
				r.subtitle = gr.members.size() + " members  ·  " + on + " online";
				r.unreadConv = "g:" + gr.id;
				r.open = () -> openChat(gr.id, true);
				r.menu = () -> groupActions(gr);
				out.add(r);
			}
		} else {
			for (FriendClient.GroupInvite gi : s.groupInvites) {
				Row r = new Row();
				r.title = gi.name;
				r.subtitle = "Invite from " + gi.owner + "  ·  " + gi.size + " members";
				r.buttons.add("Join");
				r.actions.add(() -> FriendClient.acceptGroup(gi.id));
				r.blueButton = 0;
				r.buttons.add("Deny");
				r.actions.add(() -> FriendClient.denyGroup(gi.id));
				out.add(r);
			}
		}
		return out;
	}

	/** Was mir jemand schicken will, darunter alle, denen ich etwas schicken kann. */
	private void shareRows(List<Row> out) {
		for (Share.Offer o : Share.offers()) {
			Row r = new Row();
			r.title = o.from();
			r.subtitle = "Wants to share: " + Share.what(o);
			r.buttons.add("Take a look");
			r.actions.add(() -> Share.open(o, this));
			r.blueButton = 0;
			r.buttons.add("No thanks");
			r.actions.add(() -> Share.decline(o));
			out.add(r);
		}
		java.util.Map<String, String> who = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		for (String n : FriendClient.near()) {
			who.put(n, "Near you");
		}
		for (FriendClient.Friend fr : FriendClient.state().friends) {
			if (fr.online) {
				who.put(fr.name, who.containsKey(fr.name) ? "Friend, near you" : fr.where.isEmpty() ? "Friend, online" : "Friend, " + fr.where);
			}
		}
		List<String> names = new ArrayList<>(who.keySet());
		names.sort((a, b) -> Boolean.compare(b.equalsIgnoreCase(shareWith), a.equalsIgnoreCase(shareWith)));
		for (String n : names) {
			Row r = new Row();
			r.title = n;
			r.subtitle = who.get(n);
			r.dot = 1;
			r.buttons.add("Hotkeys");
			r.actions.add(() -> minecraft.gui.setScreen(new ShareKeysScreen(this, n, null)));
			r.buttons.add("My pack");
			r.actions.add(() -> minecraft.gui.setScreen(new SharePackScreen(this, n, null)));
			out.add(r);
		}
	}

	private int buttonW(String label) {
		return Ui.width(font, label) + 18;
	}

	/** x-Positionen der Knoepfe einer Zeile (von rechts), danach ggf. "..." */
	private int[] buttonXs(Row r) {
		int[] xs = new int[r.buttons.size()];
		int right = x() + w() - 8 - (r.menu != null ? 24 : 0);
		for (int i = r.buttons.size() - 1; i >= 0; i--) {
			int bw = buttonW(r.buttons.get(i));
			right -= bw;
			xs[i] = right;
			right -= 6;
		}
		return xs;
	}

	private void drawRow(GuiGraphicsExtractor g, Row r, int y, int mx, int my) {
		boolean hov = Ui.in(mx, my, x(), y, w(), ROW_H) && my >= listTop() && my < listBottom();
		Ui.fill(g, x(), y, w(), ROW_H, 9, hov && r.open != null ? Ui.TILE_HOVER : Ui.TILE);
		// Avatar mit Anfangsbuchstabe
		int hue = Math.abs(r.title.toLowerCase(Locale.ROOT).hashCode()) % 360;
		int col = 0xFF000000 | Draw.hslToRgb(hue / 360f, 0.55f, 0.45f);
		Ui.fill(g, x() + 6, y + 5, 20, 20, 10, col);
		String initial = r.title.isEmpty() ? "?" : r.title.substring(0, 1).toUpperCase(Locale.ROOT);
		Ui.center(g, font, initial, x() + 16, y + 11, 0xFFFFFFFF);
		var head = r.unreadConv != null && r.unreadConv.startsWith("g:") ? null : Heads.get(r.title);
		if (head != null) {
			Gfx.blit(g, head, x() + 6, y + 5, 20, 20);
		}
		if (r.dot != 0) {
			Ui.fill(g, x() + 19, y + 18, 8, 8, 4, Look.dark() ? 0xFF0E0E10 : 0xFFF2F2F4);
			Ui.fill(g, x() + 20, y + 19, 6, 6, 3, r.dot == 1 ? Ui.GREEN : Ui.MUTE);
		}
		int[] xs = buttonXs(r);
		int textRight = xs.length > 0 ? xs[0] - 8 : x() + w() - 34;
		Ui.text(g, font, Ui.fit(font, r.title, textRight - x() - 34), x() + 34, y + 6, Ui.TEXT);
		Ui.textScaled(g, font, Ui.fit(font, r.subtitle, (int) ((textRight - x() - 34) / 0.8f)), Ui.REG, x() + 34, y + 18,
				r.dot == 1 ? Ui.BLUE_TEXT : Ui.MUTE, 0.8f);
		if (r.unreadConv != null) {
			int n = FriendClient.unread(r.unreadConv);
			if (n > 0) {
				String t = String.valueOf(n);
				int bw = Math.max(14, Ui.width(font, t) + 8);
				int bx = textRight - bw;
				Ui.fill(g, bx, y + 8, bw, 14, 7, Ui.BLUE);
				Ui.center(g, font, t, bx + bw / 2, y + 11, Ui.ON_ACCENT);
			}
		}
		for (int i = 0; i < r.buttons.size(); i++) {
			String b = r.buttons.get(i);
			int bw = buttonW(b);
			boolean bh = Ui.in(mx, my, xs[i], y + 6, bw, 18);
			int fill = i == r.blueButton ? (bh ? Ui.BLUE_HI : Ui.BLUE) : (bh ? Ui.TILE_HOVER : Ui.FIELD);
			Ui.fill(g, xs[i], y + 6, bw, 18, 9, fill);
			Ui.center(g, font, b, xs[i] + bw / 2, y + 11, i == r.blueButton ? Ui.ON_ACCENT : Ui.TEXT);
		}
		if (r.menu != null) {
			int dx = x() + w() - 28;
			Ui.iconButton(g, "dots", dx, y + 6, 18, Ui.in(mx, my, dx, y + 6, 18, 18), Ui.TILE_HOVER, Ui.DIM);
		}
	}

	// ---------------- Aktionen ----------------

	private List<Action> friendActions(FriendClient.Friend fr) {
		List<Action> a = new ArrayList<>();
		a.add(new Action("Message", () -> openChat(fr.name, false), false));
		if (!fr.host.isEmpty()) {
			a.add(new Action("Join world", () -> HostWorld.join(fr.host), false));
		}
		if (HostWorld.active() && fr.online) {
			a.add(new Action("Invite to my world", () -> {
				HostWorld.invite(fr.name);
				flash("World invite sent to " + fr.name + ".");
			}, false));
		} else if (!HostWorld.active()) {
			a.add(new Action("Invite to world (host one first)", () -> flash("Open your world with \"Host World\" in the pause menu first."), false));
		}
		for (FriendClient.Group gr : FriendClient.state().groups) {
			boolean in = false;
			for (FriendClient.Member m : gr.members) {
				in |= m.name.equalsIgnoreCase(fr.name);
			}
			if (!in && a.size() < 9) {
				a.add(new Action("Invite to \"" + gr.name + "\"", () -> {
					FriendClient.inviteToGroup(gr.id, fr.name);
					flash("Group invite sent.");
				}, false));
			}
		}
		if (fr.online) {
			a.add(new Action("Share hotkeys", () -> minecraft.gui.setScreen(new ShareKeysScreen(this, fr.name, null)), false));
			a.add(new Action("Share my pack", () -> minecraft.gui.setScreen(new SharePackScreen(this, fr.name, null)), false));
		}
		a.add(new Action("Friend settings", () -> minecraft.gui.setScreen(new ModSettingsScreen(new ModMenuScreen(null), Settings.CLIENT)), false));
		a.add(new Action("Remove friend", () -> FriendClient.remove(fr.name), true));
		return a;
	}

	private List<Action> groupActions(FriendClient.Group gr) {
		List<Action> a = new ArrayList<>();
		a.add(new Action("Open chat", () -> openChat(gr.id, true), false));
		String me = FriendClient.state().me;
		for (FriendClient.Friend fr : FriendClient.state().friends) {
			boolean in = gr.invited.stream().anyMatch(n -> n.equalsIgnoreCase(fr.name));
			for (FriendClient.Member m : gr.members) {
				in |= m.name.equalsIgnoreCase(fr.name);
			}
			if (!in && a.size() < 8) {
				a.add(new Action("Invite " + fr.name, () -> {
					FriendClient.inviteToGroup(gr.id, fr.name);
					flash("Invite sent to " + fr.name + ".");
				}, false));
			}
		}
		if (gr.owner.equalsIgnoreCase(me)) {
			for (FriendClient.Member m : gr.members) {
				if (!m.name.equalsIgnoreCase(me) && a.size() < 12) {
					a.add(new Action("Remove " + m.name, () -> FriendClient.kick(gr.id, m.name), true));
				}
			}
		}
		a.add(new Action("Leave group", () -> FriendClient.leaveGroup(gr.id), true));
		return a;
	}

	private void flash(String text) {
		flash = text;
		flashUntil = System.currentTimeMillis() + 3000;
	}

	private void openPopup(List<Action> actions, int mx, int my) {
		popup = actions;
		int pw = 0;
		for (Action a : actions) {
			pw = Math.max(pw, Ui.width(font, a.label()));
		}
		pw += 24;
		int ph = actions.size() * 18 + 6;
		popX = Math.min(mx, vw - pw - 4);
		popY = Math.min(my, vh - ph - 4);
	}

	private int popW() {
		int pw = 0;
		for (Action a : popup) {
			pw = Math.max(pw, Ui.width(font, a.label()));
		}
		return pw + 24;
	}

	private void renderPopup(GuiGraphicsExtractor g, int mx, int my) {
		int pw = popW();
		int ph = popup.size() * 18 + 6;
		g.pose().pushMatrix();
		g.nextStratum();
		Ui.popup(g, popX, popY, pw, ph, 10);
		for (int i = 0; i < popup.size(); i++) {
			Action a = popup.get(i);
			int iy = popY + 3 + i * 18;
			boolean h = Ui.in(mx, my, popX + 3, iy, pw - 6, 18);
			if (h) {
				Ui.fill(g, popX + 3, iy, pw - 6, 18, 6, a.danger() ? Ui.RED : Ui.BLUE);
			}
			Ui.text(g, font, a.label(), popX + 12, iy + 5, h ? (a.danger() ? 0xFFFFFFFF : Ui.ON_ACCENT) : (a.danger() ? Ui.RED : Ui.TEXT));
		}
		g.pose().popMatrix();
	}

	// ---------------- Chat ----------------

	private void openChat(String target, boolean group) {
		chatTarget = target;
		chatGroup = group;
		conv = group ? "g:" + target : FriendClient.friendConv(target);
		chatText = "";
		chatScroll = 0;
		FriendClient.openConv = conv;
		FriendClient.markRead(conv);
		FriendClient.history(conv);
		popup = null;
	}

	private void closeChat() {
		conv = null;
		FriendClient.openConv = "";
	}

	private int inputY() { return listBottom() - 22; }

	private void renderChat(GuiGraphicsExtractor g, int mx, int my) {
		FriendClient.markRead(conv);
		String title;
		String subtitle;
		if (chatGroup) {
			FriendClient.Group gr = null;
			for (FriendClient.Group x : FriendClient.state().groups) {
				if (x.id.equals(chatTarget)) {
					gr = x;
				}
			}
			if (gr == null) {
				closeChat();
				return;
			}
			title = gr.name;
			StringBuilder sb = new StringBuilder();
			for (FriendClient.Member m : gr.members) {
				if (sb.length() > 0) {
					sb.append(", ");
				}
				sb.append(m.name);
			}
			subtitle = sb.toString();
		} else {
			title = chatTarget;
			subtitle = "Offline";
			for (FriendClient.Friend fr : FriendClient.state().friends) {
				if (fr.name.equalsIgnoreCase(chatTarget)) {
					subtitle = fr.online ? (fr.where.isEmpty() ? "Online" : "Online  ·  " + fr.where) : "Offline";
				}
			}
		}
		boolean back = Ui.in(mx, my, x(), f.cy + 2, 20, 20);
		Ui.iconButton(g, "chevron_left", x(), f.cy + 2, 20, back, Ui.TILE_HOVER, Ui.TEXT);
		f.title(g, font, Ui.fit(font, title, w() - 80), Ui.fit(font, subtitle, (int) ((w() - 60) / 0.8f)), x() + 28, Ui.MUTE);
		if (!chatGroup) {
			int dx = x() + w() - 20;
			Ui.iconButton(g, "dots", dx, f.cy + 2, 20, Ui.in(mx, my, dx, f.cy + 2, 20, 20), Ui.TILE_HOVER, Ui.DIM);
		} else {
			int dx = x() + w() - 20;
			Ui.iconButton(g, "dots", dx, f.cy + 2, 20, Ui.in(mx, my, dx, f.cy + 2, 20, 20), Ui.TILE_HOVER, Ui.DIM);
		}

		int top = f.cy + 34;
		int bottom = inputY() - 6;
		List<FriendClient.Message> msgs = FriendClient.chat(conv);
		String me = FriendClient.state().me;
		int maxW = (int) (w() * 0.62f);
		// von unten nach oben aufbauen
		List<int[]> heights = new ArrayList<>();
		List<List<FormattedCharSequence>> wrapped = new ArrayList<>();
		int total = 0;
		for (FriendClient.Message m : msgs) {
			List<FormattedCharSequence> lines = font.split(Component.literal(m.text()), maxW - 16);
			boolean mine = m.from().equalsIgnoreCase(me);
			int h = lines.size() * 10 + 10 + (chatGroup && !mine ? 10 : 0) + 6;
			wrapped.add(lines);
			heights.add(new int[]{h});
			total += h;
		}
		int view = bottom - top;
		chatMax = Math.max(0, total - view);
		chatScroll = chatGlide.step(chatScroll, chatMax);
		g.enableScissor(x() - 2, top, x() + w() + 2, bottom);
		int y = bottom + chatScroll;
		SimpleDateFormat fmt = new SimpleDateFormat("HH:mm");
		for (int i = msgs.size() - 1; i >= 0; i--) {
			FriendClient.Message m = msgs.get(i);
			int h = heights.get(i)[0];
			y -= h;
			if (y > bottom || y + h < top) {
				continue;
			}
			boolean mine = m.from().equalsIgnoreCase(me);
			boolean system = m.from().equals("JenoXx");
			List<FormattedCharSequence> lines = wrapped.get(i);
			int tw = 0;
			for (FormattedCharSequence l : lines) {
				tw = Math.max(tw, font.width(l));
			}
			int bw = Math.max(tw + 16, 40);
			int by = y + (chatGroup && !mine && !system ? 10 : 0);
			int bx = mine ? x() + w() - bw : x();
			if (system) {
				bx = x() + (w() - bw) / 2;
			}
			if (chatGroup && !mine && !system) {
				Ui.textScaled(g, font, m.from(), Ui.BOLD, x() + 6, y + 1, Ui.BLUE_TEXT, 0.75f);
			}
			int bh = lines.size() * 10 + 8;
			Ui.fill(g, bx, by, bw, bh, 8, system ? Ui.TILE : mine ? Ui.BLUE : Ui.TILE_HOVER);
			for (int l = 0; l < lines.size(); l++) {
				Txt.drawString(g, font, lines.get(l), bx + 8, by + 5 + l * 10, system ? Ui.MUTE : mine ? Ui.ON_ACCENT : Ui.TEXT, false);
			}
			String time = fmt.format(new Date(m.time()));
			float tx = mine ? bx - 4 - Ui.width(font, time) * 0.7f : bx + bw + 4;
			Ui.textScaled(g, font, time, Ui.LIGHT, tx, by + bh - 8, Ui.MUTE, 0.7f);
		}
		g.disableScissor();
		if (msgs.isEmpty()) {
			Ui.center(g, font, "No messages yet. Say hi!", x() + w() / 2, (top + bottom) / 2, Ui.DIM);
		}

		// Eingabe
		int iy = inputY();
		int sendW = 24;
		int fw = w() - sendW - 6;
		Ui.box(g, x(), iy, fw, 22, 11, Ui.FIELD, Look.alpha(Ui.BLUE, 0x90));
		String shown = chatText.isEmpty() ? "Write a message..." : chatText;
		while (Ui.width(font, shown) > fw - 22 && shown.length() > 1) {
			shown = shown.substring(1);
		}
		boolean caret = (System.currentTimeMillis() / 450) % 2 == 0;
		Ui.text(g, font, chatText.isEmpty() ? (caret ? "|" : "") + shown : shown + (caret ? "|" : ""), x() + 10, iy + 7,
				chatText.isEmpty() ? Ui.MUTE : Ui.TEXT);
		boolean sh = Ui.in(mx, my, x() + fw + 6, iy, sendW, 22);
		Ui.fill(g, x() + fw + 6, iy, sendW, 22, 11, sh ? Ui.BLUE_HI : Ui.BLUE);
		Ui.icon(g, "send", x() + fw + 12, iy + 5, 12, Ui.ON_ACCENT);
	}

	private void sendChat() {
		String t = chatText.trim();
		if (t.isEmpty()) {
			return;
		}
		if (chatGroup) {
			FriendClient.groupMessage(chatTarget, t);
		} else {
			FriendClient.message(chatTarget, t);
		}
		chatText = "";
		chatScroll = 0;
	}

	// ---------------- Eingabe ----------------

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		double mx = mouseX / uiScale;
		double my = mouseY / uiScale;
		if (popup != null) {
			int pw = popW();
			if (Ui.in(mx, my, popX, popY, pw, popup.size() * 18 + 6)) {
				int i = (int) ((my - popY - 3) / 18);
				if (i >= 0 && i < popup.size()) {
					List<Action> p = popup;
					popup = null;
					MenuFrame.click();
					p.get(i).run().run();
				}
			}
			popup = null;
			return true;
		}
		int nav = button == 0 ? f.sidebarHit(mx, my) : 0;
		if (nav != 0) {
			if (nav == MenuFrame.NAV_FRIENDS) {
				closeChat();
				return true;
			}
			closeChat();
			MenuFrame.navigate(nav, parent);
			return true;
		}
		if (conv != null) {
			if (button == 0 && Ui.in(mx, my, x(), f.cy + 2, 20, 20)) {
				MenuFrame.click();
				closeChat();
				return true;
			}
			if (button == 0 && Ui.in(mx, my, x() + w() - 20, f.cy + 2, 20, 20)) {
				if (chatGroup) {
					for (FriendClient.Group gr : FriendClient.state().groups) {
						if (gr.id.equals(chatTarget)) {
							openPopup(groupActions(gr), (int) mx - 100, (int) my + 12);
						}
					}
				} else {
					for (FriendClient.Friend fr : FriendClient.state().friends) {
						if (fr.name.equalsIgnoreCase(chatTarget)) {
							openPopup(friendActions(fr), (int) mx - 100, (int) my + 12);
						}
					}
				}
				return true;
			}
			int fw = w() - 30;
			if (button == 0 && Ui.in(mx, my, x() + fw + 6, inputY(), 24, 22)) {
				sendChat();
				return true;
			}
			return true;
		}
		if (button == 0 && !FriendClient.connected()) {
			int cy = (listTop() + listBottom()) / 2 - 30;
			int bx = x() + w() / 2 - 60;
			if (Ui.in(mx, my, bx, cy + 32, 120, 20)) {
				MenuFrame.navigate(MenuFrame.NAV_SETTINGS, parent);
			}
			return true;
		}
		if (button == 0) {
			int m = Ui.segmentAt(font, modeX(), f.cy + 3, modeW(), 18, modes(), mx, my);
			if (m >= 0) {
				if (m != mode) {
					mode = m;
					sub = 0;
					scroll = 0;
					addText = "";
					MenuFrame.click();
				}
				return true;
			}
		}
		if (button == 0 && mode != 2) {
			String[] subs = subs();
			int sw = Ui.segmentedWidth(font, subs) + 8;
			int si = Ui.segmentAt(font, x(), f.cy + 32, sw, 18, subs, mx, my);
			if (si >= 0) {
				sub = si;
				scroll = 0;
				return true;
			}
			if (mode == 0 && sub == 0 && filterFits(sw)) {
				int fw = Ui.segmentedWidth(font, FILTERS) + 6;
				int fi = Ui.segmentAt(font, x() + w() - fw, f.cy + 32, fw, 18, FILTERS, mx, my);
				if (fi >= 0) {
					filter = fi;
					return true;
				}
			}
			if (mode == 0 && sub == 0 && !filterFits(sw)) {
				int fw = compactFilterWidth();
				if (Ui.in(mx, my, x() + w() - fw, f.cy + 32, fw, 18)) {
					filter = (filter + 1) % FILTERS.length;
					return true;
				}
			}
			int fy = f.cy + 58;
			int bw = Ui.width(font, mode == 0 ? "Add" : "Create") + 24;
			int fw = w() - bw - 6;
			if (Ui.in(mx, my, x() + fw + 6, fy, bw, 20)) {
				submitAdd();
				return true;
			}
			addFocus = Ui.in(mx, my, x(), fy, fw, 20);
			if (addFocus) {
				return true;
			}
		}
		if (my < listTop() || my > listBottom()) {
			return super.mouseClicked(In.mb(mouseX, mouseY, button), In.dbl);
		}
		List<Row> rows = rows();
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			int y = listTop() + i * (ROW_H + 4) - scroll;
			if (!Ui.in(mx, my, x(), y, w(), ROW_H)) {
				continue;
			}
			if (button == 1 && r.menu != null) {
				openPopup(r.menu.get(), (int) mx, (int) my);
				return true;
			}
			if (button != 0) {
				return true;
			}
			int[] xs = buttonXs(r);
			for (int b = 0; b < r.buttons.size(); b++) {
				if (Ui.in(mx, my, xs[b], y + 6, buttonW(r.buttons.get(b)), 18)) {
					MenuFrame.click();
					r.actions.get(b).run();
					return true;
				}
			}
			if (r.menu != null && Ui.in(mx, my, x() + w() - 28, y + 6, 18, 18)) {
				openPopup(r.menu.get(), (int) mx - 60, (int) my + 10);
				return true;
			}
			if (r.open != null) {
				MenuFrame.click();
				r.open.run();
			}
			return true;
		}
		return true;
	}

	private void submitAdd() {
		String t = addText.trim();
		if (t.isEmpty()) {
			return;
		}
		if (mode == 0) {
			if (!t.matches("[A-Za-z0-9_]{1,16}")) {
				flash("That is not a valid Minecraft name.");
				return;
			}
			FriendClient.addFriend(t);
			flash("Friend request sent to " + t + ".");
		} else {
			FriendClient.createGroup(t);
			flash("Group \"" + t + "\" created.");
		}
		MenuFrame.click();
		addText = "";
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double sx, double sy) {
		if (conv != null) {
			chatGlide.wheel(chatScroll, sy * 40, chatMax);
		} else {
			glide.wheel(scroll, -sy * 40, listMax);
		}
		return true;
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent jxChar) {
		char c = (char) jxChar.codepoint();
		int modifiers = 0;
		if (c < 32 || c == 127) {
			return false;
		}
		if (conv != null) {
			if (chatText.length() < 500) {
				chatText += c;
			}
			return true;
		}
		if (addFocus && addText.length() < 32) {
			addText += c;
			return true;
		}
		return super.charTyped(new net.minecraft.client.input.CharacterEvent(c));
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int key = jxKey.key(), scan = jxKey.scancode(), mods = jxKey.modifiers();
		if (popup != null && key == GLFW.GLFW_KEY_ESCAPE) {
			popup = null;
			return true;
		}
		if (conv != null) {
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				closeChat();
				return true;
			}
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (!chatText.isEmpty()) {
					chatText = chatText.substring(0, chatText.length() - 1);
				}
				return true;
			}
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				sendChat();
				return true;
			}
			if (key == GLFW.GLFW_KEY_V && minecraft.hasControlDown()) {
				chatText = (chatText + minecraft.keyboardHandler.getClipboard()).replace('\n', ' ');
				if (chatText.length() > 500) {
					chatText = chatText.substring(0, 500);
				}
				return true;
			}
			return key != GLFW.GLFW_KEY_LEFT_SHIFT && key != GLFW.GLFW_KEY_RIGHT_SHIFT;
		}
		if (addFocus) {
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (!addText.isEmpty()) {
					addText = addText.substring(0, addText.length() - 1);
				}
				return true;
			}
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				submitAdd();
				return true;
			}
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				addFocus = false;
				return true;
			}
		}
		return super.keyPressed(new net.minecraft.client.input.KeyEvent(key, scan, mods));
	}

	@Override
	public void onClose() {
		closeChat();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
