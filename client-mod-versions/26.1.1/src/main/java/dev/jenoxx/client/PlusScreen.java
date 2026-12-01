package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * JXC+ Menue (Stern-Knopf im Rechts-Shift-Menue): kaufen oder verschenken, Vorteile, Namens-Stil, Discord und
 * fuer den Besitzer die Verwaltung (JXC+ und Cosmetics vergeben, fuer alle freigeben).
 */
public class PlusScreen extends Screen {
	private static final String[] TABS = {"JXC+", "Name style", "Owner"};
	private static final String[] PERKS = {
			"50 outfit slots (not 10)",
			"500 friends (not 100)",
			"Animated name + 2nd line",
			"Show what you listen to",
			"JXC+ role on Discord",
			"Gradient star on your nametag"};
	private static int tab;
	private static String giftName = "";
	private static String adminName = "";
	private static int adminItem;
	private static List<String> draftFx;
	private static String draftLine2;

	private final Screen parent;
	private int px, py, pw, ph;

	public PlusScreen(Screen parent) {
		super(Component.literal("JXC+"));
		this.parent = parent;
	}

	public static void open(Screen parent) {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new PlusScreen(parent != null ? parent : mc.screen));
		FriendClient.send("PERKS");
	}

	private String[] tabs() {
		return Plus.owner() ? TABS : new String[]{TABS[0], TABS[1]};
	}

	private static final String[] CATALOG = {"set:frost", "set:celestial", "item:fairy_wings", "item:slime_pet", "item:bubble_aura",
			"item:comet_cape", "item:ember_dragon", "item:frost_crown", "item:frost_cape", "item:frost_aura", "item:frost_boots",
			"item:celestial_wings", "item:celestial_cape", "item:celestial_halo", "item:celestial_aura", "item:moon_pet"};

	@Override
	protected void init() {
		pw = Math.min(width - 16, 520);
		ph = Math.min(height - 16, 320);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		if (tab >= tabs().length) {
			tab = 0;
		}
		int cx = px + 16, cw = pw - 32;
		int top = py + 64;
		if (tab == 0) {
			int half = (cw - 8) / 2;
			int by = top + 46;
			GlassButton month = new GlassButton(cx + 8, by, half - 16, 20, giftName.isBlank() ? "Buy" : "Gift", 1,
					b -> Plus.buy("plus_month", giftName));
			GlassButton year = new GlassButton(cx + half + 16, by, half - 16, 20, giftName.isBlank() ? "Buy" : "Gift", 1,
					b -> Plus.buy("plus_year", giftName));
			month.active = year.active = Plus.shopReady() && FriendClient.connected();
			addRenderableWidget(month);
			addRenderableWidget(year);
			FlatEditBox gift = new FlatEditBox(font, cx + 120, by + 28, 150, 18, Component.literal("Gift"));
			gift.setMaxLength(16);
			gift.setHint(Component.literal("friend's name (optional)"));
			gift.setValue(giftName);
			gift.setResponder(v -> {
				boolean was = giftName.isBlank();
				giftName = v.replaceAll("[^A-Za-z0-9_]", "");
				if (was != giftName.isBlank()) {
					rebuildWidgets();
				}
			});
			addRenderableWidget(gift);
			GlassButton dc = new GlassButton(cx + cw - 130, by + 27, 130, 20,
					Plus.discord().isEmpty() ? "Link Discord" : "Discord: " + Plus.discord(), 0, b -> Plus.linkDiscord());
			dc.active = Plus.discordReady() && FriendClient.connected();
			addRenderableWidget(dc);
		} else if (tab == 1) {
			if (draftFx == null) {
				draftFx = new ArrayList<>(Plus.myStyle().fx());
				draftLine2 = Plus.myStyle().line2();
			}
			int bw = (cw - 6 * 4) / 7;
			for (int i = 0; i < Plus.FX.length; i++) {
				String id = Plus.FX[i];
				boolean on = draftFx.contains(id);
				int x = cx + (i % 7) * (bw + 4), y = top + 34 + (i / 7) * 24;
				addRenderableWidget(new GlassButton(x, y, bw, 20, Plus.FX_NAMES[i], on ? 1 : 0, b -> {
					if (draftFx.contains(id)) {
						draftFx.remove(id);
					} else if (draftFx.size() < 3) {
						draftFx.add(id);
					}
					rebuildWidgets();
				}));
			}
			FlatEditBox l2 = new FlatEditBox(font, cx + 90, top + 88, cw - 90, 18, Component.literal("Second line"));
			l2.setMaxLength(32);
			l2.setHint(Component.literal("e.g. JenoXx Client <3"));
			l2.setValue(draftLine2);
			l2.setResponder(v -> draftLine2 = v);
			addRenderableWidget(l2);
			addRenderableWidget(new GlassButton(cx, top + 114, 230, 20,
					"Show what I listen to: " + (Settings.PLUS_MUSIC.bool() ? "On" : "Off"), 0, b -> {
				Settings.PLUS_MUSIC.set(Settings.PLUS_MUSIC.bool() ? 0 : 1);
				Settings.save();
				rebuildWidgets();
			}));
			GlassButton save = new GlassButton(cx + cw - 100, py + ph - 30, 100, 20, "Save", 1, b -> {
				Plus.saveStyle(draftFx, draftLine2.trim());
				draftFx = null;
				rebuildWidgets();
			});
			save.active = Plus.active() && FriendClient.connected();
			addRenderableWidget(save);
		} else {
			FlatEditBox name = new FlatEditBox(font, cx + 70, top + 4, 150, 18, Component.literal("Player"));
			name.setMaxLength(16);
			name.setHint(Component.literal("player name"));
			name.setValue(adminName);
			name.setResponder(v -> adminName = v.replaceAll("[^A-Za-z0-9_]", ""));
			addRenderableWidget(name);
			int y = top + 30;
			int bw = (cw - 18) / 4;
			addRenderableWidget(new GlassButton(cx, y, bw, 20, "+ 31 days", 2, b -> Plus.admin("PLUS", adminName, "31")));
			addRenderableWidget(new GlassButton(cx + (bw + 6), y, bw, 20, "+ 1 year", 2, b -> Plus.admin("PLUS", adminName, "366")));
			addRenderableWidget(new GlassButton(cx + 2 * (bw + 6), y, bw, 20, "+ forever", 2, b -> Plus.admin("PLUS", adminName, "-1")));
			addRenderableWidget(new GlassButton(cx + 3 * (bw + 6), y, bw, 20, "Remove", 3, b -> Plus.admin("PLUS", adminName, "0")));
			y += 50;
			addRenderableWidget(new GlassButton(cx, y, 20, 20, "<", 0, b -> {
				adminItem = (adminItem - 1 + CATALOG.length) % CATALOG.length;
				rebuildWidgets();
			}));
			addRenderableWidget(new GlassButton(cx + 190, y, 20, 20, ">", 0, b -> {
				adminItem = (adminItem + 1) % CATALOG.length;
				rebuildWidgets();
			}));
			String id = CATALOG[adminItem].substring(CATALOG[adminItem].indexOf(':') + 1);
			y += 26;
			addRenderableWidget(new GlassButton(cx, y, bw, 20, "Give", 2, b -> Plus.admin("ITEM", adminName, id)));
			addRenderableWidget(new GlassButton(cx + (bw + 6), y, bw, 20, "Take away", 3, b -> Plus.admin("UNITEM", adminName, id)));
			addRenderableWidget(new GlassButton(cx + 2 * (bw + 6), y, bw, 20, "Free for all", 1, b -> Plus.admin("FREE", id)));
			addRenderableWidget(new GlassButton(cx + 3 * (bw + 6), y, bw, 20, "Paid again", 0, b -> Plus.admin("UNFREE", id)));
			addRenderableWidget(new GlassButton(cx + 230, top + 3, 110, 20, "Show info", 0, b -> Plus.admin("INFO", adminName)));
		}
		addRenderableWidget(new GlassButton(px + pw - 30, py + 12, 18, 18, "x", 0, b -> onClose()));
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		String[] t = tabs();
		int tw = Ui.segmentedWidth(font, t);
		int seg = Ui.segmentAt(font, px + 16, py + 38, tw, 18, t, mx, my);
		if (seg >= 0 && seg != tab) {
			tab = seg;
			rebuildWidgets();
			return true;
		}
		return super.mouseClicked(In.mb(mx, my, button), In.dbl);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Ui.icon(g, "star", px + 16, py + 12, 16, 0xFFFFFFFF);
		Ui.text(g, font, "JXC+", Ui.BOLD, px + 38, py + 13, 0xFFFFFFFF);
		String state;
		if (!FriendClient.connected()) {
			state = "Connect to the JenoXx friends server to use JXC+.";
		} else if (Plus.owner()) {
			state = "You are the owner - everything is unlocked.";
		} else if (Plus.active()) {
			state = Plus.until() < 0 ? "You have JXC+ forever." : "You have JXC+ until " + date(Plus.until()) + ".";
		} else {
			state = "Support JenoXx Client and get the extras below.";
		}
		Ui.text(g, font, Ui.fit(font, state, pw - 120), px + 70, py + 13, Plus.active() ? 0xFFFFD27A : Ui.DIM);
		String[] t = tabs();
		Ui.segmented(g, font, px + 16, py + 38, Ui.segmentedWidth(font, t), 18, t, tab, mouseX, mouseY);
		int cx = px + 16, cw = pw - 32, top = py + 64;
		if (tab == 0) {
			int half = (cw - 8) / 2;
			card(g, cx, top, half, 72, "1 MONTH", Plus.euro(Plus.price("plus_month")), "31 days of JXC+");
			int saving = Math.round(100 - Plus.price("plus_year") * 100f / (Plus.price("plus_month") * 12));
			card(g, cx + half + 8, top, half, 72, "1 YEAR", Plus.euro(Plus.price("plus_year")), "Save " + saving + "% compared to monthly");
			Ui.text(g, font, "Gift it to:", cx + 8, top + 79, Ui.DIM);
			if (!Plus.shopReady()) {
				Ui.text(g, font, Ui.fit(font, "Buying opens soon - payments are being set up.", cw), cx, top + 100, 0xFFFFB84D);
			} else {
				Ui.text(g, font, Ui.fit(font, "You pay safely in the browser. It unlocks within seconds after paying.", cw), cx, top + 100, Ui.MUTE);
			}
			int colW = (cw - 6) / 2;
			for (int i = 0; i < PERKS.length; i++) {
				int x = cx + (i % 2) * (colW + 6), y = top + 116 + (i / 2) * 12;
				Ui.text(g, font, "\u2713", x + 2, y, 0xFF3DDC84);
				Ui.text(g, font, Ui.fit(font, PERKS[i], colW - 18), x + 14, y, Ui.TEXT);
			}
		} else if (tab == 1) {
			if (!Plus.active()) {
				Ui.text(g, font, Ui.fit(font, "Name styles need JXC+. You can try them here - saving needs JXC+.", cw), cx, top + 2, 0xFFFFB84D);
			} else {
				Ui.text(g, font, "Pick up to 3 effects (" + (draftFx == null ? 0 : draftFx.size()) + "/3):", cx, top + 2, Ui.DIM);
			}
			// Vorschau
			String me = minecraft.getUser().getName();
			List<String> fx = draftFx == null ? Plus.myStyle().fx() : draftFx;
			Component name = NameStyle.build(me, fx);
			int nw = font.width(name);
			int pxc = cx + cw / 2;
			Ui.fill(g, pxc - nw / 2 - 18, top + 14, nw + 36, 16, 3, 0x66000000);
			Txt.drawString(g, font, Component.literal(Plus.active() || Plus.owner() ? "\uE001" : "\uE000").withStyle(s -> s.withFont(new net.minecraft.network.chat.FontDescription.Resource(NameIcon.ICON_FONT))),
					pxc - nw / 2 - 12, top + 18, 0xFFFFFFFF, false);
			Txt.drawString(g, font, name, pxc - nw / 2, top + 18, 0xFFFFFFFF, false);
			Ui.text(g, font, "Second line:", cx, top + 93, Ui.DIM);
			String l2 = draftLine2 == null ? Plus.myStyle().line2() : draftLine2;
			if (!l2.isBlank()) {
				int w = font.width(l2);
				Txt.drawString(g, font, l2, pxc - w / 2, top + 140, 0xFFE0E6F2, false);
			}
		} else {
			Ui.text(g, font, "Player:", cx, top + 9, Ui.DIM);
			String key = CATALOG[adminItem];
			Ui.text(g, font, "Cosmetic / set:", cx, top + 68, Ui.DIM);
			Ui.center(g, font, key.substring(key.indexOf(':') + 1) + "  (" + Plus.euro(Plus.price(key)) + ")", cx + 105, top + 86, Ui.TEXT);
			Ui.text(g, font, Ui.fit(font, "Gifts and changes are saved on the server and show up for the player right away.", cw), cx, top + 136, Ui.MUTE);
			Ui.text(g, font, Ui.fit(font, "\"Free for all\" unlocks a paid cosmetic or set for every player.", cw), cx, top + 150, Ui.MUTE);
		}
	}

	private void card(GuiGraphicsExtractor g, int x, int y, int w, int h, String title, String price, String sub) {
		Ui.box(g, x, y, w, h, 10, 0x22FFFFFF, 0x30FFFFFF);
		Ui.text(g, font, title, Ui.BOLD, x + 10, y + 8, Ui.DIM);
		Ui.text(g, font, price, Ui.BOLD, x + 10, y + 20, 0xFFFFFFFF);
		Ui.text(g, font, Ui.fit(font, sub, w - 20), x + 10, y + 32, Ui.MUTE);
	}

	private static String date(long ms) {
		return new java.text.SimpleDateFormat("dd.MM.yyyy").format(new java.util.Date(ms));
	}

	@Override
	public void onClose() {
		draftFx = null;
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
