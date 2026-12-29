package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * JenoXx+ Seite im Menue (eigener Eintrag in der Leiste): kaufen oder verschenken, Vorteile, Namens-Stil (Effekte,
 * eigene Farbe, Verlauf), eigener Stern (Farbe, Verlauf, Regenbogen) und fuer den Besitzer die Verwaltung.
 * Farben werden in einem eigenen Farbwaehler (Feld, Farbton, Vorlagen, Hex) ausgesucht.
 */
public class PlusScreen extends Screen {
	private static final String[] TABS = {"JenoXx+", "Name", "Star", "Music", "Owner"};
	private static final String[] PERKS = {
			"Unlimited friends (instead of 100)",
			"75 groups (instead of 10)",
			"50 outfit slots (instead of 10)",
			"15% off everything in the shop",
			"33 name effects, own colours + gradients",
			"Colour your star - even animated",
			"Show what you listen to",
			"JenoXx+ role on Discord"};
	private static final String[] NAME_MODES = {"White", "Colour", "Gradient"};
	private static final String[] ICON_MODES = {"White", "Colour", "Gradient", "Rainbow"};
	/** Schnell-Farben im Farbwaehler. */
	private static final int[] PRESETS = {0xFFFFFF, 0xFF4D6A, 0xFF8A3D, 0xFFD23D, 0x7CFF6B, 0x2BD9A0, 0x3DD8FF, 0x5C9DFF,
			0x7B5CFF, 0xC45CFF, 0xFF5CC8, 0x9AA3AF};

	private static int tab;
	private static String giftName = "";
	private static String adminName = "";
	private static int adminItem;
	/** Owner: eigene Dauer fuer JenoXx+ (Zahl + Einheit). */
	private static String customAmount = "3";
	private static int customUnit = 1;
	private static final String[] UNITS = {"hours", "days", "weeks", "months", "years"};
	private static final double[] UNIT_DAYS = {1 / 24d, 1, 7, 31, 365};

	/** Eigene Dauer in Tagen (Stunden als Bruchteil), 0 = ungueltig. */
	private static double customDays() {
		try {
			double n = Double.parseDouble(customAmount.replace(',', '.'));
			return n > 0 && n <= 100000 ? n * UNIT_DAYS[customUnit] : 0;
		} catch (NumberFormatException e) {
			return 0;
		}
	}
	/** Entwurf des Stils (bis "Save"). */
	private static Plus.Style draft;
	/** Farbwaehler: 0 = zu, 1 = Name A, 2 = Name B, 3 = Stern A, 4 = Stern B. */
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
		return Plus.owner() ? TABS : new String[]{TABS[0], TABS[1], TABS[2], TABS[3]};
	}

	private static final String[] CATALOG = catalog();

	/** Alles, was der Besitzer verschenken oder freigeben kann: Sets, einzelne Cosmetics, Emotes. */
	private static String[] catalog() {
		List<String> out = new ArrayList<>();
		for (Cosmetics.Set s : Cosmetics.SETS) {
			if (s.pieces().values().stream().anyMatch(Plus.PAID::contains)) {
				out.add("set:" + s.id());
			}
		}
		for (Cosmetics.Item it : Cosmetics.ITEMS) {
			if (Plus.PAID.contains(it.id())) {
				out.add("item:" + it.id());
			}
		}
		for (Emotes.Emote e : Emotes.ALL) {
			if (Plus.PAID_EMOTES.contains(e.id())) {
				out.add("emote:" + e.id());
			}
		}
		return out.toArray(new String[0]);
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
		if (tab >= tabs().length) {
			tab = 0;
		}
		int cx = px + PAD, cw = pw - 2 * PAD;
		int top = py + TOP;
		if (tab == 0) {
			initPlans(cx, cw, top);
		} else if (tab == 1) {
			initName(cx, cw, top);
		} else if (tab == 2) {
			initStar(cx, cw, top);
		} else if (tab == 4) {
			initOwner(cx, cw, top);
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
				b -> Plus.buy("plus_month", giftName));
		GlassButton year = new GlassButton(cx + half + 18, by, half - 20, 20, giftName.isBlank() ? "Buy" : "Gift", 1,
				b -> Plus.buy("plus_year", giftName));
		month.active = year.active = Plus.shopReady() && FriendClient.connected();
		addRenderableWidget(month);
		addRenderableWidget(year);
		FlatEditBox gift = new FlatEditBox(font, cx + 66, by + 38, 160, 20, Component.literal("Gift"));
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
				Plus.discord().isEmpty() ? "Link Discord" : "Discord: " + Plus.discord(), 0, b -> Plus.linkDiscord());
		dc.active = Plus.discordReady() && FriendClient.connected();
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

	private void initStar(int cx, int cw, int top) {
		Plus.Style d = draft();
		int rx = cx + starBox() + 16;
		int sy = top + 40;
		if (d.im() == 1 || d.im() == 2) {
			addRenderableWidget(new GlassButton(rx + 70, sy, 18, 16, "", 0, b -> openPicker(3)));
		}
		if (d.im() == 2) {
			addRenderableWidget(new GlassButton(rx + 92, sy, 18, 16, "", 0, b -> openPicker(4)));
			addRenderableWidget(new GlassButton(rx, sy + 26, 120, 16, "Moving: " + (d.ia() ? "On" : "Off"), d.ia() ? 1 : 0, b -> {
				Plus.Style s = draft();
				draft = s.withIcon(s.im(), s.i1(), s.i2(), !s.ia());
				rebuildWidgets();
			}));
		}
		addSave(cx, cw);
	}

	/** Groesse der Stern-Vorschau (kleiner bei wenig Platz). */
	private int starBox() {
		return Math.max(60, Math.min(190, ph - TOP - 48));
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

	private void initOwner(int cx, int cw, int top) {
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
		// eigene Dauer: z. B. 3 hours, 4 days, 5 years
		y += 24;
		FlatEditBox amount = new FlatEditBox(font, cx + 70, y + 1, 50, 18, Component.literal("Amount"));
		amount.setMaxLength(7);
		amount.setValue(customAmount);
		amount.setResponder(v -> customAmount = v.replaceAll("[^0-9.,]", ""));
		addRenderableWidget(amount);
		addRenderableWidget(new GlassButton(cx + 126, y, 70, 20, UNITS[customUnit], 0, b -> {
			customUnit = (customUnit + 1) % UNITS.length;
			((GlassButton) b).setLabel(UNITS[customUnit]);
		}));
		addRenderableWidget(new GlassButton(cx + 202, y, 90, 20, "+ give", 2, b -> {
			double d = customDays();
			if (d > 0) {
				Plus.admin("PLUS", adminName, String.format(java.util.Locale.ROOT, "%.5f", d));
			}
		}));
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
		String send = CATALOG[adminItem].startsWith("emote:") ? "emote_" + id : id;
		y += 26;
		addRenderableWidget(new GlassButton(cx, y, bw, 20, "Give", 2, b -> Plus.admin("ITEM", adminName, send)));
		addRenderableWidget(new GlassButton(cx + (bw + 6), y, bw, 20, "Take away", 3, b -> Plus.admin("UNITEM", adminName, send)));
		addRenderableWidget(new GlassButton(cx + 2 * (bw + 6), y, bw, 20, "Free for all", 1, b -> Plus.admin("FREE", send)));
		addRenderableWidget(new GlassButton(cx + 3 * (bw + 6), y, bw, 20, "Paid again", 0, b -> Plus.admin("UNFREE", send)));
		addRenderableWidget(new GlassButton(cx + 230, top + 3, 110, 20, "Show info", 0, b -> Plus.admin("INFO", adminName)));
	}

	// ---------- Farbwaehler ----------

	private static int pickedColor() {
		Plus.Style d = draft();
		return switch (picker) {
			case 1 -> d.n1();
			case 2 -> d.n2();
			case 3 -> d.i1();
			default -> d.i2();
		};
	}

	private static void setPicked(int rgb) {
		Plus.Style d = draft();
		rgb &= 0xFFFFFF;
		switch (picker) {
			case 1 -> draft = d.withName(d.nc(), rgb, d.n2(), d.na());
			case 2 -> draft = d.withName(d.nc(), d.n1(), rgb, d.na());
			case 3 -> draft = d.withIcon(d.im(), rgb, d.i2(), d.ia());
			case 4 -> draft = d.withIcon(d.im(), d.i1(), rgb, d.ia());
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
		if (seg >= 0 && seg != tab) {
			tab = seg;
			rebuildWidgets();
			return true;
		}
		int cx = px + PAD, top = py + TOP;
		if (tab == 3 && button == 0) {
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
		} else if (tab == 2) {
			int m = Ui.segmentAt(font, cx + starBox() + 16, top + 14, Ui.segmentedWidth(font, ICON_MODES), 16, ICON_MODES, mx, my);
			if (m >= 0) {
				Plus.Style d = draft();
				draft = d.withIcon(m, d.i1(), d.i2(), d.ia());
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
		frame.title(g, font, "JenoXx+", state, frame.cx, Plus.active() ? Ui.pick(0xFFFFD27A, 0xFF9A6A00) : Ui.DIM);
		String[] t = tabs();
		Ui.segmented(g, font, px + PAD, py + 48, Ui.segmentedWidth(font, t), 20, t, tab, mouseX, mouseY);
		int cx = px + PAD, cw = pw - 2 * PAD, top = py + TOP;
		if (tab == 0) {
			renderPlans(g, cx, cw, top);
		} else if (tab == 1) {
			renderName(g, cx, cw, top, mouseX, mouseY);
		} else if (tab == 2) {
			renderStar(g, cx, cw, top, mouseX, mouseY);
		} else if (tab == 3) {
			renderMusic(g, cx, cw, top, mouseX, mouseY);
		} else {
			renderOwner(g, cx, cw, top);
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
		Component name = NameStyle.build(me, draft()), icon = NameStyle.icon(draft(), true);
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
				: "Buying opens soon - payments are being set up.", (int) (cw / 0.8f)), Ui.REG, cx + 4, y0 + 27, Plus.shopReady() ? Ui.MUTE : 0xFFFFB84D, 0.8f);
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
		Component icon = NameStyle.icon(d, true);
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

	private void renderStar(GuiGraphicsExtractor g, int cx, int cw, int top, int mouseX, int mouseY) {
		Plus.Style d = draft();
		// grosser Stern links
		int box = starBox();
		float k = (box - 28) / 9f;
		Ui.iosTile(g, cx, top, box, box, 20, 0f, 0.1f);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx + box / 2f - 5 * k, top + box / 2f - 5 * k);
		pose.scale(k, k);
		Txt.drawString(g, font, NameStyle.icon(d, true), 0, 1, 0xFFFFFFFF, false);
		pose.popMatrix();
		int rx = cx + box + 16;
		Ui.text(g, font, "Your star", Ui.BOLD, rx, top + 2, Ui.TEXT);
		Ui.segmented(g, font, rx, top + 14, Ui.segmentedWidth(font, ICON_MODES), 16, ICON_MODES, d.im(), mouseX, mouseY);
		if (d.im() == 1 || d.im() == 2) {
			Ui.text(g, font, d.im() == 1 ? "Colour" : "Colours", rx, top + 44, Ui.DIM);
			swatch(g, rx + 70, top + 40, d.i1());
		}
		if (d.im() == 2) {
			swatch(g, rx + 92, top + 40, d.i2());
			Ui.text(g, font, Ui.fit(font, d.ia() ? "Flows from bottom left to top right" : "Bottom left to top right",
					cw - (rx - cx) - 130), rx + 126, top + 70, Ui.MUTE);
		} else if (d.im() == 3) {
			Ui.text(g, font, "All colours, always moving.", rx, top + 44, Ui.MUTE);
		} else if (d.im() == 0) {
			Ui.text(g, font, "The classic JenoXx+ star.", rx, top + 44, Ui.MUTE);
		}
		int pvW = cw - (rx - cx);
		boolean large = box >= 170;
		if (large) {
			Ui.iosTile(g, rx, top + 94, pvW, 96, 16, 0f, 0.1f);
			preview(g, rx + pvW / 2, top + 112, 2.2f);
			Ui.center(g, font, Ui.fit(font, "Everyone with JenoXx sees it like this.", pvW - 16), rx + pvW / 2, top + 168, Ui.MUTE);
			return;
		}
		preview(g, rx + pvW / 2, top + 92, 1.25f);
		if (top + 124 < py + ph - 32) {
			Ui.text(g, font, Ui.fit(font, "Everyone with JenoXx sees it like this.", pvW), rx, top + 118, Ui.MUTE);
		}
	}

	private void renderOwner(GuiGraphicsExtractor g, int cx, int cw, int top) {
		Ui.text(g, font, "Player:", cx, top + 9, Ui.DIM);
		String key = CATALOG[adminItem];
		Ui.text(g, font, "Custom time:", cx, top + 60, Ui.DIM);
		Ui.text(g, font, "Cosmetic / set / emote:", cx, top + 92, Ui.DIM);
		Ui.center(g, font, key.substring(key.indexOf(':') + 1) + "  (" + Plus.euro(Plus.price(key)) + ")", cx + 105, top + 110, Ui.TEXT);
		Ui.text(g, font, Ui.fit(font, "Gifts and changes are saved on the server and show up for the player right away.", cw), cx, top + 160, Ui.MUTE);
		Ui.text(g, font, Ui.fit(font, "\"Free for all\" unlocks a paid cosmetic or set for every player.", cw), cx, top + 174, Ui.MUTE);
	}

	private void renderPicker(GuiGraphicsExtractor g) {
		int mx = (vw - mw()) / 2, my = (vh - mh()) / 2;
		g.fill(-4, -4, vw + 4, vh + 4, 0x88000000);
		Ui.popup(g, mx, my, mw(), mh(), 16);
		Ui.text(g, font, picker <= 2 ? "Name colour " + (picker == 1 ? "A" : "B") : "Star colour " + (picker == 3 ? "A" : "B"),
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
