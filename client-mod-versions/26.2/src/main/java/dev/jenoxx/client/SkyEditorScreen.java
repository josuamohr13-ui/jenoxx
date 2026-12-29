package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.concurrent.CompletableFuture;

/** Himmel-Editor: einen fertigen Himmel umfaerben, live ansehen, benennen und speichern (siehe {@link MySkies}). */
public class SkyEditorScreen extends Screen {
	private static final int GLOW = 0, TOP = 1, HORIZON = 2, CLOUDS = 3;
	private static final String[] TARGETS = {"Glow", "Top", "Horizon", "Clouds"};
	private static final int[] QUICK = {0xFF3B30, 0xFF8A1F, 0xFFD23C, 0x35E06A, 0x22D8D0, 0x3C8CFF, 0x8B5CFF, 0xFF5CB8, 0xFFFFFF};
	private static Identifier tex;
	private static DynamicTexture texture;
	private static int texW, texH;

	private final Screen parent;
	private int id, base;
	private String name;
	private boolean typing;
	private final Setting strength = Setting.slider("", "Colour strength", 0, 100, 1, 0, Setting.PCT);
	private final Setting hue = Setting.slider("", "Shift colours", -180, 180, 5, 0, v -> v + "\u00B0");
	private final Setting sat = Setting.slider("", "Saturation", 0, 200, 5, 100, Setting.PCT);
	private final Setting bright = Setting.slider("", "Brightness", 20, 250, 5, 100, Setting.PCT);
	private final Setting contrast = Setting.slider("", "Contrast", 40, 220, 5, 100, Setting.PCT);
	private final Setting stars = Setting.slider("", "Stars", 0, 300, 10, 100, Setting.PCT);
	private final Setting[] sliders = {strength, hue, sat, bright, contrast, stars};
	/** Farben zu TARGETS; -1 = passend zum Rest. */
	private final int[] colors = {0xFF3B30, -1, -1, -1};
	private int target;
	private float cH, cS = 1, cL = 0.5f;

	private float uiScale = 1f;
	private int vw, vh, x, y, w, h, lx, lw, rx, rw, ph;
	/** Was die Maus gerade zieht: 0 nichts, 1 Farbton, 2 Helligkeit, 3 Himmel drehen, 10+ Regler. */
	private int drag;
	private double lastX;
	private float turn;
	private CompletableFuture<SkyScenes.Raw> job;
	private String asked = "", painted = "";
	private SkyScenes.Raw raw;

	public SkyEditorScreen(Screen parent, int index) {
		super(Component.literal("Sky editor"));
		this.parent = parent;
		MySkies.Sky s = MySkies.at(index);
		if (s == null) {
			s = MySkies.at(1);
		}
		id = s.id();
		base = s.base();
		name = id == 0 ? "My " + s.name() : s.name();
		show(s.edit());
		pickTarget(GLOW);
	}

	/** Oeffnet den gerade gewaehlten Himmel. */
	public static void open() {
		open(Settings.SKY_SCENE.get());
	}

	static void open(int index) {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new SkyEditorScreen(mc.gui.screen(), index));
	}

	private void show(SkyScenes.Edit e) {
		strength.set(e.strength());
		hue.set(e.hue());
		sat.set(e.sat());
		bright.set(e.bright());
		contrast.set(e.contrast());
		stars.set(e.stars());
		colors[GLOW] = e.color();
		colors[TOP] = e.top();
		colors[HORIZON] = e.horizon();
		colors[CLOUDS] = e.cloud();
	}

	private SkyScenes.Edit edit() {
		return new SkyScenes.Edit(colors[GLOW], strength.get(), hue.get(), sat.get(), bright.get(), contrast.get(), stars.get(),
				colors[TOP], colors[HORIZON], colors[CLOUDS]);
	}

	/** Farbe, die gerade zu sehen ist (auch wenn sie automatisch ist). */
	private int color(int t) {
		if (colors[t] >= 0) {
			return colors[t];
		}
		SkyScenes.Scene s = SkyScenes.scene("", base, edit());
		return t == TOP ? s.zenith() : t == HORIZON ? s.horizon() : s.cloud();
	}

	private boolean automatic(int t) {
		return t == GLOW ? strength.get() == 0 : colors[t] < 0;
	}

	private void pickTarget(int t) {
		target = t;
		float[] hsl = Draw.rgbToHsl(color(t));
		cH = hsl[0];
		cS = hsl[1] < 0.05f ? 1 : hsl[1];
		cL = hsl[2];
	}

	private void applyColor() {
		colors[target] = Draw.hslToRgb(cH, cS, cL) & 0xFFFFFF;
		if (target == GLOW && strength.get() == 0) {
			strength.set(100);
		}
	}

	private void quick(int i) {
		if (i == 0) { // zurueck zum Original
			if (target == GLOW) {
				strength.set(0);
			} else {
				colors[target] = -1;
				pickTarget(target);
			}
			return;
		}
		float keep = cL;
		float[] hsl = Draw.rgbToHsl(QUICK[i - 1]);
		cH = hsl[0];
		cS = hsl[1];
		cL = target == TOP || target == HORIZON ? Mth.clamp(keep, 0.06f, 0.8f) : hsl[2]; // dunkle Himmel bleiben dunkel
		applyColor();
	}

	@Override
	protected void init() {
		uiScale = MenuFrame.scale();
		uiScale *= Math.min(1f, Math.min(height / uiScale / 340f, width / uiScale / 580f)); // kleines Fenster: alles kleiner statt gequetscht
		vw = (int) (width / uiScale);
		vh = (int) (height / uiScale);
		w = Math.min(680, vw - 16);
		h = Math.min(346, vh - 12);
		x = (vw - w) / 2;
		y = (vh - h) / 2;
		lx = x + 18;
		lw = (w - 54) * 54 / 100;
		rx = lx + lw + 18;
		rw = x + w - 18 - rx;
		ph = Math.min(lw * 9 / 16, h - 156);
	}

	// ---- Plaetze ----

	private int previewY() {
		return y + 40;
	}

	private int[] baseRect(int i) {
		int cols = 4, gap = 6, tw = (lw - (cols - 1) * gap) / cols, th = Math.min(30, (h - 116 - ph) / 2);
		return new int[] {lx + i % cols * (tw + gap), previewY() + ph + 24 + i / cols * (th + gap), tw, th};
	}

	private int[] quickRect(int i) {
		int step = rw / (QUICK.length + 1);
		return new int[] {rx + i * step + (step - 16) / 2, y + 128, 16, 16};
	}

	private int sliderY(int i) {
		int from = y + 156, room = h - 156 - 46;
		return from + i * Math.min(24, room / sliders.length);
	}

	private int[] track() {
		return new int[] {rx + 92, rw - 92 - 40};
	}

	/** Knoepfe unten: Save, Save as new, Cancel, Reset, Delete. */
	private int[] button(int i) {
		int by = y + h - 34, right = x + w - 18;
		return switch (i) {
			case 0 -> new int[] {right - 74, by, 74, 22};
			case 1 -> new int[] {right - 74 - 96, by, 90, 22};
			case 2 -> new int[] {right - 74 - (id != 0 ? 96 : 0) - 70, by, 64, 22};
			case 3 -> new int[] {lx, by, 64, 22};
			default -> new int[] {lx + 70, by, 64, 22};
		};
	}

	private boolean shown(int i) {
		return id != 0 || i != 1 && i != 4;
	}

	private static boolean in(double mx, double my, int[] r) {
		return Ui.in(mx, my, r[0], r[1], r[2], r[3]);
	}

	// ---- Zeichnen ----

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
		renderScaled(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale), mouseX / uiScale);
		g.pose().popMatrix();
	}

	private void renderScaled(GuiGraphicsExtractor g, int mx, int my, float exactX) {
		Look.update();
		drag(exactX);
		Ui.iosGlass(g, x, y, w, h, 24);
		Ui.text(g, font, "Sky editor", Ui.BOLD, lx, y + 18, Ui.TEXT);

		// Vorschau
		int py = previewY();
		SkyScenes.Scene sc = SkyScenes.scene("", base, edit());
		if (picture()) {
			Gfx.blit(g, tex, lx, py, lw, ph);
		} else {
			Ui.gradient(g, lx, py, lw, ph, 14, 0xFF000000 | sc.zenith(), 0xFF000000 | sc.horizon());
		}
		if (target == CLOUDS) {
			clouds(g, py, 0xB0000000 | sc.cloud());
		}
		Ui.ring(g, lx, py, lw, ph, 14, Ui.LINE);
		if (drag != 3) {
			String tip = "Drag to look around";
			int tw = Ui.width(font, tip) + 14;
			Ui.fill(g, lx + 8, py + 8, tw, 15, 7, 0x70000000);
			Ui.text(g, font, tip, lx + 15, py + 12, 0xFFFFFFFF);
		}

		// Himmel, auf dem er beruht
		Ui.spaced(g, font, "START FROM", Ui.BOLD, lx, py + ph + 12, Ui.MUTE, 0.8f, 0.7f);
		String over = SkyScenes.ALL[base].name();
		for (int i = 1; i < MySkies.BUILT_IN; i++) {
			int[] r = baseRect(i - 1);
			boolean hov = in(mx, my, r);
			Identifier pic = Preview.thumb(i);
			if (hov) {
				over = SkyScenes.ALL[i].name();
			}
			if (pic != null) {
				Gfx.blit(g, pic, r[0], r[1], r[2], r[3]);
			} else {
				Ui.fill(g, r[0], r[1], r[2], r[3], 6, 0xFF000000 | SkyScenes.ALL[i].horizon());
			}
			if (i == base || hov) {
				Ui.ring(g, r[0] - 2, r[1] - 2, r[2] + 4, r[3] + 4, 8, i == base ? Ui.TEXT : Ui.MUTE);
			}
		}
		Ui.right(g, font, over, lx + lw, py + ph + 11, Ui.DIM);

		// Name
		int ny = y + 18;
		Ui.box(g, rx, ny, rw, 22, 11, Ui.FIELD, typing ? Look.alpha(Ui.BLUE, 0xB0) : Ui.LINE);
		boolean caret = typing && System.currentTimeMillis() / 450 % 2 == 0;
		if (name.isEmpty() && !typing) {
			Ui.text(g, font, "Name of your sky", rx + 12, ny + 7, Ui.MUTE);
		} else {
			String s = Ui.fit(font, name, rw - 48);
			Ui.text(g, font, s, rx + 12, ny + 7, Ui.TEXT);
			if (caret) {
				int cx = rx + 13 + Ui.width(font, s);
				g.fill(cx, ny + 6, cx + 1, ny + 16, Ui.TEXT);
			}
		}
		if (!name.isEmpty()) {
			FlatEditBox.drawClear(g, rx, ny, rw, 22, FlatEditBox.overClear(mx, my, rx, ny, rw, 22));
		}

		// Farbe
		Ui.segmented(g, font, rx, y + 50, rw, 18, TARGETS, target, mx, my);
		for (int i = 0; i < rw; i++) {
			g.fill(rx + i, y + 78, rx + i + 1, y + 90, 0xFF000000 | Draw.hslToRgb(i / (float) rw, 1f, 0.5f));
			g.fill(rx + i, y + 102, rx + i + 1, y + 110, 0xFF000000 | Draw.hslToRgb(cH, cS, 1f - i / (float) (rw - 1)));
		}
		Ui.ring(g, rx - 1, y + 77, rw + 2, 14, 4, Ui.LINE);
		Ui.ring(g, rx - 1, y + 101, rw + 2, 10, 3, Ui.LINE);
		boolean auto = automatic(target);
		knob(g, rx + Math.round(cH * (rw - 1)), y + 75, 18, auto);
		knob(g, rx + Math.round((1 - cL) * (rw - 1)), y + 99, 14, auto);
		for (int i = 0; i <= QUICK.length; i++) {
			int[] r = quickRect(i);
			boolean sel = i == 0 ? auto : !auto && colors[target] == QUICK[i - 1];
			if (sel || in(mx, my, r)) {
				Ui.ring(g, r[0] - 3, r[1] - 3, 22, 22, 11, sel ? Ui.TEXT : Ui.MUTE);
			}
			if (i == 0) {
				Ui.box(g, r[0], r[1], 16, 16, 8, Ui.FIELD, Ui.LINE);
				Ui.icon(g, "refresh", r[0] + 4, r[1] + 4, 8, Ui.TEXT);
			} else {
				Ui.box(g, r[0], r[1], 16, 16, 8, 0xFF000000 | QUICK[i - 1], Ui.LINE);
			}
		}

		// Regler
		int[] t = track();
		for (int i = 0; i < sliders.length; i++) {
			Setting s = sliders[i];
			int sy = sliderY(i);
			boolean act = drag == 10 + i || overSlider(i, mx, my);
			Ui.text(g, font, s.label, rx, sy + 4, act ? Ui.TEXT : Ui.DIM);
			int filled = (int) Math.round(t[1] * s.fraction());
			Ui.fill(g, t[0], sy + 6, t[1], 4, 2, Ui.TRACK);
			Ui.fill(g, t[0], sy + 6, Math.max(4, filled), 4, 2, Ui.BLUE);
			Ui.fill(g, t[0] + filled - 6, sy + 3, 12, 12, 6, 0x30000000);
			Ui.fill(g, t[0] + filled - 5, sy + 3, 10, 10, 5, act ? 0xFFFFFFFF : 0xFFE8E8EC);
			Ui.right(g, font, s.display(), rx + rw, sy + 4, Ui.TEXT);
		}

		String[] labels = {"Save", "Save as new", "Cancel", "Reset", "Delete"};
		for (int i = 0; i < labels.length; i++) {
			if (!shown(i)) {
				continue;
			}
			int[] b = button(i);
			boolean hov = in(mx, my, b), off = i < 2 && blocked(i);
			if (i == 0 && !off) {
				Ui.gem(g, b[0], b[1], b[2], b[3], 11, hov ? Ui.BLUE_HI : Ui.BLUE);
			} else {
				Ui.box(g, b[0], b[1], b[2], b[3], 11, hov && !off ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
			}
			Ui.center(g, font, labels[i], b[0] + b[2] / 2, b[1] + 7, off ? Ui.MUTE : i == 0 ? Ui.ON_ACCENT : i == 4 ? Ui.RED : Ui.TEXT);
		}
	}

	private static void knob(GuiGraphicsExtractor g, int cx, int ky, int kh, boolean faint) {
		Ui.fill(g, cx - 3, ky - 1, 7, kh + 2, 3, 0x60000000);
		Ui.fill(g, cx - 2, ky, 5, kh, 2, faint ? 0x90FFFFFF : 0xFFFFFFFF);
	}

	/** Ein paar Minecraft-Wolken in der gewaehlten Farbe. */
	private void clouds(GuiGraphicsExtractor g, int py, int argb) {
		int[][] at = {{8, 30, 24, 5}, {14, 26, 12, 4}, {44, 40, 20, 5}, {50, 36, 18, 4}, {74, 24, 18, 5}, {70, 29, 16, 3}};
		for (int[] c : at) {
			g.fill(lx + lw * c[0] / 100, py + ph * c[1] / 100, lx + lw * (c[0] + c[2]) / 100, py + ph * (c[1] + c[3]) / 100, argb);
		}
	}

	/** Alle Plaetze belegt: neue Himmel lassen sich dann nicht speichern. */
	private boolean blocked(int button) {
		return MySkies.full() && (button == 1 || id == 0);
	}

	/** Bild berechnen (nebenbei) und umfaerben (sofort); false = noch keins da. */
	private boolean picture() {
		int deg = Math.floorMod(Math.round(turn), 360);
		// beim Umsehen klein und schnell, danach scharf
		int iw = drag == 3 ? 240 : Preview.pixels(lw, 720), ih = Math.max(8, Math.round(ph * iw / (float) lw));
		SkyGround.prepare();
		String want = base + "|" + deg + "|" + iw + "x" + ih;
		if (!want.equals(asked) && (job == null || job.isDone())) {
			asked = want;
			int b = base;
			job = CompletableFuture.supplyAsync(() -> SkyScenes.raw(b, iw, ih, 0, deg));
		}
		if (job != null && job.isDone() && !job.isCompletedExceptionally()) {
			raw = job.join();
		}
		if (raw == null || raw.scene() != base) {
			return false;
		}
		String look = System.identityHashCode(raw) + "|" + edit();
		if (!look.equals(painted)) {
			painted = look;
			int[] px = SkyScenes.compose(raw, edit(), SkyScenes.mood(base, edit(), 1f, 1f), dev.jenoxx.client.Look.r(14) * raw.w() / (float) lw);
			if (texture == null || texW != raw.w() || texH != raw.h()) {
				texW = raw.w();
				texH = raw.h();
				texture = Gfx.texture(texW, texH);
				tex = Identifier.fromNamespaceAndPath("jenoxxclient", "dynamic/sky_editor");
				Minecraft.getInstance().getTextureManager().register(tex, texture);
			}
			Preview.upload(texture, px, texW);
		}
		return true;
	}

	// ---- Eingabe ----

	private boolean overSlider(int i, double mx, double my) {
		int[] t = track();
		return Ui.in(mx, my, t[0] - 6, sliderY(i) - 1, t[1] + 12, Math.min(18, sliderY(1) - sliderY(0)));
	}

	private void drag(float mx) {
		if (drag == 1) {
			cH = Mth.clamp((mx - rx) / (rw - 1), 0f, 1f);
			cS = Math.max(cS, 0.6f);
			cL = Mth.clamp(cL, 0.03f, 0.92f);
			applyColor();
		} else if (drag == 2) {
			cL = 1 - Mth.clamp((mx - rx) / (rw - 1), 0f, 1f);
			applyColor();
		} else if (drag == 3) {
			turn += (float) (lastX - mx) * 90 / lw;
		} else if (drag >= 10) {
			int[] t = track();
			sliders[drag - 10].setFraction((mx - t[0]) / t[1]);
		}
		lastX = mx;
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
		lastX = mouseX;
		typing = Ui.in(mouseX, mouseY, rx, y + 18, rw, 22);
		if (typing) {
			if (!name.isEmpty() && FlatEditBox.overClear(mouseX, mouseY, rx, y + 18, rw, 22)) {
				name = "";
				MenuFrame.click();
			}
			return true;
		}
		if (Ui.in(mouseX, mouseY, lx, previewY(), lw, ph)) {
			drag = 3;
			return true;
		}
		for (int i = 1; i < MySkies.BUILT_IN; i++) {
			if (in(mouseX, mouseY, baseRect(i - 1))) {
				if (id == 0 && name.equals("My " + SkyScenes.ALL[base].name())) {
					name = "My " + SkyScenes.ALL[i].name();
				}
				base = i;
				pickTarget(target);
				MenuFrame.click();
				return true;
			}
		}
		if (Ui.in(mouseX, mouseY, rx, y + 50, rw, 18)) {
			int s = Ui.segmentAt(font, rx, y + 50, rw, 18, TARGETS, mouseX, mouseY);
			if (s >= 0) {
				pickTarget(s);
				MenuFrame.click();
			}
			return true;
		}
		if (Ui.in(mouseX, mouseY, rx - 4, y + 74, rw + 8, 20)) {
			drag = 1;
			return true;
		}
		if (Ui.in(mouseX, mouseY, rx - 4, y + 97, rw + 8, 18)) {
			drag = 2;
			return true;
		}
		for (int i = 0; i <= QUICK.length; i++) {
			if (in(mouseX, mouseY, quickRect(i))) {
				quick(i);
				MenuFrame.click();
				return true;
			}
		}
		for (int i = 0; i < sliders.length; i++) {
			if (overSlider(i, mouseX, mouseY)) {
				drag = 10 + i;
				return true;
			}
		}
		for (int i = 0; i < 5; i++) {
			if (shown(i) && in(mouseX, mouseY, button(i)) && !(i < 2 && blocked(i))) {
				MenuFrame.click();
				press(i);
				return true;
			}
		}
		return true;
	}

	private void press(int i) {
		switch (i) {
			case 0, 1 -> {
				MySkies.save(i == 0 ? id : 0, name, base, edit());
				onClose();
			}
			case 2 -> onClose();
			case 3 -> {
				show(SkyScenes.Edit.NONE);
				pickTarget(target);
			}
			default -> {
				MySkies.delete(id);
				onClose();
			}
		}
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		drag = 0;
		return super.mouseReleased(In.mb(mouseX, mouseY, button));
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent jxChar) {
		char codePoint = (char) jxChar.codepoint();
		if (typing && codePoint >= 32 && codePoint != 127 && codePoint != '|' && codePoint != ';' && codePoint != '\u00A7' && name.length() < MySkies.NAME) {
			name += codePoint;
		}
		return true;
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int keyCode = jxKey.key(), scanCode = jxKey.scancode(), modifiers = jxKey.modifiers();
		if (typing && keyCode == GLFW.GLFW_KEY_BACKSPACE) {
			name = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0 || name.isEmpty() ? "" : name.substring(0, name.length() - 1);
			return true;
		}
		if (typing && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
			typing = false;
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
