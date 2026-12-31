package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Die grosse Suche: eine Glas-Zeile mitten im Bild, darunter wachsen die Treffer heraus. Schalter lassen sich direkt
 * in der Liste umlegen, ein Klick (oder Enter) springt genau zu der Einstellung.
 */
public class SearchScreen extends Screen {
	private static final int BAR = 38, ROW = 30;
	private static final String[] KINDS = {"All", "Mods", "Settings", "Pages", "Looks"};
	/** Vorschlaege, solange nichts getippt ist: Symbol und Wort. */
	private static final String[][] IDEAS = {
			{"chart", "FPS"}, {"dot", "PvP"}, {"moon", "Sky"}, {"play", "Music"}, {"send", "Chat"}, {"palette", "Colour"}, {"speaker_off", "Sound"}, {"image", "Clip"},
	};
	private static String text = "";
	private static int kind;
	private final Screen parent;
	private float uiScale = 1f;
	private int vw, vh, x, y, w;
	private int scroll, sel;
	private final Glide glide = new Glide();
	/** Geglaettete Hoehe des Treffer-Fensters. */
	private float grown;
	private long last = System.nanoTime();
	private List<Search.Hit> hits = List.of();
	private String asked = "\n";
	private long askedAt;

	public SearchScreen(Screen parent) {
		super(Component.literal("Search"));
		this.parent = parent;
	}

	private static boolean held;

	private static boolean down(Minecraft mc, int key) {
		return com.mojang.blaze3d.platform.InputConstants.isKeyDown(mc.getWindow(), key);
	}

	/** Strg + K: Suche von ueberall (im Spiel und in unseren Menues, nicht waehrend man im Chat oder auf einem Schild schreibt). */
	public static void tick(Minecraft mc) {
		boolean k = Settings.CL_CTRL_K.bool() && (mc.gui.screen() == null ? mc.level != null : mc.gui.screen() instanceof ModMenuScreen || mc.gui.screen() instanceof ModSettingsScreen
				|| mc.gui.screen() instanceof HudEditorScreen || mc.gui.screen() instanceof CosmeticsScreen || mc.gui.screen() instanceof FriendsScreen) && down(mc, org.lwjgl.glfw.GLFW.GLFW_KEY_K)
				&& (down(mc, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL) || down(mc, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_CONTROL));
		if (k && !held) {
			mc.gui.setScreen(new SearchScreen(mc.gui.screen()));
		}
		held = k;
	}

	static void open() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		mc.gui.setScreen(new SearchScreen(mc.gui.screen() instanceof SearchScreen s ? s.parent : mc.gui.screen()));
	}

	@Override
	protected void init() {
		uiScale = MenuFrame.scale();
		vw = (int) (width / uiScale);
		vh = (int) (height / uiScale);
		w = Math.min(440, vw - 40);
		x = (vw - w) / 2;
		y = Math.max(16, vh / 2 - 160);
	}

	private void ask() {
		String key = kind + text;
		if (!key.equals(asked) || System.currentTimeMillis() - askedAt > 1500) {
			if (!key.equals(asked)) {
				scroll = 0;
				sel = 0;
			}
			asked = key;
			askedAt = System.currentTimeMillis();
			hits = Search.find(text, kind);
		}
		sel = Mth.clamp(sel, 0, Math.max(0, hits.size() - 1));
	}

	private boolean idle() {
		return text.isBlank();
	}

	private int panelY() {
		return y + BAR + 8;
	}

	private int panelH() {
		int max = Math.min(290, vh - 14 - panelY());
		return idle() ? Math.min(max, 112) : Math.min(max, 34 + Math.max(2, hits.size()) * ROW + 10);
	}

	private int listY() {
		return panelY() + 32;
	}

	private int listH() {
		return panelH() - 40;
	}

	/** Platz rechts vom Zaehler: mit Text sitzt dort das X. */
	private int endGap() {
		return text.isEmpty() ? 12 : BAR;
	}

	private int maxScroll() {
		return Math.max(0, hits.size() * ROW - listH());
	}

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
		g.pose().popMatrix();
	}

	private void renderScaled(GuiGraphicsExtractor g, int mx, int my) {
		Look.update();
		ask();
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1e9f);
		last = now;
		int want = panelH();
		grown = Settings.TH_ANIM.bool() ? grown + (want - grown) * (1 - (float) Math.exp(-dt * 16)) : want;
		if (Math.abs(want - grown) < 0.6f) {
			grown = want;
		}

		// Suchzeile
		Ui.iosGlass(g, x, y, w, BAR, BAR / 2);
		Ui.icon(g, "search", x + 15, y + 12, 14, Ui.TEXT);
		float s = 1.35f;
		boolean caret = now / 450_000_000L % 2 == 0;
		if (text.isEmpty()) {
			Ui.textScaled(g, font, "Search everything", Ui.REG, x + 40, y + 14, Ui.MUTE, s);
			if (caret) {
				g.fill(x + 38, y + 12, x + 39, y + 26, Ui.TEXT);
			}
		} else {
			String shown = text;
			while (Ui.width(font, shown) * s > w - 124 && shown.length() > 1) {
				shown = shown.substring(1);
			}
			Ui.textScaled(g, font, shown, Ui.REG, x + 40, y + 14, Ui.TEXT, s);
			if (caret) {
				int cx = x + 41 + Math.round(Ui.width(font, shown) * s);
				g.fill(cx, y + 12, cx + 1, y + 26, Ui.TEXT);
			}
		}
		if (!text.isEmpty()) {
			FlatEditBox.drawClear(g, x, y, w, BAR, FlatEditBox.overClear(mx, my, x, y, w, BAR));
		}
		String count = idle() ? "ESC" : String.valueOf(hits.size());
		int cw = Ui.width(font, count) + 14;
		Ui.box(g, x + w - cw - endGap(), y + 11, cw, 16, 8, Ui.FIELD, Ui.LINE);
		Ui.center(g, font, count, x + w - endGap() - cw / 2, y + 15, Ui.DIM);

		// Treffer
		int py = panelY(), ph = Math.round(grown);
		Ui.iosGlass(g, x, py, w, ph, 22);
		g.enableScissor(x + 2, py + 2, x + w - 2, py + ph - 2);
		if (idle()) {
			ideas(g, mx, my);
		} else {
			kinds(g, mx, my);
			results(g, mx, my);
		}
		g.disableScissor();
	}

	private void ideas(GuiGraphicsExtractor g, int mx, int my) {
		Ui.spaced(g, font, "TRY", Ui.BOLD, x + 18, panelY() + 14, Ui.MUTE, 0.8f, 0.7f);
		for (int i = 0; i < IDEAS.length; i++) {
			int[] r = idea(i);
			boolean hov = Ui.in(mx, my, r[0], r[1], r[2], r[3]);
			Ui.iosTile(g, r[0], r[1], r[2], r[3], 14, hov ? 1 : 0, 0.2f);
			Ui.icon(g, IDEAS[i][0], r[0] + 11, r[1] + 10, 11, hov ? Ui.TEXT : Ui.DIM);
			Ui.text(g, font, IDEAS[i][1], r[0] + 28, r[1] + 12, Ui.TEXT);
		}
	}

	private int[] idea(int i) {
		int gap = 6, iw = (w - 32 - 3 * gap) / 4;
		return new int[] {x + 16 + (i % 4) * (iw + gap), panelY() + 28 + (i / 4) * 37, iw, 31};
	}

	private int[] kindEdges() {
		int[] e = new int[KINDS.length + 1];
		e[0] = x + 14;
		for (int i = 0; i < KINDS.length; i++) {
			e[i + 1] = e[i] + Ui.width(font, KINDS[i]) + 20;
		}
		return e;
	}

	private void kinds(GuiGraphicsExtractor g, int mx, int my) {
		int[] e = kindEdges();
		int ky = panelY() + 9;
		for (int i = 0; i < KINDS.length; i++) {
			int kw = e[i + 1] - e[i] - 4;
			boolean hov = Ui.in(mx, my, e[i], ky, kw, 17);
			if (i == kind) {
				Ui.gem(g, e[i], ky, kw, 17, 8, Ui.BLUE);
			} else if (hov) {
				Ui.fill(g, e[i], ky, kw, 17, 8, Ui.TILE_HOVER);
			}
			Ui.center(g, font, KINDS[i], e[i] + kw / 2, ky + 5, i == kind ? Ui.ON_ACCENT : hov ? Ui.TEXT : Ui.DIM);
		}
		Ui.right(g, font, "Enter opens it", x + w - 18, ky + 5, Ui.MUTE);
	}

	/** Schalter rechts in der Zeile (Mods und An/Aus-Einstellungen). */
	private static boolean switchable(Search.Hit h) {
		return h.kind == Search.MOD && h.module.action == null || h.setting != null && h.setting.type == Setting.Type.BOOL;
	}

	private void results(GuiGraphicsExtractor g, int mx, int my) {
		if (hits.isEmpty()) {
			Ui.center(g, font, "Nothing found", x + w / 2, listY() + 18, Ui.DIM);
			return;
		}
		scroll = glide.step(scroll, maxScroll());
		g.enableScissor(x + 4, listY(), x + w - 4, listY() + listH());
		for (int i = 0; i < hits.size(); i++) {
			int ry = listY() + i * ROW - scroll;
			if (ry + ROW < listY() || ry > listY() + listH()) {
				continue;
			}
			Search.Hit h = hits.get(i);
			boolean hov = Ui.in(mx, my, x + 8, Math.max(ry, listY()), w - 22, ROW) && my < listY() + listH();
			if (i == sel || hov) {
				Ui.iosTile(g, x + 8, ry + 1, w - 22, ROW - 2, 12, hov ? 1 : 0, i == sel ? 0.8f : 0.2f);
			}
			boolean on = h.kind == Search.MOD && h.module.enabled;
			Ui.fill(g, x + 14, ry + 5, 20, 20, 7, on ? Ui.BLUE : Ui.TILE_HOVER);
			int tint = on ? Ui.ON_ACCENT : Ui.DIM;
			if (h.module != null) {
				ModIcons.draw(g, h.icon, x + 18, ry + 9, 12, tint);
			} else {
				Ui.icon(g, h.icon, x + 18, ry + 9, 12, tint);
			}
			int right = x + w - 24;
			if (switchable(h)) {
				Ui.toggle(g, right - 26, ry + 8, 26, 14, h.setting != null ? h.setting.bool() : h.module.enabled, false);
				right -= 36;
			} else {
				String v = h.setting == null ? h.kind == Search.PAGE ? "Page" : h.kind == Search.LOOK ? "Look" : "Open"
						: h.setting.type == Setting.Type.BUTTON || h.setting.type == Setting.Type.TEXT ? "" : h.setting.display();
				v = Ui.fit(font, v, w / 3);
				Ui.right(g, font, v, right, ry + 11, Ui.MUTE);
				right -= Ui.width(font, v) + 10;
			}
			int room = right - x - 42;
			Ui.text(g, font, Ui.fit(font, h.title, room), x + 42, ry + 6, Ui.TEXT);
			Ui.textScaled(g, font, Ui.fit(font, h.path, (int) (room / 0.74f)), Ui.REG, x + 42, ry + 17, Ui.MUTE, 0.74f);
		}
		g.disableScissor();
		if (maxScroll() > 0) {
			Ui.scrollbar(g, x + w - 11, listY() + 2, listH() - 8, hits.size() * ROW, listH(), scroll, false);
		}
	}

	private void flip(Search.Hit h) {
		MenuFrame.click();
		if (h.setting != null) {
			h.setting.cycle(1);
		} else {
			h.module.toggle();
		}
		Settings.save();
	}

	private void go(Search.Hit h) {
		if (h.open != null) {
			h.open.run();
			return;
		}
		MenuFrame.click();
		ModSettingsScreen s = new ModSettingsScreen(this, h.module);
		s.focus(h.setting);
		minecraft.gui.setScreen(s);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		mouseX /= uiScale;
		mouseY /= uiScale;
		if (button != 0) {
			return super.mouseClicked(In.mb(mouseX, mouseY, button), In.dbl);
		}
		if (Ui.in(mouseX, mouseY, x, y, w, BAR)) {
			if (!text.isEmpty() && FlatEditBox.overClear(mouseX, mouseY, x, y, w, BAR)) {
				text = "";
				MenuFrame.click();
			}
			return true;
		}
		if (!Ui.in(mouseX, mouseY, x, panelY(), w, panelH())) {
			onClose();
			return true;
		}
		if (idle()) {
			for (int i = 0; i < IDEAS.length; i++) {
				int[] r = idea(i);
				if (Ui.in(mouseX, mouseY, r[0], r[1], r[2], r[3])) {
					MenuFrame.click();
					text = IDEAS[i][1];
				}
			}
			return true;
		}
		int[] e = kindEdges();
		for (int i = 0; i < KINDS.length; i++) {
			if (Ui.in(mouseX, mouseY, e[i], panelY() + 9, e[i + 1] - e[i] - 4, 17)) {
				MenuFrame.click();
				kind = i;
				return true;
			}
		}
		if (Ui.in(mouseX, mouseY, x + 8, listY(), w - 22, listH())) {
			int i = (int) ((mouseY - listY() + scroll) / ROW);
			if (i >= 0 && i < hits.size()) {
				sel = i;
				Search.Hit h = hits.get(i);
				if (switchable(h) && mouseX > x + w - 56) {
					flip(h);
				} else {
					go(h);
				}
			}
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		glide.wheel(scroll, -scrollY * ROW * 1.6, maxScroll());
		return true;
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent jxChar) {
		char codePoint = (char) jxChar.codepoint();
		if (codePoint >= 32 && codePoint != 127 && text.length() < 40) {
			text += codePoint;
		}
		return true;
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int keyCode = jxKey.key(), scanCode = jxKey.scancode(), modifiers = jxKey.modifiers();
		if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
			text = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0 || text.isEmpty() ? "" : text.substring(0, text.length() - 1);
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP) {
			sel = Mth.clamp(sel + (keyCode == GLFW.GLFW_KEY_DOWN ? 1 : -1), 0, Math.max(0, hits.size() - 1));
			scroll = Mth.clamp(scroll, (sel + 1) * ROW - listH(), sel * ROW);
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
			if (!idle() && !hits.isEmpty()) {
				go(hits.get(sel));
			}
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_ESCAPE && !text.isEmpty()) {
			text = "";
			return true;
		}
		return super.keyPressed(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, modifiers));
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
