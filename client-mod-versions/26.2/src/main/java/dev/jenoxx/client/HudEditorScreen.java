package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * HUD-Editor (Rechte Umschalt-Taste): alle HUDs lassen sich mit der Maus frei verschieben.
 * Pro HUD: Punkt unten rechts = Groesse aendern, Kreuz oben rechts = entfernen, Zahnrad oben links = Einstellungen.
 * Beim Verschieben zeigen Hilfslinien, wenn ein HUD genau mit einem anderen bzw. der Bildschirmmitte fluchtet.
 * In der Mitte: schlanke Leiste mit "Mods" und Symbol-Knoepfen fuer Cosmetics, Emotes, JenoXx+, Freunde und MCStory.
 */
public class HudEditorScreen extends Screen {
	/** true, solange der Editor offen ist: HUDs ohne Inhalt zeigen dann Beispieldaten. */
	public static boolean active = false;

	private static final int CHIP = 9;
	private static final int CHIP_HIT = 6;

	private static final int GUIDE_CENTER = 0xE0FFC857;
	private static final int GUIDE_HUD = 0xE05CE1FF;
	private static final int GUIDE_EDGE = 0xA08FA3C4;

	private final Screen parent;
	private ClientModule dragging;
	private ClientModule resizing;
	private int dragButton;
	private int grabX;
	private int grabY;
	private float resizeW0;
	private float resizeH0;

	/** Mehrere HUDs auf einmal: mit der Maus auf freier Flaeche umrahmen oder mit Umschalt anklicken. */
	private final java.util.Set<ClientModule> picked = new java.util.LinkedHashSet<>();
	private boolean band;
	private int bandX, bandY, bandX1, bandY1;

	/** Aktive Hilfslinien: {Position, Farbe}. */
	private final List<int[]> guidesV = new ArrayList<>();
	private final List<int[]> guidesH = new ArrayList<>();

	public HudEditorScreen(Screen parent) {
		super(Component.literal("HUD Editor"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		active = true;
		// Mono: eine kleine Leiste in der Mitte - Zeichen, Mods-Knopf, Trennstrich, Symbol-Knoepfe
		int y = dockY();
		// Nur ein breiter Mods-Knopf unter Stern und Titel
		addRenderableWidget(new GlassButton(width / 2 - 66, y + 12, 132, 22, "MODS", 1,
				b -> minecraft.gui.setScreen(new ModMenuScreen(this))));
	}

	private static final int DOCK_H = 30;
	private static final int DOCK_W = 230;

	/** Oberkante des Stapels (Zeichen, Mods, Symbol-Knoepfe), mittig im Bild. */
	private int dockY() {
		return height / 2 - DOCK_H / 2;
	}

	@Override
	public void removed() {
		active = false;
		TvWindow.drop();
		TvWindow.cursor(minecraft, 0);
		Settings.save();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		g.fillGradient(0, 0, width, height, Look.dark() ? 0x48000000 : 0x30FFFFFF, Look.dark() ? 0x60000000 : 0x40F2F2F4);
	}

	private List<ClientModule> modules() {
		return ClientModule.ALL;
	}

	private boolean bounds(ClientModule m) {
		return m.enabled && m.hud != null && HudRenderer.wasDrawn(m.hud);
	}

	private ClientModule hit(double mx, double my) {
		List<ClientModule> all = modules();
		for (int i = all.size() - 1; i >= 0; i--) {
			ClientModule m = all.get(i);
			if (!bounds(m)) {
				continue;
			}
			HudSettings h = m.hud;
			if (mx >= h.bx && mx < h.bx + h.bw && my >= h.by && my < h.by + h.bh) {
				return m;
			}
		}
		return null;
	}

	// Chip-Mittelpunkte (bleiben innerhalb des Bildschirms, damit sie auch am Rand klickbar sind)
	private int cx(int x) { return Mth.clamp(x, CHIP / 2 + 1, width - CHIP / 2 - 1); }
	private int cy(int y) { return Mth.clamp(y, CHIP / 2 + 1, height - CHIP / 2 - 1); }
	private int gearX(HudSettings h) { return cx(h.bx); }
	private int gearY(HudSettings h) { return cy(h.by); }
	private int crossX(HudSettings h) { return cx(h.bx + h.bw); }
	private int crossY(HudSettings h) { return cy(h.by); }
	private int dotX(HudSettings h) { return cx(h.bx + h.bw); }
	private int dotY(HudSettings h) { return cy(h.by + h.bh); }

	private static boolean near(double mx, double my, int cx, int cy) {
		return Math.abs(mx - cx) <= CHIP_HIT && Math.abs(my - cy) <= CHIP_HIT;
	}

	/** 1 = Zahnrad, 2 = Kreuz, 3 = Punkt, 0 = nichts. */
	private int chipAt(ClientModule m, double mx, double my) {
		HudSettings h = m.hud;
		if (near(mx, my, dotX(h), dotY(h))) {
			return 3;
		}
		if (near(mx, my, crossX(h), crossY(h))) {
			return 2;
		}
		if (near(mx, my, gearX(h), gearY(h))) {
			return 1;
		}
		return 0;
	}

	/** HUD, dessen Knoepfe gerade sichtbar sind (das unter der Maus, oder das zuletzt beruehrte, solange die Maus nah ist). */
	private ClientModule focus;

	private void updateFocus(double mx, double my) {
		if (dragging != null || resizing != null) {
			focus = dragging != null ? dragging : resizing;
			return;
		}
		if (focus != null && bounds(focus) && corner(focus.hud, mx, my)) {
			return;
		}
		ClientModule h = hit(mx, my);
		if (h != null) {
			if (focus == null || !bounds(focus) || chipAt(focus, mx, my) == 0) {
				focus = h;
			}
			return;
		}
		if (focus != null && (!bounds(focus) || (chipAt(focus, mx, my) == 0 && !nearBox(focus.hud, mx, my)))) {
			focus = null;
		}
	}

	private static boolean nearBox(HudSettings h, double mx, double my) {
		return mx >= h.bx - 10 && mx < h.bx + h.bw + 10 && my >= h.by - 10 && my < h.by + h.bh + 10;
	}

	/** Ecke unten rechts: gross genug, um sie ohne genaues Zielen zu treffen. */
	private static boolean corner(HudSettings h, double mx, double my) {
		int in = Math.min(14, Math.min(h.bw, h.bh) / 3);
		return mx >= h.bx + h.bw - in && mx < h.bx + h.bw + 12 && my >= h.by + h.bh - in && my < h.by + h.bh + 12;
	}

	private void startSize(ClientModule m) {
		resizing = m;
		resizeW0 = Math.max(1f, m.hud.bw / m.hud.bs);
		resizeH0 = Math.max(1f, m.hud.bh / m.hud.bs);
	}

	private ClientModule chipOwner(double mx, double my) {
		return focus != null && bounds(focus) && chipAt(focus, mx, my) != 0 ? focus : null;
	}

	private static void chip(GuiGraphicsExtractor g, String icon, int cx, int cy, boolean hover, int hoverColor) {
		int r = CHIP / 2;
		Ui.shadow(g, cx - r, cy - r, CHIP, CHIP, r);
		Ui.box(g, cx - r, cy - r, CHIP, CHIP, r, hover ? hoverColor : Ui.PANEL, Ui.PANEL_RING);
		Ui.icon(g, icon, cx - 3, cy - 3, 7, Ui.TEXT);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);

		updateFocus(mouseX, mouseY);
		ClientModule chipHover = dragging == null && resizing == null ? chipOwner(mouseX, mouseY) : null;

		for (ClientModule m : modules()) {
			if (!bounds(m)) {
				continue;
			}
			HudSettings h = m.hud;
			boolean act = m == focus || picked.contains(m);
			Ui.ring(g, h.bx - 2, h.by - 2, h.bw + 4, h.bh + 4, 4, act ? Ui.TEXT : Look.alpha(Ui.TEXT, 0x50));
			if (act) {
				Ui.fill(g, h.bx - 2, h.by - 2, h.bw + 4, h.bh + 4, 4, Look.alpha(Ui.BLUE, 0x18));
			}
			Ui.ring(g, h.bx - 2, h.by - 2, h.bw + 4, h.bh + 4, 3, act ? 0xF0FFFFFF : 0x36FFFFFF);
		}

		if (band) {
			int x = Math.min(bandX, bandX1), y = Math.min(bandY, bandY1), w = Math.abs(bandX1 - bandX), h = Math.abs(bandY1 - bandY);
			if (w > 2 || h > 2) {
				g.fill(x, y, x + w, y + h, 0x28FFFFFF);
				g.fill(x, y, x + w, y + 1, 0xC0FFFFFF);
				g.fill(x, y + h - 1, x + w, y + h, 0xC0FFFFFF);
				g.fill(x, y, x + 1, y + h, 0xC0FFFFFF);
				g.fill(x + w - 1, y, x + w, y + h, 0xC0FFFFFF);
			}
		}
		// Hilfslinien
		for (int[] v : guidesV) {
			g.fill(v[0], 0, v[0] + 1, height, v[1]);
		}
		for (int[] hz : guidesH) {
			g.fill(0, hz[0], width, hz[0] + 1, hz[1]);
		}

		// Name + Knoepfe nur beim aktiven HUD (kein Durcheinander mehr)
		String tip = null;
		if (focus != null && bounds(focus)) {
			HudSettings h = focus.hud;
			String name = focus.name;
			int lw = (int) (Ui.width(font, name) * 0.8f) + 12;
			int lx = Mth.clamp(h.bx + h.bw / 2 - lw / 2, 2, width - lw - 2);
			int ly = h.by >= 26 ? h.by - 26 : h.by + h.bh + 12;
			Ui.box(g, lx, ly, lw, 13, 6, Ui.PANEL, Ui.PANEL_RING);
			Ui.textScaled(g, font, name, Ui.REG, lx + 6, ly + 3.5f, Ui.TEXT, 0.8f);

			int hv = chipHover == focus ? chipAt(focus, mouseX, mouseY) : 0;
			if (hv == 0 && dragging == null && corner(h, mouseX, mouseY)) {
				hv = 3;
			}
			int ex = h.bx + h.bw + 3, ey = h.by + h.bh + 3, ec = hv == 3 || resizing == focus ? 0xFFFFFFFF : 0xA0FFFFFF; // feiner Griff an der Ecke
			Gfx.push(g);
			Gfx.translate(g, ex, ey);
			Gfx.scale(g, 0.5f);
			g.fill(-11, -2, 0, 0, ec);
			g.fill(-2, -11, 0, -2, ec);
			Gfx.pop(g);
			if (resizing == focus) {
				hv = 3;
			}
			chip(g, "gear", gearX(h), gearY(h), hv == 1, Ui.BLUE);
			chip(g, "close", crossX(h), crossY(h), hv == 2, Ui.RED);
			if (hv != 0) {
				tip = hv == 1 ? "Settings" : hv == 2 ? "Hide" : h.scale.get() + "%";
			}
		}
		if (tip != null) {
			float k = 0.7f;
			int tw = Math.round(Ui.width(font, tip) * k) + 8, tx = Mth.clamp(mouseX + 7, 2, width - tw - 2), ty = Mth.clamp(mouseY + 9, 2, height - 13);
			Ui.fill(g, tx, ty, tw, 11, 5, 0xD8101013);
			Ui.textScaled(g, font, tip, Ui.REG, tx + 4, ty + 2.8f, 0xFFF2F2F4, k);
		}

		// Logo + Name ueber dem Mods-Button
		ModIcons.draw(g, "logo", width / 2 - 17, height / 2 - 58, 34, 0xFFFFFFFF);
		int tw = Ui.width(font, "JenoXx", Ui.BOLD) + 5 + Ui.width(font, "Client", Ui.LIGHT);
		Ui.text(g, font, "JenoXx", Ui.BOLD, width / 2 - tw / 2, height / 2 - 20, 0xFFFFFFFF);
		Ui.text(g, font, "Client", Ui.LIGHT, width / 2 - tw / 2 + Ui.width(font, "JenoXx", Ui.BOLD) + 5, height / 2 - 20, 0xFFE0E0E6);
		if (!Hooks.configOk) {
			Ui.center(g, font, "Mixin config missing - some mods are off!", width / 2, height / 2 + 30, Ui.RED);
		} else if (picked.size() > 1) {
			String s = picked.size() + " HUDs selected - drag one to move them all";
			Ui.textScaled(g, font, s, Ui.REG, width / 2f - Ui.width(font, s) * 0.4f, height / 2 + 26, 0xB0FFFFFF, 0.8f);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		if (super.mouseClicked(In.mb(mouseX, mouseY, button), In.dbl)) {
			return true;
		}
		// Chips zuerst (sie ragen ueber den Rahmen hinaus)
		if (button == 0) {
			ClientModule owner = chipOwner(mouseX, mouseY);
			if (owner == null) {
				updateFocus(mouseX, mouseY);
				owner = chipOwner(mouseX, mouseY);
			}
			if (owner != null) {
				int chip = chipAt(owner, mouseX, mouseY);
				HudSettings h = owner.hud;
				if (chip == 1) {
					minecraft.gui.setScreen(new ModSettingsScreen(this, owner));
				} else if (chip == 2) {
					owner.enabled = false;
					Settings.save();
				} else {
					startSize(owner);
				}
				return true;
			}
			if (focus != null && bounds(focus) && corner(focus.hud, mouseX, mouseY)) {
				startSize(focus);
				return true;
			}
		}
		ClientModule m = hit(mouseX, mouseY);
		if (m != null) {
			if (minecraft.hasShiftDown() && button == 0) {
				if (!picked.remove(m)) {
					picked.add(m);
				}
				return true;
			}
			if (!picked.contains(m)) {
				picked.clear();
			}
			// links und rechts: beides verschiebt
			if (button <= 1 && dragging == null) {
				dragging = m;
				dragButton = button;
				grabX = (int) mouseX - m.hud.bx;
				grabY = (int) mouseY - m.hud.by;
			}
			return true;
		}
		picked.clear();
		if (button <= 1 && TvWindow.grab(minecraft, mouseX / width, mouseY / height, null, true)) {
			return true; // Bildschirm von Watch Together in der Welt
		}
		if (button == 0) {
			band = true;
			bandX = bandX1 = (int) mouseX;
			bandY = bandY1 = (int) mouseY;
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dragX, double dragY) {
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		if (resizing != null && button == 0) {
			HudSettings h = resizing.hud;
			float sx = (float) (mouseX - h.bx) / resizeW0;
			float sy = (float) (mouseY - h.by) / resizeH0;
			float s = Mth.clamp((sx + sy) / 2f, 0.5f, 2.5f);
			int topLeftX = h.bx;
			int topLeftY = h.by;
			h.scale.set(Math.round(s * 100f));
			float ns = h.scale.get() / 100f;
			h.bs = ns;
			h.bw = Math.round(resizeW0 * ns);
			h.bh = Math.round(resizeH0 * ns);
			// links oben bleibt stehen
			HudRenderer.moveTo(h, topLeftX, topLeftY, width, height);
			return true;
		}
		if (band && button == 0) {
			bandX1 = (int) mouseX;
			bandY1 = (int) mouseY;
			picked.clear();
			for (ClientModule m : modules()) {
				if (bounds(m) && m.hud.bx < Math.max(bandX, bandX1) && m.hud.bx + m.hud.bw > Math.min(bandX, bandX1)
						&& m.hud.by < Math.max(bandY, bandY1) && m.hud.by + m.hud.bh > Math.min(bandY, bandY1)) {
					picked.add(m);
				}
			}
			return true;
		}
		if (dragging != null && button == dragButton) {
			HudSettings h = dragging.hud;
			if (picked.size() > 1 && picked.contains(dragging)) {
				moveAll((int) mouseX - grabX - h.bx, (int) mouseY - grabY - h.by);
				return true;
			}
			int x = Math.max(0, Math.min(width - h.bw, (int) mouseX - grabX));
			int y = Math.max(0, Math.min(height - h.bh, (int) mouseY - grabY));
			int[] snapped = snap(dragging, x, y);
			HudRenderer.moveTo(h, snapped[0], snapped[1], width, height);
			return true;
		}
		return super.mouseDragged(In.mb(mouseX, mouseY, button), dragX, dragY);
	}

	/** Alle ausgewaehlten HUDs gemeinsam verschieben; am Bildrand halten alle zusammen an. */
	private void moveAll(int dx, int dy) {
		picked.removeIf(m -> !bounds(m));
		for (ClientModule m : picked) {
			dx = Math.max(-m.hud.bx, Math.min(width - m.hud.bw - m.hud.bx, dx));
			dy = Math.max(-m.hud.by, Math.min(height - m.hud.bh - m.hud.by, dy));
		}
		for (ClientModule m : picked) {
			int x = m.hud.bx + dx, y = m.hud.by + dy;
			HudRenderer.moveTo(m.hud, x, y, width, height);
			m.hud.bx = x; // bis zum naechsten Bild
			m.hud.by = y;
		}
	}

	/** Rastet an Bildschirmmitte, Raendern und anderen HUDs ein und sammelt die Hilfslinien. */
	private int[] snap(ClientModule moving, int x, int y) {
		guidesV.clear();
		guidesH.clear();
		HudSettings h = moving.hud;
		if (minecraft.hasAltDown()) {
			return new int[]{x, y};
		}
		List<int[]> candX = new ArrayList<>(); // {Position, Farbe}
		List<int[]> candY = new ArrayList<>();
		candX.add(new int[]{width / 2, GUIDE_CENTER});
		candY.add(new int[]{height / 2, GUIDE_CENTER});
		candX.add(new int[]{0, GUIDE_EDGE});
		candX.add(new int[]{width - 1, GUIDE_EDGE});
		candY.add(new int[]{0, GUIDE_EDGE});
		candY.add(new int[]{height - 1, GUIDE_EDGE});
		for (ClientModule m : modules()) {
			if (m == moving || !bounds(m)) {
				continue;
			}
			HudSettings o = m.hud;
			candX.add(new int[]{o.bx, GUIDE_HUD});
			candX.add(new int[]{o.bx + o.bw / 2, GUIDE_HUD});
			candX.add(new int[]{o.bx + o.bw - 1, GUIDE_HUD});
			candY.add(new int[]{o.by, GUIDE_HUD});
			candY.add(new int[]{o.by + o.bh / 2, GUIDE_HUD});
			candY.add(new int[]{o.by + o.bh - 1, GUIDE_HUD});
		}
		int[] ax = {0, h.bw / 2, h.bw - 1};
		int[] ay = {0, h.bh / 2, h.bh - 1};
		x += Snap.bestOffset(x, ax, candX);
		y += Snap.bestOffset(y, ay, candY);
		x = Math.max(0, Math.min(width - h.bw, x));
		y = Math.max(0, Math.min(height - h.bh, y));
		Snap.collect(x, ax, candX, guidesV);
		Snap.collect(y, ay, candY, guidesH);
		return new int[]{x, y};
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		if (TvWindow.drop()) {
			return true;
		}
		if (band && button == 0) {
			band = false;
			return true;
		}
		if (dragging != null || resizing != null) {
			dragging = null;
			resizing = null;
			guidesV.clear();
			guidesH.clear();
			Settings.save();
			return true;
		}
		return super.mouseReleased(In.mb(mouseX, mouseY, button));
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int keyCode = jxKey.key(), scanCode = jxKey.scancode(), modifiers = jxKey.modifiers();
		if (JenoXxClient.menuKey != null && JenoXxClient.menuKey.matches(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, 0))) {
			onClose();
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
