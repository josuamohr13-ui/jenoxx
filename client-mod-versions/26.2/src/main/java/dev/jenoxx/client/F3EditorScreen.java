package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Better F3 Editor: Bloecke links/rechts nach oben/unten schieben und einzelne Zeilen aus- oder einblenden. */
public class F3EditorScreen extends Screen {
	private static final int ROW = 16;
	private final Screen parent;
	private final List<String> orderL = new ArrayList<>();
	private final Set<String> hiddenL = new LinkedHashSet<>();
	private final List<String> orderR = new ArrayList<>();
	private final Set<String> hiddenR = new LinkedHashSet<>();
	private List<List<String>> blocksL = new ArrayList<>();
	private List<List<String>> blocksR = new ArrayList<>();
	private int scrollL, scrollR;
	private int px, py, pw, ph;

	public F3EditorScreen(Screen parent) {
		super(Component.literal("Better F3"));
		this.parent = parent;
		String[] p = BetterF3.parts();
		orderL.addAll(BetterF3.list(p[0]));
		hiddenL.addAll(BetterF3.list(p[1]));
		orderR.addAll(BetterF3.list(p[2]));
		hiddenR.addAll(BetterF3.list(p[3]));
		blocksL = sorted(BetterF3.blocks(BetterF3.lastGame), orderL);
		blocksR = sorted(BetterF3.blocks(BetterF3.lastSystem), orderR);
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new F3EditorScreen(mc.gui.screen()));
	}

	private static List<List<String>> sorted(List<List<String>> blocks, List<String> order) {
		List<List<String>> out = new ArrayList<>(blocks);
		out.sort((a, b) -> {
			int ia = order.indexOf(BetterF3.key(a.get(0)));
			int ib = order.indexOf(BetterF3.key(b.get(0)));
			return Integer.compare(ia < 0 ? 1000 + blocks.indexOf(a) : ia, ib < 0 ? 1000 + blocks.indexOf(b) : ib);
		});
		return out;
	}

	@Override
	protected void init() {
		pw = Math.min(width - 16, 560);
		ph = height - 16;
		px = (width - pw) / 2;
		py = 8;
		addRenderableWidget(new GlassButton(px + pw - 16 - 70, py + 10, 70, 18, "Done", 1, b -> onClose()));
		addRenderableWidget(new GlassButton(px + pw - 16 - 70 - 76, py + 10, 70, 18, "Reset", 0, b -> {
			orderL.clear();
			hiddenL.clear();
			orderR.clear();
			hiddenR.clear();
			blocksL = BetterF3.blocks(BetterF3.lastGame);
			blocksR = BetterF3.blocks(BetterF3.lastSystem);
			save();
		}));
	}

	private void save() {
		orderL.clear();
		for (List<String> b : blocksL) {
			orderL.add(BetterF3.key(b.get(0)));
		}
		orderR.clear();
		for (List<String> b : blocksR) {
			orderR.add(BetterF3.key(b.get(0)));
		}
		BetterF3.save(orderL, hiddenL, orderR, hiddenR);
	}

	private int colW() { return (pw - 48) / 2; }
	private int colX(boolean left) { return left ? px + 16 : px + 32 + colW(); }
	private int top() { return py + 52; }
	private int bottom() { return py + ph - 12; }

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		Ui.shadow(g, px, py, pw, ph, 14);
		Look.update();
		Ui.glass(g, px, py, pw, ph, 16, Ui.BG);
		ModIcons.draw(g, "better_f3", px + 16, py + 12, 16, Ui.TEXT);
		Ui.textScaled(g, font, "Better F3", Ui.BOLD, px + 38, py + 12, Ui.TEXT, 1.2f);
		Ui.textScaled(g, font, "Arrows move a block, the switch shows / hides a line", Ui.REG, px + 38, py + 26, Ui.MUTE, 0.8f);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		if (blocksL.isEmpty() && blocksR.isEmpty()) {
			Ui.center(g, font, "Open F3 once in a world, then come back here.", px + pw / 2, py + ph / 2, Ui.DIM);
			return;
		}
		column(g, true, mouseX, mouseY);
		column(g, false, mouseX, mouseY);
	}

	private void column(GuiGraphicsExtractor g, boolean left, int mx, int my) {
		int x = colX(left);
		int w = colW();
		Ui.textScaled(g, font, left ? "LEFT SIDE" : "RIGHT SIDE", Ui.BOLD, x, top() - 12, Ui.BLUE_TEXT, 0.75f);
		List<List<String>> blocks = left ? blocksL : blocksR;
		Set<String> hidden = left ? hiddenL : hiddenR;
		int y = top() - (left ? scrollL : scrollR);
		g.enableScissor(x - 2, top(), x + w + 2, bottom());
		for (int bi = 0; bi < blocks.size(); bi++) {
			List<String> b = blocks.get(bi);
			Ui.fill(g, x, y, w, ROW + 2, 6, Look.alpha(Ui.BLUE, 0x20));
			Ui.text(g, font, Ui.fit(font, "Block: " + BetterF3.key(b.get(0)), w - 50), Ui.BOLD, x + 6, y + 5, Ui.TEXT);
			Ui.iconButton(g, "chevron_down", x + w - 40, y + 1, 16, Ui.in(mx, my, x + w - 40, y + 1, 16, 16), Ui.TILE_HOVER, Ui.DIM);
			g.pose().pushMatrix();
			// Pfeil nach oben = gespiegelter Pfeil nach unten
			g.pose().translate(x + w - 12, y + 17);
			g.pose().scale(1, -1);
			Ui.iconButton(g, "chevron_down", -8, 0, 16, Ui.in(mx, my, x + w - 20, y + 1, 16, 16), Ui.TILE_HOVER, Ui.DIM);
			g.pose().popMatrix();
			y += ROW + 4;
			Set<String> seen = new LinkedHashSet<>();
			for (String line : b) {
				String k = BetterF3.key(line);
				if (!seen.add(k)) {
					continue;
				}
				boolean on = !hidden.contains(k);
				Ui.text(g, font, Ui.fit(font, line, w - 44), x + 8, y + 4, on ? Ui.TEXT : Ui.MUTE);
				Ui.toggle(g, x + w - 30, y + 2, 22, 12, on, Ui.in(mx, my, x + w - 30, y + 2, 22, 12));
				y += ROW;
			}
			y += 6;
		}
		g.disableScissor();
	}

	private int contentH(boolean left) {
		int h = 0;
		for (List<String> b : left ? blocksL : blocksR) {
			Set<String> keys = new LinkedHashSet<>();
			for (String l : b) {
				keys.add(BetterF3.key(l));
			}
			h += ROW + 4 + keys.size() * ROW + 6;
		}
		return h;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (super.mouseClicked(In.mb(mx, my, button), In.dbl)) {
			return true;
		}
		for (boolean left : new boolean[]{true, false}) {
			if (clickColumn(left, mx, my)) {
				save();
				MenuFrame.click();
				return true;
			}
		}
		return false;
	}

	private boolean clickColumn(boolean left, double mx, double my) {
		if (my < top() || my > bottom()) {
			return false;
		}
		int x = colX(left);
		int w = colW();
		List<List<String>> blocks = left ? blocksL : blocksR;
		Set<String> hidden = left ? hiddenL : hiddenR;
		int y = top() - (left ? scrollL : scrollR);
		for (int bi = 0; bi < blocks.size(); bi++) {
			List<String> b = blocks.get(bi);
			if (Ui.in(mx, my, x + w - 20, y + 1, 16, 16) && bi > 0) {
				blocks.add(bi - 1, blocks.remove(bi));
				return true;
			}
			if (Ui.in(mx, my, x + w - 40, y + 1, 16, 16) && bi < blocks.size() - 1) {
				blocks.add(bi + 1, blocks.remove(bi));
				return true;
			}
			y += ROW + 4;
			Set<String> seen = new LinkedHashSet<>();
			for (String line : b) {
				String k = BetterF3.key(line);
				if (!seen.add(k)) {
					continue;
				}
				if (Ui.in(mx, my, x + w - 32, y, 26, ROW)) {
					if (!hidden.remove(k)) {
						hidden.add(k);
					}
					return true;
				}
				y += ROW;
			}
			y += 6;
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		boolean left = mx < px + pw / 2;
		int max = Math.max(0, contentH(left) - (bottom() - top()));
		if (left) {
			scrollL = Mth.clamp(scrollL - (int) (sy * 20), 0, max);
		} else {
			scrollR = Mth.clamp(scrollR - (int) (sy * 20), 0, max);
		}
		return true;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
