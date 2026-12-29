package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Liste aller Partikel-Arten: an/aus, Menge und Groesse je Art, mit Suche. */
public class ParticlesScreen extends Screen {
	private static final int ROW = 22;

	private final Screen parent;
	private final List<String> all = ParticleControl.allIds();
	private String search = "";
	private boolean searchFocus;
	private int scroll;
	private final Glide glide = new Glide();
	private boolean dragBar;
	private int dragGrab;
	/** Gerade gezogener Regler: Zeilen-ID und Spalte (1 = Menge, 2 = Groesse). */
	private String dragId;
	private int dragCol;
	private int px, py, pw, ph, listX, listY, listW, listH;

	public ParticlesScreen(Screen parent) {
		super(Component.literal("Particles"));
		this.parent = parent;
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new ParticlesScreen(mc.gui.screen()));
	}

	@Override
	protected void init() {
		pw = Math.min(Mth.clamp((int) (width * 0.62), 400, 560), width - 12);
		ph = Math.min(Mth.clamp((int) (height * 0.78), 240, 380), height - 12);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		listX = px + 16;
		listW = pw - 40;
		listY = py + 58;
		listH = py + ph - 12 - listY;
	}

	private List<String> filtered() {
		String q = search.trim().toLowerCase(Locale.ROOT);
		List<String> out = new ArrayList<>();
		for (String id : all) {
			if (q.isEmpty() || ParticleControl.nice(id).toLowerCase(Locale.ROOT).contains(q) || id.contains(q)) {
				out.add(id);
			}
		}
		return out;
	}

	private int contentH(int n) { return n * ROW; }
	private int maxScroll(int n) { return Math.max(0, contentH(n) - listH); }
	private int barX() { return px + pw - 12; }

	// Spalten
	private int switchX() { return listX + listW - 24; }
	private int sizeX() { return switchX() - 12 - 70; }
	private int amountX() { return sizeX() - 16 - 90; }

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level != null) {
			if (!Liquid.on()) {
				extractBlurredBackground(g);
			}
			g.fill(0, 0, width, height, Look.dark() ? 0x48000000 : 0x30FFFFFF);
		} else {
			super.extractBackground(g, mouseX, mouseY, partialTick);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		Ui.shadow(g, px, py, pw, ph, 14);
		Look.update();
		Ui.glass(g, px, py, pw, ph, 16, Ui.BG);
		g.enableScissor(px + 2, py + 2, px + pw - 2, py + ph - 2);
		
		g.disableScissor();

		boolean back = Ui.in(mouseX, mouseY, px + 14, py + 14, 20, 20);
		Ui.iconButton(g, "chevron_left", px + 14, py + 14, 20, back, Ui.TILE_HOVER, Ui.TEXT);
		Ui.textScaled(g, font, "Particles", Ui.BOLD, px + 42, py + 15, Ui.TEXT, 1.35f);
		Ui.textScaled(g, font, all.size() + " particle types", Ui.REG, px + 42, py + 29, Ui.MUTE, 0.8f);

		// Suche + Zuruecksetzen
		int rw = Ui.width(font, "Reset all") + 20;
		int rx = px + pw - 16 - rw;
		boolean rh = Ui.in(mouseX, mouseY, rx, py + 15, rw, 18);
		Ui.box(g, rx, py + 15, rw, 18, 9, rh ? Ui.TILE_HOVER : Ui.FIELD, Ui.LINE);
		Ui.center(g, font, "Reset all", rx + rw / 2, py + 20, Ui.TEXT);
		int sw = 130;
		int sx = rx - 8 - sw;
		Ui.box(g, sx, py + 15, sw, 18, 9, Ui.FIELD, searchFocus ? Look.alpha(Ui.BLUE, 0xB0) : Ui.LINE);
		Ui.icon(g, "search", sx + 7, py + 19, 9, Ui.MUTE);
		String shown = search.isEmpty() && !searchFocus ? "Search" : search + (searchFocus && (System.currentTimeMillis() / 450) % 2 == 0 ? "|" : "");
		if (!search.isEmpty()) {
			FlatEditBox.drawClear(g, sx, py + 15, sw, 18, FlatEditBox.overClear(mouseX, mouseY, sx, py + 15, sw, 18));
		}
		Ui.text(g, font, Ui.fit(font, shown, sw - 40), sx + 21, py + 20, search.isEmpty() && !searchFocus ? Ui.MUTE : Ui.TEXT);

		// Spaltenkoepfe
		Ui.textScaled(g, font, "AMOUNT", Ui.BOLD, amountX(), listY - 10, Ui.MUTE, 0.7f);
		Ui.textScaled(g, font, "SIZE", Ui.BOLD, sizeX(), listY - 10, Ui.MUTE, 0.7f);
		Ui.textScaled(g, font, "ON", Ui.BOLD, switchX() + 4, listY - 10, Ui.MUTE, 0.7f);

		List<String> list = filtered();
		scroll = glide.step(scroll, maxScroll(list.size()));
		g.enableScissor(listX - 2, listY, listX + listW + 2, listY + listH);
		for (int i = 0; i < list.size(); i++) {
			int y = listY + i * ROW - scroll;
			if (y + ROW < listY || y > listY + listH) {
				continue;
			}
			String id = list.get(i);
			int[] v = ParticleControl.get(id);
			boolean changed = v[0] == 0 || v[1] != 100 || v[2] != 100;
			Ui.fill(g, listX, y + 1, listW, ROW - 2, 7, i % 2 == 0 ? Ui.TILE : Look.alpha(Ui.TILE, (Ui.TILE >>> 24) / 2));
			if (changed) {
				Ui.fill(g, listX + 4, y + 8, 4, 4, 2, Ui.BLUE);
			}
			ParticlePreview.draw(g, id, listX + 11, y + 2, 18);
			Ui.text(g, font, Ui.fit(font, ParticleControl.nice(id), amountX() - listX - 44), listX + 34, y + 7,
					v[0] == 1 ? Ui.TEXT : Ui.MUTE);
			slider(g, amountX(), y, 90, v[1] / 500.0, v[1] + "%", v[0] == 1);
			slider(g, sizeX(), y, 70, (v[2] - 25) / 275.0, v[2] + "%", v[0] == 1);
			boolean sh = Ui.in(mouseX, mouseY, switchX(), y + 5, 24, 12);
			Ui.toggle(g, switchX(), y + 5, 24, 12, v[0] == 1, sh);
		}
		g.disableScissor();
		if (maxScroll(list.size()) > 0) {
			Ui.scrollbar(g, barX(), listY, listH, contentH(list.size()), listH, scroll,
					dragBar || Ui.in(mouseX, mouseY, barX() - 3, listY, 10, listH));
		}
	}

	private void slider(GuiGraphicsExtractor g, int x, int y, int w, double f, String value, boolean on) {
		int trackW = w - 30;
		int ty = y + ROW / 2 - 2;
		Ui.fill(g, x, ty, trackW, 4, 2, Ui.TRACK);
		int filled = (int) Math.round(trackW * Mth.clamp(f, 0, 1));
		Ui.fill(g, x, ty, Math.max(4, filled), 4, 2, on ? Ui.BLUE : Ui.MUTE);
		Ui.fill(g, Mth.clamp(x + filled - 4, x - 1, x + trackW - 7), ty - 3, 10, 10, 5, 0xFFFFFFFF);
		Ui.textScaled(g, font, value, Ui.REG, x + trackW + 5, y + 7.5f, Ui.DIM, 0.8f);
	}

	private void applySlider(String id, int col, double mx) {
		int[] v = ParticleControl.get(id);
		if (col == 1) {
			double f = Mth.clamp((mx - amountX()) / 60.0, 0, 1);
			int amount = (int) (Math.round(f * 500 / 10.0) * 10);
			ParticleControl.set(id, v[0], amount, v[2]);
		} else {
			double f = Mth.clamp((mx - sizeX()) / 40.0, 0, 1);
			int size = 25 + (int) (Math.round(f * 275 / 5.0) * 5);
			ParticleControl.set(id, v[0], v[1], size);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (button != 0) {
			return super.mouseClicked(In.mb(mx, my, button), In.dbl);
		}
		if (Ui.in(mx, my, px + 14, py + 14, 20, 20)) {
			MenuFrame.click();
			onClose();
			return true;
		}
		int rw = Ui.width(font, "Reset all") + 20;
		int rx = px + pw - 16 - rw;
		if (Ui.in(mx, my, rx, py + 15, rw, 18)) {
			MenuFrame.click();
			ParticleControl.resetAll();
			return true;
		}
		searchFocus = Ui.in(mx, my, rx - 8 - 130, py + 15, 130, 18);
		if (searchFocus) {
			if (!search.isEmpty() && FlatEditBox.overClear(mx, my, rx - 8 - 130, py + 15, 130, 18)) {
				search = "";
				scroll = 0;
				MenuFrame.click();
			}
			return true;
		}
		List<String> list = filtered();
		if (maxScroll(list.size()) > 0 && Ui.in(mx, my, barX() - 3, listY, 10, listH)) {
			int content = contentH(list.size());
			int thumbH = Math.max(18, (int) ((long) listH * listH / Math.max(1, content)));
			int thumbY = listY + (int) ((listH - thumbH) * (scroll / (double) Math.max(1, maxScroll(list.size()))));
			dragGrab = my >= thumbY && my < thumbY + thumbH ? (int) (my - thumbY) : thumbH / 2;
			scroll = Ui.scrollFromThumb(my, listY, listH, content, listH, dragGrab);
			dragBar = true;
			return true;
		}
		if (!Ui.in(mx, my, listX, listY, listW, listH)) {
			return super.mouseClicked(In.mb(mx, my, button), In.dbl);
		}
		int i = (int) ((my - listY + scroll) / ROW);
		if (i < 0 || i >= list.size()) {
			return true;
		}
		String id = list.get(i);
		int y = listY + i * ROW - scroll;
		if (Ui.in(mx, my, switchX() - 2, y + 3, 28, 16)) {
			int[] v = ParticleControl.get(id);
			ParticleControl.set(id, v[0] == 1 ? 0 : 1, v[1], v[2]);
			MenuFrame.click();
			return true;
		}
		if (Ui.in(mx, my, amountX() - 4, y, 68, ROW)) {
			dragId = id;
			dragCol = 1;
			applySlider(id, 1, mx);
			return true;
		}
		if (Ui.in(mx, my, sizeX() - 4, y, 48, ROW)) {
			dragId = id;
			dragCol = 2;
			applySlider(id, 2, mx);
			return true;
		}
		return true;
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (dragBar) {
			scroll = Ui.scrollFromThumb(my, listY, listH, contentH(filtered().size()), listH, dragGrab);
			return true;
		}
		if (dragId != null) {
			applySlider(dragId, dragCol, mx);
			return true;
		}
		return super.mouseDragged(In.mb(mx, my, button), dx, dy);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (dragId != null) {
			Settings.save();
		}
		dragBar = false;
		dragId = null;
		return super.mouseReleased(In.mb(mx, my, button));
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		glide.wheel(scroll, -sy * 44, maxScroll(filtered().size()));
		return true;
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent jxChar) {
		char c = (char) jxChar.codepoint();
		int modifiers = 0;
		if (c >= 32 && c != 127 && search.length() < 24 && (searchFocus || Character.isLetterOrDigit(c))) {
			searchFocus = true;
			search += c;
			scroll = 0;
			return true;
		}
		return super.charTyped(new net.minecraft.client.input.CharacterEvent(c));
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int key = jxKey.key(), scan = jxKey.scancode(), mods = jxKey.modifiers();
		if (searchFocus) {
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (!search.isEmpty()) {
					search = search.substring(0, search.length() - 1);
				}
				return true;
			}
			if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) {
				searchFocus = false;
				return true;
			}
		}
		return super.keyPressed(new net.minecraft.client.input.KeyEvent(key, scan, mods));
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
