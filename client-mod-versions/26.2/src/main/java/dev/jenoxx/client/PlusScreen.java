package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * JenoXx+ Seite im Menue (eigener Eintrag in der Leiste): kaufen oder verschenken, Vorteile, Namens-Stil (Effekte,
 * eigene Farbe, Verlauf), Musik-Schild und fuer den Besitzer die Rollen und die Verwaltung.
 * Farben werden in einem eigenen Farbwaehler (Feld, Farbton, Vorlagen, Hex) ausgesucht.
 */
public class PlusScreen extends Screen {
	private static final String[] TABS = {"JenoXx+", "Name", "Music", "Roles", "Gifts", "Creator"};
	private static final int CREATOR = 5;
	private static final String[] PERKS = {
			"Unlimited friends (instead of 100)",
			"75 groups (instead of 10)",
			"50 outfit slots (instead of 10)",
			"15% off everything in the shop",
			Plus.FX.length + " name effects, own colours + gradients",
			"Your own black star in front of your name",
			"Show what you listen to",
			"JenoXx+ role on Discord"};
	private static final String[] NAME_MODES = {"White", "Colour", "Gradient"};
	/** Schnell-Farben im Farbwaehler. */
	private static final int[] PRESETS = {0xFFFFFF, 0xFF4D6A, 0xFF8A3D, 0xFFD23D, 0x7CFF6B, 0x2BD9A0, 0x3DD8FF, 0x5C9DFF,
			0x7B5CFF, 0xC45CFF, 0xFF5CC8, 0x9AA3AF};

	private static int tab;
	private static String giftName = "";
	/** Entwurf des Stils (bis "Save"). */
	private static Plus.Style draft;
	/** Farbwaehler: 0 = zu, 1 = Name A, 2 = Name B. */
	private static int picker;
	private static float pHue, pSat, pVal;

	private final Screen parent;
	private int px, py, pw, ph;
	private MenuFrame frame;
	private float uiScale = 1f;
	private int vw, vh;
	/** Farbwaehler-Flaechen (fuer Klick/Ziehen): Feld und Farbton-Leiste. */
	private int sqX, sqY, sqW, sqH, hueX;
	private int dragging;
	private FlatEditBox hexBox;

	public PlusScreen(Screen parent) {
		super(Component.literal("JenoXx+"));
		this.parent = parent;
	}

	public static void open(Screen parent) {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new PlusScreen(parent != null ? parent : mc.gui.screen()));
		FriendClient.send("PERKS");
	}

	private String[] tabs() {
		int[] ids = tabIds();
		String[] t = new String[ids.length];
		for (int i = 0; i < t.length; i++) {
			t[i] = ids[i] == 3 && !Plus.owner() ? "Star" : TABS[ids[i]];
		}
		return t;
	}

	/** Welche Seiten es fuer diesen Spieler gibt. */
	private static int[] tabIds() {
		return Plus.owner() ? new int[]{0, 1, 2, 3, 4, CREATOR} : Plus.hasStars() ? new int[]{0, 1, 2, 3, CREATOR} : new int[]{0, 1, 2, CREATOR};
	}

	private static int tabAt() {
		int[] ids = tabIds();
		for (int i = 0; i < ids.length; i++) {
			if (ids[i] == tab) {
				return i;
			}
		}
		return -1;
	}

	private static Plus.Style draft() {
		if (draft == null) {
			draft = Plus.myStyle();
		}
		return draft;
	}

	// ---------- Aufbau ----------

	@Override
	protected void init() {
		uiScale = MenuFrame.scale();
		vw = (int) (width / uiScale);
		vh = (int) (height / uiScale);
		frame = MenuFrame.layout(vw, vh);
		px = frame.px;
		py = frame.py + 4;
		pw = frame.pw;
		ph = frame.ph - 8;
		if (picker != 0) {
			initPicker();
			return;
		}
		if (tabAt() < 0) {
			tab = 0;
		}
		int cx = px + PAD, cw = pw - 2 * PAD;
		int top = py + TOP;
		if (tab == 0) {
			initPlans(cx, cw, top);
		} else if (tab == 1) {
			initName(cx, cw, top);
		} else if (tab == 3 && Plus.owner()) {
			initRoles(cx, cw, top);
		} else if (tab == 4) {
			initOwner(cx, cw, top);
		} else if (tab == CREATOR) {
			initCreator(cx, cw, top);
		}
	}

	private static final int PAD = 20, TOP = 82;

	/** Genug Hoehe fuer die grossen Karten? (sonst enger, z. B. im kleinen Fenster) */
	private boolean big() {
		return ph >= 390;
	}

	private int planH() {
		return big() ? 112 : 72;
	}

	private void initPlans(int cx, int cw, int top) {
		int half = (cw - 8) / 2;
		int by = top + planH() - 30;
		GlassButton month = new GlassButton(cx + 10, by, half - 20, 20, giftName.isBlank() ? "Buy" : "Gift", 1,
				b -> minecraft.gui.setScreen(new BuyScreen(this, "plus_month", "JenoXx+ for 1 month", "All benefits for 31 days").gift(giftName)));
		GlassButton year = new GlassButton(cx + half + 18, by, half - 20, 20, giftName.isBlank() ? "Buy" : "Gift", 1,
				b -> minecraft.gui.setScreen(new BuyScreen(this, "plus_year", "JenoXx+ for 1 year", "All benefits for 366 days").gift(giftName)));
		month.active = year.active = (Plus.topUp() || Plus.credit() >= Plus.price("plus_month")) && FriendClient.connected();
		addRenderableWidget(month);
		addRenderableWidget(year);
		int cw2 = Math.min(108, cw - 66 - 136 - 80); // Guthaben, links neben Discord
		addRenderableWidget(new GlassButton(cx + cw - 136 - cw2, by + 38, cw2, 20, "Credit: " + Plus.euro(Plus.credit()), 0, b -> minecraft.gui.setScreen(new CreditScreen(this))));
		FlatEditBox gift = new FlatEditBox(font, cx + 66, by + 38, Math.min(160, cw - 66 - 136 - cw2 - 8), 20, Component.literal("Gift"));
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
		GlassButton dc = new GlassButton(cx + cw - 130, by + 38, 130, 20,
				!Plus.discord().isEmpty() ? "Discord: " + Plus.discord() : "Get Discord role", 0, b -> Plus.linkDiscord());
		dc.active = Plus.active() && Plus.discordReady() && FriendClient.connected();
		addRenderableWidget(dc);
	}

	/**
	 * Effekt-Knoepfe: jede Gruppe beginnt in einer neuen Zeile, ihr Name steht links in einer eigenen Spalte.
	 * Ergebnis: je Effekt {x, y, w}, danach je Gruppe {x, y, 0} fuer die Beschriftung.
	 */
	private int[][] fxLayout(int cx, int cw, int y0) {
		int[][] out = new int[Plus.FX.length + Plus.FX_GROUP_START.length][3];
		int left = cx + 54, x = left, y = y0 - rowH(), g = 0;
		for (int i = 0; i < Plus.FX.length; i++) {
			int w = Ui.width(font, Plus.FX_NAMES[i]) + 14;
			if (g < Plus.FX_GROUP_START.length && i == Plus.FX_GROUP_START[g]) {
				x = left;
				y += rowH();
				out[Plus.FX.length + g++] = new int[]{cx, y, 0};
			} else if (x + w > cx + cw) {
				x = left;
				y += rowH();
			}
			out[i] = new int[]{x, y, w};
			x += w + 4;
		}
		return out;
	}

	private int rowH() {
		return big() ? 24 : 16;
	}

	private void initName(int cx, int cw, int top) {
		Plus.Style d = draft();
		nameRowY = top + (big() ? 84 : 22);
		int[][] lay = fxLayout(cx, cw, fxTop(top));
		for (int i = 0; i < Plus.FX.length; i++) {
			String id = Plus.FX[i];
			boolean on = d.fx().contains(id);
			addRenderableWidget(new GlassButton(lay[i][0], lay[i][1], lay[i][2], rowH() - 4, Plus.FX_NAMES[i], on ? 1 : 0, b -> {
				List<String> fx = new ArrayList<>(draft().fx());
				if (fx.contains(id)) {
					fx.remove(id);
				} else if (fx.size() < Plus.MAX_FX) {
					fx.add(id);
				}
				draft = draft().withFx(fx);
				rebuildWidgets();
			}));
		}
		int ry = nameRowY;
		int sx = cx + 40 + Ui.segmentedWidth(font, NAME_MODES) + 8;
		if (d.nc() >= 1) {
			addRenderableWidget(new GlassButton(sx, ry, 18, 16, "", 0, b -> openPicker(1)));
		}
		if (d.nc() == 2) {
			addRenderableWidget(new GlassButton(sx + 22, ry, 18, 16, "", 0, b -> openPicker(2)));
			addRenderableWidget(new GlassButton(sx + 46, ry, 92, 16, "Moving: " + (d.na() ? "On" : "Off"), d.na() ? 1 : 0, b -> {
				Plus.Style s = draft();
				draft = s.withName(s.nc(), s.n1(), s.n2(), !s.na());
				rebuildWidgets();
			}));
		}
		addSave(cx, cw);
	}

	private int nameRowY;

	/** Wo die Effekte anfangen (unter Vorschau und Farbzeile). */
	private int fxTop(int top) {
		return top + (big() ? 128 : 54);
	}

	private void addSave(int cx, int cw) {
		GlassButton save = new GlassButton(cx + cw - 100, py + ph - 28, 100, 18, "Save", 1, b -> {
			Plus.saveStyle(draft());
			draft = null;
			rebuildWidgets();
		});
		save.active = Plus.active() && FriendClient.connected();
		addRenderableWidget(save);
		addRenderableWidget(new GlassButton(cx + cw - 180, py + ph - 28, 74, 18, "Reset", 0, b -> {
			draft = Plus.Style.NONE;
			rebuildWidgets();
		}));
	}

	private void initCreator(int cx, int cw, int top) {
		CreatorPage.layout(cx, top, cw, py + ph - 6);
		if (CreatorPage.usePage()) {
			field(CreatorPage.codeBox(), "creator code", CreatorPage.code, v -> CreatorPage.code = v);
			int[] r = CreatorPage.codeButton();
			GlassButton use = new GlassButton(r[0], r[1], r[2], r[3], "Use code", 1, b -> {
				CreatorPage.use();
				rebuildWidgets();
			});
			use.active = FriendClient.connected();
			addRenderableWidget(use);
		}
		if (Plus.owner() && CreatorPage.teamPage()) {
			field(CreatorPage.adminBox(0), "player name", CreatorPage.player, v -> CreatorPage.player = v);
			field(CreatorPage.adminBox(1), "new code", CreatorPage.newCode, v -> CreatorPage.newCode = v);
			int[] r = CreatorPage.adminButton();
			addRenderableWidget(new GlassButton(r[0], r[1], r[2], r[3], "Make creator", 1, b -> {
				CreatorPage.make();
				rebuildWidgets();
			}));
		}
		if (CreatorPage.wishPage()) {
			FlatEditBox box = new FlatEditBox(font, CreatorPage.wishBox()[0], CreatorPage.wishBox()[1], CreatorPage.wishBox()[2], CreatorPage.wishBox()[3], Component.literal("Your icon"));
			box.setMaxLength(160);
			box.setHint(Component.literal("for example: a blue wolf with headphones"));
			box.setValue(CreatorPage.wish);
			box.setResponder(v -> CreatorPage.wish = v);
			box.setEditable(!CreatorPage.wishLocked());
			addRenderableWidget(box);
			int[] r = CreatorPage.wishButton();
			GlassButton send = new GlassButton(r[0], r[1], r[2], r[3], Creators.wish != null && Creators.wish.state().equals("open") ? "Change wish" : "Send wish", 1, b -> {
				CreatorPage.sendWish();
				rebuildWidgets();
			});
			send.active = FriendClient.connected() && !CreatorPage.wishLocked();
			addRenderableWidget(send);
		}
		creatorState = creatorState();
	}

	/** Womit die Creator-Seite aufgebaut wurde; aendert sich das, wird sie neu aufgebaut. */
	private String creatorState = "";

	private static String creatorState() {
		return String.valueOf(Creators.own != null) + Plus.owner() + (CreatorPage.wishPage() && Creators.wish != null ? Creators.wish.state() : "");
	}

	private void field(int[] r, String hint, String value, java.util.function.Consumer<String> to) {
		FlatEditBox box = new FlatEditBox(font, r[0], r[1], r[2], r[3], Component.literal(hint));
		box.setMaxLength(16);
		box.setHint(Component.literal(hint));
		box.setValue(value);
		box.setResponder(v -> to.accept(v.replaceAll("[^A-Za-z0-9_]", "")));
		addRenderableWidget(box);
	}

	private void initOwner(int cx, int cw, int top) {
		GiftPage.layout(cx, top, cw, py + ph - 6);
		int[] r = GiftPage.nameBox();
		FlatEditBox name = new FlatEditBox(font, r[0], r[1], r[2], r[3], Component.literal("Player"));
		name.setMaxLength(16);
		name.setHint(Component.literal("player name"));
		name.setValue(GiftPage.name);
		name.setResponder(GiftPage::named);
		addRenderableWidget(name);
		boolean time = GiftPage.timePage();
		r = time ? GiftPage.own(0) : GiftPage.searchBox();
		FlatEditBox box = new FlatEditBox(font, r[0], r[1], r[2], r[3], Component.literal(time ? "Amount" : "Search"));
		if (time) {
			box.setMaxLength(6);
			box.setValue(GiftPage.amount);
			box.setResponder(v -> GiftPage.amount = v.replaceAll("[^0-9.,]", ""));
		} else {
			box.icon("search");
			box.setMaxLength(30);
			box.setHint(Component.literal("Search all gifts"));
			box.setValue(GiftPage.search);
			box.setResponder(v -> GiftPage.search = v);
		}
		addRenderableWidget(box);
	}

	// ---------- Farbwaehler ----------

	private static int pickedColor() {
		Plus.Style d = draft();
		return picker == 1 ? d.n1() : d.n2();
	}

	private static void setPicked(int rgb) {
		Plus.Style d = draft();
		rgb &= 0xFFFFFF;
		switch (picker) {
			case 1 -> draft = d.withName(d.nc(), rgb, d.n2(), d.na());
			case 2 -> draft = d.withName(d.nc(), d.n1(), rgb, d.na());
			default -> { }
		}
	}

	private void openPicker(int which) {
		picker = which;
		float[] hsv = toHsv(pickedColor());
		pHue = hsv[0];
		pSat = hsv[1];
		pVal = hsv[2];
		rebuildWidgets();
	}

	private int mw() {
		return 252;
	}

	private int mh() {
		return 176;
	}

	private void initPicker() {
		int mx = (vw - mw()) / 2, my = (vh - mh()) / 2;
		sqX = mx + 12;
		sqY = my + 30;
		sqW = 150;
		sqH = 90;
		hueX = sqX + sqW + 6;
		FlatEditBox hex = new FlatEditBox(font, hueX + 18, sqY + 52, 56, 16, Component.literal("Hex"));
		hex.setMaxLength(7);
		hex.setValue(String.format("#%06X", pickedColor()));
		hex.setResponder(v -> {
			String s = v.trim().replace("#", "");
			if (s.matches("[0-9a-fA-F]{6}")) {
				int rgb = Integer.parseInt(s, 16);
				if (rgb != pickedColor()) {
					setPicked(rgb);
					float[] hsv = toHsv(rgb);
					pHue = hsv[0];
					pSat = hsv[1];
					pVal = hsv[2];
				}
			}
		});
		addRenderableWidget(hex);
		hexBox = hex;
		addRenderableWidget(new GlassButton(mx + mw() - 82, my + mh() - 28, 70, 20, "Done", 1, b -> {
			picker = 0;
			rebuildWidgets();
		}));
	}

	private boolean pickerInput(double mx, double my, boolean start) {
		if (start) {
			dragging = 0;
			if (Ui.in(mx, my, sqX, sqY, sqW, sqH)) {
				dragging = 1;
			} else if (Ui.in(mx, my, hueX, sqY, 12, sqH)) {
				dragging = 2;
			} else {
				int x0 = (vw - mw()) / 2 + 12, y0 = sqY + sqH + 8;
				for (int i = 0; i < PRESETS.length; i++) {
					if (Ui.in(mx, my, x0 + i * 19, y0, 16, 16)) {
						setPicked(PRESETS[i]);
						float[] hsv = toHsv(PRESETS[i]);
						pHue = hsv[0];
						pSat = hsv[1];
						pVal = hsv[2];
						rebuildWidgets();
						return true;
					}
				}
				return false;
			}
		}
		if (dragging == 1) {
			pSat = clamp01((float) ((mx - sqX) / (sqW - 1)));
			pVal = 1 - clamp01((float) ((my - sqY) / (sqH - 1)));
		} else if (dragging == 2) {
			pHue = clamp01((float) ((my - sqY) / (sqH - 1)));
		} else {
			return false;
		}
		setPicked(NameStyle.hsv(pHue, pSat, pVal));
		if (hexBox != null) {
			hexBox.setValue(String.format("#%06X", pickedColor()));
		}
		return true;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		mx /= uiScale;
		my /= uiScale;
		if (picker != 0) {
			if (button == 0 && pickerInput(mx, my, true)) {
				return true;
			}
			return super.mouseClicked(In.mb(mx, my, button), In.dbl);
		}
		int nav = button == 0 ? frame.sidebarHit(mx, my) : 0;
		if (nav != 0) {
			if (nav != MenuFrame.NAV_PLUS) {
				draft = null;
				MenuFrame.navigate(nav, parent);
			}
			return true;
		}
		String[] t = tabs();
		int tw = Ui.segmentedWidth(font, t);
		int seg = Ui.segmentAt(font, px + PAD, py + 48, tw, 20, t, mx, my);
		if (seg >= 0 && tabIds()[seg] != tab) {
			tab = tabIds()[seg];
			if (tab == 3 && Plus.owner()) {
				Plus.admin("ROLES");
			}
			if (tab == 4) {
				GiftPage.open();
			}
			if (tab == CREATOR) {
				CreatorPage.open();
			}
			rebuildWidgets();
			return true;
		}
		int cx = px + PAD, top = py + TOP;
		if (tab == 3 && button == 0 && !Plus.owner()) {
			List<Roles.Role> own = myStars();
			for (int i = 0; i < own.size(); i++) {
				int[] r = myStarTile(cx, pw - 2 * PAD, top, own.size(), i);
				if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
					String id = own.get(i).id();
					Plus.pickStar(id.equals("plus") || id.equals("white") ? id : "role");
					MenuFrame.click();
					return true;
				}
			}
		}
		if (tab == 3 && button == 0 && Plus.owner() && rolesClick(mx, my, cx, pw - 2 * PAD, top)) {
			return true;
		}
		if (tab == CREATOR && button == 0 && CreatorPage.click(font, mx, my)) {
			MenuFrame.click();
			rebuildWidgets();
			return true;
		}
		if (tab == 4 && button == 0 && GiftPage.click(font, mx, my)) {
			rebuildWidgets();
			return true;
		}
		if (tab == 2 && button == 0) {
			for (int i = 0; i < MUSIC_ROWS.length; i++) {
				if (Ui.in(mx, my, cx, musicRow(top, i), pw - 2 * PAD, 28)) {
					MUSIC_ROWS[i].set(MUSIC_ROWS[i].bool() ? 0 : 1);
					Settings.save();
					MenuFrame.click();
					return true;
				}
			}
		}
		if (tab == 1) {
			int m = Ui.segmentAt(font, cx + 40, nameRowY, Ui.segmentedWidth(font, NAME_MODES), 16, NAME_MODES, mx, my);
			if (m >= 0) {
				Plus.Style d = draft();
				draft = d.withName(m, d.n1(), d.n2(), d.na());
				rebuildWidgets();
				return true;
			}
		}
		return super.mouseClicked(In.mb(mx, my, button), In.dbl);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		mx /= uiScale;
		my /= uiScale;
		if (picker != 0 && dragging != 0 && pickerInput(mx, my, false)) {
			return true;
		}
		return super.mouseDragged(In.mb(mx, my, button), dx, dy);
	}

	// ---------- Zeichnen ----------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// Neuere Versionen zeichnen den Hintergrund ausserhalb von render(): dann hier selbst skalieren
		if (!inScaled) {
			backdrop(g, mouseX, mouseY, partialTick);
			g.pose().pushMatrix();
			g.pose().scale(uiScale, uiScale);
			drawPage(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale));
			g.pose().popMatrix();
			return;
		}
		g.pose().pushMatrix();
		g.pose().scale(1f / uiScale, 1f / uiScale);
		backdrop(g, Math.round(mouseX * uiScale), Math.round(mouseY * uiScale), partialTick);
		g.pose().popMatrix();
		drawPage(g, mouseX, mouseY);
	}

	private boolean inScaled;

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		g.pose().pushMatrix();
		g.pose().scale(uiScale, uiScale);
		inScaled = true;
		super.extractRenderState(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale), partialTick);
		inScaled = false;
		g.pose().popMatrix();
	}

	private void backdrop(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level != null) {
			if (!Liquid.on()) {
				extractBlurredBackground(g);
			}
			Ui.iosBackdrop(g, width, height);
		} else {
			super.extractBackground(g, mouseX, mouseY, partialTick);
		}
	}

	private void drawPage(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		frame.drawPanel(g);
		frame.drawSidebar(g, font, MenuFrame.NAV_PLUS, -1, picker != 0 ? -1 : mouseX, picker != 0 ? -1 : mouseY);
		String state;
		if (!FriendClient.connected()) {
			state = "Connect to the JenoXx friends server to use JenoXx+.";
		} else if (Plus.owner()) {
			state = "You are the owner - everything is unlocked.";
		} else if (Plus.active()) {
			state = Plus.until() < 0 ? "You have JenoXx+ forever." : "You have JenoXx+ until " + date(Plus.until()) + ".";
		} else {
			state = "Support JenoXx Client and get the extras below.";
		}
		if (Plus.role() != null && !Plus.owner()) {
			state = "Your role: " + Plus.role().name() + ". " + state;
		}
		frame.title(g, font, "JenoXx+", state, frame.cx, Plus.active() ? Ui.pick(0xFFFFD27A, 0xFF9A6A00) : Ui.DIM);
		String[] t = tabs();
		Ui.segmented(g, font, px + PAD, py + 48, Ui.segmentedWidth(font, t), 20, t, tabAt(), mouseX, mouseY);
		int cx = px + PAD, cw = pw - 2 * PAD, top = py + TOP;
		if (tab == 0) {
			renderPlans(g, cx, cw, top);
		} else if (tab == 1) {
			renderName(g, cx, cw, top, mouseX, mouseY);
		} else if (tab == 2) {
			renderMusic(g, cx, cw, top, mouseX, mouseY);
		} else if (tab == 3 && !Plus.owner()) {
			renderStars(g, cx, cw, top, mouseX, mouseY);
		} else if (tab == 3) {
			renderRoles(g, cx, cw, top, mouseX, mouseY);
		} else if (tab == CREATOR) {
			if (picker == 0 && !creatorState.equals(creatorState())) {
				minecraft.execute(this::rebuildWidgets);
			}
			CreatorPage.render(g, font, mouseX, mouseY);
		} else {
			GiftPage.render(g, font, mouseX, mouseY);
		}
		if (picker != 0) {
			renderPicker(g);
		}
	}

	// ---------- Musik ----------

	private static final Setting[] MUSIC_ROWS = {Settings.PLUS_MUSIC, Settings.PLUS_MUSIC_COVER, Settings.PLUS_MUSIC_OWN, Settings.PLUS_MUSIC_OTHERS};
	private static final String[] MUSIC_TEXT = {"Show what I listen to", "Album cover on the signs", "My own sign in 3rd person", "Signs of other players"};
	private static final String[] MUSIC_SUB = {"Song and artist above your name, for all JenoXx players near you. Needs JenoXx+.",
			"The picture is looked up by song and artist.", "You see your own sign when you look at yourself.", "Turn this off if you do not want to see any signs."};

	private int musicRow(int top, int i) {
		return top + 108 + i * 32;
	}

	/** Vorschau des Schilds ueber dem eigenen Namen, darunter die Schalter. */
	private void renderMusic(GuiGraphicsExtractor g, int cx, int cw, int top, int mouseX, int mouseY) {
		Ui.iosTile(g, cx, top, cw, 98, 16, 0f, 0.1f);
		MediaBridge.want();
		MediaBridge.Info i = MediaBridge.latest();
		boolean live = i != null && i.title() != null && !i.title().isBlank();
		String title = live ? i.title() : "Your song", artist = live ? (i.artist() == null ? "" : i.artist()) : "Artist";
		String me = minecraft.getUser().getName();
		float bg = Math.max(0.35f, PlusLabels.background(minecraft));
		Gfx.push(g);
		Gfx.translate(g, cx + cw / 2f, top + 12);
		Gfx.scale(g, 1.9f);
		PlusLabels.sign(g, font, title, artist, bg);
		Gfx.pop(g);
		Gfx.push(g);
		Gfx.translate(g, cx + cw / 2f, top + 60);
		Gfx.scale(g, 1.9f);
		Component name = NameStyle.build(me, draft()), icon = NameStyle.icon(Plus.role(), true);
		int w = font.width(icon) + 3 + font.width(name);
		g.fill(-w / 2 - 2, 0, w / 2 + 2, 11, Math.round(bg * 255) << 24);
		g.text(font, icon, -w / 2, 2, 0xFFFFFFFF, false);
		g.text(font, name, -w / 2 + font.width(icon) + 3, 2, 0xFFFFFFFF, false);
		Gfx.pop(g);
		if (!live) {
			Ui.textScaled(g, font, "Play a song in Spotify or your browser to see it here.", Ui.REG, cx + 10, top + 86, Ui.MUTE, 0.72f);
		}
		for (int k = 0; k < MUSIC_ROWS.length; k++) {
			int y = musicRow(top, k);
			if (y + 28 > py + ph - 8) {
				break;
			}
			boolean hov = picker == 0 && Ui.in(mouseX, mouseY, cx, y, cw, 28);
			Ui.iosTile(g, cx, y, cw, 28, 12, hov ? 1f : 0f, 0f);
			Ui.text(g, font, MUSIC_TEXT[k], Ui.BOLD, cx + 12, y + 5, Ui.TEXT);
			Ui.textScaled(g, font, Ui.fit(font, MUSIC_SUB[k], (int) ((cw - 60) / 0.74f)), Ui.REG, cx + 12, y + 17, Ui.MUTE, 0.74f);
			Ui.toggle(g, cx + cw - 38, y + 7, 26, 14, MUSIC_ROWS[k].bool(), hov);
		}
	}

	private void renderPlans(GuiGraphicsExtractor g, int cx, int cw, int top) {
		int half = (cw - 8) / 2, h = planH();
		card(g, cx, top, half, h, "1 month", Plus.euro(Plus.price("plus_month")), "31 days of JenoXx+", false);
		int saving = Math.round(100 - Plus.price("plus_year") * 100f / (Plus.price("plus_month") * 12));
		card(g, cx + half + 8, top, half, h, "1 year", Plus.euro(Plus.price("plus_year")), "Save " + saving + "% compared to monthly", true);
		int y0 = top + h + 8;
		Ui.text(g, font, "Gift it to", cx + 4, y0 + 6, Ui.DIM);
		Ui.textScaled(g, font, Ui.fit(font, Plus.shopReady() ? "You pay safely in the browser. It unlocks within seconds after paying."
				: Plus.viaKofi() ? "You pay with your credit. It unlocks right away." : "Buying opens soon - payments are being set up.", (int) (cw / 0.8f)), Ui.REG, cx + 4, y0 + 27, Plus.topUp() ? Ui.MUTE : 0xFFFFB84D, 0.8f);
		int colW = (cw - 6) / 2, start = y0 + 42;
		int step = Math.min(38, (py + ph - 8 - start) / ((PERKS.length + 1) / 2));
		for (int i = 0; i < PERKS.length; i++) {
			int x = cx + (i % 2) * (colW + 6), y = start + (i / 2) * step;
			if (step >= 22) {
				Ui.iosTile(g, x, y, colW, step - 6, 12, 0f, 0f);
			}
			int ty = y + (step >= 22 ? (step - 6 - 8) / 2 : 0);
			Ui.text(g, font, "✓", x + 12, ty, Ui.GREEN);
			Ui.text(g, font, Ui.fit(font, PERKS[i], colW - 40), x + 28, ty, Ui.TEXT);
		}
	}

	/** Vorschau: Stern + Name gross in einer dunklen Leiste. */
	private void preview(GuiGraphicsExtractor g, int cxMid, int y, float scale) {
		preview(g, cxMid, y, scale, draft());
	}

	private void preview(GuiGraphicsExtractor g, int cxMid, int y, float scale, Plus.Style d) {
		String me = minecraft.getUser().getName();
		Component icon = NameStyle.icon(Plus.role(), true);
		Component name = NameStyle.build(me, d);
		int w = font.width(icon) + 4 + font.width(name);
		int bw = Math.round(w * scale) + 28;
		Ui.fill(g, cxMid - bw / 2, y, bw, Math.round(14 * scale) + 4, 4, 0x70000000);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cxMid - w * scale / 2f, y + 3 + scale);
		pose.scale(scale, scale);
		Txt.drawString(g, font, icon, 0, 1, 0xFFFFFFFF, false);
		Txt.drawString(g, font, name, font.width(icon) + 4, 1, 0xFFFFFFFF, false);
		pose.popMatrix();
	}

	private void renderName(GuiGraphicsExtractor g, int cx, int cw, int top, int mouseX, int mouseY) {
		Plus.Style d = draft();
		int[][] lay = fxLayout(cx, cw, fxTop(top));
		Plus.Style shown = d;
		for (int i = 0; i < Plus.FX.length; i++) { // Maus auf einem Effekt: gleich oben zeigen
			if (!d.fx().contains(Plus.FX[i]) && Ui.in(mouseX, mouseY, lay[i][0], lay[i][1], lay[i][2], rowH() - 4)) {
				List<String> fx = new ArrayList<>(d.fx());
				fx.add(Plus.FX[i]);
				shown = d.withFx(fx);
			}
		}
		if (big()) {
			Ui.iosTile(g, cx, top, cw, 74, 16, 0f, 0.1f);
			preview(g, cx + cw / 2, top + 18, 2.4f, shown);
		} else {
			preview(g, cx + cw / 2, top - 4, 1.25f, shown);
		}
		Ui.text(g, font, "Colour", cx, nameRowY + 4, Ui.DIM);
		Ui.segmented(g, font, cx + 40, nameRowY, Ui.segmentedWidth(font, NAME_MODES), 16, NAME_MODES, d.nc(), mouseX, mouseY);
		int sx = cx + 40 + Ui.segmentedWidth(font, NAME_MODES) + 8;
		Ui.text(g, font, "Effects " + d.fx().size() + "/" + Plus.MAX_FX + (Plus.active() ? "" : " - try them, saving needs JenoXx+"),
				cx, fxTop(top) - (big() ? 16 : 11), Plus.active() ? Ui.DIM : 0xFFFFB84D);
		for (int gi = 0; gi < Plus.FX_GROUP_START.length; gi++) {
			int[] at = lay[Plus.FX.length + gi];
			Ui.text(g, font, Plus.FX_GROUP_NAMES[gi], at[0], at[1] + (rowH() - 4 - 8) / 2, Ui.MUTE);
		}
		if (d.nc() >= 1) {
			swatch(g, sx, nameRowY, d.n1());
		}
		if (d.nc() == 2) {
			swatch(g, sx + 22, nameRowY, d.n2());
		}
	}

	// ---------- Rollen (nur Besitzer) ----------

	private static int rolePick;
	private static int roleScroll;

	private int roleTileH() {
		return big() ? 92 : 50;
	}

	/** Alle Sterne, die der Spieler tragen darf: Rolle, JenoXx+ (schwarz), normal (weiss). */
	private static List<Roles.Role> myStars() {
		List<Roles.Role> l = new ArrayList<>();
		if (Plus.realRole() != null) {
			l.add(Plus.realRole());
		}
		if (Plus.active()) {
			l.add(Roles.of("plus"));
		}
		l.add(Roles.of("white"));
		return l;
	}

	private int[] myStarTile(int cx, int cw, int top, int n, int i) {
		int w = Math.min(150, (cw - 10 * (n - 1)) / n);
		return new int[]{cx + i * (w + 10), top + 24, w, 112};
	}

	/** "Star": zwischen dem besonderen und dem normalen Stern wechseln. */
	private void renderStars(GuiGraphicsExtractor g, int cx, int cw, int top, int mouseX, int mouseY) {
		List<Roles.Role> own = myStars();
		String shown = Plus.role() != null ? Plus.role().id() : Plus.active() ? "plus" : "white", who = minecraft.getUser().getName();
		Ui.text(g, font, "Choose the star in front of your name. Everyone with JenoXx sees it.", cx, top + 4, Ui.DIM);
		for (int i = 0; i < own.size(); i++) {
			Roles.Role role = own.get(i);
			int[] r = myStarTile(cx, cw, top, own.size(), i);
			boolean on = role.id().equals(shown), hov = Ui.in(mouseX, mouseY, r[0], r[1], r[2], r[3]);
			Ui.iosTile(g, r[0], r[1], r[2], r[3], 16, hov ? 1f : 0f, on ? 0.5f : 0f);
			if (on) {
				Ui.ring(g, r[0], r[1], r[2], r[3], 16, 0xFF000000 | role.rgb());
			}
			int mid = r[0] + r[2] / 2;
			if (Ui.light()) {
				Ui.fill(g, mid - 25, r[1] + 10, 50, 44, 12, 0xFF3A3F4A);
			}
			star(g, role, mid, r[1] + 14, 36);
			Ui.center(g, font, role.id().equals("white") ? "Normal" : role.name(), mid, r[1] + 62, Ui.TEXT);
			Component icon = NameStyle.icon(role, true); // so steht es ueber dem Kopf
			float k = Math.min(0.9f, (r[2] - 20) / (float) (font.width(icon) + 11 + font.width(who)));
			int tw = Math.round((font.width(icon) + 3 + font.width(who)) * k);
			Ui.fill(g, mid - tw / 2 - 4, r[1] + 78, tw + 8, 13, 5, 0x90000000);
			Gfx.push(g);
			Gfx.translate(g, mid - tw / 2f, r[1] + 81);
			Gfx.scale(g, k);
			Txt.drawString(g, font, icon, 0, 0, 0xFFFFFFFF, false);
			Txt.drawString(g, font, who, font.width(icon) + 3, 0, 0xFFFFFFFF, false);
			Gfx.pop(g);
			Ui.center(g, font, on ? "You wear this" : "Click to wear", mid, r[1] + 97, on ? Ui.TEXT : Ui.MUTE);
		}
	}

	/** Kachel i der Rollen: 0 = Owner (fest), danach die vergebbaren. */
	private int[] roleTile(int cx, int cw, int top, int i) {
		int n = Roles.GIVE.size() + 1, w = (cw - 6 * (n - 1)) / n;
		return new int[]{cx + i * (w + 6), top + 28, w, roleTileH()};
	}

	private int roleListY(int top) {
		return starRowY(top) + 22 + 24;
	}

	/** Zeile "Your star": der Besitzer sucht sich seinen eigenen Stern aus. */
	private int starRowY(int top) {
		return top + 28 + roleTileH() + 8;
	}

	private int[] starRect(int cx, int top, int i) {
		return new int[]{cx + 62 + i * 26, starRowY(top), 22, 22};
	}

	/** Sichtbare Zeilen der Liste (zwei Spieler je Zeile). */
	private int roleRows(int top) {
		return Math.max(1, (py + ph - 6 - roleListY(top)) / 28);
	}

	private int[] memberRect(int cx, int cw, int top, int i) {
		int w = (cw - 6) / 2, k = i - roleScroll * 2;
		return new int[]{cx + (i % 2) * (w + 6), roleListY(top) + (k / 2) * 28, w, 24};
	}

	private void initRoles(int cx, int cw, int top) {
		FlatEditBox name = new FlatEditBox(font, cx + 44, top, 136, 20, Component.literal("Player"));
		name.setMaxLength(16);
		name.setHint(Component.literal("player name"));
		name.setValue(GiftPage.name);
		name.setResponder(GiftPage::named);
		addRenderableWidget(name);
		addRenderableWidget(new GlassButton(cx + 188, top, 84, 20, "Give role", 1, b -> Plus.admin("ROLE", GiftPage.name, Roles.GIVE.get(rolePick).id())));
		addRenderableWidget(new GlassButton(cx + 278, top, 84, 20, "Remove role", 3, b -> Plus.admin("ROLE", GiftPage.name, "none")));
	}

	private boolean rolesClick(double mx, double my, int cx, int cw, int top) {
		for (int i = 0; i < Roles.GIVE.size(); i++) {
			int[] r = roleTile(cx, cw, top, i + 1);
			if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
				rolePick = i;
				MenuFrame.click();
				return true;
			}
		}
		for (int i = 0; i < Roles.STARS.size(); i++) {
			int[] r = starRect(cx, top, i);
			if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
				Plus.admin("ROLE", minecraft.getUser().getName(), Roles.STARS.get(i).id());
				MenuFrame.click();
				return true;
			}
		}
		List<Roles.Member> all = Roles.members();
		for (int i = roleScroll * 2; i < Math.min(all.size(), (roleScroll + roleRows(top)) * 2); i++) {
			int[] r = memberRect(cx, cw, top, i);
			if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
				if (mx >= r[0] + r[2] - 24) {
					Plus.admin("ROLE", all.get(i).name(), "none");
				} else {
					GiftPage.named(all.get(i).name());
					rolePick = Roles.GIVE.indexOf(all.get(i).role());
					rebuildWidgets();
				}
				MenuFrame.click();
				return true;
			}
		}
		return false;
	}

	/** Stern in Gross, Kantenlaenge size, Mitte bei cx. */
	private void star(GuiGraphicsExtractor g, Roles.Role role, float cx, float y, float size) {
		Gfx.push(g);
		Gfx.translate(g, cx - size / 2, y);
		Gfx.scale(g, size / 9f);
		Txt.drawString(g, font, NameStyle.icon(role, true), 0, 1, 0xFFFFFFFF, false);
		Gfx.pop(g);
	}

	private void renderRoles(GuiGraphicsExtractor g, int cx, int cw, int top, int mouseX, int mouseY) {
		Ui.text(g, font, "Player", cx, top + 6, Ui.DIM);
		String shown = GiftPage.name.isEmpty() ? "Name" : GiftPage.name;
		for (int i = 0; i <= Roles.GIVE.size(); i++) {
			Roles.Role role = i == 0 ? Roles.OWNER : Roles.GIVE.get(i - 1);
			int[] r = roleTile(cx, cw, top, i);
			int mid = r[0] + r[2] / 2;
			boolean sel = i - 1 == rolePick, hov = i > 0 && Ui.in(mouseX, mouseY, r[0], r[1], r[2], r[3]);
			Ui.iosTile(g, r[0], r[1], r[2], r[3], 14, hov ? 1f : 0f, sel ? 0.6f : 0f);
			if (sel) {
				Ui.ring(g, r[0], r[1], r[2], r[3], 14, 0xFF000000 | role.rgb());
			}
			star(g, role, mid, r[1] + (big() ? 10 : 6), big() ? 30 : 18);
			Ui.center(g, font, Ui.fit(font, role.name(), r[2] - 6), mid, r[1] + (big() ? 45 : 28), Ui.TEXT);
			String sub = role.text();
			float k = Math.min(0.74f, (r[2] - 8) / (float) Math.max(1, Ui.width(font, sub)));
			Ui.textScaled(g, font, sub, Ui.REG, mid - Ui.width(font, sub) * k / 2, r[1] + (big() ? 57 : 39), Ui.MUTE, k);
			if (big()) {
				// so sieht der Name im Spiel aus
				String who = i == 0 ? minecraft.getUser().getName() : shown;
				Component icon = NameStyle.icon(role, true);
				int w = font.width(icon) + 3 + font.width(who);
				float q = Math.min(1f, (r[2] - 12) / (float) (w + 4));
				Gfx.push(g);
				Gfx.translate(g, mid - w * q / 2, r[1] + 73);
				Gfx.scale(g, q);
				g.fill(-2, -1, w + 2, 10, 0x70000000);
				Txt.drawString(g, font, icon, 0, 1, 0xFFFFFFFF, false);
				Txt.drawString(g, font, who, font.width(icon) + 3, 1, 0xFFFFFFFF, false);
				Gfx.pop(g);
			}
		}
		Roles.Role mine = Plus.role() == null ? Roles.OWNER : Plus.role(), over = null;
		Ui.text(g, font, "Your star", Ui.BOLD, cx, starRowY(top) + 7, Ui.TEXT);
		for (int i = 0; i < Roles.STARS.size(); i++) {
			Roles.Role role = Roles.STARS.get(i);
			int[] r = starRect(cx, top, i);
			boolean hov = Ui.in(mouseX, mouseY, r[0], r[1], r[2], r[3]);
			over = hov ? role : over;
			Ui.iosTile(g, r[0], r[1], r[2], r[3], 8, hov ? 1f : 0f, role == mine ? 0.6f : 0f);
			if (role == mine) {
				Ui.ring(g, r[0], r[1], r[2], r[3], 8, 0xFF000000 | role.rgb());
			}
			if (Ui.light() && role.id().equals("white")) { // weiss auf hellem Glas sieht man sonst nicht
				Ui.fill(g, r[0] + 2, r[1] + 2, 18, 18, 7, 0xFF3A3F4A);
			}
			star(g, role, r[0] + 11, r[1] + 4, 14);
		}
		int after = starRect(cx, top, Roles.STARS.size())[0] + 4;
		Ui.text(g, font, Ui.fit(font, over != null ? over.name() : mine.name() + " - click a star to wear it", cx + cw - after), after, starRowY(top) + 7, Ui.MUTE);
		List<Roles.Member> all = Roles.members();
		int rows = roleRows(top), max = Math.max(0, (all.size() + 1) / 2 - rows);
		roleScroll = Math.max(0, Math.min(max, roleScroll));
		Ui.text(g, font, "Players with a role: " + all.size(), Ui.BOLD, cx, roleListY(top) - 14, Ui.TEXT);
		if (all.isEmpty()) {
			Ui.text(g, font, Ui.fit(font, "Nobody yet. Roles only change the star - they give no extra rights.", cw), cx, roleListY(top) + 4, Ui.MUTE);
		}
		for (int i = roleScroll * 2; i < Math.min(all.size(), (roleScroll + rows) * 2); i++) {
			Roles.Member m = all.get(i);
			int[] r = memberRect(cx, cw, top, i);
			boolean hov = Ui.in(mouseX, mouseY, r[0], r[1], r[2], r[3]), x = hov && mouseX >= r[0] + r[2] - 24;
			Ui.iosTile(g, r[0], r[1], r[2], r[3], 11, hov ? 1f : 0f, 0f);
			star(g, m.role(), r[0] + 14, r[1] + 6, 12);
			Ui.text(g, font, m.name(), Ui.BOLD, r[0] + 26, r[1] + 8, Ui.TEXT);
			int nx = r[0] + 32 + Ui.width(font, m.name(), Ui.BOLD);
			Ui.text(g, font, Ui.fit(font, m.role().name(), r[0] + r[2] - 28 - nx), nx, r[1] + 8, Ui.MUTE);
			Ui.icon(g, "close", r[0] + r[2] - 17, r[1] + 8, 8, x ? Ui.RED : Ui.MUTE);
		}
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (picker == 0 && tab == 3) {
			roleScroll = Math.max(0, roleScroll - (int) Math.signum(dy));
			return true;
		}
		if (picker == 0 && tab == CREATOR) {
			CreatorPage.wheel(dy);
			return true;
		}
		if (picker == 0 && tab == 4) {
			GiftPage.wheel(dy);
			return true;
		}
		return super.mouseScrolled(mx, my, dx, dy);
	}

	private void renderPicker(GuiGraphicsExtractor g) {
		int mx = (vw - mw()) / 2, my = (vh - mh()) / 2;
		g.fill(-4, -4, vw + 4, vh + 4, 0x88000000);
		Ui.popup(g, mx, my, mw(), mh(), 16);
		Ui.text(g, font, "Name colour " + (picker == 1 ? "A" : "B"),
				Ui.BOLD, mx + 12, my + 11, Ui.TEXT);
		// Feld: links -> rechts Saettigung, oben -> unten Helligkeit
		for (int x = 0; x < sqW; x++) {
			int topC = 0xFF000000 | NameStyle.hsv(pHue, x / (float) (sqW - 1), 1f);
			g.fillGradient(sqX + x, sqY, sqX + x + 1, sqY + sqH, topC, 0xFF000000);
		}
		int kx = sqX + Math.round(pSat * (sqW - 1)), ky = sqY + Math.round((1 - pVal) * (sqH - 1));
		Draw.outline(g, kx - 3, ky - 3, kx + 4, ky + 4, 0xFFFFFFFF);
		// Farbton-Leiste
		for (int y = 0; y < sqH; y++) {
			g.fill(hueX, sqY + y, hueX + 12, sqY + y + 1, 0xFF000000 | NameStyle.hsv(y / (float) (sqH - 1), 1f, 1f));
		}
		int hy = sqY + Math.round(pHue * (sqH - 1));
		g.fill(hueX - 2, hy - 1, hueX + 14, hy + 1, 0xFFFFFFFF);
		// aktuelle Farbe + Vorschau
		int cur = pickedColor();
		Ui.fill(g, hueX + 18, sqY, 56, 44, 6, 0xFF000000 | cur);
		Ui.text(g, font, "Hex", hueX + 18, sqY + 72, Ui.MUTE);
		// Vorlagen
		int x0 = mx + 12, y0 = sqY + sqH + 8;
		for (int i = 0; i < PRESETS.length; i++) {
			Ui.fill(g, x0 + i * 19, y0, 16, 16, 4, 0xFF000000 | PRESETS[i]);
			if ((PRESETS[i] & 0xFFFFFF) == (cur & 0xFFFFFF)) {
				Ui.ring(g, x0 + i * 19 - 1, y0 - 1, 18, 18, 5, Ui.TEXT);
			}
		}
		preview(g, mx + 90, my + mh() - 28, 1f);
	}

	private void swatch(GuiGraphicsExtractor g, int x, int y, int rgb) {
		Ui.fill(g, x + 3, y + 3, 12, 10, 2, 0xFF000000 | rgb);
	}

	private void card(GuiGraphicsExtractor g, int x, int y, int w, int h, String title, String price, String sub, boolean best) {
		Ui.iosTile(g, x, y, w, h, 16, 0f, best ? 1f : 0f);
		float k = big() ? 2.4f : 1.4f;
		Ui.text(g, font, title, Ui.BOLD, x + 14, y + (big() ? 12 : 7), Ui.DIM);
		Ui.textScaled(g, font, price, Ui.BOLD, x + 14, y + (big() ? 27 : 18), Ui.TEXT, k);
		Ui.textScaled(g, font, Ui.fit(font, sub, (int) ((w - 28) / 0.8f)), Ui.REG, x + 14, y + (big() ? 56 : 32), Ui.MUTE, 0.8f);
	}

	// ---------- Helfer ----------

	private static float clamp01(float f) {
		return Math.max(0f, Math.min(1f, f));
	}

	/** RGB -> {Farbton, Saettigung, Helligkeit}, alle 0..1. */
	private static float[] toHsv(int rgb) {
		float r = ((rgb >> 16) & 0xFF) / 255f, g = ((rgb >> 8) & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
		float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
		float h = 0;
		if (d > 0) {
			if (max == r) {
				h = ((g - b) / d) % 6;
			} else if (max == g) {
				h = (b - r) / d + 2;
			} else {
				h = (r - g) / d + 4;
			}
			h /= 6;
			if (h < 0) {
				h += 1;
			}
		}
		return new float[]{h, max == 0 ? 0 : d / max, max};
	}

	private static String date(long ms) {
		return new java.text.SimpleDateFormat("dd.MM.yyyy").format(new java.util.Date(ms));
	}

	@Override
	public void onClose() {
		draft = null;
		picker = 0;
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
