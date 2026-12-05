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
 * In der Mitte: Start-Karte mit "Open Mods" und Kacheln fuer Cosmetics, Emotes, JenoXx+, Freunde und MCStory.
 */
public class HudEditorScreen extends Screen {
	/** true, solange der Editor offen ist: HUDs ohne Inhalt zeigen dann Beispieldaten. */
	public static boolean active = false;

	private static final int CHIP = 13;
	private static final int CHIP_HIT = 8;

	private static final int GUIDE_CENTER = 0xE0FFC857;
	private static final int GUIDE_HUD = 0xE05CE1FF;
	private static final int GUIDE_EDGE = 0xA08FA3C4;

	private final Screen parent;
	private ClientModule dragging;
	private ClientModule resizing;
	private int grabX;
	private int grabY;
	private float resizeW0;
	private float resizeH0;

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
		// beta.71: Start-Karte in der Mitte - Logo, grosser "Open Mods"-Knopf, darunter beschriftete Kacheln
		int cw = cardW(), cx = (width - cw) / 2, cy = cardY();
		addRenderableWidget(new GlassButton(cx + 14, cy + 78, cw - 28, 28, "Open Mods", 7,
				b -> minecraft.setScreen(new ModMenuScreen(this))));
		// Reihenfolge: Cosmetics, Emotes, JenoXx+, Freunde, MCStory
		String[] icons = {"shirt|Cosmetics", "emote|Emotes", "star|JenoXx+", "friends|Friends", "camera|MCStory"};
		Button.OnPress[] actions = {
				b -> minecraft.setScreen(new CosmeticsScreen(this)),
				b -> minecraft.setScreen(new CosmeticsScreen(this, true)),
				b -> PlusScreen.open(this),
				b -> minecraft.setScreen(new FriendsScreen(this)),
				b -> minecraft.setScreen(new McStoryScreen(this))};
		int tw = (cw - 28 - 4 * 6) / 5;
		for (int i = 0; i < icons.length; i++) {
			addRenderableWidget(new GlassButton(cx + 14 + i * (tw + 6), cy + 114, tw, 46, icons[i], 6, actions[i]));
		}
	}

	private int cardW() {
		return Math.min(320, width - 16);
	}

	private int cardY() {
		return Math.max(4, height / 2 - 94);
	}

	private static final int CARD_H = 174;

	@Override
	public void removed() {
		active = false;
		Settings.save();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		g.fillGradient(0, 0, width, height, 0x50040810, 0x60081224);
		int cw = cardW(), cx = (width - cw) / 2, cy = cardY();
		Ui.glow(g, width / 2, cy + CARD_H / 2, cw / 2 + 40, Ui.blue(0x22));
		Ui.shadow(g, cx, cy, cw, CARD_H, 18);
		Ui.box(g, cx, cy, cw, CARD_H, 18, 0xC40A0C12, 0x2AFFFFFF);
		g.fill(cx + 18, cy, cx + cw - 18, cy + 1, 0x24FFFFFF);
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

	private ClientModule chipOwner(double mx, double my) {
		return focus != null && bounds(focus) && chipAt(focus, mx, my) != 0 ? focus : null;
	}

	private static void chip(GuiGraphicsExtractor g, String icon, int cx, int cy, boolean hover, int hoverColor) {
		int r = CHIP / 2;
		Ui.shadow(g, cx - r, cy - r, CHIP, CHIP, r);
		Ui.box(g, cx - r, cy - r, CHIP, CHIP, r, hover ? hoverColor : 0xF5101520, hover ? 0x60FFFFFF : 0x40FFFFFF);
		Ui.icon(g, icon, cx - 3, cy - 3, 7, hover ? 0xFFFFFFFF : 0xFFD5DEEE);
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
			boolean act = m == focus;
			Ui.ring(g, h.bx - 2, h.by - 2, h.bw + 4, h.bh + 4, 4, act ? 0xE0FFFFFF : 0x40FFFFFF);
			if (act) {
				Ui.fill(g, h.bx - 2, h.by - 2, h.bw + 4, h.bh + 4, 4, Ui.blue(0x14));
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
			Ui.box(g, lx, ly, lw, 13, 6, 0xF0101520, 0x30FFFFFF);
			Ui.textScaled(g, font, name, Ui.REG, lx + 6, ly + 3.5f, 0xFFFFFFFF, 0.8f);

			int hv = chipHover == focus ? chipAt(focus, mouseX, mouseY) : 0;
			if (resizing == focus) {
				hv = 3;
			}
			chip(g, "gear", gearX(h), gearY(h), hv == 1, Ui.BLUE);
			chip(g, "close", crossX(h), crossY(h), hv == 2, Ui.RED);
			chip(g, "resize", dotX(h), dotY(h), hv == 3, Ui.BLUE);
			if (hv != 0) {
				tip = hv == 1 ? "Settings" : hv == 2 ? "Hide" : "Resize  " + h.scale.get() + "%";
			}
		}
		if (tip != null) {
			WaypointsTab.tooltip(g, font, tip, mouseX, mouseY);
		}

		// Logo, Name und Status in der Start-Karte
		int cw = cardW(), cy = cardY();
		Ui.glow(g, width / 2, cy + 26, 30, Ui.blue(0x40));
		ModIcons.draw(g, "logo", width / 2 - 13, cy + 12, 26, 0xFFFFFFFF);
		int jw = Ui.width(font, "JENOXX", Ui.BOLD);
		int tw = jw + 5 + Ui.width(font, "CLIENT", Ui.LIGHT);
		Ui.text(g, font, "JENOXX", Ui.BOLD, width / 2 - tw / 2, cy + 44, 0xFFFFFFFF);
		Ui.text(g, font, "CLIENT", Ui.LIGHT, width / 2 - tw / 2 + jw + 5, cy + 44, 0xFFE0E6F2);
		int huds = 0;
		for (ClientModule m : modules()) {
			if (m.enabled && m.hud != null) {
				huds++;
			}
		}
		String sub = "HUD Editor  ·  " + huds + (huds == 1 ? " HUD" : " HUDs") + " on screen";
		float sw = Ui.width(font, sub) * 0.75f;
		Ui.textScaled(g, font, sub, Ui.REG, width / 2f - sw / 2f, cy + 58, Ui.MUTE, 0.75f);
		// Hilfe unten
		String help = "Drag a HUD to move  ·  Corner dot: resize  ·  Right-click: reset  ·  Hold Alt: no snapping";
		float hw = Ui.width(font, help) * 0.72f;
		if (hw + 24 < width) {
			Ui.box(g, Math.round(width / 2f - hw / 2f - 10), cy + CARD_H + 8, Math.round(hw + 20), 14, 7, 0xB00A0C12, 0x20FFFFFF);
			Ui.textScaled(g, font, help, Ui.REG, width / 2f - hw / 2f, cy + CARD_H + 11.5f, Ui.DIM, 0.72f);
		}
		if (!Hooks.configOk) {
			Ui.center(g, font, "Mixin config missing - some mods are off!", width / 2, cy + CARD_H + 28, 0xFFFF6B6B);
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
					minecraft.setScreen(new ModSettingsScreen(this, owner));
				} else if (chip == 2) {
					owner.enabled = false;
					Settings.save();
				} else {
					resizing = owner;
					resizeW0 = Math.max(1f, h.bw / h.bs);
					resizeH0 = Math.max(1f, h.bh / h.bs);
				}
				return true;
			}
		}
		ClientModule m = hit(mouseX, mouseY);
		if (m != null) {
			if (button == 0) {
				dragging = m;
				grabX = (int) mouseX - m.hud.bx;
				grabY = (int) mouseY - m.hud.by;
			} else if (button == 1) {
				HudRenderer.resetPosition(m.hud);
				Settings.save();
			}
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
		if (dragging != null && button == 0) {
			HudSettings h = dragging.hud;
			int x = Math.max(0, Math.min(width - h.bw, (int) mouseX - grabX));
			int y = Math.max(0, Math.min(height - h.bh, (int) mouseY - grabY));
			int[] snapped = snap(dragging, x, y);
			HudRenderer.moveTo(h, snapped[0], snapped[1], width, height);
			return true;
		}
		return super.mouseDragged(In.mb(mouseX, mouseY, button), dragX, dragY);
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
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
