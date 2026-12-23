package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Eigenes Fadenkreuz malen: 15 x 15 Pixel, Zeichnen / Radieren, Spiegeln, Vorschau in echter Groesse. */
public class CrosshairEditorScreen extends Screen {
	private static final int G = CrosshairRenderer.CUSTOM;
	private static final String[] TOOLS = {"Draw", "Erase"};
	private static final String[] MIRROR = {"No mirror", "Mirror", "4-way"};

	private final Screen parent;
	/** true = Zielform des Indicators malen (beim Zielen auf einen Spieler). */
	private final boolean target;
	private int template = -1;
	private final boolean[] cells = new boolean[G * G];
	private int tool = 0;
	private int mirror = 2;
	private int px, py, pw = 330, ph = 270;
	private int cell;

	public CrosshairEditorScreen(Screen parent) {
		this(parent, false);
	}

	public CrosshairEditorScreen(Screen parent, boolean target) {
		super(Component.literal("Crosshair editor"));
		this.parent = parent;
		this.target = target;
		String d = (target ? Settings.CH_IND_DATA : Settings.CH_DATA).getText();
		if (d.length() < G * G || d.indexOf('1') < 0) {
			d = target ? CrosshairRenderer.shapeToData(CrosshairRenderer.targetShape(6))
					: CrosshairRenderer.presetToData(Settings.CH_PRESET.get());
		}
		for (int i = 0; i < G * G && i < d.length(); i++) {
			cells[i] = d.charAt(i) == '1';
		}
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new CrosshairEditorScreen(mc.gui.screen()));
	}

	/** Zielform des Indicators selbst malen. */
	public static void openIndicator() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new CrosshairEditorScreen(mc.gui.screen(), true));
	}

	private static final String[] TEMPLATE_NAMES = {"X", "Corners", "Circle", "Circle + dot", "Square", "Cross + dot", "Vanilla + corners"};

	@Override
	protected void init() {
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		cell = 12;
		addRenderableWidget(new GlassButton(px + 220, py + 120, 94, 18, "Clear", 0, b -> java.util.Arrays.fill(cells, false)));
		if (target) {
			// Vorlage: jede Zielform als Startpunkt zum Weitermalen (Klick = naechste)
			addRenderableWidget(new GlassButton(px + 220, py + 142, 94, 18,
					template < 0 ? "Template..." : Ui.fit(font, TEMPLATE_NAMES[template], 86), 0, b -> {
				template = (template + 1) % CrosshairRenderer.TEMPLATES;
				String d = CrosshairRenderer.shapeToData(CrosshairRenderer.targetShape(template));
				for (int i = 0; i < G * G; i++) {
					cells[i] = d.charAt(i) == '1';
				}
				rebuildWidgets();
			}));
		} else addRenderableWidget(new GlassButton(px + 220, py + 142, 94, 18, "From preset", 0, b -> {
			String d = CrosshairRenderer.presetToData(Settings.CH_PRESET.get() == 8 ? 0 : Settings.CH_PRESET.get());
			for (int i = 0; i < G * G; i++) {
				cells[i] = d.charAt(i) == '1';
			}
		}));
		addRenderableWidget(new GlassButton(px + pw - 16 - 74, py + ph - 30, 74, 20, "Save", 1, b -> save()));
		addRenderableWidget(new GlassButton(px + pw - 16 - 74 - 80, py + ph - 30, 74, 20, "Cancel", 0, b -> onClose()));
	}

	private int gx() { return px + 16; }
	private int gy() { return py + 40; }

	private void save() {
		StringBuilder sb = new StringBuilder();
		for (boolean b : cells) {
			sb.append(b ? '1' : '0');
		}
		if (target) {
			Settings.CH_IND_DATA.setText(sb.toString());
			Settings.CH_IND_SHAPE.set(7); // "Custom (drawn)"
		} else {
			Settings.CH_DATA.setText(sb.toString());
			Settings.CH_PRESET.set(8);
		}
		Settings.save();
		onClose();
	}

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
		Ui.shadow(g, px, py, pw, ph, 14);
		Look.update();
		Ui.glass(g, px, py, pw, ph, 16, Ui.BG);
		ModIcons.draw(g, "crosshair", px + 16, py + 12, 14, Ui.TEXT);
		Ui.textScaled(g, font, "Draw your crosshair", Ui.BOLD, px + 36, py + 13, Ui.TEXT, 1.15f);
		g.fill(px + 16, py + 32, px + pw - 16, py + 33, Ui.LINE);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		int gx = gx();
		int gy = gy();
		int size = G * cell;
		Ui.fill(g, gx - 3, gy - 3, size + 6, size + 6, 6, 0x50000000);
		int c = G / 2;
		for (int y = 0; y < G; y++) {
			for (int x = 0; x < G; x++) {
				int sx = gx + x * cell;
				int sy = gy + y * cell;
				boolean on = cells[y * G + x];
				boolean hov = Ui.in(mouseX, mouseY, sx, sy, cell, cell);
				int bg = (x == c || y == c) ? Look.alpha(Ui.BLUE, 0x22) : Look.alpha(Ui.TEXT, 0x0C);
				g.fill(sx + 1, sy + 1, sx + cell, sy + cell, on ? Ui.TEXT : (hov ? Look.alpha(Ui.TEXT, 0x40) : bg));
			}
		}
		// Werkzeuge
		int tx = px + 220;
		Ui.text(g, font, "Tool", tx, py + 42, Ui.DIM);
		Ui.segmented(g, font, tx, py + 52, 94, 16, TOOLS, tool, mouseX, mouseY);
		Ui.text(g, font, "Symmetry", tx, py + 76, Ui.DIM);
		Ui.segmented(g, font, tx, py + 86, 94, 16, new String[]{"1", "2", "4"}, mirror, mouseX, mouseY);
		Ui.textScaled(g, font, MIRROR[mirror], Ui.LIGHT, tx, py + 105, Ui.MUTE, 0.8f);

		// Vorschau in Spielgroesse
		Ui.text(g, font, "Preview", tx, py + 170, Ui.DIM);
		Ui.fill(g, tx, py + 180, 40, 30, 6, 0xFF6E8F5A);
		int cx = tx + 20;
		int cy = py + 195;
		for (int y = 0; y < G; y++) {
			for (int x = 0; x < G; x++) {
				if (cells[y * G + x]) {
					g.fill(cx - c + x, cy - c + y, cx - c + x + 1, cy - c + y + 1,
							target && Settings.CH_IND_MODE.get() != 0 ? Settings.CH_IND_COLOR.argb() : Settings.CH_COLOR.argb());
				}
			}
		}
		Ui.textScaled(g, font, "Tip: drag to paint", Ui.LIGHT, gx, py + ph - 24, Ui.MUTE, 0.8f);
	}

	private boolean paint(double mx, double my, boolean erase) {
		int x = (int) Math.floor((mx - gx()) / cell);
		int y = (int) Math.floor((my - gy()) / cell);
		if (x < 0 || y < 0 || x >= G || y >= G) {
			return false;
		}
		boolean v = !erase;
		setCell(x, y, v);
		if (mirror >= 1) {
			setCell(G - 1 - x, y, v);
		}
		if (mirror == 2) {
			setCell(x, G - 1 - y, v);
			setCell(G - 1 - x, G - 1 - y, v);
		}
		return true;
	}

	private void setCell(int x, int y, boolean v) {
		cells[y * G + x] = v;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		int t = Ui.segmentAt(font, px + 220, py + 52, 94, 16, TOOLS, mx, my);
		if (t >= 0) {
			tool = t;
			return true;
		}
		int m = Ui.segmentAt(font, px + 220, py + 86, 94, 16, new String[]{"1", "2", "4"}, mx, my);
		if (m >= 0) {
			mirror = m;
			return true;
		}
		if (paint(mx, my, tool == 1 || button == 1)) {
			return true;
		}
		return super.mouseClicked(In.mb(mx, my, button), In.dbl);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (paint(mx, my, tool == 1 || button == 1)) {
			return true;
		}
		return super.mouseDragged(In.mb(mx, my, button), dx, dy);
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
