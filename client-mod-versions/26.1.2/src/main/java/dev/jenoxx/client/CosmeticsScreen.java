package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Cosmetics-Menue (T-Shirt-Knopf im HUD-Editor): Cosmetics anlegen, Emotes abspielen / aufs Rad legen,
 * Skins von anderen Spielern uebernehmen oder eigene hochladen. Links eine Live-Vorschau des eigenen Spielers.
 * Passt sich an kleine Fenster an (Reiter brechen um, Listen scrollen).
 */
public final class CosmeticsScreen extends Screen {
	static int tab = 0;
	/** Gewaehlte Kategorie; null = Sets. */
	private static Cosmetics.Slot slot = null;

	private static String[] categories() {
		Cosmetics.Slot[] s = Cosmetics.Slot.values();
		String[] out = new String[s.length + 1];
		out[0] = "Sets & Outfits";
		for (int i = 0; i < s.length; i++) {
			out[i + 1] = s[i].title;
		}
		return out;
	}

	private static Cosmetics.Slot slotAt(int i) {
		return i == 0 ? null : Cosmetics.Slot.values()[i - 1];
	}
	private static int scroll = 0;

	private final Screen parent;
	private int px, py, pw, ph;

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
		if (mc.screen == null) {
			mc.setScreen(new CosmeticsScreen(null));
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
	private static final String[] EMOTE_TABS = {"Emotes"};

	private String[] tabs() {
		return emotes ? EMOTE_TABS : LOOK_TABS;
	}

	/** Position des aktiven Reiters in der Leiste (tab: 0 Cosmetics, 1 Emotes, 2 Skins). */
	private int tabIdx() {
		return emotes ? 0 : (tab == 2 ? 1 : 0);
	}

	private int tabFrom(int i) {
		return emotes ? 1 : (i == 1 ? 2 : 0);
	}

	// ---------- Layout ----------

	private int previewW() {
		return pw < 470 ? 104 : 140;
	}

	private int contentX() {
		return px + previewW() + 16;
	}

	private int contentW() {
		return pw - previewW() - 30;
	}

	private int contentY() {
		return py + 40;
	}

	private int footerY() {
		return py + ph - 16;
	}

	/** Kategorie-Chips (brechen bei wenig Platz um): {x, y, w} je Platz. */
	private List<int[]> chips() {
		List<int[]> out = new ArrayList<>();
		int x = contentX();
		int y = contentY();
		for (String title : categories()) {
			int w = Ui.width(font, title) + 14;
			if (x + w > contentX() + contentW() && x > contentX()) {
				x = contentX();
				y += 20;
			}
			out.add(new int[]{x, y, w});
			x += w + 4;
		}
		return out;
	}

	private int listY() {
		if (tab == 0) {
			List<int[]> c = chips();
			return c.get(c.size() - 1)[1] + 22;
		}
		return contentY() + 16;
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

	private static final int COS_W = 84, COS_H = 104, EMO_H = 88, SET_H = 76, SET_MIN_W = 220;

	private int contentHeight() {
		if (tab == 0) {
			if (slot == null) {
				int n = setCards();
				return (n + columns(SET_MIN_W) - 1) / columns(SET_MIN_W) * (SET_H + 5);
			}
			int n = Cosmetics.items(slot).size();
			return (n + columns(COS_W) - 1) / columns(COS_W) * (COS_H + 5);
		}
		int n = Emotes.ALL.size();
		return (n + columns(92) - 1) / columns(92) * (EMO_H + 5);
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
			Ui.fill(g, px, y, size, size, 6, 0x1CFFFFFF);
			CosmeticThumbs.draw(g, id, px + 1, y + 1, size - 2);
			if (!CosmeticThumbs.has(id)) {
				Cosmetics.Item it = Cosmetics.item(id);
				String t = it != null && !it.name().isEmpty() ? it.name().substring(0, 1) : "?";
				Ui.center(g, f, t, px + size / 2, y + 10, Ui.DIM);
			}
			i++;
		}
		if (shown < n) {
			int px = x + shown * step;
			Ui.fill(g, px, y, size, size, 6, 0x1CFFFFFF);
			Ui.center(g, f, "+" + (n - shown), px + size / 2, y + 10, Ui.DIM);
		}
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

	private void clampScroll() {
		int max = Math.max(0, contentHeight() - (listBottom() - listY()));
		scroll = Math.max(0, Math.min(scroll, max));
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
		int vw = (int) (width / uiScale), vh = (int) (height / uiScale);
		pw = Math.min(Math.max(600, (int) (vw * 0.78)), vw - 16);
		ph = Math.min(Math.max(340, (int) (vh * 0.8)), vh - 16);
		px = (vw - pw) / 2;
		py = (vh - ph) / 2;
		clampScroll();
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
		return contentY() + 82;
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

	private void clampSkinScroll() {
		int rows = (galleryNames().size() + skinCols() - 1) / skinCols();
		int max = Math.max(0, rows * (skinH() + 6) - (galleryBottom() - galleryY()));
		skinScroll = Math.max(0, Math.min(skinScroll, max));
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
			super.extractBackground(g, mouseX, mouseY, partialTick);
			g.pose().pushMatrix();
			g.pose().scale(uiScale, uiScale);
			drawFrame(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale));
			g.pose().popMatrix();
			return;
		}
		g.pose().pushMatrix();
		g.pose().scale(1f / uiScale, 1f / uiScale);
		super.extractBackground(g, Math.round(mouseX * uiScale), Math.round(mouseY * uiScale), partialTick);
		g.pose().popMatrix();
		drawFrame(g, mouseX, mouseY);
	}

	private boolean inScaled;

	/** 3D-Figuren werden ab 1.21.6 ausserhalb der Skalierung gezeichnet: Koordinaten selbst umrechnen. */
	private int s(int v) {
		return Math.round(v * uiScale);
	}

	/** Panel (und Seitenleiste) in Menue-Koordinaten. */
	private void drawFrame(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Ui.shadow(g, px, py, pw, ph, 18);
		Ui.box(g, px, py, pw, ph, 18, 0xCC0A0C12, 0x24FFFFFF);
		g.enableScissor(px, py, px + pw, py + ph);
		Ui.glow(g, px + 8 + previewW() / 2, py + ph / 2, previewW(), Ui.blue(0x14));
		g.disableScissor();
		Ui.box(g, px + 8, py + 8, previewW(), ph - 16, 12, 0x0AFFFFFF, 0x16FFFFFF);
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
		int pcx = px + 8 + previewW() / 2;
		Ui.center(g, f, Ui.fit(f, emotes ? "JenoXx Emotes" : "JenoXx Cosmetics", previewW() - 8), pcx, py + 16, Ui.TEXT);
		if (minecraft.player != null) {
			int x1 = px + 12, y1 = py + 30, x2 = px + 4 + previewW(), y2 = py + ph - 26;
			// Maus in der Vorschau: Spieler folgt ihr, sonst dreht er sich langsam hin und her (Fluegel, Umhang ... von allen Seiten)
			boolean inPreview = mouseX >= x1 && mouseX < x2 && mouseY >= y1 && mouseY < y2;
			float t = animTime();
			int lookX = inPreview ? mouseX : pcx + Math.round((float) Math.sin(t * 0.7f) * 140f);
			int lookY = inPreview ? mouseY : y1 + (y2 - y1) / 3 + Math.round((float) Math.sin(t * 0.45f) * 12f);
			// Emotes-Reiter: Maus auf einer Kachel = gross vorfuehren (solange du selbst kein Emote spielst)
			Emotes.Emote show = tab == 1 && Emotes.current() == null ? hoverEmote : null;
			if (show == null || !EmotePreview.draw(g, 60, show, s(x1), s(y1), s(x2), s(y2), s(Math.max(24, Math.min(60, (y2 - y1) / 3))), (float) Math.sin(t * 0.7f) * 0.5f)) {
				InventoryScreen.extractEntityInInventoryFollowsMouse(g, s(x1), s(y1), s(x2), s(y2), s(Math.max(24, Math.min(60, (y2 - y1) / 3))),
						0.0625f, s(lookX), s(lookY), minecraft.player);
			}
			Ui.center(g, f, Ui.fit(f, "Hover here to turn", previewW() - 8), pcx, py + ph - 22, Ui.MUTE);
		} else {
			Ui.center(g, f, "Join a world", pcx, py + ph / 2 - 10, Ui.DIM);
			Ui.center(g, f, "for the preview", pcx, py + ph / 2 + 2, Ui.DIM);
		}

		int tw = Ui.segmentedWidth(f, tabs());
		Ui.segmented(g, f, contentX(), py + 12, tw, 20, tabs(), tabIdx(), mouseX, mouseY);
		Ui.iconButton(g, "close", px + pw - 28, py + 12, 20, Ui.in(mouseX, mouseY, px + pw - 28, py + 12, 20, 20), 0x40FFFFFF, Ui.DIM);

		switch (tab) {
			case 0 -> renderCosmetics(g, mouseX, mouseY);
			case 1 -> renderEmotes(g, mouseX, mouseY);
			default -> renderSkins(g, mouseX, mouseY);
		}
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
		List<int[]> chips = chips();
		String[] cats = categories();
		for (int i = 0; i < cats.length; i++) {
			int[] c = chips.get(i);
			boolean sel = slotAt(i) == slot;
			boolean hov = Ui.in(mx, my, c[0], c[1], c[2], 16);
			Ui.box(g, c[0], c[1], c[2], 16, 8, sel ? 0x2CFFFFFF : (hov ? Ui.CARD_HOVER : Ui.CARD), 0);
			Ui.center(g, f, cats[i], c[0] + c[2] / 2, c[1] + 4, 0xFFFFFFFF);
		}
		g.enableScissor(contentX() - 2, listY(), contentX() + contentW() + 2, listBottom());
		if (slot == null) {
			// Sets: Karte mit Akzentfarbe, ein Klick legt alle Teile an
			for (int i = 0; i < Cosmetics.SETS.size(); i++) {
				Cosmetics.Set set = Cosmetics.SETS.get(i);
				int[] r = card(setBase() + i, SET_MIN_W, SET_H);
				int cy = r[1] - scroll;
				boolean on = Cosmetics.wearing(set);
				boolean hov = inList(mx, my) && Ui.in(mx, my, r[0], cy, r[2], r[3]);
				int accent = set.color();
				Ui.box(g, r[0], cy, r[2], r[3], 9, on ? (accent & 0xFFFFFF) | 0x55000000 : (hov ? Ui.CARD_HOVER : Ui.CARD),
						on ? (accent & 0xFFFFFF) | 0xC0000000 : Ui.CARD_RING);
				Ui.fill(g, r[0] + 4, cy + 5, 3, r[3] - 10, 1, accent);
				Ui.text(g, f, Ui.fit(f, set.name(), r[2] - 18), r[0] + 11, cy + 5, Ui.TEXT);
				Ui.text(g, f, Ui.fit(f, set.desc(), r[2] - 18), r[0] + 11, cy + 17, Ui.DIM);
				pieceStrip(g, f, set.pieces(), r[0] + 11, cy + 30, r[2] - 18);
				boolean locked = !Cosmetics.owns(set);
				String state = locked ? "★ " + Plus.euro(Plus.myPrice("set:" + set.id())) + " - click to buy"
						: on ? "Wearing all - click to remove" : set.pieces().size() + " pieces - click to wear";
				Ui.text(g, f, Ui.fit(f, state, r[2] - 18), r[0] + 11, cy + 63, locked ? 0xFFFFD27A : on ? 0xFF000000 | (accent & 0xFFFFFF) : Ui.MUTE);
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
				Ui.box(g, r[0], cy, r[2], r[3], 9, on ? Ui.blue(0x55) : (hov ? Ui.CARD_HOVER : Ui.CARD), on ? Ui.blue(0xC0) : Ui.CARD_RING);
				Ui.text(g, f, Ui.fit(f, o.name(), r[2] - 34), r[0] + 11, cy + 5, Ui.TEXT);
				Ui.text(g, f, Ui.fit(f, pieceNames(o.pieces()), r[2] - 18), r[0] + 11, cy + 17, Ui.DIM);
				pieceStrip(g, f, o.pieces(), r[0] + 11, cy + 30, r[2] - 18);
				String state = on ? "Wearing - click to take off" : hov ? "Click: wear - right-click: save current" : o.pieces().size() + " pieces - click to wear";
				Ui.text(g, f, Ui.fit(f, state, r[2] - 18), r[0] + 11, cy + 63, on ? Ui.BLUE_TEXT : Ui.MUTE);
				// Loeschen (x oben rechts)
				boolean xh = inList(mx, my) && Ui.in(mx, my, r[0] + r[2] - 18, cy + 3, 14, 14);
				Ui.center(g, f, "x", r[0] + r[2] - 11, cy + 5, xh ? 0xFFFF6B6B : Ui.MUTE);
			}
			if (outfits.size() < Cosmetics.maxOutfits()) {
				int[] r = card(base + outfits.size(), SET_MIN_W, SET_H);
				int cy = r[1] - scroll;
				boolean hov = inList(mx, my) && Ui.in(mx, my, r[0], cy, r[2], r[3]);
				boolean empty = Cosmetics.local().isEmpty();
				Ui.box(g, r[0], cy, r[2], r[3], 9, hov && !empty ? Ui.CARD_HOVER : 0x18FFFFFF, Ui.CARD_RING);
				Ui.text(g, f, "+ Save current outfit", r[0] + 11, cy + 25, empty ? Ui.MUTE : Ui.TEXT);
				Ui.text(g, f, Ui.fit(f, empty ? "Pick some cosmetics in the other tabs first" : "Saves everything you wear right now", r[2] - 18),
						r[0] + 11, cy + 39, Ui.DIM);
			}
			g.disableScissor();
			scrollbar(g);
			Ui.text(g, f, Ui.fit(f, "Sets and your own outfits: one click equips everything.", contentW()), contentX(), footerY(), Ui.MUTE);
			return;
		}
		List<Cosmetics.Item> items = Cosmetics.items(slot);
		for (int i = 0; i < items.size(); i++) {
			Cosmetics.Item it = items.get(i);
			int[] r = card(i, COS_W, COS_H);
			int cy = r[1] - scroll;
			boolean on = Cosmetics.equipped(it);
			boolean hov = inList(mx, my) && Ui.in(mx, my, r[0], cy, r[2], r[3]);
			Ui.box(g, r[0], cy, r[2], r[3], 9, on ? Ui.blue(0x55) : (hov ? Ui.CARD_HOVER : Ui.CARD), on ? Ui.blue(0xC0) : Ui.CARD_RING);
			// Bild des Cosmetics (vorgerendert, wie im Shop auf der Webseite), darunter Name und Zustand
			int pic = Math.min(r[2] - 12, COS_H - 34);
			int picX = r[0] + (r[2] - pic) / 2;
			Ui.fill(g, r[0] + 4, cy + 4, r[2] - 8, pic + 4, 7, on ? Ui.blue(0x30) : 0x16FFFFFF);
			// schwebt leicht; beim Drueberfahren sanft groesser
			float grow = hoverAnim(it.id(), hov);
			int g2 = Math.round(grow * 8f) & ~1;
			int bob = Math.round((float) Math.sin(animTime() * 2.1f + i * 0.85f) * 1.6f * (1f - grow));
			CosmeticThumbs.draw(g, it.id(), picX - g2 / 2, cy + 6 - g2 / 2 + bob, pic + g2);
			boolean locked = !Plus.owns(it.id());
			if (locked) {
				Ui.text(g, f, "★", r[0] + r[2] - 14, cy + 7, 0xFFFFD27A);
			}
			Ui.center(g, f, Ui.fit(f, it.name(), r[2] - 8), r[0] + r[2] / 2, cy + pic + 12, Ui.TEXT);
			String desc = locked ? Plus.euro(Plus.myPrice("item:" + it.id())) : on ? "Equipped" : hov ? "Click to wear" : it.desc();
			if (it.slot() == Cosmetics.Slot.MINIME && (on || hov)) {
				desc = "Right-click: skin";
			}
			Ui.center(g, f, Ui.fit(f, desc, r[2] - 8), r[0] + r[2] / 2, cy + pic + 23,
					locked ? 0xFFFFD27A : on ? Ui.BLUE_TEXT : Ui.DIM);
		}
		g.disableScissor();
		scrollbar(g);
		Ui.text(g, f, Ui.fit(f, slot == Cosmetics.Slot.MINIME ? "Right-click a Mini Me to pick whose skin it has."
				: "★ = in the shop. JenoXx players near you see your cosmetics too.", contentW()), contentX(), footerY(), Ui.MUTE);
	}

	private void renderEmotes(GuiGraphicsExtractor g, int mx, int my) {
		var f = font;
		String key = Settings.CL_EMOTE_KEY.isKeyBound() ? Settings.CL_EMOTE_KEY.display() : "-";
		Ui.text(g, f, Ui.fit(f, "Click = play, star = favourite (" + Emotes.wheel().size() + "/8, wheel page 1)", contentW()),
				contentX(), contentY() + 2, Ui.DIM);
		List<Emotes.Emote> all = Emotes.ALL;
		Emotes.Emote cur = Emotes.current();
		hoverEmote = null;
		g.enableScissor(contentX() - 2, listY(), contentX() + contentW() + 2, listBottom());
		for (int i = 0; i < all.size(); i++) {
			Emotes.Emote e = all.get(i);
			int[] r = card(i, 92, EMO_H);
			int cy = r[1] - scroll;
			boolean hov = inList(mx, my) && Ui.in(mx, my, r[0], cy, r[2], r[3]);
			boolean playing = e == cur;
			if (hov) {
				hoverEmote = e;
			}
			if (cy + r[3] < listY() || cy > listBottom()) {
				continue;
			}
			Ui.box(g, r[0], cy, r[2], r[3], 11, playing ? Ui.blue(0x40) : (hov ? Ui.CARD_HOVER : Ui.CARD),
					playing ? Ui.blue(0xC0) : (hov ? 0x40FFFFFF : Ui.CARD_RING));
			// kleine Figur fuehrt das Emote in Schleife vor
			if (!EmotePreview.draw(g, i, e, s(r[0] + 2), s(cy + 2), s(r[0] + r[2] - 2), s(cy + r[3] - 16), s((r[3] - 18) * 2 / 5), 0.3f)) {
				Ui.center(g, f, "?", r[0] + r[2] / 2, cy + r[3] / 2 - 10, Ui.MUTE);
			}
			Ui.fill(g, r[0] + 1, cy + r[3] - 17, r[2] - 2, 16, 10, 0x40000000);
			Ui.center(g, f, Ui.fit(f, e.name(), r[2] - 8), r[0] + r[2] / 2, cy + r[3] - 13, playing ? Ui.BLUE_TEXT : (hov ? Ui.TEXT : Ui.DIM));
			boolean star = Emotes.onWheel(e);
			boolean starHov = hov && Ui.in(mx, my, r[0] + r[2] - 20, cy + 2, 18, 18);
			if (star || hov) {
				Ui.center(g, f, star ? "★" : "☆", r[0] + r[2] - 11, cy + 6, star ? 0xFFFFD54A : (starHov ? Ui.TEXT : Ui.MUTE));
			}
		}
		g.disableScissor();
		scrollbar(g);
		String foot = cur != null ? "Playing " + cur.name() + " - move to stop" : minecraft.player == null
				? "Join a world to play emotes" : "In game: hold " + key + " for the emote wheel";
		Ui.text(g, f, Ui.fit(f, foot, contentW()), contentX(), footerY(), cur != null ? Ui.BLUE_TEXT : Ui.MUTE);
	}

	private void renderSkins(GuiGraphicsExtractor g, int mx, int my) {
		var f = font;
		int dy = contentY() + 26;
		Ui.fill(g, contentX(), dy, contentW(), 34, 8, 0x22FFFFFF);
		int statusColor = statusError ? 0xFFFF7A7A : 0xFF8CE0A8;
		if (found != null) {
			drawSkinFront(g, found, contentX() + 8, dy + 1, 1);
			Ui.text(g, f, Ui.fit(f, found.owner(), 86), contentX() + 30, dy + 7, Ui.TEXT);
			if (!status.isEmpty()) {
				Ui.text(g, f, Ui.fit(f, status, 86), contentX() + 30, dy + 19, statusColor);
			} else {
				Ui.text(g, f, found.slim() ? "Slim arms" : "Classic arms", contentX() + 30, dy + 19, Ui.DIM);
			}
		} else {
			String info = !status.isEmpty() ? status : "Pick a skin below or type a name - JenoXx players see your new skin right away.";
			List<net.minecraft.util.FormattedCharSequence> lines = f.split(Component.literal(info), contentW() - 16);
			for (int i = 0; i < Math.min(2, lines.size()); i++) {
				g.text(f, lines.get(i), contentX() + 8, dy + 7 + i * 10, !status.isEmpty() ? statusColor : Ui.DIM, false);
			}
		}
		int lw = Ui.segmentedWidth(f, SKIN_LISTS);
		Ui.segmented(g, f, contentX(), contentY() + 64, lw, 16, SKIN_LISTS, skinList, mx, my);
		java.util.List<String> names = galleryNames();
		if (names.isEmpty()) {
			Ui.text(g, f, Ui.fit(f, skinList == 1 ? "No favourites yet - pick a skin and click the star." : "Skins you use show up here.", contentW()),
					contentX(), galleryY() + 6, Ui.MUTE);
			return;
		}
		g.enableScissor(contentX() - 2, galleryY(), contentX() + contentW() + 2, galleryBottom());
		for (int i = 0; i < names.size(); i++) {
			int[] r = skinCard(i);
			if (r[1] + r[3] < galleryY() || r[1] > galleryBottom()) {
				continue;
			}
			String n = names.get(i);
			boolean sel = found != null && found.owner().equalsIgnoreCase(n);
			boolean hov = Ui.in(mx, my, r[0], r[1], r[2], r[3]) && my >= galleryY() && my < galleryBottom();
			Ui.box(g, r[0], r[1], r[2], r[3], 8, sel ? Ui.blue(0x55) : hov ? Ui.CARD_HOVER : Ui.CARD, sel ? Ui.blue(0xC0) : Ui.CARD_RING);
			SkinTools.Skin sk = SkinGallery.get(n);
			if (sk != null) {
				int sc = skinScale();
				drawSkinFront(g, sk, r[0] + r[2] / 2 - 8 * sc, r[1] + 5, sc);
			} else {
				Ui.center(g, f, SkinGallery.failed(n) ? "?" : "...", r[0] + r[2] / 2, r[1] + 34, Ui.MUTE);
			}
			Ui.center(g, f, Ui.fit(f, n, r[2] - 6), r[0] + r[2] / 2, r[1] + r[3] - 12, Ui.TEXT);
			if (SkinGallery.isFavourite(n)) {
				Ui.text(g, f, "★", r[0] + r[2] - 11, r[1] + 3, 0xFFFFD27A);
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
			scroll -= (int) Math.round(scrollY * 20);
			clampScroll();
			return true;
		}
		skinScroll -= (int) Math.round(scrollY * 24);
		clampSkinScroll();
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
		if (Ui.in(mx, my, px + pw - 28, py + 12, 20, 20)) {
			onClose();
			return true;
		}
		int tw = Ui.segmentedWidth(font, tabs());
		int t = Ui.segmentAt(font, contentX(), py + 12, tw, 20, tabs(), mx, my);
		if (t >= 0 && tabFrom(t) != tab) {
			tab = tabFrom(t);
			scroll = 0;
			rebuildWidgets();
			return true;
		}
		if (tab == 2) {
			int lw = Ui.segmentedWidth(font, SKIN_LISTS);
			int seg = Ui.segmentAt(font, contentX(), contentY() + 64, lw, 16, SKIN_LISTS, mx, my);
			if (seg >= 0) {
				skinList = seg;
				skinScroll = 0;
				return true;
			}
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
			List<int[]> chips = chips();
			for (int i = 0; i < categories().length; i++) {
				int[] c = chips.get(i);
				if (Ui.in(mx, my, c[0], c[1], c[2], 16)) {
					slot = slotAt(i);
					scroll = 0;
					return true;
				}
			}
			if (!inList(mx, my)) {
				return false;
			}
			if (slot == null) {
				for (int i = 0; i < Cosmetics.SETS.size(); i++) {
					int[] r = card(setBase() + i, SET_MIN_W, SET_H);
					if (Ui.in(mx, my, r[0], r[1] - scroll, r[2], r[3])) {
						Cosmetics.Set set = Cosmetics.SETS.get(i);
						if (!Cosmetics.owns(set)) {
							minecraft.setScreen(new BuyScreen(this, "set:" + set.id(), set.name(), set.desc()));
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
			List<Cosmetics.Item> items = Cosmetics.items(slot);
			for (int i = 0; i < items.size(); i++) {
				int[] r = card(i, COS_W, COS_H);
				if (Ui.in(mx, my, r[0], r[1] - scroll, r[2], r[3])) {
					Cosmetics.Item it = items.get(i);
					if (button == 1 && it.slot() == Cosmetics.Slot.MINIME) {
						// Rechtsklick: welcher Spieler (Skin) der Mini Me ist
						minecraft.setScreen(new NamePromptScreen(this, "MINI ME", "Type a player name - the Mini Me gets their skin.",
								MiniMe.localName(), name -> {
									MiniMe.setLocalName(name);
									MiniMe.forget(MiniMe.localName());
									if (!Cosmetics.equipped(it)) {
										Cosmetics.toggle(it);
									}
								}));
						return true;
					}
					if (!Plus.owns(it.id())) {
						minecraft.setScreen(new BuyScreen(this, "item:" + it.id(), it.name(), it.desc()));
						return true;
					}
					Cosmetics.toggle(it);
					return true;
				}
			}
		} else if (tab == 1 && inList(mx, my)) {
			for (int i = 0; i < Emotes.ALL.size(); i++) {
				Emotes.Emote e = Emotes.ALL.get(i);
				int[] r = card(i, 92, EMO_H);
				int cy = r[1] - scroll;
				if (!Ui.in(mx, my, r[0], cy, r[2], r[3])) {
					continue;
				}
				if (button == 1 || Ui.in(mx, my, r[0] + r[2] - 20, cy + 2, 18, 18)) {
					Emotes.toggleWheel(e);
				} else if (Emotes.current() == e) {
					Emotes.stop();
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
		super.removed();
	}

	@Override
	public void onClose() {
		Settings.save();
		minecraft.setScreen(parent);
	}
}
