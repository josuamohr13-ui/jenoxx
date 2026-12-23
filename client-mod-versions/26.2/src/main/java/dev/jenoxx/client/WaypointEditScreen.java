package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Waypoint anlegen oder bearbeiten: Name, Koordinaten, Dimension, Farbe. */
public class WaypointEditScreen extends Screen {
	private final Screen parent;
	private final Waypoints.Waypoint editing;
	private int dim;
	private int color;

	private EditBox nameBox;
	private EditBox abbrBox;
	private EditBox xBox;
	private EditBox yBox;
	private EditBox zBox;

	private int px, py, pw = 360, ph = 236;

	public WaypointEditScreen(Screen parent, Waypoints.Waypoint editing, int defaultDim) {
		super(Component.literal(editing == null ? "New waypoint" : "Edit waypoint"));
		this.parent = parent;
		this.editing = editing;
		this.dim = editing != null ? editing.dim : defaultDim;
		this.color = editing != null ? editing.color : 4;
	}

	@Override
	protected void init() {
		px = (width - pw) / 2;
		py = (height - ph) / 2;

		String name = editing != null ? editing.name : "";
		int x = 0;
		int y = 64;
		int z = 0;
		if (editing != null) {
			x = editing.x;
			y = editing.y;
			z = editing.z;
		} else if (minecraft != null && minecraft.player != null) {
			x = (int) Math.floor(minecraft.player.getX());
			y = (int) Math.floor(minecraft.player.getY());
			z = (int) Math.floor(minecraft.player.getZ());
			int n = Waypoints.inDim(dim).size() + 1;
			name = "Waypoint " + n;
		}

		nameBox = new FlatEditBox(font, px + 104, py + 34, 154, 22, Component.literal("Name"));
		nameBox.setMaxLength(Waypoints.MAX_NAME);
		nameBox.setValue(name);
		addRenderableWidget(nameBox);

		abbrBox = new FlatEditBox(font, px + 300, py + 34, 44, 22, Component.literal("Abbreviation"));
		abbrBox.setMaxLength(3);
		EditBoxFilter.apply(abbrBox, v -> v.matches("[A-Za-z0-9]{0,3}"));
		abbrBox.setHint(Component.literal("auto").withStyle(st -> st.withColor(0x5F7090)));
		abbrBox.setValue(editing != null && editing.abbr != null ? editing.abbr : "");
		addRenderableWidget(abbrBox);

		xBox = number(px + 104, py + 72, 68, x);
		yBox = number(px + 190, py + 72, 68, y);
		zBox = number(px + 276, py + 72, 68, z);


		addRenderableWidget(new GlassButton(px + 16, py + ph - 34, 130, 20, "Use my position", 0, b -> {
			if (minecraft != null && minecraft.player != null) {
				xBox.setValue(String.valueOf((int) Math.floor(minecraft.player.getX())));
				yBox.setValue(String.valueOf((int) Math.floor(minecraft.player.getY())));
				zBox.setValue(String.valueOf((int) Math.floor(minecraft.player.getZ())));
				dim = Waypoints.currentDim(minecraft);
			}
		}));
		addRenderableWidget(new GlassButton(px + pw - 16 - 164, py + ph - 34, 78, 20, "Cancel", 0, b -> onClose()));
		addRenderableWidget(new GlassButton(px + pw - 16 - 80, py + ph - 34, 80, 20, "Save", 2, b -> save()));
		setInitialFocus(nameBox);
	}

	private EditBox number(int x, int y, int w, int value) {
		EditBox b = new FlatEditBox(font, x, y - 2, w, 22, Component.literal("Number"));
		b.setMaxLength(9);
		EditBoxFilter.apply(b, s -> s.matches("-?\\d{0,9}"));
		b.setValue(String.valueOf(value));
		addRenderableWidget(b);
		return b;
	}

	private static int parse(EditBox b) {
		try {
			return Integer.parseInt(b.getValue().trim());
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private void save() {
		int x = parse(xBox);
		int y = parse(yBox);
		int z = parse(zBox);
		if (editing == null) {
			Waypoints.add(nameBox.getValue(), abbrBox.getValue(), x, y, z, dim, color);
		} else {
			String n = nameBox.getValue().trim();
			editing.name = n.isEmpty() ? editing.name : n;
			editing.x = x;
			editing.y = y;
			editing.z = z;
			editing.dim = dim;
			editing.color = color;
			editing.abbr = Waypoints.cleanAbbr(abbrBox.getValue());
			Waypoints.save();
		}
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
		g.enableScissor(px + 2, py + 2, px + pw - 2, py + ph - 2);
		
		g.disableScissor();
		Ui.icon(g, "pin", px + 16, py + 13, 12, Ui.BLUE_TEXT);
		Ui.textScaled(g, font, editing == null ? "New waypoint" : "Edit waypoint", Ui.BOLD, px + 34, py + 13, Ui.TEXT, 1.2f);
		g.fill(px + 16, py + 27, px + pw - 16, py + 28, Ui.LINE);
		Ui.text(g, font, "Name", px + 16, py + 41, Ui.DIM);
		Ui.text(g, font, "Abbr.", px + 266, py + 41, Ui.DIM);
		Ui.text(g, font, "Position", px + 16, py + 77, Ui.DIM);
		Ui.text(g, font, "X", Ui.BOLD, px + 93, py + 77, Ui.BLUE_TEXT);
		Ui.text(g, font, "Y", Ui.BOLD, px + 179, py + 77, Ui.BLUE_TEXT);
		Ui.text(g, font, "Z", Ui.BOLD, px + 265, py + 77, Ui.BLUE_TEXT);
		Ui.text(g, font, "Dimension", px + 16, py + 113, Ui.DIM);
		Ui.text(g, font, "Colour", px + 16, py + 148, Ui.DIM);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		Ui.segmented(g, font, px + 104, py + 109, 240, 18, Waypoints.DIM_NAMES, dim, mouseX, mouseY);
		for (int i = 0; i < Waypoints.COLORS.length; i++) {
			int sx = px + 104 + i * 30;
			int sy = py + 142;
			boolean hover = ModMenuScreen.in(mouseX, mouseY, sx, sy, 24, 20);
			if (i == color) {
				Ui.ring(g, sx - 3, sy - 3, 30, 26, 8, Ui.TEXT);
			} else if (hover) {
				Ui.ring(g, sx - 3, sy - 3, 30, 26, 8, Look.alpha(Ui.TEXT, 0x70));
			}
			Ui.fill(g, sx, sy, 24, 20, 6, 0xFF000000 | Waypoints.COLORS[i]);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		if (button == 0) {
			int seg = Ui.segmentAt(font, px + 104, py + 109, 240, 18, Waypoints.DIM_NAMES, mouseX, mouseY);
			if (seg >= 0) {
				dim = seg;
				MenuFrame.click();
				return true;
			}
			for (int i = 0; i < Waypoints.COLORS.length; i++) {
				if (ModMenuScreen.in(mouseX, mouseY, px + 104 + i * 30, py + 142, 24, 20)) {
					color = i;
					return true;
				}
			}
		}
		return super.mouseClicked(In.mb(mouseX, mouseY, button), In.dbl);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int keyCode = jxKey.key(), scanCode = jxKey.scancode(), modifiers = jxKey.modifiers();
		if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
			save();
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
