package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Skill Trainer: links die Uebungen, rechts das "Video" (live gemalt) mit den Tasten, darunter die Erklaerung. */
final class SkillScreen extends PanelScreen {
	private static final int LEFT = 138;
	private static final double[] SPEEDS = {0.25, 0.5, 1};
	private static String chosen = "crit";
	private static int speed = 1;
	private final LiveImage video = new LiveImage();
	private final Set<String> done = SkillPractice.done();
	private Skills.Lesson lesson;
	private double t;
	private long last;
	private boolean paused;
	private int vx, vy, vw, vh;

	SkillScreen(Screen parent) {
		super(parent, "Skill Trainer", 520, 330);
		SkillStage.prepare();
		pick(Skills.byId(chosen) == null || !there(Skills.byId(chosen)) ? Skills.ALL.get(0) : Skills.byId(chosen));
	}

	static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new SkillScreen(mc.gui.screen()));
	}

	private static boolean there(Skills.Lesson l) {
		return l.needs() == null || SkillStage.has(l.needs());
	}

	private void pick(Skills.Lesson l) {
		lesson = l;
		chosen = l.id();
		t = 0;
		paused = false;
	}

	@Override
	protected void build() {
		button(px + pw - 14 - 92, py + ph - 30, 92, "Practice now", 1, () -> {
			Settings.SKILLS.enabled = true;
			SkillPractice.start(lesson);
			minecraft.gui.setScreen(null);
		}).active = minecraft.player != null;
		if (SkillPractice.now() != null) {
			button(px + pw - 14 - 92 - 88, py + ph - 30, 84, "Stop practice", 0, () -> {
				SkillPractice.stop();
				rebuild();
			});
		}
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		long now = System.nanoTime();
		if (last != 0 && !paused) {
			t += Math.min(0.1, (now - last) / 1e9) * SPEEDS[speed];
			if (t > lesson.length()) {
				t = 0;
			}
		}
		last = now;
		right(g, mx, my);
		// Liste
		listY = py + 36;
		listH = ph - 48;
		g.enableScissor(px + 6, listY, px + LEFT + 8, listY + listH);
		int y = listY - scroll(), start = y, x = px + 14, w = LEFT - 12;
		for (int c = 0; c < Skills.CATS.length; c++) {
			Ui.textScaled(g, font, Skills.CATS[c], Ui.BOLD, x + 2, y + 5, Ui.MUTE, 0.85f);
			y += 17;
			for (Skills.Lesson l : Skills.ALL) {
				if (l.cat() != c || !there(l)) {
					continue;
				}
				if (shown(y, 20)) {
					boolean on = l == lesson, h = my >= listY && my < listY + listH && Ui.in(mx, my, x, y, w, 19);
					Ui.fill(g, x, y, w, 19, 7, on ? Ui.BLUE : h ? Ui.TILE_HOVER : Ui.TILE);
					Ui.textScaled(g, font, Ui.fit(font, l.title(), (int) ((w - 34) / 0.9f)), on ? Ui.BOLD : Ui.REG, x + 7, y + 5.8f, on ? Ui.ON_ACCENT : Ui.TEXT, 0.9f);
					if (done.contains(l.id())) {
						Ui.icon(g, "check", x + w - 14, y + 5, 9, on ? Ui.ON_ACCENT : OK);
					} else {
						for (int i = 0; i < 3; i++) {
							Ui.fill(g, x + w - 18 + i * 5, y + 8, 3, 3, 1, i < l.level() ? on ? Ui.ON_ACCENT : Ui.DIM : Look.alpha(on ? Ui.ON_ACCENT : Ui.TEXT, 0x30));
						}
					}
					listHit(x, y, w, 19, () -> pick(l));
				}
				y += 21;
			}
			y += 5;
		}
		content = y - start;
		g.disableScissor();
	}

	private void right(GuiGraphicsExtractor g, int mx, int my) {
		vx = px + LEFT + 14;
		vy = py + 36;
		vw = pw - LEFT - 28;
		vh = Math.min(Math.round(vw * 9 / 16f), ph - 178);
		Ui.fill(g, vx, vy, vw, vh, 12, 0xFF7FB4EE);
		double at = t;
		Skills.Lesson l = lesson;
		video.draw(g, vx, vy, vw, vh, 640, (w, h) -> SkillStage.paint(l, at, w, h, 12f * w / vw));
		// Tempo und Pause im Bild
		int bx = vx + vw - 6;
		for (int i = SPEEDS.length - 1; i >= 0; i--) {
			String s = SPEEDS[i] == 1 ? "1x" : SPEEDS[i] == 0.5 ? "0.5x" : "0.25x";
			int n = i, bw = Math.round(Ui.width(font, s) * 0.85f) + 12;
			bx -= bw;
			Ui.fill(g, bx, vy + 6, bw, 14, 7, speed == i ? 0xF0FFFFFF : 0x80101014);
			Ui.textScaled(g, font, s, Ui.REG, bx + 6, vy + 9.8f, speed == i ? 0xFF101014 : 0xFFFFFFFF, 0.85f);
			hit(bx, vy + 6, bw, 14, () -> speed = n);
			bx -= 3;
		}
		hit(vx, vy + 22, vw, vh - 22, () -> paused = !paused);
		if (paused) {
			Ui.fill(g, vx + vw / 2 - 15, vy + vh / 2 - 15, 30, 30, 15, 0xA0101014);
			Ui.icon(g, "play", vx + vw / 2 - 6, vy + vh / 2 - 7, 14, 0xFFFFFFFF);
		}
		Ui.fill(g, vx + 10, vy + vh - 6, vw - 20, 2, 1, 0x60FFFFFF);
		Ui.fill(g, vx + 10, vy + vh - 6, Math.max(2, (int) ((vw - 20) * t / lesson.length())), 2, 1, 0xFFFFFFFF);
		keys(g);
		// Erklaerung
		int y = vy + vh + 29;
		Ui.text(g, font, lesson.title(), Ui.BOLD, vx, y, Ui.TEXT);
		y = para(g, lesson.what(), vx, y + 12, vw, Ui.DIM) + 3;
		int cur = 0;
		for (int i = 0; i < lesson.steps().size(); i++) {
			if (t >= lesson.steps().get(i).at()) {
				cur = i;
			}
		}
		for (int i = 0; i < lesson.steps().size(); i++) {
			boolean on = i == cur;
			Ui.fill(g, vx, y + 1, 9, 9, 4, on ? Ui.BLUE : Ui.TILE);
			String n = String.valueOf(i + 1);
			Ui.textScaled(g, font, n, Ui.BOLD, vx + 4.5f - Ui.width(font, n, Ui.BOLD) * 0.35f, y + 2.8f, on ? Ui.ON_ACCENT : Ui.DIM, 0.7f);
			int top = y;
			String s = lesson.steps().get(i).text();
			y = para(g, s, vx + 14, y + 1, i >= lesson.steps().size() - 2 ? vw - 110 : vw - 14, on ? Ui.TEXT : Ui.MUTE) + 1;
			double jump = lesson.steps().get(i).at();
			hit(vx, top, vw, y - top, () -> t = jump);
		}
	}

	/** Tasten unter dem Video: leuchten genau dann, wenn man sie druecken muss. */
	private void keys(GuiGraphicsExtractor g) {
		List<Integer> used = new ArrayList<>();
		for (Skills.Hold h : lesson.keys()) {
			if (!used.contains(h.key())) {
				used.add(h.key());
			}
		}
		int w = 0;
		for (int k : used) {
			w += width(k) + 5;
		}
		int x = vx + (vw - w + 5) / 2, y = vy + vh + 6;
		for (int k : used) {
			boolean on = lesson.keys().stream().anyMatch(h -> h.key() == k && t >= h.from() && t < h.to());
			int kw = width(k);
			Ui.box(g, x, y + (on ? 1 : 0), kw, 17, 6, on ? Ui.BLUE : Ui.TILE, on ? Ui.BLUE : Ui.LINE);
			String s = name(k);
			Ui.textScaled(g, font, s, Ui.REG, x + (kw - Ui.width(font, s) * 0.9f) / 2, y + 5 + (on ? 1 : 0), on ? Ui.ON_ACCENT : Ui.TEXT, 0.9f);
			x += kw + 5;
		}
	}

	private int width(int k) {
		return Math.max(19, Math.round(Ui.width(font, name(k)) * 0.9f) + 12);
	}

	private static String name(int k) {
		var o = Minecraft.getInstance().options;
		return switch (k) {
			case Skills.W -> SkillPractice.key(o.keyUp);
			case Skills.A -> SkillPractice.key(o.keyLeft);
			case Skills.S -> SkillPractice.key(o.keyDown);
			case Skills.D -> SkillPractice.key(o.keyRight);
			case Skills.JUMP -> SkillPractice.key(o.keyJump);
			case Skills.SNEAK -> SkillPractice.key(o.keyShift);
			case Skills.SPRINT -> "Sprint";
			case Skills.HIT -> "Left click";
			case Skills.USE -> "Right click";
			case Skills.SWAP -> SkillPractice.key(o.keySwapOffhand);
			case Skills.SLOT + 1 -> "Sword";
			case Skills.SLOT + 2 -> "Axe";
			case Skills.SLOT + 3 -> "Mace";
			case Skills.SLOT + 4 -> "Spear";
			case Skills.SLOT + 5 -> "Totem";
			case Skills.SLOT + 6 -> "Wind charge";
			case Skills.SLOT + 7 -> "Water bucket";
			default -> "Blocks";
		};
	}

	@Override
	public void removed() {
		video.close();
		super.removed();
	}
}
