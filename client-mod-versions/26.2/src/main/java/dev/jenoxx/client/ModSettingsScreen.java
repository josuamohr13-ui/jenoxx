package dev.jenoxx.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Einstellungsseite eines Moduls: Ein/Aus, Hotkey und alle modulspezifischen Einstellungen. */
public class ModSettingsScreen extends Screen {
	/** Menue wird auf eine feste Groesse skaliert (wirkt wie GUI-Groesse 2). */
	float uiScale = 1f;
	/** Zuletzt geoeffnete Mod (Links-Shift + Rechts-Shift oeffnet sie wieder). */
	public static ClientModule lastModule;
	int vw, vh;

	/** Datei auf das Fenster gezogen (Text & Picture). */
	@Override
	public void onFilesDrop(List<java.nio.file.Path> files) {
		if (module == Settings.TEXT_BOX && !files.isEmpty()) {
			BoxHud.use(files.get(0));
		}
	}

	private static final int ROW_H = 26;
	private static final int HEADER_H = 24;


	private static final int SPECIAL_NONE = 0;
	private static final int SPECIAL_ENABLED = 1;
	private static final int SPECIAL_KEY = 2;
	private static final int SPECIAL_HOOK = 3;
	private static final int SPECIAL_STATUS = 4;

	/** Eine sichtbare Zeile der Liste. */
	private static final class Row {
		final String label;
		final Setting setting;
		final int special;
		final boolean header;
		int y; // Position relativ zum Listenanfang (ohne Scroll)
		ClientModule mod; // Seite "Hotkeys": die Mod, der diese Taste gehoert

		Row(String label, Setting setting, int special, boolean header) {
			this.label = label;
			this.setting = setting;
			this.special = special;
			this.header = header;
		}

		int height() {
			if (setting == Settings.TH_PRESET) {
				return 50;
			}
			return header ? HEADER_H : (special == SPECIAL_HOOK || special == SPECIAL_STATUS ? 18 : ROW_H);
		}
	}

	private final Screen parent;
	private final ClientModule module;
	private int scroll = 0;
	private final Glide glide = new Glide(), pickGlide = new Glide();
	private boolean listeningKey = false;
	private ClientModule listeningMod;
	private Setting listeningSetting;
	private Setting editingText;
	private Setting dragging;

	// Farbwaehler (kleines Fenster ueber der Einstellungsseite)
	private Setting colorTarget;
	private int cpX, cpY;
	private float cpH, cpS, cpL;
	private int cpDrag; // 0 nichts, 1 Farbton, 2 Helligkeit
	private static final int CP_W = 168;
	private static final int CP_H = 112;

	private int px, py, pw, ph;
	private int listX, listY, listW, listH;
	private MenuFrame f;
	private boolean dragBar;
	private int dragGrab;

	// Ausklappliste fuer Auswahl-Einstellungen mit vielen / langen Optionen
	private Setting dropFor;
	private int dropX, dropY, dropW;
	private static final int DROP_ROW = 16;

	/** Von der Suche: zu dieser Einstellung rollen und sie kurz aufleuchten lassen. */
	private Setting focus;
	private long focusAt;

	void focus(Setting s) {
		focus = s;
		focusAt = 0;
	}

	/** Vorschau eingeblendet? (gemerkt, bis das Spiel beendet wird) */
	private static boolean previewOn = true;

	private boolean hasPreview() {
		return Preview.has(module) && f.cw >= 400 && minecraft.level != null;
	}

	private int previewW() {
		return Mth.clamp(f.cw * 34 / 100, 150, 220);
	}

	private void layoutList() {
		listW = f.cw - 8 - (hasPreview() && previewOn ? previewW() + 12 : 0);
	}

	private int previewX() {
		return f.cx + f.cw - previewW();
	}

	private int fpsY;

	/** Kleiner Knopf (Auge) im Kopf: Vorschau zeigen oder verstecken. */
	private int eyeX() {
		return f.cx + f.cw - 8 - (module.pageOnly || module == Settings.WAYPOINTS ? 18 : 108);
	}

	private void drawPreview(GuiGraphicsExtractor g, int mx, int my) {
		if (!hasPreview()) {
			return;
		}
		Ui.iconButton(g, previewOn ? "eye" : "eye_off", eyeX(), f.cy + 2, 18, Ui.in(mx, my, eyeX(), f.cy + 2, 18, 18), Ui.TILE_HOVER, Ui.DIM);
		if (!previewOn) {
			return;
		}
		int row = FpsCheck.can(module) ? 24 : 0, x = previewX(), w = previewW(), h = Math.min(w * 3 / 4, listH - 22 - row);
		Ui.iosTile(g, x, listY + 1, w, h + 24 + row, 18, 0f, 0.3f);
		if (row > 0) {
			fpsY = listY + h + 23;
			FpsCheck.draw(g, font, module, x + 6, fpsY, w - 12, Ui.in(mx, my, x + 6, fpsY, w - 12, 20));
		}
		// Maus ueber einer Auswahl: gleich zeigen, wie sie aussehen wuerde
		Setting s = hoverSetting;
		int keep = s == null ? 0 : s.get();
		if (s != null) {
			s.set(hoverOption);
			Preview.picking = s;
		}
		try {
			Preview.draw(g, font, module, x + 5, listY + 6, w - 10, h - 4);
		} finally {
			if (s != null) {
				s.set(keep);
				Preview.picking = null;
			}
		}
		Ui.fill(g, x + 12, listY + h + 10, 5, 5, 2, s != null ? Ui.BLUE : Ui.GREEN);
		String what = s != null ? s.type == Setting.Type.BOOL ? s.label + ": " + (hoverOption == 1 ? "on" : "off") : s.choices[hoverOption] : "Live preview";
		Ui.textScaled(g, font, Ui.fit(font, what, (int) ((w - 30) / 0.8f)), Ui.REG, x + 21, listY + h + 9.5f, s != null ? Ui.TEXT : Ui.DIM, 0.8f);
	}

	/** Moeglichkeit unter der Maus (Schalter mit mehreren Feldern oder Ausklappliste); null = keine. */
	private Setting hoverSetting;
	private int hoverOption;

	private void findHover(List<Row> rows, int mx, int my) {
		hoverSetting = null;
		if (dropFor != null) {
			int i = dropFor.pictures ? -1 : dropAt(mx, my);
			if (i >= 0) {
				hoverSetting = dropFor;
				hoverOption = i;
			}
			return;
		}
		if (colorTarget != null || dragBar || !inList(mx, my)) {
			return;
		}
		for (Row r : rows) {
			if (r.setting != null && !r.header && r.setting.type == Setting.Type.CHOICE && r.setting != Settings.TH_PRESET && segmentedChoice(r.setting)) {
				int[] c = controlRect(r);
				int i = in(mx, my, c[0], c[1], c[2], c[3]) ? Ui.segmentAt(font, c[0], c[1], c[2], c[3], r.setting.choices, mx, my) : -1;
				if (i >= 0 && i != r.setting.get()) {
					hoverSetting = r.setting;
					hoverOption = i;
					return;
				}
			}
		}
	}

	/** Zeile der Ausklappliste an dieser Stelle, sonst -1. */
	private int dropAt(double mx, double my) {
		int i = (int) Math.floor((my - dropY - 3) / DROP_ROW);
		return mx >= dropX && mx < dropX + dropW && i >= 0 && i < dropFor.choices.length ? i : -1;
	}

	public ModSettingsScreen(Screen parent, ClientModule module) {
		super(Component.literal(module.name));
		FpsCheck.opened();
		lastModule = module;
		this.parent = parent;
		this.module = module;
	}

	@Override
	protected void init() {
		uiScale = MenuFrame.scale();
		vw = (int) (width / uiScale);
		vh = (int) (height / uiScale);
		f = MenuFrame.layout(vw, vh);
		px = f.px;
		py = f.py;
		pw = f.pw;
		ph = f.ph;
		listX = f.cx;
		listY = f.cy + (tabs() ? 66 : 40);
		layoutList();
		listH = py + ph - 12 - listY;
	}

	/** Baut die aktuell sichtbaren Zeilen auf (Einstellungen koennen sich gegenseitig ein-/ausblenden). */
	private List<Row> rows() {
		if (tabs() && keysTab) {
			return keyRows();
		}
		List<Row> rows = new ArrayList<>();
		if (module.status != null) {
			rows.add(new Row("", null, SPECIAL_STATUS, false));
		}
		if (module.hookCheck != null && (module.enabled || !Hooks.configOk) && !module.pageOnly) {
			rows.add(new Row("", null, SPECIAL_HOOK, false));
		}
		if (!module.pageOnly) {
			rows.add(new Row("Hotkey", null, SPECIAL_KEY, false));
		}
		if (module.keyMode != null) {
			rows.add(new Row(module.keyMode.label, module.keyMode, SPECIAL_NONE, false));
		}
		if (!module.pageOnly) {
			rows.add(new Row(module.notify.label, module.notify, SPECIAL_NONE, false));
		}

		Row pendingHeader = null;
		int headerCount = 0;
		for (Setting s : module.settings) {
			if (s.type == Setting.Type.HEADER) {
				pendingHeader = tabs() && headerCount == 0 ? null : new Row(s.label, s, SPECIAL_NONE, true); // "General" steht schon oben
				headerCount++;
				continue;
			}
			if (!s.isVisible() || tabs() && s.type == Setting.Type.KEY) {
				continue;
			}
			if (pendingHeader != null) {
				rows.add(pendingHeader);
				pendingHeader = null;
			}
			rows.add(new Row(s.label, s, SPECIAL_NONE, false));
		}

		return stack(rows);
	}

	private static List<Row> stack(List<Row> rows) {
		int y = 0;
		for (Row r : rows) {
			r.y = y;
			y += r.height();
		}
		return rows;
	}

	// ---- Seite "Settings": oben umschalten zwischen General und Hotkeys ----

	private static final String[] TABS = {"GENERAL", "HOTKEYS"};
	private static boolean keysTab;
	/** Suche auf der Hotkey-Seite. */
	private String find = "";
	private boolean finding;
	/** Reihenfolge der Mods: belegte zuerst. Bleibt stehen, solange die Seite offen ist, sonst springen die Zeilen. */
	private List<ClientModule> order;

	private boolean tabs() {
		return module == Settings.CLIENT;
	}

	private int[] tabRect(int i) {
		int x = listX;
		for (int k = 0; k < i; k++) {
			x += tabRect(k)[2] + 6;
		}
		return new int[]{x, f.cy + 38, Ui.width(font, TABS[i], Ui.BOLD) + 24, 20};
	}

	private int[] findRect() {
		int w = Math.min(150, f.cw - 220);
		return new int[]{f.cx + f.cw - 8 - w, f.cy + 38, w, 20};
	}

	private void drawTabs(GuiGraphicsExtractor g, int mx, int my) {
		for (int i = 0; i < TABS.length; i++) {
			int[] t = tabRect(i);
			boolean on = keysTab == (i == 1), hov = in(mx, my, t[0], t[1], t[2], t[3]);
			Ui.box(g, t[0], t[1], t[2], t[3], 10, on ? Ui.BLUE : hov ? Ui.TILE_HOVER : Ui.TILE, on ? Ui.BLUE : Look.alpha(Ui.TEXT, 0x50));
			Ui.text(g, font, TABS[i], Ui.BOLD, t[0] + 12, t[1] + 6, on ? Ui.ON_ACCENT : hov ? Ui.TEXT : Ui.DIM);
		}
		if (keysTab) {
			int[] s = findRect();
			Ui.box(g, s[0], s[1], s[2], s[3], 10, Ui.FIELD, finding ? Look.alpha(Ui.BLUE, 0xB0) : Ui.LINE);
			Ui.icon(g, "search", s[0] + 7, s[1] + 5, 10, Ui.MUTE);
			boolean blink = finding && (System.currentTimeMillis() / 400) % 2 == 0;
			String shown = find.isEmpty() && !finding ? "Search hotkeys" : Ui.fit(font, find, s[2] - 46) + (blink ? "|" : "");
			Ui.text(g, font, shown, s[0] + 22, s[1] + 6, find.isEmpty() ? Ui.MUTE : Ui.TEXT);
			if (!find.isEmpty()) {
				Ui.iconButton(g, "close", s[0] + s[2] - 18, s[1] + 2, 16, in(mx, my, s[0] + s[2] - 18, s[1] + 2, 16, 16), Ui.TILE_HOVER, Ui.TEXT);
			}
		}
	}

	/** Klick auf Umschalter oder Suche; true = verbraucht. */
	private boolean tabsClick(double mx, double my) {
		for (int i = 0; i < TABS.length; i++) {
			int[] t = tabRect(i);
			if (in(mx, my, t[0], t[1], t[2], t[3])) {
				if (keysTab != (i == 1)) {
					keysTab = i == 1;
					scroll = 0;
					order = null;
					finding = false;
				}
				clickSound();
				return true;
			}
		}
		int[] s = findRect();
		finding = keysTab && in(mx, my, s[0], s[1], s[2], s[3]);
		if (finding && !find.isEmpty() && mx >= s[0] + s[2] - 20) {
			find = "";
			scroll = 0;
		}
		return finding;
	}

	private void keyGroup(List<Row> rows, String title, List<Row> group) {
		String q = find.trim().toLowerCase(java.util.Locale.ROOT);
		group.removeIf(r -> !q.isEmpty() && !r.label.toLowerCase(java.util.Locale.ROOT).contains(q) && !title.toLowerCase(java.util.Locale.ROOT).contains(q)
				&& !(r.mod != null ? r.mod.isBound() ? r.mod.keyName() : "" : r.setting.isKeyBound() ? r.setting.display() : "").toLowerCase(java.util.Locale.ROOT).contains(q));
		if (!group.isEmpty()) {
			rows.add(new Row(title, null, SPECIAL_NONE, true));
			rows.addAll(group);
		}
	}

	private static Row key(String label, Setting s) {
		return new Row(label, s, SPECIAL_NONE, false);
	}

	/** Alle Tasten von JenoXx auf einer Seite, nach Themen sortiert. */
	private List<Row> keyRows() {
		if (order == null) {
			order = new ArrayList<>(ClientModule.ALL);
			order.removeIf(m -> m.pageOnly || m.menuHidden || m.action != null);
			order.sort(java.util.Comparator.comparing((ClientModule m) -> !m.isBound()).thenComparing(m -> m.name.toLowerCase(java.util.Locale.ROOT)));
		}
		List<Row> rows = new ArrayList<>();
		keyGroup(rows, "General", new ArrayList<>(List.of(key("Open the menu", Settings.CL_MENU_KEY), key("Next profile", Settings.CL_PROFILE_KEY),
				key("Hide / show the whole HUD", Settings.CL_HUD_KEY))));
		keyGroup(rows, "Cosmetics & Emotes", new ArrayList<>(List.of(key("Emote wheel (hold)", Settings.CL_EMOTE_KEY), key("Open cosmetics", Settings.CL_COSMETICS_KEY),
				key("Sit down on a bench", Settings.CO_BENCH_KEY))));
		List<Row> hold = new ArrayList<>(), toggle = new ArrayList<>(), inside = new ArrayList<>();
		for (ClientModule m : order) {
			Row r = new Row(m.name, null, SPECIAL_KEY, false);
			r.mod = m;
			(m.keyMode != null ? hold : toggle).add(r);
		}
		for (ClientModule m : ClientModule.ALL) {
			if (m == Settings.CLIENT || m.menuHidden && m != Settings.WAYPOINTS) {
				continue;
			}
			for (Setting s : m.settings) {
				if (s.type == Setting.Type.KEY && s.isVisible()) {
					inside.add(key(m.name + ": " + s.label, s));
				}
			}
		}
		keyGroup(rows, "Use a mod", hold);
		keyGroup(rows, "Actions in mods", inside);
		keyGroup(rows, "Turn mods on and off", toggle);
		return stack(rows);
	}

	/** Wer benutzt dieselbe Taste noch? "" = niemand. */
	private String sameKey(Row r) {
		InputConstants.Key k = r.mod != null ? r.mod.key : r.setting.getKey();
		if (k == null || k.getValue() == -1) {
			return "";
		}
		for (ClientModule m : ClientModule.ALL) {
			if (m != r.mod && !m.pageOnly && !m.menuHidden && m.action == null && k.equals(m.key)) {
				return m.name;
			}
			for (Setting s : m.settings) {
				if (s.type == Setting.Type.KEY && s != r.setting && k.equals(s.getKey())) {
					return m == Settings.CLIENT ? s.label : m.name + ": " + s.label;
				}
			}
		}
		for (var km : minecraft.options.keyMappings) {
			if (km != JenoXxClient.menuKey && !km.getName().startsWith("key.debug") && km.saveString().equals(k.getName())) {
				return "Minecraft: " + Component.translatable(km.getName()).getString();
			}
		}
		return "";
	}

	private int contentHeight(List<Row> rows) {
		if (rows.isEmpty()) {
			return 0;
		}
		Row last = rows.get(rows.size() - 1);
		return last.y + last.height();
	}

	private int maxScroll(List<Row> rows) {
		return Math.max(0, contentHeight(rows) - listH);
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private boolean inList(double mx, double my) {
		return in(mx, my, listX, listY, listW, listH);
	}

	// ---- Geometrie der Bedienelemente (rechts in der Zeile) ----

	private int controlRight() {
		return listX + listW - 12;
	}

	private int rowScreenY(Row r) {
		return listY + r.y - scroll;
	}

	/** Bedienelemente in der (hoeheren) Zeile vertikal mittig. */
	private int ctlY(int y) {
		return y + 1;
	}

	/** Rechteck {x, y, w, h} des klickbaren Elements einer Zeile. */
	private int[] controlRect(Row r) {
		int y = ctlY(rowScreenY(r));
		if (r.special == SPECIAL_ENABLED) {
			return new int[]{controlRight() - 28, y + 5, 28, 14};
		}
		if (r.special == SPECIAL_KEY) {
			return new int[]{controlRight() - 110, y + 4, 110, 16};
		}
		if (r.special == SPECIAL_HOOK || r.special == SPECIAL_STATUS) {
			return new int[]{0, 0, 0, 0};
		}
		if (r.setting == Settings.TH_PRESET) {
			return new int[]{listX + 8, y + 24, listW - 16, 20};
		}
		switch (r.setting.type) {
			case KEY:
				return new int[]{controlRight() - 110, y + 4, 110, 16};
			case TEXT:
				return new int[]{controlRight() - 160, y + 4, 160, 16};
			case BUTTON:
				return new int[]{controlRight() - 120, y + 4, 120, 16};
			case BOOL:
				return new int[]{controlRight() - 28, y + 5, 28, 14};
			case CHOICE: {
				int w = choiceWidth(r.setting);
				return new int[]{controlRight() - w, y + 4, w, 16};
			}
			case INT:
				int sw = listW < 300 ? 72 : 110; // neben der Vorschau ist weniger Platz
				return new int[]{controlRight() - sw, y + 5, sw, 14};
			case COLOR:
				return new int[]{controlRight() - 28, y + 4, 28, 16};
			default:
				return new int[]{0, 0, 0, 0};
		}
	}

	/** Segment-Schalter, wenn alle Optionen nebeneinander passen; sonst Ausklappliste. */
	private boolean segmentedChoice(Setting s) {
		return !s.pictures && s.choices.length <= 4 && Ui.segmentedWidth(font, s.choices) <= listW * 0.56;
	}

	private int choiceWidth(Setting s) {
		if (segmentedChoice(s)) {
			return Ui.segmentedWidth(font, s.choices);
		}
		int w = s.pictures ? 14 : 0;
		for (String c : s.choices) {
			w = Math.max(w, Ui.width(font, c));
		}
		return Mth.clamp(w + 34, 110, (int) (listW * 0.5));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (FpsCheck.still()) {
			return;
		}
		if (minecraft.level != null) {
			if (!Liquid.on()) {
				extractBlurredBackground(g);
			}
			Ui.iosBackdrop(g, width, height);
		} else {
			super.extractBackground(g, mouseX, mouseY, partialTick);
		}
	}

	private boolean headerToggleHover(int mx, int my) {
		return Ui.in(mx, my, f.cx + f.cw - 34, f.cy + 4, 26, 14);
	}

	private void renderHeader(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		f.drawPanel(g);
		boolean popup = colorTarget != null || dropFor != null;
		f.drawSidebar(g, font, module == Settings.WAYPOINTS ? MenuFrame.NAV_WAYPOINTS
						: module == Settings.CLIENT ? MenuFrame.NAV_SETTINGS
						: module == Settings.DESIGN ? MenuFrame.NAV_DESIGN : MenuFrame.NAV_MODS,
				module.menuHidden ? -1 : ModIcons.categoryOf(module.id),
				popup ? -1 : mouseX, popup ? -1 : mouseY);
		int hx = f.cx;
		boolean backHover = !popup && Ui.in(mouseX, mouseY, hx, f.cy + 2, 20, 20);
		Ui.iconButton(g, "chevron_left", hx, f.cy + 2, 20, backHover, Ui.TILE_HOVER, Ui.TEXT);
		Ui.box(g, hx + 28, f.cy, 24, 24, 7, module.enabled && !module.pageOnly ? Ui.SURFACE : Ui.TILE, Ui.LINE);
		ModIcons.draw(g, module == Settings.DESIGN ? "palette_mod" : module.id, hx + 32, f.cy + 4, 16, Ui.TEXT);
		String sub;
		int subColor = Ui.MUTE;
		if (listeningKey || listeningSetting != null) {
			sub = "Press a key or mouse button  \u00b7  ESC cancel  \u00b7  BACKSPACE clear";
			subColor = Ui.BLUE_TEXT;
		} else if (module == Settings.WAYPOINTS) {
			sub = "Waypoint settings";
		} else if (module == Settings.CLIENT) {
			sub = "General settings of JenoXx Client";
		} else if (module == Settings.DESIGN) {
			sub = "Light or dark, colours and corners";
		} else {
			String c = ModIcons.CATEGORIES[ModIcons.categoryOf(module.id)];
			sub = c.charAt(0) + c.substring(1).toLowerCase(java.util.Locale.ROOT) + " mod";
		}
		f.title(g, font, Ui.fit(font, module.name, f.cw - 200), sub, hx + 60, subColor);
		if (module != Settings.WAYPOINTS && !module.pageOnly) {
			boolean th = !popup && headerToggleHover(mouseX, mouseY);
			Ui.right(g, font, FpsCheck.on(module) ? "Enabled" : "Disabled", f.cx + f.cw - 40, f.cy + 7,
					FpsCheck.on(module) ? Ui.GREEN_HI : Ui.MUTE);
			Ui.toggle(g, f.cx + f.cw - 34, f.cy + 4, 26, 14, FpsCheck.on(module), th);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (FpsCheck.still()) {
			return;
		}
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		g.pose().pushMatrix();
		g.pose().scale(uiScale, uiScale);
		renderScaled(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale), partialTick);
		f.drawOverlay(g, font);
		g.pose().popMatrix();
	}

	/** Inhalt in Menue-Koordinaten (unabhaengig von der GUI-Groesse). */
	private void renderScaled(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		renderHeader(g, mouseX, mouseY);
		boolean popup = colorTarget != null || dropFor != null || dragBar;
		int mx = popup ? -1000 : mouseX; // hinter dem Farbwaehler keine Hover-Effekte
		int my = popup ? -1000 : mouseY;

		layoutList();
		List<Row> rows = rows();
		if (tabs()) {
			if (focus != null && focusAt == 0 && keysTab != (focus.type == Setting.Type.KEY)) {
				keysTab = !keysTab;
				rows = rows();
			}
			drawTabs(g, mx, my);
		}
		if (focus != null && focusAt == 0) {
			focusAt = System.currentTimeMillis();
			for (Row r : rows) {
				if (r.setting == focus) {
					scroll = r.y - listH / 2 + 13;
				}
			}
		}
		scroll = glide.step(scroll, maxScroll(rows));
		findHover(rows, mouseX, mouseY);
		drawPreview(g, mx, my);

		g.enableScissor(listX - 2, listY, listX + listW + 2, listY + listH);
		Gfx.push(g);
		Gfx.translate(g, 0, -glide.rest(uiScale));
		// beta.70: zusammenhaengende Zeilen liegen in einer Glas-Karte, getrennt durch feine Linien
		java.util.Set<Row> firstInGroup = new java.util.HashSet<>();
		Row gStart = null, gEnd = null;
		for (int i = 0; i <= rows.size(); i++) {
			Row r = i < rows.size() ? rows.get(i) : null;
			boolean plain = r != null && !r.header && r.special != SPECIAL_HOOK && r.special != SPECIAL_STATUS;
			if (plain) {
				if (gStart == null) {
					gStart = r;
					firstInGroup.add(r);
				}
				gEnd = r;
				continue;
			}
			if (gStart != null) {
				int gy = rowScreenY(gStart);
				int gh = rowScreenY(gEnd) + gEnd.height() - gy;
				Ui.iosTile(g, listX, gy + 1, listW, gh - 2, 14, 0f, 0.15f);
				gStart = null;
			}
		}
		for (Row r : rows) {
			int y = rowScreenY(r);
			if (y + r.height() < listY || y > listY + listH) {
				continue;
			}
			if (r.header) {
				String hl = r.label.toUpperCase(java.util.Locale.ROOT);
				Ui.spaced(g, font, hl, Ui.BOLD, listX + 12, y + 11, Ui.MUTE, 0.8f, 0.7f);
				continue;
			}
			if (r.special == SPECIAL_STATUS) {
				String st = module.status.get();
				int sc = st.contains("failed") || st.contains("needs") ? Ui.RED : Ui.BLUE_TEXT;
				Ui.text(g, font, Ui.fit(font, st, listW - 12), listX + 6, y + 5, sc);
				continue;
			}
			if (r.special == SPECIAL_HOOK) {
				drawHookStatus(g, y);
				continue;
			}
			if (!firstInGroup.contains(r)) {
				g.fill(listX + 12, y, listX + listW - 12, y + 1, Ui.LINE); // feine Trennlinie
			}
			if (focus != null && r.setting == focus) {
				float k = 1 - (System.currentTimeMillis() - focusAt) / 2600f;
				if (k > 0) {
					float a = Math.min(1, k * 2) * (0.65f + 0.35f * (float) Math.cos((1 - k) * 18));
					Ui.fill(g, listX + 4, y + 2, listW - 8, r.height() - 4, 10, Ui.fade(Look.alpha(Ui.BLUE, 0x48), a));
					Ui.ring(g, listX + 4, y + 2, listW - 8, r.height() - 4, 10, Ui.fade(Ui.BLUE, a));
				}
			}
			int[] cr = controlRect(r);
			int labelRoom = cr[0] - listX - 22 - (r.setting != null && r.setting.type == Setting.Type.INT ? Math.max(50, Ui.width(font, r.setting.display()) + 18) : 0);
			String label = Ui.fit(font, r.label, Math.max(40, labelRoom));
			Ui.text(g, font, label, listX + 12, y + 9, Ui.TEXT);
			if (tabs() && keysTab) {
				String other = sameKey(r);
				int room = labelRoom - Ui.width(font, label) - 34;
				if (!other.isEmpty() && room > 40) {
					Ui.right(g, font, Ui.fit(font, "Also: " + other, room), cr[0] - 26, y + 9, Ui.RED);
				}
			}
			drawControl(g, r, mx, my);
		}
		Gfx.pop(g);
		g.disableScissor();

		int max = maxScroll(rows);
		if (max > 0) {
			Ui.scrollbar(g, barX(), listY, listH, contentHeight(rows), listH, scroll,
					dragBar || Ui.in(mouseX, mouseY, barX() - 3, listY, 10, listH));
		}

		if (colorTarget != null) {
			renderColorPicker(g, mouseX, mouseY);
		}
		if (dropFor != null) {
			renderDropdown(g, mouseX, mouseY);
		}
	}

	private void drawControl(GuiGraphicsExtractor g, Row r, int mouseX, int mouseY) {
		int[] c = controlRect(r);
		boolean hover = inList(mouseX, mouseY) && in(mouseX, mouseY, c[0], c[1], c[2], c[3]);

		if (r.special == SPECIAL_ENABLED) {
			Ui.toggle(g, c[0], c[1], c[2], c[3], FpsCheck.on(module), hover);
			return;
		}
		if (r.special == SPECIAL_KEY) {
			ClientModule m = r.mod != null ? r.mod : module;
			boolean listening = listeningKey && listeningMod == m;
			pillField(g, c, listening ? "PRESS A KEY..." : m.keyName(), hover, listening, listening || m.isBound());
			if (m.isBound() && !listening) {
				clearButton(g, c, mouseX, mouseY);
			}
			return;
		}
		Setting s = r.setting;
		if (s == Settings.TH_PRESET) {
			drawPresets(g, c, inList(mouseX, mouseY) ? mouseX : -1000, mouseY);
			return;
		}
		switch (s.type) {
			case BOOL -> Ui.toggle(g, c[0], c[1], c[2], c[3], s.bool(), hover);
			case BUTTON -> {
				Ui.fill(g, c[0], c[1], c[2], c[3], 8, hover ? Ui.BLUE_HI : Ui.BLUE);
				Ui.center(g, font, Ui.fit(font, s.getText(), c[2] - 8), c[0] + c[2] / 2, c[1] + 4, Ui.ON_ACCENT);
			}
			case CHOICE -> {
				if (segmentedChoice(s)) {
					Ui.segmented(g, font, c[0], c[1], c[2], c[3], s.choices, s.get(),
							inList(mouseX, mouseY) ? mouseX : -1, mouseY);
				} else {
					boolean open = dropFor == s;
					Ui.box(g, c[0], c[1], c[2], c[3], 8, open ? Ui.SURFACE : (hover ? Ui.TILE_HOVER : Ui.FIELD),
							open ? Look.alpha(Ui.BLUE, 0xA0) : Ui.LINE);
					Ui.text(g, font, Ui.fit(font, s.display(), c[2] - 26), c[0] + 9, c[1] + 4, Ui.TEXT);
					Ui.icon(g, s.pictures ? "grid" : "chevron_down", c[0] + c[2] - 15, c[1] + 4, 8, Ui.DIM);
				}
			}
			case KEY -> {
				boolean listening = listeningSetting == s;
				pillField(g, c, listening ? "PRESS A KEY..." : s.display(), hover, listening, listening || s.isKeyBound());
				if (s.isKeyBound() && !listening) {
					clearButton(g, c, mouseX, mouseY);
				}
			}
			case TEXT -> {
				if (s.itemPicker != 0) {
					// Item-Auswahl: wie ein Auswahlfeld, Klick oeffnet die Item-Liste
					Ui.box(g, c[0], c[1], c[2], c[3], 8, hover ? Ui.TILE_HOVER : Ui.FIELD, Ui.LINE);
					String v = ItemPickerScreen.summary(s);
					Ui.text(g, font, Ui.fit(font, v, c[2] - 26), c[0] + 9, c[1] + 4, s.getText().isBlank() ? Ui.MUTE : Ui.TEXT);
					Ui.icon(g, "chevron_down", c[0] + c[2] - 15, c[1] + 4, 8, Ui.DIM);
					break;
				}
				boolean editing = editingText == s;
				Ui.box(g, c[0], c[1], c[2], c[3], 8, Ui.FIELD, editing ? Look.alpha(Ui.BLUE, 0xB0) : Ui.LINE);
				String shown = editing ? s.getText() + ((System.currentTimeMillis() / 400) % 2 == 0 ? "|" : "") : s.display();
				while (Ui.width(font, shown) > c[2] - 12 && shown.length() > 1) {
					shown = shown.substring(1); // lange Texte: Ende zeigen
				}
				Ui.text(g, font, shown, c[0] + 6, c[1] + 4, s.getText().isEmpty() && !editing ? Ui.MUTE : Ui.TEXT);
			}
			case COLOR -> {
				Ui.swatch(g, c[0], c[1], c[2], c[3], s);
				if (hover || colorTarget == s) {
					Ui.ring(g, c[0] - 1, c[1] - 1, c[2] + 2, c[3] + 2, 5, Ui.TEXT);
				}
			}
			case INT -> {
				// Wert links neben dem Regler, Regler rechts
				// Wert in einem kleinen Feld links, Regler rechts (duenne Spur, runder Knopf)
				String value = s.display();
				int vw = Math.max(36, Ui.width(font, value) + 10);
				Ui.box(g, c[0] - vw - 10, c[1], vw, c[3], 7, Ui.FIELD, Ui.LINE);
				Ui.center(g, font, value, c[0] - 10 - vw / 2, c[1] + 3, Ui.TEXT);
				int trackY = c[1] + c[3] / 2 - 2;
				Ui.fill(g, c[0], trackY, c[2], 4, 2, Ui.TRACK);
				int filled = (int) Math.round(c[2] * s.fraction());
				Ui.fill(g, c[0], trackY, Math.max(4, filled), 4, 2, Ui.BLUE);
				Ui.sheen(g, c[0], trackY, Math.max(4, filled), 4, 2, 0x20);
				boolean active = hover || dragging == s;
				int kx = Mth.clamp(c[0] + filled - 6, c[0] - 1, c[0] + c[2] - 11);
				Ui.fill(g, kx, c[1] + 2, 12, 12, 6, 0x30000000);
				Ui.fill(g, kx, c[1] + 1, 12, 12, 6, active ? 0xFFFFFFFF : 0xFFF2F2F4);
			}
			default -> { }
		}
	}

	/** Die zehn Design-Vorlagen + "Eigene" als Farbkreise (links Akzent im dunklen, rechts im hellen Modus). */
	private void drawPresets(GuiGraphicsExtractor g, int[] c, int mouseX, int mouseY) {
		int n = Look.PRESET_NAMES.length;
		int slot = c[2] / n;
		int d = Math.min(16, slot - 4);
		int sel = Settings.TH_PRESET.get();
		String name = Look.PRESET_NAMES[sel];
		for (int i = 0; i < n; i++) {
			int cx = c[0] + slot * i + slot / 2;
			int x = cx - d / 2;
			int y = c[1] + (c[3] - d) / 2;
			boolean hov = Ui.in(mouseX, mouseY, c[0] + slot * i, c[1], slot, c[3]);
			if (hov) {
				name = Look.PRESET_NAMES[i];
			}
			if (i == sel || hov) {
				Ui.ring(g, x - 3, y - 3, d + 6, d + 6, (d + 6) / 2, i == sel ? Ui.TEXT : Ui.LINE | 0x40000000);
			}
			if (i < Look.CUSTOM) {
				Ui.fill(g, x, y, d, d, d / 2, 0xFF000000 | (Look.dark() ? Look.DARK[i] : Look.LIGHT[i]));
				Ui.ring(g, x, y, d, d, d / 2, Ui.LINE);
			} else {
				Ui.box(g, x, y, d, d, d / 2, 0xFF000000 | Settings.TH_ACCENT.rgb(), Ui.LINE);
				Ui.icon(g, "plus", x + 3, y + 3, d - 6, Look.luminance(Settings.TH_ACCENT.rgb()) > 0.42 ? 0xFF0B0B0C : 0xFFFFFFFF);
			}
		}
		Ui.right(g, font, name, controlRight(), c[1] - 16, Ui.DIM);
	}

	/** Kleines X links neben einem Tasten-Feld: Taste entfernen. */
	private void clearButton(GuiGraphicsExtractor g, int[] c, int mouseX, int mouseY) {
		boolean h = inList(mouseX, mouseY) && Ui.in(mouseX, mouseY, c[0] - 20, c[1], 16, 16);
		Ui.iconButton(g, "close", c[0] - 20, c[1], 16, h, Ui.TILE_HOVER, Ui.MUTE);
	}

	private int barX() {
		return px + pw - 10;
	}

	// ---- Ausklappliste ----

	// ---- Auswahl mit Bildern ----

	private int pickScroll;

	private int pickCols() {
		return dropFor.choices.length == 4 ? 2 : 3;
	}

	/** x, y, Breite, sichtbare Hoehe, Kachelbreite, Kachelhoehe, ganze Hoehe des Inhalts. */
	private int[] pickBox() {
		int cols = pickCols(), n = dropFor.choices.length, rows = (n + cols - 1) / cols;
		int w = Math.min(vw - 24, cols == 2 ? 330 : 420), tw = (w - 16 - (cols - 1) * 6) / cols, th = tw * 9 / 16 + 17;
		int all = rows * th + (rows - 1) * 6, h = Math.min(all, vh - 74);
		return new int[]{(vw - w) / 2, Math.max(8, (vh - h - 40) / 2), w, h, tw, th, all};
	}

	private int pickAt(double mx, double my) {
		int[] b = pickBox();
		double x = mx - b[0] - 8, y = my - b[1] - 30;
		if (x < 0 || y < 0 || y >= b[3]) {
			return -1;
		}
		y += pickScroll;
		int c = (int) (x / (b[4] + 6)), r = (int) (y / (b[5] + 6)), i = r * pickCols() + c;
		return c < pickCols() && x - c * (b[4] + 6) < b[4] && y - r * (b[5] + 6) < b[5] && i < dropFor.choices.length ? i : -1;
	}

	/** Stift oben rechts auf einem Himmel-Bild: x, y, Groesse; null = hier nicht bearbeitbar. */
	private int[] pickPencil(int i) {
		if (dropFor != Settings.SKY_SCENE || i < 1) {
			return null;
		}
		int[] b = pickBox();
		return new int[]{b[0] + 8 + i % pickCols() * (b[4] + 6) + b[4] - 22, b[1] + 30 + i / pickCols() * (b[5] + 6) - pickScroll + 6, 16};
	}

	private boolean overPencil(int i, double mx, double my) {
		int[] p = pickPencil(i);
		return p != null && Ui.in(mx, my, p[0] - 2, p[1] - 2, p[2] + 4, p[2] + 4);
	}

	private void renderPictures(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int[] b = pickBox();
		pickScroll = pickGlide.step(pickScroll, Math.max(0, b[6] - b[3]));
		int hov = pickAt(mouseX, mouseY), now = dropFor.get();
		g.pose().pushMatrix();
		g.pose().translate(0, 0);
		g.fill(0, 0, vw, vh, 0x70000000);
		Ui.popup(g, b[0], b[1], b[2], b[3] + 40, 18);
		Ui.text(g, font, dropFor.label, Ui.BOLD, b[0] + 14, b[1] + 11, Ui.TEXT);
		Ui.right(g, font, hov >= 0 ? dropFor.choices[hov] : dropFor.display(), b[0] + b[2] - 14, b[1] + 11, Ui.DIM);
		g.enableScissor(b[0] + 2, b[1] + 28, b[0] + b[2] - 2, b[1] + 32 + b[3]);
		Preview.small = true;
		Preview.picking = dropFor;
		try {
			for (int i = 0; i < dropFor.choices.length; i++) {
				int x = b[0] + 8 + i % pickCols() * (b[4] + 6), y = b[1] + 30 + i / pickCols() * (b[5] + 6) - pickScroll, ph = b[5] - 17;
				if (y + b[5] < b[1] + 28 || y > b[1] + 32 + b[3]) {
					continue;
				}
				Ui.fill(g, x, y, b[4], b[5], 12, i == now ? Ui.BLUE : i == hov ? Ui.TILE_HOVER : Ui.TILE);
				dropFor.set(i);
				Preview.draw(g, font, module, x + 2, y + 2, b[4] - 4, ph);
				int[] pen = pickPencil(i);
				if (pen != null && (i == hov || i == now || MySkies.isOwn(i))) {
					boolean on = i == hov && overPencil(i, mouseX, mouseY);
					Ui.fill(g, pen[0], pen[1], pen[2], pen[2], pen[2] / 2, on ? 0xFFFFFFFF : 0x90000000);
					Ui.icon(g, "pencil", pen[0] + 4, pen[1] + 4, 8, on ? 0xFF101014 : 0xFFFFFFFF);
				}
				Ui.center(g, font, Ui.fit(font, dropFor.choices[i], b[4] - 12), x + b[4] / 2, y + ph + 5, i == now ? Ui.ON_ACCENT : i == hov ? Ui.TEXT : Ui.DIM);
			}
		} finally {
			dropFor.set(now);
			Preview.small = false;
			Preview.picking = null;
			g.disableScissor();
		}
		if (b[6] > b[3]) {
			Ui.scrollbar(g, b[0] + b[2] - 6, b[1] + 30, b[3], b[6], b[3], pickScroll, false);
		}
		g.pose().popMatrix();
	}

	private void openDropdown(Setting s, int[] c) {
		dropFor = s;
		if (s.pictures) {
			pickScroll = 0;
			int[] b = pickBox();
			pickScroll = Math.max(0, s.get() / pickCols() * (b[5] + 6) - b[3] / 2); // die gewaehlte ist gleich zu sehen
			return;
		}
		dropW = c[2];
		for (String name : s.choices) { // so breit, dass jede Auswahl ganz zu lesen ist
			dropW = Math.max(dropW, Math.min(vw - 8, Ui.width(font, name) + 32));
		}
		dropX = Math.max(4, Math.min(c[0] + c[2], vw - 4) - dropW);
		int h = s.choices.length * DROP_ROW + 6;
		dropY = c[1] + c[3] + 3;
		if (dropY + h > vh - 4) {
			dropY = c[1] - h - 3;
		}
		dropY = Mth.clamp(dropY, 4, Math.max(4, vh - h - 4));
	}

	private void renderDropdown(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (dropFor.pictures) {
			renderPictures(g, mouseX, mouseY);
			return;
		}
		int h = dropFor.choices.length * DROP_ROW + 6;
		g.pose().pushMatrix();
		g.nextStratum();
		Ui.popup(g, dropX, dropY, dropW, h, 10);
		for (int i = 0; i < dropFor.choices.length; i++) {
			int iy = dropY + 3 + i * DROP_ROW;
			boolean sel = dropFor.get() == i;
			boolean hov = Ui.in(mouseX, mouseY, dropX + 3, iy, dropW - 6, DROP_ROW);
			if (sel) {
				Ui.fill(g, dropX + 3, iy, dropW - 6, DROP_ROW, 7, Ui.BLUE);
			} else if (hov) {
				Ui.fill(g, dropX + 3, iy, dropW - 6, DROP_ROW, 6, Ui.TILE_HOVER);
			}
			Ui.text(g, font, Ui.fit(font, dropFor.choices[i], dropW - 30), dropX + 10, iy + 4, sel ? Ui.ON_ACCENT : hov ? Ui.TEXT : Ui.DIM);
			if (sel) {
				Ui.icon(g, "check", dropX + dropW - 17, iy + 4, 8, Ui.ON_ACCENT);
			}
		}
		g.pose().popMatrix();
	}

	private boolean dropdownClick(double mx, double my) {
		int i = dropFor.pictures ? pickAt(mx, my) : dropAt(mx, my);
		if (i >= 0 && dropFor.pictures && overPencil(i, mx, my)) {
			dropFor = null;
			clickSound();
			SkyEditorScreen.open(i);
			return true;
		}
		if (i >= 0) {
			dropFor.set(i);
			Settings.save();
			clickSound();
		} else if (dropFor.pictures) {
			int[] b = pickBox();
			if (Ui.in(mx, my, b[0], b[1], b[2], b[3] + 40)) {
				return true; // zwischen den Bildern: offen lassen
			}
		}
		dropFor = null;
		return true;
	}

	private void pillField(GuiGraphicsExtractor g, int[] c, String text, boolean hover, boolean active, boolean bright) {
		Ui.box(g, c[0], c[1], c[2], c[3], 8, active ? Ui.BLUE : (hover ? Ui.TILE_HOVER : Ui.FIELD),
				active ? 0 : Ui.LINE);
		Ui.center(g, font, Ui.fit(font, text, c[2] - 10), c[0] + c[2] / 2, c[1] + 4, active ? Ui.ON_ACCENT : (bright ? Ui.TEXT : Ui.MUTE));
	}

	private void drawHookStatus(GuiGraphicsExtractor g, int y) {
		String text;
		int color;
		if (!Hooks.configOk) {
			text = "Mixin config MISSING - this mod does not work. Copy src/main/resources from the update.";
			color = 0xFFFF5555;
		} else if (module.hookCheck.getAsBoolean()) {
			text = "Mixin hook: active";
			color = 0xFF55E58A;
		} else {
			// kein Fehler: der Eingriff wurde nur noch nicht benutzt
			text = "Not used yet - " + module.hookHint;
			color = Ui.MUTE;
		}
		Ui.text(g, font, Ui.fit(font, text, listW - 12), listX + 6, y + 5, color);
	}

	// ---- Farbwaehler ----

	private void openColorPicker(Setting s, int[] c) {
		colorTarget = s;
		float[] hsl = Draw.rgbToHsl(s.rgb());
		cpH = hsl[0];
		cpS = hsl[1] < 0.05f ? 1f : hsl[1];
		cpL = hsl[2];
		cpX = Mth.clamp(c[0] + c[2] - CP_W, 4, vw - CP_W - 4);
		cpY = c[1] + c[3] + 6;
		if (cpY + CP_H > vh - 4) {
			cpY = c[1] - CP_H - 6;
		}
		cpY = Mth.clamp(cpY, 4, vh - CP_H - 4);
	}

	private void applyPicker() {
		if (colorTarget != null) {
			colorTarget.setRgb(Draw.hslToRgb(cpH, cpS, cpL));
		}
	}

	private int hueBarX() { return cpX + 12; }
	private int hueBarY() { return cpY + 14; }
	private int hueBarW() { return CP_W - 24; }
	private int lightBarY() { return cpY + 40; }
	private int rainbowY() { return cpY + 84; }

	private void renderColorPicker(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		g.pose().pushMatrix();
		g.nextStratum();
		Ui.popup(g, cpX, cpY, CP_W, CP_H, 12);

		// Farbton: Regenbogen-Leiste
		int bx = hueBarX();
		int bw = hueBarW();
		for (int i = 0; i < bw; i++) {
			g.fill(bx + i, hueBarY(), bx + i + 1, hueBarY() + 14, 0xFF000000 | Draw.hslToRgb(i / (float) bw, 1f, 0.5f));
		}
		Ui.ring(g, bx - 1, hueBarY() - 1, bw + 2, 16, 4, Ui.LINE);
		int kx = bx + Math.round(cpH * (bw - 1));
		Ui.fill(g, kx - 2, hueBarY() - 3, 5, 20, 2, 0xFFFFFFFF);

		// Helligkeit: weiss -> Farbe -> schwarz (kleiner)
		int lby = lightBarY();
		for (int i = 0; i < bw; i++) {
			float l = 1f - i / (float) (bw - 1);
			g.fill(bx + i, lby, bx + i + 1, lby + 8, 0xFF000000 | Draw.hslToRgb(cpH, cpS, l));
		}
		Ui.ring(g, bx - 1, lby - 1, bw + 2, 10, 3, Ui.LINE);
		int lx = bx + Math.round((1f - cpL) * (bw - 1));
		Ui.fill(g, lx - 2, lby - 3, 5, 14, 2, 0xFFFFFFFF);

		// Vorschau + Hex
		Ui.swatch(g, bx, cpY + 58, 26, 16, colorTarget);
		Ui.text(g, font, colorTarget.rainbow() ? "Rainbow" : String.format("#%06X", colorTarget.rgb()), bx + 34, cpY + 62, Ui.DIM);

		// Rainbow-Schalter
		Ui.text(g, font, "Rainbow", bx, rainbowY() + 3, Ui.TEXT);
		boolean hov = in(mouseX, mouseY, cpX + CP_W - 12 - 28, rainbowY(), 28, 14);
		Ui.toggle(g, cpX + CP_W - 12 - 28, rainbowY(), 28, 14, colorTarget.rainbow(), hov);
		g.pose().popMatrix();
	}

	/** Klick im Farbwaehler; liefert true, wenn der Klick verbraucht wurde. */
	private boolean colorPickerClick(double mx, double my, int button) {
		if (!in(mx, my, cpX, cpY, CP_W, CP_H)) {
			colorTarget = null;
			Settings.save();
			return true; // Klick ausserhalb schliesst nur das Fenster
		}
		if (button != 0) {
			return true;
		}
		if (in(mx, my, hueBarX() - 3, hueBarY() - 4, hueBarW() + 6, 22)) {
			cpDrag = 1;
			dragPicker(mx);
		} else if (in(mx, my, hueBarX() - 3, lightBarY() - 4, hueBarW() + 6, 16)) {
			cpDrag = 2;
			dragPicker(mx);
		} else if (in(mx, my, cpX + CP_W - 12 - 28, rainbowY(), 28, 14)) {
			colorTarget.setRainbow(!colorTarget.rainbow());
			Settings.save();
			clickSound();
		}
		return true;
	}

	private void dragPicker(double mx) {
		float f = Mth.clamp((float) ((mx - hueBarX()) / (hueBarW() - 1)), 0f, 1f);
		if (cpDrag == 1) {
			cpH = f;
		} else if (cpDrag == 2) {
			cpL = 1f - f;
		}
		applyPicker();
	}

	private void clickSound() {
		MenuFrame.click();
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		mouseX /= uiScale;
		mouseY /= uiScale;
		if (colorTarget != null) {
			return colorPickerClick(mouseX, mouseY, button);
		}
		if (listeningKey) {
			if (button >= 2) {
				listeningMod.bind(InputConstants.Type.MOUSE.getOrCreate(button));
			}
			listeningKey = false;
			return true;
		}
		if (listeningSetting != null) {
			if (button >= 2) {
				listeningSetting.setKey(InputConstants.Type.MOUSE.getOrCreate(button));
				Settings.save();
			}
			listeningSetting = null;
			return true;
		}
		if (editingText != null) {
			editingText = null;
			Settings.save();
		}
		if (dropFor != null) {
			return dropdownClick(mouseX, mouseY);
		}
		if (button == 0 && tabs() && tabsClick(mouseX, mouseY)) {
			return true;
		}
		if (button == 0 && in(mouseX, mouseY, f.cx, f.cy + 2, 20, 20)) {
			clickSound();
			onClose();
			return true;
		}
		if (button == 0 && module != Settings.WAYPOINTS && !module.pageOnly && headerToggleHover((int) mouseX, (int) mouseY)) {
			module.toggle();
			Settings.save();
			clickSound();
			return true;
		}
		if (button == 0 && hasPreview() && previewOn && FpsCheck.can(module) && in(mouseX, mouseY, previewX() + 6, fpsY, previewW() - 12, 20)) {
			clickSound();
			FpsCheck.again(module);
			return true;
		}
		if (button == 0 && hasPreview() && in(mouseX, mouseY, eyeX(), f.cy + 2, 18, 18)) {
			previewOn = !previewOn;
			clickSound();
			return true;
		}
		int nav = button == 0 ? f.sidebarHit(mouseX, mouseY) : 0;
		if (nav != 0) {
			boolean inMenu = nav == MenuFrame.NAV_MODS || nav == MenuFrame.NAV_WAYPOINTS || nav == MenuFrame.NAV_TODO
					|| nav >= MenuFrame.NAV_CATEGORY;
			if (inMenu && parent instanceof ModMenuScreen mm) {
				clickSound();
				Settings.save();
				ModMenuScreen.tab = nav == MenuFrame.NAV_WAYPOINTS ? ModMenuScreen.TAB_WAYPOINTS
						: nav == MenuFrame.NAV_TODO ? ModMenuScreen.TAB_TODO : ModMenuScreen.TAB_MODS;
				if (nav == MenuFrame.NAV_MODS) {
					ModMenuScreen.category = ModIcons.CAT_ALL;
				} else if (nav >= MenuFrame.NAV_CATEGORY) {
					ModMenuScreen.category = nav - MenuFrame.NAV_CATEGORY;
				}
				minecraft.gui.setScreen(mm);
			} else if ((nav == MenuFrame.NAV_SETTINGS && module == Settings.CLIENT)
					|| (nav == MenuFrame.NAV_DESIGN && module == Settings.DESIGN)) {
				return true;
			} else {
				MenuFrame.navigate(nav, parent);
			}
			return true;
		}
		List<Row> all = rows();
		if (button == 0 && maxScroll(all) > 0 && in(mouseX, mouseY, barX() - 3, listY, 10, listH)) {
			int content = contentHeight(all);
			int thumbH = Math.max(18, (int) ((long) listH * listH / Math.max(1, content)));
			int thumbY = listY + (int) ((listH - thumbH) * (scroll / (double) Math.max(1, maxScroll(all))));
			dragGrab = mouseY >= thumbY && mouseY < thumbY + thumbH ? (int) (mouseY - thumbY) : thumbH / 2;
			scroll = Ui.scrollFromThumb(mouseY, listY, listH, content, listH, dragGrab);
			dragBar = true;
			return true;
		}
		if (!inList(mouseX, mouseY)) {
			return super.mouseClicked(In.mb(mouseX, mouseY, button), In.dbl);
		}
		for (Row r : all) {
			if (r.header || r.special == SPECIAL_HOOK || r.special == SPECIAL_STATUS) {
				continue;
			}
			int[] c0 = controlRect(r);
			boolean keyBound = r.special == SPECIAL_KEY ? (r.mod != null ? r.mod : module).isBound()
					: (r.setting != null && r.setting.type == Setting.Type.KEY && r.setting.isKeyBound());
			if (button == 0 && keyBound && in(mouseX, mouseY, c0[0] - 20, c0[1], 16, 16)) {
				if (r.special == SPECIAL_KEY) {
					(r.mod != null ? r.mod : module).clearKey();
				} else {
					r.setting.setKey(InputConstants.UNKNOWN);
					Settings.save();
				}
				clickSound();
				return true;
			}
		}
		for (Row r : rows()) {
			if (r.header) {
				continue;
			}
			int[] c = controlRect(r);
			if (!in(mouseX, mouseY, c[0], c[1], c[2], c[3])) {
				continue;
			}
			if (r.special == SPECIAL_ENABLED) {
				if (button == 0) {
					module.toggle();
					Settings.save();
					clickSound();
				}
			} else if (r.special == SPECIAL_KEY) {
				if (button == 0) {
					listeningKey = true;
					listeningMod = r.mod != null ? r.mod : module;
					clickSound();
				} else if (button == 1) {
					(r.mod != null ? r.mod : module).clearKey();
					clickSound();
				}
			} else {
				Setting s = r.setting;
				if (s.type == Setting.Type.KEY) {
					if (button == 0) {
						listeningSetting = s;
						clickSound();
					} else if (button == 1) {
						s.setKey(InputConstants.UNKNOWN);
						Settings.save();
						clickSound();
					}
				} else if (s.type == Setting.Type.BUTTON) {
					if (button == 0 && s.action != null) {
						clickSound();
						s.action.run();
					}
				} else if (s.type == Setting.Type.TEXT) {
					if (button == 0 && s.itemPicker != 0) {
						clickSound();
						ItemPickerScreen.open(s);
					} else if (button == 0) {
						editingText = s;
						clickSound();
					} else if (button == 1) {
						s.setText("");
						Settings.save();
					}
				} else if (s.type == Setting.Type.COLOR) {
					if (button == 0) {
						openColorPicker(s, c);
						clickSound();
					}
				} else if (s.type == Setting.Type.INT) {
					if (button == 0) {
						dragging = s;
						s.setFraction((mouseX - c[0]) / (double) c[2]);
					}
				} else if (s == Settings.TH_PRESET) {
					if (button == 0) {
						int i = (int) ((mouseX - c[0]) / Math.max(1, c[2] / Look.PRESET_NAMES.length));
						if (i >= 0 && i < Look.PRESET_NAMES.length && i != s.get()) {
							s.set(i);
							Settings.save();
							Look.update();
							clickSound();
						}
					}
				} else if (s.type == Setting.Type.CHOICE) {
					if (button == 0) {
						if (segmentedChoice(s)) {
							int i = Ui.segmentAt(font, c[0], c[1], c[2], c[3], s.choices, mouseX, mouseY);
							if (i >= 0 && i != s.get()) {
								s.set(i);
								Settings.save();
								clickSound();
							}
						} else {
							openDropdown(s, c);
							clickSound();
						}
					}
				} else if (button == 0) {
					s.cycle(1);
					Settings.save();
					clickSound();
				}
			}
			return true;
		}
		return super.mouseClicked(In.mb(mouseX, mouseY, button), In.dbl);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dragX, double dragY) {
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		mouseX /= uiScale;
		mouseY /= uiScale;
		if (dragBar) {
			List<Row> all = rows();
			scroll = Ui.scrollFromThumb(mouseY, listY, listH, contentHeight(all), listH, dragGrab);
			return true;
		}
		if (cpDrag != 0 && colorTarget != null) {
			dragPicker(mouseX);
			return true;
		}
		if (dragging != null) {
			for (Row r : rows()) {
				if (r.setting == dragging) {
					int[] c = controlRect(r);
					dragging.setFraction((mouseX - c[0]) / (double) c[2]);
					return true;
				}
			}
		}
		return super.mouseDragged(In.mb(mouseX, mouseY, button), dragX, dragY);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		mouseX /= uiScale;
		mouseY /= uiScale;
		dragBar = false;
		if (cpDrag != 0) {
			cpDrag = 0;
			Settings.save();
			return true;
		}
		if (dragging != null) {
			dragging = null;
			Settings.save();
			return true;
		}
		return super.mouseReleased(In.mb(mouseX, mouseY, button));
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		mouseX /= uiScale;
		mouseY /= uiScale;
		if (dropFor != null && dropFor.pictures) {
			int[] b = pickBox();
			pickGlide.wheel(pickScroll, -scrollY * 48, Math.max(0, b[6] - b[3]));
			return true;
		}
		if (colorTarget != null || dropFor != null) {
			return true;
		}
		glide.wheel(scroll, -scrollY * 40, maxScroll(rows()));
		return true;
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent jxChar) {
		char codePoint = (char) jxChar.codepoint();
		int modifiers = 0;
		if (finding && editingText == null) {
			if (codePoint >= 32 && codePoint != 127 && find.length() < 30) {
				find += codePoint;
				scroll = 0;
			}
			return true;
		}
		if (editingText != null) {
			if (codePoint >= 32 && codePoint != '|' && codePoint != 127) {
				editingText.setText(editingText.getText() + codePoint);
			}
			return true;
		}
		return super.charTyped(new net.minecraft.client.input.CharacterEvent(codePoint));
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int keyCode = jxKey.key(), scanCode = jxKey.scancode(), modifiers = jxKey.modifiers();
		if (dropFor != null) {
			if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
				dropFor = null;
			}
			return true;
		}
		if (colorTarget != null) {
			if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
				colorTarget = null;
				Settings.save();
			}
			return true;
		}
		if (editingText != null) {
			if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
				String t = editingText.getText();
				if (!t.isEmpty()) {
					editingText.setText(t.substring(0, t.length() - 1));
				}
			} else if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER
					|| keyCode == GLFW.GLFW_KEY_ESCAPE) {
				editingText = null;
				Settings.save();
			}
			return true;
		}
		if (listeningSetting != null) {
			if (keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE) {
				listeningSetting.setKey(InputConstants.UNKNOWN);
			} else if (keyCode != GLFW.GLFW_KEY_ESCAPE) {
				listeningSetting.setKey(InputConstants.getKey(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, 0)));
			}
			Settings.save();
			listeningSetting = null;
			return true;
		}
		if (listeningKey) {
			if (keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE) {
				listeningMod.clearKey();
			} else if (keyCode != GLFW.GLFW_KEY_ESCAPE) {
				listeningMod.bind(InputConstants.getKey(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, 0)));
			}
			listeningKey = false;
			return true;
		}
		if (finding) {
			if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !find.isEmpty()) {
				find = find.substring(0, find.length() - 1);
				scroll = 0;
			} else if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
				finding = false;
			}
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_F && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
			SearchScreen.open();
			return true;
		}
		if (JenoXxClient.menuKey != null && JenoXxClient.menuKey.matches(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, 0))) {
			Settings.save();
			minecraft.gui.setScreen(null);
			return true;
		}
		return super.keyPressed(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, modifiers));
	}

	@Override
	public void onClose() {
		Settings.save();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
