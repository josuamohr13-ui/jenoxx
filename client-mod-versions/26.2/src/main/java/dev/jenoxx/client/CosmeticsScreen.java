package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Cosmetics, Skins und Emotes: links die Kategorien, in der Mitte die Kacheln, rechts gross der eigene Spieler.
 * Was unter der Maus liegt, probiert die Vorschau gleich an (auch Sachen, die man noch nicht hat).
 */
public final class CosmeticsScreen extends Screen {
	static int tab = 0;
	/** Gewaehlte Kategorie; null = Sets. */
	private static Cosmetics.Slot slot = null;

	/** Emote-Kategorie (0 = alle). */
	private static int emoteCat = 0;
	private static String query = "";

	private String[] categories() {
		if (emotes) {
			return Emotes.CATEGORIES;
		}
		if (tab == 2) {
			return SKIN_LISTS;
		}
		Cosmetics.Slot[] s = Cosmetics.Slot.values();
		String[] out = new String[s.length + 1];
		out[0] = "Sets & Outfits";
		for (int i = 0; i < s.length; i++) {
			out[i + 1] = s[i].title;
		}
		return out;
	}

	private int category() {
		return emotes ? emoteCat : tab == 2 ? skinList : slot == null ? 0 : slot.ordinal() + 1;
	}

	private void pickCategory(int i) {
		if (emotes) {
			emoteCat = i;
		} else if (tab == 2) {
			skinList = i;
			skinScroll = 0;
		} else {
			slot = i == 0 ? null : Cosmetics.Slot.values()[i - 1];
		}
		scroll = 0;
		boolean had = !query.isEmpty();
		query = "";
		if (had) {
			rebuildWidgets();
		}
	}

	/** Kacheln der Kategorie bzw. alle Treffer der Suche. */
	private static List<Cosmetics.Item> items() {
		if (query.isEmpty()) {
			return Cosmetics.items(slot);
		}
		String q = query.toLowerCase(java.util.Locale.ROOT);
		List<Cosmetics.Item> out = new ArrayList<>();
		for (Cosmetics.Item it : Cosmetics.ITEMS) {
			if (it.name().toLowerCase(java.util.Locale.ROOT).contains(q) || it.slot().title.toLowerCase(java.util.Locale.ROOT).contains(q)) {
				out.add(it);
			}
		}
		return out;
	}

	private static List<Emotes.Emote> emoteList() {
		String q = query.toLowerCase(java.util.Locale.ROOT);
		List<Emotes.Emote> out = new ArrayList<>();
		for (Emotes.Emote e : Emotes.ALL) {
			if (q.isEmpty() ? Emotes.inCategory(e, emoteCat) : e.name().toLowerCase(java.util.Locale.ROOT).contains(q)) {
				out.add(e);
			}
		}
		return out;
	}

	private static boolean sets() {
		return slot == null && query.isEmpty();
	}

	private static int scroll = 0;
	private static final Glide GLIDE = new Glide(), SKIN_GLIDE = new Glide();

	private final Screen parent;
	private int px, py, pw, ph;
	private MenuFrame frame;

	// Skins
	private FlatEditBox nameBox;
	static SkinTools.Skin found;
	private static String status = "";
	private static boolean statusError;
	private static boolean busy;
	private static boolean uploadSlim;
	private static String lastName = "";

	/** Taste aus den Client-Einstellungen. */
	public static void openKey() {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.gui.screen() == null) {
			mc.gui.setScreen(new CosmeticsScreen(null));
		}
	}

	public CosmeticsScreen(Screen parent) {
		this(parent, false);
	}

	/** emotes = eigenes Emote-Menue (eigener Knopf im R-Shift-Menue), sonst Cosmetics und Skins. */
	public CosmeticsScreen(Screen parent, boolean emotes) {
		super(Component.literal(emotes ? "Emotes" : "Cosmetics"));
		this.parent = parent;
		this.emotes = emotes;
		if (emotes) {
			tab = 1;
		} else if (tab == 1) {
			tab = 0;
		}
	}

	private final boolean emotes;
	/** Emote-Kachel unter der Maus (grosse Vorschau links). */
	private Emotes.Emote hoverEmote;
	private static final String[] LOOK_TABS = {"Cosmetics", "Skins"};

	/** Position des aktiven Reiters in der Leiste (tab: 0 Cosmetics, 1 Emotes, 2 Skins). */
	private int tabIdx() {
		return emotes ? 0 : (tab == 2 ? 1 : 0);
	}

	private int tabFrom(int i) {
		return emotes ? 1 : (i == 1 ? 2 : 0);
	}

	/** Farbe fuer Shop-Preise und Favoriten (im hellen Modus dunkler, damit man sie lesen kann). */
	private static int GOLD() {
		return Ui.pick(0xFFFFC24D, 0xFFB47A00);
	}

	// ---------- Layout ----------

	private int previewW() {
		return pw < 470 ? 104 : pw < 560 ? 130 : 168;
	}

	private int previewX() {
		return px + pw - 10 - previewW();
	}

	private int catX() {
		return px + 14;
	}

	private int catW() {
		return pw < 470 ? 76 : 96;
	}

	private int catY() {
		return py + 48;
	}

	private int catH() {
		return Math.max(12, Math.min(25, (py + ph - 14 - catY()) / categories().length));
	}

	private int contentX() {
		return catX() + catW() + 12;
	}

	private int contentW() {
		return previewX() - 14 - contentX();
	}

	private int contentY() {
		return py + 48;
	}

	private int footerY() {
		return py + ph - 18;
	}

	private int listY() {
		return contentY();
	}

	private int listBottom() {
		return footerY() - 6;
	}

	private int columns(int minW) {
		return Math.max(1, (contentW() + 6) / (minW + 6));
	}

	private static final java.util.Map<String, double[]> HOVER = new java.util.HashMap<>();

	/** Sekunden fuer Animationen (laeuft immer weiter, unabhaengig von Ticks). */
	private static float animTime() {
		return (System.currentTimeMillis() % 3_600_000L) / 1000f;
	}

	/** 0..1, geht beim Drueberfahren weich hoch und danach wieder runter. */
	private static float hoverAnim(String id, boolean hov) {
		long now = System.nanoTime();
		double[] v = HOVER.computeIfAbsent(id, k -> new double[] {0, now});
		float dt = Math.min(0.1f, (now - (long) v[1]) / 1e9f);
		v[1] = now;
		float target = hov ? 1f : 0f;
		v[0] += (target - v[0]) * Math.min(1f, dt * 14f);
		return (float) v[0];
	}

	private static final int COS_W = 82, COS_H = 122, EMO_W = 82, EMO_H = 100, SET_H = 98, SET_MIN_W = 210;

	private int contentHeight() {
		if (tab == 0) {
			if (sets()) {
				int n = setCards();
				return (n + columns(SET_MIN_W) - 1) / columns(SET_MIN_W) * (SET_H + 5);
			}
			int n = items().size();
			return (n + columns(COS_W) - 1) / columns(COS_W) * (COS_H + 5);
		}
		int n = emoteList().size();
		return (n + columns(EMO_W) - 1) / columns(EMO_W) * (EMO_H + 5);
	}

	/** Erste Karte der festen Sets (davor: eigene Outfits und ggf. "Outfit speichern"). */
	private static int setBase() {
		int o = Cosmetics.outfits().size();
		return o + (o < Cosmetics.maxOutfits() ? 1 : 0);
	}

	/** Karten im Sets-Tab: eigene Outfits, (falls Platz) "Outfit speichern" und die festen Sets. */
	private static int setCards() {
		int o = Cosmetics.outfits().size();
		return Cosmetics.SETS.size() + o + (o < Cosmetics.maxOutfits() ? 1 : 0);
	}

	/** Bilder der Teile nebeneinander (Sets und Outfits); was nicht mehr passt, wird als "+N" gezeigt. */
	private static void pieceStrip(GuiGraphicsExtractor g, net.minecraft.client.gui.Font f, java.util.Map<Cosmetics.Slot, String> pieces, int x, int y, int w) {
		final int size = 28, step = 31;
		int fit = Math.max(1, (w + 3) / step);
		int n = pieces.size();
		int shown = n > fit ? fit - 1 : n;
		int i = 0;
		for (String id : pieces.values()) {
			if (i >= shown) {
				break;
			}
			int px = x + i * step;
			Ui.fill(g, px, y, size, size, 6, id.equals(overPiece) ? Ui.TILE_HOVER : Ui.TILE);
			CosmeticThumbs.draw(g, id, px + 1, y + 1, size - 2);
			if (!CosmeticThumbs.has(id)) {
				Cosmetics.Item it = Cosmetics.item(id);
				String t = it != null && !it.name().isEmpty() ? it.name().substring(0, 1) : "?";
				Ui.center(g, f, t, px + size / 2, y + 10, Ui.DIM);
			}
			if (Cosmetics.item(id) != null && Cosmetics.hasStyles(Cosmetics.item(id))) { // kleines Schild: in welchem Look
				boolean pix = Cosmetics.style(id) == 2;
				Ui.fill(g, px + size - 10, y + size - 10, 10, 10, 4, pix ? Ui.BLUE : Ui.FIELD);
				String t = pix ? "P" : "R";
				Ui.textScaled(g, f, t, Ui.BOLD, px + size - 5 - Ui.width(f, t, Ui.BOLD) * 0.35f, y + size - 8, pix ? Ui.ON_ACCENT : Ui.DIM, 0.7f);
			}
			i++;
		}
		if (shown < n) {
			int px = x + shown * step;
			Ui.fill(g, px, y, size, size, 6, Ui.TILE);
			Ui.center(g, f, "+" + (n - shown), px + size / 2, y + 10, Ui.DIM);
		}
	}

	/** Teil, auf das die Maus in einer Set-Karte zeigt. */
	private static String overPiece;

	/** Welches Teil einer Set-Karte liegt unter der Maus? */
	private String pieceAt(java.util.Map<Cosmetics.Slot, String> pieces, int[] r, int cy, double mx, double my) {
		int fit = Math.max(1, (r[2] - 18 + 3) / 31), n = pieces.size(), i = 0;
		for (String id : pieces.values()) {
			if (i >= (n > fit ? fit - 1 : n)) {
				break;
			}
			if (Ui.in(mx, my, r[0] + 11 + i * 31, cy + 30, 28, 28)) {
				return Cosmetics.item(id) != null && Cosmetics.hasStyles(Cosmetics.item(id)) ? id : null;
			}
			i++;
		}
		return null;
	}

	/** Klick auf den Look: unten fuers ganze Set, auf einem Teil nur fuer dieses. */
	private boolean setLook(java.util.Map<Cosmetics.Slot, String> pieces, int[] r, int cy, double mx, double my) {
		int all = styleAt(r, cy, mx, my);
		String one = pieceAt(pieces, r, cy, mx, my);
		if (all < 0 && one == null) {
			return false;
		}
		if (all >= 0) {
			Cosmetics.setStyles(pieces.values(), all);
		} else {
			Cosmetics.setStyle(one, 2 - Cosmetics.style(one));
		}
		MenuFrame.click();
		return true;
	}

	/** Kurzliste der Teile eines Outfits ("Angel Wings, Galaxy, Crown ..."). */
	private static String pieceNames(java.util.Map<Cosmetics.Slot, String> pieces) {
		StringBuilder sb = new StringBuilder();
		for (String id : pieces.values()) {
			Cosmetics.Item it = Cosmetics.item(id);
			if (it != null) {
				sb.append(sb.length() > 0 ? ", " : "").append(it.name());
			}
		}
		return sb.toString();
	}

	private int maxScroll() {
		return Math.max(0, contentHeight() - (listBottom() - listY()));
	}

	private void clampScroll() {
		scroll = Math.max(0, Math.min(scroll, maxScroll()));
	}

	/** Karte i im Raster: {x, y, w, h} (y ohne Scroll). */
	private int[] card(int i, int minW, int h) {
		int cols = columns(minW);
		int cw = (contentW() - (cols - 1) * 6) / cols;
		return new int[]{contentX() + (i % cols) * (cw + 6), listY() + (i / cols) * (h + 5), cw, h};
	}

	@Override
	protected void init() {
		// beta.70: feste Menue-Groesse wie die anderen JenoXx-Seiten (nicht riesig bei grosser GUI)
		uiScale = MenuFrame.scale();
		frame = MenuFrame.layout((int) (width / uiScale), (int) (height / uiScale));
		px = frame.px;
		py = frame.py;
		pw = frame.pw;
		ph = frame.ph;
		clampScroll();
		if (tab != 2) {
			int sw = Math.min(170, contentW() - (emotes ? 0 : 20));
			FlatEditBox find = new FlatEditBox(font, contentX() + contentW() - sw, py + 16, sw, 20, Component.literal("Search")).icon("search");
			find.setHint(Component.literal(emotes ? "Search emotes" : "Search cosmetics"));
			find.setMaxLength(24);
			find.setValue(query);
			find.setResponder(v -> {
				query = v.trim();
				scroll = 0;
			});
			addRenderableWidget(find);
		}
		if (tab == 2) {
			int y = contentY();
			nameBox = new FlatEditBox(font, contentX(), y, contentW() - 84, 20, Component.literal("Player name"));
			nameBox.setMaxLength(16);
			nameBox.setHint(Component.literal("Player name"));
			nameBox.setValue(lastName);
			nameBox.setResponder(s -> lastName = s);
			addRenderableWidget(nameBox);
			addRenderableWidget(new GlassButton(contentX() + contentW() - 78, y, 78, 20, "Find skin", 1, b -> search()));
			if (found != null) {
				int dy = contentY() + 26;
				addRenderableWidget(new GlassButton(contentX() + 120, dy + 7, 110, 20, "Use this skin", 2, b -> useFound()));
				boolean fav = SkinGallery.isFavourite(found.owner());
				addRenderableWidget(new GlassButton(contentX() + 236, dy + 7, Math.max(60, Math.min(110, contentW() - 240)), 20,
						fav ? "★ Favourite" : "☆ Favourite", fav ? 1 : 0, b -> {
					SkinGallery.toggleFavourite(found.owner());
					rebuildWidgets();
				}));
			}
			int by = footerY() - 24;
			int bw = (contentW() - 8) / 3;
			addRenderableWidget(new GlassButton(contentX(), by, bw, 20, "Upload PNG", 0, b -> uploadFile()));
			addRenderableWidget(new GlassButton(contentX() + bw + 4, by, bw, 20, uploadSlim ? "Arms: Slim" : "Arms: Classic", 0, b -> {
				uploadSlim = !uploadSlim;
				rebuildWidgets();
			}));
			addRenderableWidget(new GlassButton(contentX() + 2 * (bw + 4), by, bw, 20, "Reset skin", 3, b -> run(SkinTools.reset())));
		}
	}

	private void useFound() {
		if (found == null) {
			return;
		}
		SkinGallery.addRecent(found.owner());
		run(SkinTools.applyUrl(found.url(), found.slim()));
	}

	// ---------- Skin-Galerie ----------

	private static final String[] SKIN_LISTS = {"Popular", "Favourites", "Recent"};
	private static int skinList = 0;
	private static int skinScroll = 0;
	private static final int SKIN_W = 64;

	/** Vorschau-Groesse: in kleinen Fenstern einfach, sonst doppelt. */
	private int skinScale() {
		return galleryBottom() - galleryY() >= 96 ? 2 : 1;
	}

	private int skinH() {
		return skinScale() * 32 + 20;
	}

	private int galleryY() {
		return contentY() + 66;
	}

	private int galleryBottom() {
		return footerY() - 30;
	}

	private int skinCols() {
		return Math.max(1, (contentW() + 6) / (SKIN_W + 6));
	}

	private java.util.List<String> galleryNames() {
		return switch (skinList) {
			case 1 -> SkinGallery.favourites();
			case 2 -> SkinGallery.recent();
			default -> SkinGallery.POPULAR;
		};
	}

	private int[] skinCard(int i) {
		int cols = skinCols();
		int cw = (contentW() - (cols - 1) * 6) / cols;
		return new int[]{contentX() + (i % cols) * (cw + 6), galleryY() + (i / cols) * (skinH() + 6) - skinScroll, cw, skinH()};
	}

	private int maxSkinScroll() {
		int rows = (galleryNames().size() + skinCols() - 1) / skinCols();
		return Math.max(0, rows * (skinH() + 6) - (galleryBottom() - galleryY()));
	}

	// ---------- Skins ----------

	private void search() {
		String name = nameBox.getValue().trim();
		if (name.isEmpty() || busy) {
			return;
		}
		busy = true;
		setStatus("Looking up " + name + "...", false);
		SkinTools.lookup(name).whenComplete((skin, err) -> minecraft.execute(() -> {
			busy = false;
			if (err != null) {
				found = null;
				setStatus(SkinTools.message(err), true);
			} else {
				found = skin;
				SkinGallery.put(skin);
				setStatus("", false);
			}
			rebuildWidgets();
		}));
	}

	private void uploadFile() {
		if (busy) {
			return;
		}
		Path p = SkinTools.pickPng();
		if (p == null) {
			return;
		}
		try {
			run(SkinTools.upload(SkinTools.read(p), uploadSlim));
		} catch (Exception e) {
			setStatus(SkinTools.message(e), true);
		}
	}

	private void run(java.util.concurrent.CompletableFuture<String> job) {
		if (busy) {
			return;
		}
		busy = true;
		setStatus("Talking to Mojang...", false);
		job.whenComplete((msg, err) -> minecraft.execute(() -> {
			busy = false;
			if (err != null) {
				setStatus(SkinTools.message(err), true);
			} else {
				setStatus(msg, false);
			}
		}));
	}

	private static void setStatus(String s, boolean error) {
		status = s;
		statusError = error;
	}

	// ---------- Zeichnen ----------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// Neuere Versionen zeichnen den Hintergrund ausserhalb von render(): dann hier selbst skalieren
		if (!inScaled) {
			backdrop(g, mouseX, mouseY, partialTick);
			g.pose().pushMatrix();
			g.pose().scale(uiScale, uiScale);
			drawFrame(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale));
			g.pose().popMatrix();
			return;
		}
		g.pose().pushMatrix();
		g.pose().scale(1f / uiScale, 1f / uiScale);
		backdrop(g, Math.round(mouseX * uiScale), Math.round(mouseY * uiScale), partialTick);
		g.pose().popMatrix();
		drawFrame(g, mouseX, mouseY);
	}

	private boolean inScaled;

	/** 3D-Figuren werden ab 1.21.6 ausserhalb der Skalierung gezeichnet: Koordinaten selbst umrechnen. */
	private int s(int v) {
		return Math.round(v * uiScale);
	}

	/** Weltbild unscharf (wie auf allen JenoXx-Seiten), im Hauptmenue das normale Panorama. */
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

	/** Panel (und Seitenleiste) in Menue-Koordinaten. */
	private void drawFrame(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		frame.drawPanel(g);
		frame.drawSidebar(g, font, emotes ? MenuFrame.NAV_EMOTES : MenuFrame.NAV_COSMETICS, -1, mouseX, mouseY);
		// Buehne fuer die Vorschau: helleres Glas mit weichem Licht hinter dem Spieler
		int vx = previewX(), vw = previewW();
		Ui.iosTile(g, vx, py + 10, vw, ph - 20, 18, 0f, 0.12f);
		Ui.glow(g, vx + vw / 2, py + ph / 2 - 20, vw / 2, Look.dark() ? 0x30FFFFFF : 0x90FFFFFF);
		int by = figureBottom();
		Ui.fill(g, vx + vw / 2 - 30, by - 3, 60, 5, 2, Look.dark() ? 0x30000000 : 0x18000000);
	}

	/** Unterkante der Figur; darunter steht, was gerade gezeigt wird. */
	private int figureBottom() {
		return py + ph - 88;
	}

	private float uiScale = 1f;

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		g.pose().pushMatrix();
		g.pose().scale(uiScale, uiScale);
		inScaled = true;
		renderScaled(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale), partialTick);
		inScaled = false;
		g.pose().popMatrix();
	}

	private void renderScaled(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		var f = font;
		int vx = previewX(), vw = previewW(), pcx = vx + vw / 2;
		Cosmetics.tryOn = null;
		hoverItem = null;
		overStyle = false;
		hoverEmote = null;
		// Ueberschrift bzw. Reiter links oben
		if (emotes) {
			Ui.textScaled(g, f, "Emotes", Ui.BOLD, catX() + 2, py + 18, Ui.TEXT, 1.5f);
		} else {
			Ui.segmented(g, f, catX(), py + 16, Ui.segmentedWidth(f, LOOK_TABS), 20, LOOK_TABS, tabIdx(), mouseX, mouseY);
		}
		drawCategories(g, mouseX, mouseY);
		switch (tab) {
			case 0 -> renderCosmetics(g, mouseX, mouseY);
			case 1 -> renderEmotes(g, mouseX, mouseY);
			default -> renderSkins(g, mouseX, mouseY);
		}
		Cosmetics.tryOn = hoverItem;

		// Vorschau rechts
		int y1 = py + 22, y2 = figureBottom();
		if (minecraft.player != null) {
			int x1 = vx + 4, x2 = vx + vw - 4;
			// Maus in der Vorschau: Spieler folgt ihr, sonst dreht er sich langsam hin und her (Fluegel, Umhang ... von allen Seiten)
			boolean inPreview = mouseX >= x1 && mouseX < x2 && mouseY >= y1 && mouseY < y2;
			float t = animTime();
			int lookX = inPreview ? mouseX : pcx + Math.round((float) Math.sin(t * 0.7f) * 140f);
			int lookY = inPreview ? mouseY : y1 + (y2 - y1) / 3 + Math.round((float) Math.sin(t * 0.45f) * 12f);
			Emotes.Emote show = tab == 1 && Emotes.current() == null ? (hoverEmote != null ? hoverEmote : lastEmote) : null;
			int ps = s(previewScale(y2 - y1));
			if (show == null || !EmotePreview.draw(g, 60, show, s(x1), s(y1), s(x2), s(y2), ps, (float) Math.sin(t * 0.7f) * 0.5f)) {
				InventoryScreen.extractEntityInInventoryFollowsMouse(g, s(x1), s(y1), s(x2), s(y2), ps,
						0.0625f, s(lookX), s(lookY), minecraft.player);
			}
		} else {
			Ui.center(g, f, "Join a world", pcx, py + ph / 2 - 26, Ui.DIM);
			Ui.center(g, f, "for the preview", pcx, py + ph / 2 - 14, Ui.DIM);
		}
		details(g, vx, y2 + 8, vw, mouseX, mouseY);
	}

	private Cosmetics.Item hoverItem;
	private boolean overStyle;
	private static Emotes.Emote lastEmote;

	/** Unter der Figur: Name, Beschreibung und Preis von dem, was gezeigt wird; bei Haustieren die Position. */
	private void details(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
		var f = font;
		int cx = x + w / 2;
		String title = minecraft.getUser().getName(), sub, price = null;
		if (hoverItem != null) {
			title = hoverItem.name();
			sub = hoverItem.desc();
			price = !Plus.owns(hoverItem.id()) ? Plus.euro(Plus.myPrice("item:" + hoverItem.id())) + " - click to buy"
					: Cosmetics.equipped(hoverItem) ? "Equipped - click to take off" : "Click to wear";
		} else if (tab == 1) {
			Emotes.Emote e = hoverEmote != null ? hoverEmote : Emotes.current() != null ? Emotes.current() : lastEmote;
			if (e != null) {
				title = e.name();
				sub = Emotes.describe(e) + (EmoteSound.has(e.id()) ? " With sound." : "");
				price = !Plus.ownsEmote(e.id()) ? Plus.euro(Plus.myPrice("emote:" + e.id())) + " - click to buy"
						: Emotes.playing(e) ? "Playing - move to stop" : "Click to play";
			} else {
				sub = "Point at an emote to see it here.";
			}
		} else if (tab == 0) {
			int n = Cosmetics.local().size();
			sub = n == 0 ? "Point at something to try it on." : "Wearing " + n + (n == 1 ? " cosmetic." : " cosmetics.");
		} else {
			sub = "Your skin with your cosmetics.";
		}
		if (petControl()) {
			Ui.center(g, f, "Pet position", cx, y, Ui.DIM);
			int sw = Ui.segmentedWidth(f, PET_MODES);
			if (sw > w - 10) {
				sw = w - 10;
			}
			Ui.segmented(g, f, cx - sw / 2, y + 13, sw, 18, PET_MODES, Cosmetics.petMode(Cosmetics.local().get(Cosmetics.Slot.PET)), mx, my);
			y += 37;
			Ui.center(g, f, Ui.fit(f, title, w - 14), cx, y, Ui.TEXT);
			if (price != null) {
				line(g, price, cx, y + 13, w, price.contains("€") ? GOLD() : Ui.DIM);
			}
			return;
		}
		if (styleControl()) {
			Ui.center(g, f, "Look of all cosmetics", cx, y, Ui.DIM);
			Ui.segmented(g, f, cx - styleW() / 2, y + 13, styleW(), 18, STYLES, Cosmetics.allStyle() == 2 ? 1 : Cosmetics.allStyle(), mx, my);
			line(g, sub, cx, y + 40, w, Ui.DIM);
			line(g, "Or one by one on the tiles.", cx, y + 51, w, Ui.MUTE);
			return;
		}
		String t = Ui.fit(f, title, w - 14);
		Ui.text(g, f, t, Ui.BOLD, cx - Ui.width(f, t, Ui.BOLD) / 2, y + 4, Ui.TEXT);
		// Beschreibung: bis zu zwei Zeilen
		String rest = sub;
		int ly = y + 18;
		for (int i = 0; i < 2 && !rest.isEmpty(); i++) {
			String l = rest;
			int max = (int) ((w - 18) / 0.8f);
			while (Ui.width(f, l) > max && l.lastIndexOf(' ') > 0) {
				l = l.substring(0, l.lastIndexOf(' '));
			}
			if (i == 1 && l.length() < rest.length()) {
				l = Ui.fit(f, rest, max);
			}
			line(g, l, cx, ly, w, Ui.DIM);
			ly += 11;
			rest = rest.length() > l.length() ? rest.substring(l.length()).trim() : "";
		}
		if (price != null) {
			line(g, price, cx, y + 46, w, price.contains("€") ? GOLD() : Ui.TEXT);
		}
	}

	private void line(GuiGraphicsExtractor g, String s, int cx, int y, int w, int color) {
		s = Ui.fit(font, s, (int) ((w - 12) / 0.8f));
		Ui.textScaled(g, font, s, Ui.REG, cx - Ui.width(font, s) * 0.4f, y, color, 0.8f);
	}

	private static final String[] PET_MODES = {"Fly", "Walk", "Shoulder"};

	/** Position des Haustiers einstellen (in der Kategorie Pets, wenn eins an ist). */
	private boolean petControl() {
		return tab == 0 && slot == Cosmetics.Slot.PET && query.isEmpty() && Cosmetics.local().containsKey(Cosmetics.Slot.PET);
	}

	private float catAnim = -1;

	private void drawCategories(GuiGraphicsExtractor g, int mx, int my) {
		var f = font;
		String[] cats = categories();
		int x = catX(), w = catW(), h = catH(), sel = query.isEmpty() || tab == 2 ? category() : -1;
		if (sel >= 0) {
			float target = catY() + sel * h;
			catAnim = catAnim < 0 || !Settings.TH_ANIM.bool() ? target : MenuFrame.approach(catAnim, target, 20);
			Ui.gem(g, x, Math.round(catAnim), w, h - 2, Math.min(11, (h - 2) / 2), Ui.BLUE);
		}
		for (int i = 0; i < cats.length; i++) {
			int y = catY() + i * h;
			boolean hov = i != sel && Ui.in(mx, my, x, y, w, h - 2);
			if (hov) {
				Ui.fill(g, x, y, w, h - 2, Math.min(11, (h - 2) / 2), Ui.TILE_HOVER);
			}
			int ty = y + (h - 10) / 2;
			Ui.text(g, f, Ui.fit(f, cats[i], w - 24), x + 10, ty, i == sel ? Ui.ON_ACCENT : hov ? Ui.TEXT : Ui.DIM);
			// Punkt: aus dieser Kategorie ist etwas angelegt
			if (tab == 0 && i > 0 && Cosmetics.local().containsKey(Cosmetics.Slot.values()[i - 1])) {
				Ui.fill(g, x + w - 13, y + (h - 2) / 2 - 2, 4, 4, 2, i == sel ? Ui.ON_ACCENT : Ui.TEXT);
			}
		}
	}

	/** Groesse der Figur in der Vorschau. */
	private int previewScale(int h) {
		return Math.max(24, Math.min(previewW() < 120 ? 48 : 84, h / 3));
	}

	private boolean inList(double mx, double my) {
		return Ui.in(mx, my, contentX() - 2, listY(), contentW() + 4, listBottom() - listY());
	}

	private void scrollbar(GuiGraphicsExtractor g) {
		int view = listBottom() - listY();
		int content = contentHeight();
		if (content > view) {
			Ui.scrollbar(g, contentX() + contentW() + 3, listY(), view, content, view, scroll, false);
		}
	}

	private void renderCosmetics(GuiGraphicsExtractor g, int mx, int my) {
		var f = font;
		scroll = GLIDE.step(scroll, maxScroll());
		g.enableScissor(contentX() - 2, listY(), contentX() + contentW() + 2, listBottom());
		if (sets()) {
			String over = null;
			// Sets: Karte mit Akzentfarbe, ein Klick legt alle Teile an
			for (int i = 0; i < Cosmetics.SETS.size(); i++) {
				Cosmetics.Set set = Cosmetics.SETS.get(i);
				int[] r = card(setBase() + i, SET_MIN_W, SET_H);
				int cy = r[1] - scroll;
				boolean on = Cosmetics.wearing(set);
				boolean hov = inList(mx, my) && Ui.in(mx, my, r[0], cy, r[2], r[3]);
				int accent = set.color();
				Ui.iosTile(g, r[0], cy, r[2], r[3], 14, hoverAnim("set:" + set.id(), hov), on ? 1f : 0f);
				Ui.fill(g, r[0] + r[2] - 14, cy + 8, 6, 6, 3, 0xFF000000 | accent);
				Ui.text(g, f, Ui.fit(f, set.name(), r[2] - 28), Ui.BOLD, r[0] + 11, cy + 6, Ui.TEXT);
				Ui.textScaled(g, f, Ui.fit(f, set.desc(), (int) ((r[2] - 22) / 0.8f)), Ui.REG, r[0] + 11, cy + 18, Ui.DIM, 0.8f);
				String op = hov ? pieceAt(set.pieces(), r, cy, mx, my) : null;
				over = op != null ? op : over;
				pieceStrip(g, f, set.pieces(), r[0] + 11, cy + 30, r[2] - 18);
				styleSwitch(g, r, cy, Cosmetics.styleOfAll(set.pieces().values()), hov ? styleAt(r, cy, mx, my) : -1, ALL_STYLES);
				boolean locked = !Cosmetics.owns(set);
				String state = locked ? "★ " + Plus.euro(Plus.myPrice("set:" + set.id())) + " - click to buy"
						: on ? "Wearing all - click to remove" : set.pieces().size() + " pieces - click to wear";
				Ui.textScaled(g, f, Ui.fit(f, state, (int) ((r[2] - 22) / 0.85f)), Ui.REG, r[0] + 11, cy + 62, locked ? GOLD() : on ? Ui.TEXT : Ui.MUTE, 0.85f);
			}
			// Eigene Outfits
			List<Cosmetics.Outfit> outfits = Cosmetics.outfits();
			int base = 0;
			for (int i = 0; i < outfits.size(); i++) {
				Cosmetics.Outfit o = outfits.get(i);
				int[] r = card(base + i, SET_MIN_W, SET_H);
				int cy = r[1] - scroll;
				boolean on = Cosmetics.wearing(o);
				boolean hov = inList(mx, my) && Ui.in(mx, my, r[0], cy, r[2], r[3]);
				Ui.iosTile(g, r[0], cy, r[2], r[3], 14, hoverAnim("out:" + i, hov), on ? 1f : 0f);
				Ui.text(g, f, Ui.fit(f, o.name(), r[2] - 34), Ui.BOLD, r[0] + 11, cy + 6, Ui.TEXT);
				Ui.textScaled(g, f, Ui.fit(f, pieceNames(o.pieces()), (int) ((r[2] - 22) / 0.8f)), Ui.REG, r[0] + 11, cy + 18, Ui.DIM, 0.8f);
				String op = hov ? pieceAt(o.pieces(), r, cy, mx, my) : null;
				over = op != null ? op : over;
				pieceStrip(g, f, o.pieces(), r[0] + 11, cy + 30, r[2] - 18);
				styleSwitch(g, r, cy, Cosmetics.styleOfAll(o.pieces().values()), hov ? styleAt(r, cy, mx, my) : -1, ALL_STYLES);
				String state = on ? "Wearing - click to take off" : hov ? "Click: wear - right-click: save current" : o.pieces().size() + " pieces - click to wear";
				Ui.textScaled(g, f, Ui.fit(f, state, (int) ((r[2] - 22) / 0.85f)), Ui.REG, r[0] + 11, cy + 62, on ? Ui.BLUE_TEXT : Ui.MUTE, 0.85f);
				// Loeschen (x oben rechts)
				boolean xh = inList(mx, my) && Ui.in(mx, my, r[0] + r[2] - 18, cy + 3, 14, 14);
				Ui.icon(g, "close", r[0] + r[2] - 15, cy + 6, 8, xh ? Ui.RED : Ui.MUTE);
			}
			if (outfits.size() < Cosmetics.maxOutfits()) {
				int[] r = card(base + outfits.size(), SET_MIN_W, SET_H);
				int cy = r[1] - scroll;
				boolean hov = inList(mx, my) && Ui.in(mx, my, r[0], cy, r[2], r[3]);
				boolean empty = Cosmetics.local().isEmpty();
				Ui.iosTile(g, r[0], cy, r[2], r[3], 14, hoverAnim("out:new", hov && !empty), 0f);
				Ui.text(g, f, "+ Save current outfit", r[0] + 11, cy + 25, empty ? Ui.MUTE : Ui.TEXT);
				Ui.text(g, f, Ui.fit(f, empty ? "Pick some cosmetics in the other tabs first" : "Saves everything you wear right now", r[2] - 18),
						r[0] + 11, cy + 39, Ui.DIM);
			}
			g.disableScissor();
			scrollbar(g);
			overPiece = over;
			foot(g, over == null ? "Click a card to wear it. Click a small picture to change only its look." : Cosmetics.item(over).name() + ": " + (Cosmetics.style(over) == 2 ? "Pixel - click for Real" : "Real - click for Pixel"), over == null ? Ui.MUTE : Ui.TEXT);
			return;
		}
		List<Cosmetics.Item> items = items();
		for (int i = 0; i < items.size(); i++) {
			Cosmetics.Item it = items.get(i);
			int[] r = card(i, COS_W, COS_H);
			int cy = r[1] - scroll;
			boolean on = Cosmetics.equipped(it);
			boolean hov = inList(mx, my) && Ui.in(mx, my, r[0], cy, r[2], r[3]);
			if (hov) {
				hoverItem = it;
			}
			if (cy + r[3] < listY() || cy > listBottom()) {
				continue;
			}
			float grow = hoverAnim(it.id(), hov);
			Ui.iosTile(g, r[0], cy, r[2], r[3], 16, grow, on ? 1f : 0f);
			// das Teil selbst, in Bewegung; darunter Name, Zustand und der Look
			int pic = Math.min(r[2] - 12, COS_H - 52);
			int picX = r[0] + (r[2] - pic) / 2;
			Ui.glow(g, r[0] + r[2] / 2, cy + 6 + pic / 2, pic / 2, Look.dark() ? 0x14FFFFFF : 0x60FFFFFF);
			if (!CosmeticTiles.draw(g, i % 40, it, r[0] + 3, cy + 3, r[0] + r[2] - 3, cy + r[3] - 46, grow)) {
				int g2 = Math.round(grow * 8f) & ~1;
				CosmeticThumbs.draw(g, it.id(), picX - g2 / 2, cy + 6 - g2 / 2, pic + g2);
			}
			boolean locked = !Plus.owns(it.id());
			if (on) {
				Ui.fill(g, r[0] + r[2] - 19, cy + 6, 13, 13, 6, Ui.BLUE);
				Ui.icon(g, "check", r[0] + r[2] - 16, cy + 9, 7, Ui.ON_ACCENT);
			}
			String nm = Ui.fit(f, it.name(), (int) ((r[2] - 14) / 0.88f));
			Ui.textScaled(g, f, nm, Ui.BOLD, r[0] + 9, cy + r[3] - 44, Ui.TEXT, 0.88f);
			String st = locked ? Plus.euro(Plus.myPrice("item:" + it.id())) : on ? "Equipped" : it.slot() == Cosmetics.Slot.MINIME ? "Right-click: skin" : "Owned";
			Ui.textScaled(g, f, st, Ui.REG, r[0] + 9, cy + r[3] - 33, locked ? GOLD() : on ? Ui.TEXT : Ui.MUTE, 0.78f);
			if (Cosmetics.hasStyles(it)) {
				int over = hov ? styleAt(r, cy, mx, my) : -1;
				overStyle |= over >= 0;
				styleSwitch(g, r, cy, Cosmetics.style(it.id()), over, STYLES);
			}
		}
		g.disableScissor();
		scrollbar(g);
		if (items.isEmpty()) {
			Ui.center(g, f, "Nothing found.", contentX() + contentW() / 2, listY() + 30, Ui.MUTE);
		}
		foot(g, slot == Cosmetics.Slot.MINIME ? "Right-click a Mini Me to pick whose skin it has."
				: overStyle ? "Look of " + hoverItem.name() + " - other JenoXx players see it like this too."
				: "Pick the look of every cosmetic on its tile: Real or Pixel.", overStyle ? Ui.TEXT : Ui.MUTE);
	}

	private static final String[] STYLES = {"Real", "Pixel"}, ALL_STYLES = {"All Real", "All Pixel"};
	/** Rechter Rand eines Teils im Schalter der Kachel. */
	private static int styleEdge(int[] r, int i) {
		return r[0] + 6 + (i < 0 ? 2 : i == 1 ? r[2] - 14 : (r[2] - 12) / 2);
	}

	/** Look-Schalter unten in einer Kachel: 0 = Real, 2 = Pixel, -1 = Maus woanders. */
	private static int styleAt(int[] r, int cy, double mx, double my) {
		return !Ui.in(mx, my, r[0] + 5, cy + r[3] - 21, r[2] - 10, 17) ? -1 : mx < styleEdge(r, 0) ? 0 : 2;
	}

	private void styleSwitch(GuiGraphicsExtractor g, int[] r, int cy, int now, int over, String[] names) {
		int x = r[0] + 6, y = cy + r[3] - 20, w = r[2] - 12;
		Ui.fill(g, x, y, w, 15, 7, Ui.FIELD);
		Ui.ring(g, x, y, w, 15, 7, Ui.LINE);
		for (int i = 0; i < 2; i++) {
			int sx = styleEdge(r, i - 1), sw = styleEdge(r, i) - sx;
			if (i * 2 == now) {
				Ui.fill(g, sx, y + 2, sw, 11, 5, Ui.BLUE);
			} else if (i * 2 == over) {
				Ui.fill(g, sx, y + 2, sw, 11, 5, Ui.TILE_HOVER);
			}
			String s = names[i];
			float k = Math.min(0.8f, (sw - 3f) / Ui.width(font, names[1]));
			Ui.textScaled(g, font, s, Ui.REG, sx + sw / 2f - Ui.width(font, s) * k / 2, y + 7.5f - 4.2f * k, i * 2 == now ? Ui.ON_ACCENT : i * 2 == over ? Ui.TEXT : Ui.DIM, k);
		}
	}

	/** Alle Cosmetics auf einmal umstellen (unter der Figur, solange nichts anderes gezeigt wird). */
	private boolean styleControl() {
		return tab == 0 && hoverItem == null && !petControl();
	}

	private int styleW() {
		return Math.min(previewW() - 10, Ui.segmentedWidth(font, STYLES));
	}

	private void foot(GuiGraphicsExtractor g, String s, int color) {
		Ui.textScaled(g, font, Ui.fit(font, s, (int) (contentW() / 0.76f)), Ui.REG, contentX() + 1, footerY() + 1, color, 0.76f);
	}

	private void renderEmotes(GuiGraphicsExtractor g, int mx, int my) {
		var f = font;
		String key = Settings.CL_EMOTE_KEY.isKeyBound() ? Settings.CL_EMOTE_KEY.display() : "-";
		List<Emotes.Emote> all = emoteList();
		Emotes.Emote cur = Emotes.current();
		scroll = GLIDE.step(scroll, maxScroll());
		g.enableScissor(contentX() - 2, listY(), contentX() + contentW() + 2, listBottom());
		for (int i = 0; i < all.size(); i++) {
			Emotes.Emote e = all.get(i);
			int[] r = card(i, EMO_W, EMO_H);
			int cy = r[1] - scroll;
			boolean hov = inList(mx, my) && Ui.in(mx, my, r[0], cy, r[2], r[3]);
			boolean playing = Emotes.playing(e);
			if (hov) {
				hoverEmote = e;
				lastEmote = e;
			}
			if (cy + r[3] < listY() || cy > listBottom()) {
				continue;
			}
			Ui.iosTile(g, r[0], cy, r[2], r[3], 16, hoverAnim("emo:" + e.id(), hov), playing ? 1f : 0f);
			// kleine Figur fuehrt das Emote in Schleife vor
			if (!EmotePreview.draw(g, i, e, s(r[0] + 2), s(cy + 4), s(r[0] + r[2] - 2), s(cy + r[3] - 26), s((r[3] - 26) * 2 / 5), 0.3f)) {
				Ui.center(g, f, "?", r[0] + r[2] / 2, cy + r[3] / 2 - 14, Ui.MUTE);
			}
			Ui.textScaled(g, f, Ui.fit(f, e.name(), (int) ((r[2] - 14) / 0.88f)), Ui.BOLD, r[0] + 9, cy + r[3] - 25, Ui.TEXT, 0.88f);
			boolean own = Plus.ownsEmote(e.id());
			Ui.textScaled(g, f, !own ? Plus.euro(Plus.myPrice("emote:" + e.id())) : playing ? "Playing" : Emotes.kind(e), Ui.REG,
					r[0] + 9, cy + r[3] - 13, !own ? GOLD() : playing ? Ui.TEXT : Ui.MUTE, 0.78f);
			if (EmoteSound.has(e.id()) && Settings.CO_EMOTE_SOUND.get() < 3) {
				note(g, r[0] + r[2] - 15, cy + r[3] - 15, hov ? Ui.TEXT : Ui.MUTE);
			}
			boolean star = Emotes.onWheel(e);
			boolean starHov = hov && Ui.in(mx, my, r[0] + r[2] - 20, cy + 2, 18, 18);
			if (star || hov) {
				Ui.icon(g, "star", r[0] + r[2] - 16, cy + 6, 9, star ? GOLD() : (starHov ? Ui.TEXT : Ui.MUTE));
			}
		}
		g.disableScissor();
		scrollbar(g);
		String foot = cur != null ? "Playing " + cur.name() + " - move to stop" : minecraft.player == null
				? "Join a world to play emotes" : "In game: hold " + key + " for the emote wheel";
		if (all.isEmpty()) {
			Ui.center(g, f, emoteCat == 1 ? "No favourites yet - click the star on an emote." : "Nothing found.", contentX() + contentW() / 2, listY() + 30, Ui.MUTE);
		}
		foot(g, foot + "  -  star = favourite (" + Emotes.wheel().size() + "/8 on the wheel)", cur != null ? Ui.TEXT : Ui.MUTE);
	}

	/** Kleine Musiknote: dieses Emote hat Ton. */
	private static void note(GuiGraphicsExtractor g, int x, int y, int color) {
		g.fill(x + 2, y, x + 7, y + 1, color);
		g.fill(x + 2, y + 1, x + 3, y + 6, color);
		g.fill(x + 6, y + 1, x + 7, y + 5, color);
		g.fill(x, y + 5, x + 2, y + 7, color);
		g.fill(x + 4, y + 4, x + 6, y + 6, color);
	}

	private void renderSkins(GuiGraphicsExtractor g, int mx, int my) {
		var f = font;
		int dy = contentY() + 26;
		Ui.iosTile(g, contentX(), dy, contentW(), 34, 12, 0f, 0.1f);
		int statusColor = statusError ? Ui.RED : Ui.GREEN;
		if (found != null) {
			drawSkinFront(g, found, contentX() + 8, dy + 1, 1);
			Ui.text(g, f, Ui.fit(f, found.owner(), 86), contentX() + 30, dy + 7, Ui.TEXT);
			if (!status.isEmpty()) {
				Ui.text(g, f, Ui.fit(f, status, 86), contentX() + 30, dy + 19, statusColor);
			} else {
				Ui.text(g, f, found.slim() ? "Slim arms" : "Classic arms", contentX() + 30, dy + 19, Ui.DIM);
			}
		} else {
			String info = !status.isEmpty() ? status : "Pick a skin below or type a player name.";
			Ui.textScaled(g, f, Ui.fit(f, info, (int) ((contentW() - 20) / 0.85f)), Ui.REG, contentX() + 10, dy + 13, !status.isEmpty() ? statusColor : Ui.DIM, 0.85f);
		}
		java.util.List<String> names = galleryNames();
		if (names.isEmpty()) {
			Ui.text(g, f, Ui.fit(f, skinList == 1 ? "No favourites yet - pick a skin and click the star." : "Skins you use show up here.", contentW()),
					contentX(), galleryY() + 6, Ui.MUTE);
			return;
		}
		skinScroll = SKIN_GLIDE.step(skinScroll, maxSkinScroll());
		g.enableScissor(contentX() - 2, galleryY(), contentX() + contentW() + 2, galleryBottom());
		for (int i = 0; i < names.size(); i++) {
			int[] r = skinCard(i);
			if (r[1] + r[3] < galleryY() || r[1] > galleryBottom()) {
				continue;
			}
			String n = names.get(i);
			boolean sel = found != null && found.owner().equalsIgnoreCase(n);
			boolean hov = Ui.in(mx, my, r[0], r[1], r[2], r[3]) && my >= galleryY() && my < galleryBottom();
			Ui.iosTile(g, r[0], r[1], r[2], r[3], 12, hoverAnim("skin:" + n, hov), sel ? 1f : 0f);
			SkinTools.Skin sk = SkinGallery.get(n);
			if (sk != null) {
				int sc = skinScale();
				drawSkinFront(g, sk, r[0] + r[2] / 2 - 8 * sc, r[1] + 5, sc);
			} else {
				Ui.center(g, f, SkinGallery.failed(n) ? "?" : "...", r[0] + r[2] / 2, r[1] + 34, Ui.MUTE);
			}
			Ui.center(g, f, Ui.fit(f, n, r[2] - 6), r[0] + r[2] / 2, r[1] + r[3] - 12, Ui.TEXT);
			if (SkinGallery.isFavourite(n)) {
				Ui.icon(g, "star", r[0] + r[2] - 12, r[1] + 4, 8, GOLD());
			}
		}
		g.disableScissor();
	}

	/** Vorderansicht eines Skins aus einzelnen Pixeln (keine Textur noetig - gleich in jeder Version). */
	private static void drawSkinFront(GuiGraphicsExtractor g, SkinTools.Skin s, int x, int y, int sc) {
		boolean tall = s.height() >= 64;
		int arm = s.slim() ? 3 : 4;
		blitPart(g, s, 8, 8, 8, 8, x + 4 * sc, y, sc, false);
		blitPart(g, s, 40, 8, 8, 8, x + 4 * sc, y, sc, false);
		blitPart(g, s, 20, 20, 8, 12, x + 4 * sc, y + 8 * sc, sc, false);
		if (tall) {
			blitPart(g, s, 20, 36, 8, 12, x + 4 * sc, y + 8 * sc, sc, false);
		}
		blitPart(g, s, 44, 20, arm, 12, x + (4 - arm) * sc, y + 8 * sc, sc, false);
		if (tall) {
			blitPart(g, s, 44, 36, arm, 12, x + (4 - arm) * sc, y + 8 * sc, sc, false);
			blitPart(g, s, 36, 52, arm, 12, x + 12 * sc, y + 8 * sc, sc, false);
			blitPart(g, s, 52, 52, arm, 12, x + 12 * sc, y + 8 * sc, sc, false);
		} else {
			blitPart(g, s, 44, 20, arm, 12, x + 12 * sc, y + 8 * sc, sc, true);
		}
		blitPart(g, s, 4, 20, 4, 12, x + 4 * sc, y + 20 * sc, sc, false);
		if (tall) {
			blitPart(g, s, 4, 36, 4, 12, x + 4 * sc, y + 20 * sc, sc, false);
			blitPart(g, s, 20, 52, 4, 12, x + 8 * sc, y + 20 * sc, sc, false);
			blitPart(g, s, 4, 52, 4, 12, x + 8 * sc, y + 20 * sc, sc, false);
		} else {
			blitPart(g, s, 4, 20, 4, 12, x + 8 * sc, y + 20 * sc, sc, true);
		}
	}

	private static void blitPart(GuiGraphicsExtractor g, SkinTools.Skin s, int u, int v, int w, int h, int x, int y, int sc, boolean mirror) {
		for (int i = 0; i < w; i++) {
			for (int j = 0; j < h; j++) {
				int c = s.pixel(u + (mirror ? w - 1 - i : i), v + j);
				if ((c >>> 24) > 16) {
					g.fill(x + i * sc, y + j * sc, x + (i + 1) * sc, y + (j + 1) * sc, c | 0xFF000000);
				}
			}
		}
	}

	// ---------- Eingaben ----------

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		In.mods = jxEvent.modifiers();
		return super.mouseReleased(In.mb(jxEvent.x() / uiScale, jxEvent.y() / uiScale, jxEvent.button()));
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		In.mods = jxEvent.modifiers();
		return super.mouseDragged(In.mb(jxEvent.x() / uiScale, jxEvent.y() / uiScale, jxEvent.button()), dx / uiScale, dy / uiScale);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (tab != 2) {
			GLIDE.wheel(scroll, -scrollY * 46, maxScroll());
			return true;
		}
		SKIN_GLIDE.wheel(skinScroll, -scrollY * 46, maxSkinScroll());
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
		if (super.mouseClicked(In.mb(mx, my, button), In.dbl)) {
			return true;
		}
		int nav = button == 0 ? frame.sidebarHit(mx, my) : 0;
		if (nav != 0) {
			if (nav != (emotes ? MenuFrame.NAV_EMOTES : MenuFrame.NAV_COSMETICS)) {
				MenuFrame.navigate(nav, parent);
			}
			return true;
		}
		int t = emotes ? -1 : Ui.segmentAt(font, catX(), py + 16, Ui.segmentedWidth(font, LOOK_TABS), 20, LOOK_TABS, mx, my);
		if (t >= 0 && tabFrom(t) != tab) {
			tab = tabFrom(t);
			scroll = 0;
			query = "";
			catAnim = -1;
			rebuildWidgets();
			return true;
		}
		for (int i = 0; i < categories().length; i++) {
			if (Ui.in(mx, my, catX(), catY() + i * catH(), catW(), catH() - 2)) {
				pickCategory(i);
				MenuFrame.click();
				return true;
			}
		}
		if (petControl()) {
			int sw = Math.min(previewW() - 10, Ui.segmentedWidth(font, PET_MODES));
			int m = Ui.segmentAt(font, previewX() + previewW() / 2 - sw / 2, figureBottom() + 21, sw, 18, PET_MODES, mx, my);
			if (m >= 0) {
				Settings.CO_PET_MODE.set(m + 1);
				Settings.save();
				MenuFrame.click();
				return true;
			}
		}
		if (styleControl()) {
			int m = Ui.segmentAt(font, previewX() + previewW() / 2 - styleW() / 2, figureBottom() + 21, styleW(), 18, STYLES, mx, my);
			if (m >= 0) {
				Cosmetics.setAllStyle(m * 2);
				MenuFrame.click();
				return true;
			}
		}
		if (tab == 2) {
			if (my >= galleryY() && my < galleryBottom()) {
				java.util.List<String> names = galleryNames();
				for (int i = 0; i < names.size(); i++) {
					int[] r = skinCard(i);
					if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
						SkinTools.Skin sk = SkinGallery.get(names.get(i));
						if (sk != null) {
							found = sk;
							lastName = sk.owner();
							setStatus("", false);
							if (button == 1) {
								SkinGallery.toggleFavourite(sk.owner());
							}
							rebuildWidgets();
						}
						return true;
					}
				}
			}
			return false;
		}
		if (tab == 0) {
			if (!inList(mx, my)) {
				return false;
			}
			if (sets()) {
				for (int i = 0; i < Cosmetics.SETS.size(); i++) {
					int[] r = card(setBase() + i, SET_MIN_W, SET_H);
					if (Ui.in(mx, my, r[0], r[1] - scroll, r[2], r[3])) {
						Cosmetics.Set set = Cosmetics.SETS.get(i);
						if (setLook(set.pieces(), r, r[1] - scroll, mx, my)) {
							return true;
						}
						if (!Cosmetics.owns(set)) {
							minecraft.gui.setScreen(new BuyScreen(this, "set:" + set.id(), set.name(), set.desc()));
						} else {
							Cosmetics.toggle(set);
						}
						return true;
					}
				}
				List<Cosmetics.Outfit> outfits = Cosmetics.outfits();
				int base = 0;
				for (int i = 0; i < outfits.size(); i++) {
					int[] r = card(base + i, SET_MIN_W, SET_H);
					int cy = r[1] - scroll;
					if (Ui.in(mx, my, r[0] + r[2] - 18, cy + 3, 14, 14)) {
						Cosmetics.deleteOutfit(i);
						clampScroll();
						return true;
					}
					if (Ui.in(mx, my, r[0], cy, r[2], r[3])) {
						if (button == 0 && setLook(outfits.get(i).pieces(), r, cy, mx, my)) {
							return true;
						}
						if (button == 1) {
							Cosmetics.updateOutfit(i);
						} else {
							Cosmetics.toggle(outfits.get(i));
						}
						return true;
					}
				}
				if (outfits.size() < Cosmetics.maxOutfits()) {
					int[] r = card(base + outfits.size(), SET_MIN_W, SET_H);
					if (Ui.in(mx, my, r[0], r[1] - scroll, r[2], r[3])) {
						Cosmetics.saveOutfit();
						return true;
					}
				}
				return false;
			}
			List<Cosmetics.Item> items = items();
			for (int i = 0; i < items.size(); i++) {
				int[] r = card(i, COS_W, COS_H);
				if (Ui.in(mx, my, r[0], r[1] - scroll, r[2], r[3])) {
					Cosmetics.Item it = items.get(i);
					if (button == 1 && it.slot() == Cosmetics.Slot.MINIME) {
						// Rechtsklick: welcher Spieler (Skin) der Mini Me ist
						minecraft.gui.setScreen(new NamePromptScreen(this, "MINI ME", "Type a player name - the Mini Me gets their skin.",
								MiniMe.localName(), name -> {
									MiniMe.setLocalName(name);
									MiniMe.forget(MiniMe.localName());
									if (!Cosmetics.equipped(it)) {
										Cosmetics.toggle(it);
									}
								}));
						return true;
					}
					int look = styleAt(r, r[1] - scroll, mx, my);
					if (Cosmetics.hasStyles(it) && (button == 1 || look >= 0)) {
						Cosmetics.setStyle(it.id(), look >= 0 ? look : 2 - Cosmetics.style(it.id()));
						MenuFrame.click();
						return true;
					}
					if (!Plus.owns(it.id())) {
						minecraft.gui.setScreen(new BuyScreen(this, "item:" + it.id(), it.name(), it.desc()));
						return true;
					}
					Cosmetics.toggle(it);
					return true;
				}
			}
		} else if (tab == 1 && inList(mx, my)) {
			List<Emotes.Emote> all = emoteList();
			for (int i = 0; i < all.size(); i++) {
				Emotes.Emote e = all.get(i);
				int[] r = card(i, EMO_W, EMO_H);
				int cy = r[1] - scroll;
				if (!Ui.in(mx, my, r[0], cy, r[2], r[3])) {
					continue;
				}
				if (button == 1 || Ui.in(mx, my, r[0] + r[2] - 20, cy + 2, 18, 18)) {
					Emotes.toggleWheel(e);
				} else if (Emotes.playing(e)) {
					Emotes.stop();
				} else if (!Plus.ownsEmote(e.id())) {
					minecraft.gui.setScreen(new BuyScreen(this, "emote:" + e.id(), e.name(), "Emote with its own effects - other JenoXx players see it too"));
				} else {
					Emotes.play(e.id());
				}
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		EmotePreview.clear();
		CosmeticTiles.clear();
		Cosmetics.tryOn = null;
		super.removed();
	}

	@Override
	public void onClose() {
		Settings.save();
		minecraft.gui.setScreen(parent);
	}
}
