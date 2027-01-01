package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** Skill Trainer: links die Uebungen, rechts das "Video" (live gemalt) mit den Tasten, darunter die Erklaerung. */
final class SkillScreen extends PanelScreen {
	private static final int LEFT = 138;
	private static final double[] SPEEDS = {0.25, 0.5, 1};
	private static String chosen = "crit";
	private static int speed = 1;
	private static boolean eyes;
	private final LiveImage video = new LiveImage();
	private Skills.Lesson lesson;
	private double t;
	private long last;
	private boolean paused;
	private int vx, vy, vw, vh, mouse;

	SkillScreen(Screen parent) {
		super(parent, "Skill Trainer", 600, 345);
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
			if (t > lesson.length() + 0.5) { // kurz stehen bleiben, dann von vorn
				t = 0;
			}
		}
		last = now;
		SkillStage.mine();
		mouse = mx;
		right(g, mx, my);
		int all = 0, have = 0;
		for (Skills.Lesson l : Skills.ALL) {
			if (there(l)) {
				all++;
				have += SkillPractice.medal(l) > 0 ? 1 : 0;
			}
		}
		String sum = have + " / " + all;
		Ui.textScaled(g, font, sum, Ui.REG, px + LEFT + 2 - Ui.width(font, sum) * 0.85f, py + 16.5f, Ui.MUTE, 0.85f);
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
					int m = SkillPractice.medal(l);
					if (m > 0) {
						SkillPractice.medal(g, x + w - 16, y + 4, 11, m, true);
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
		vw = pw - LEFT - 28;
		Skills.Lesson l = lesson;
		Ui.text(g, font, l.title(), Ui.BOLD, vx, py + 14, Ui.TEXT);
		String lv = l.level() == 1 ? "Easy" : l.level() == 2 ? "Medium" : "Hard";
		int lw = Math.round(Ui.width(font, lv) * 0.8f) + 12, lx = vx + Ui.width(font, l.title(), Ui.BOLD) + 8, lc = l.level() == 1 ? OK : l.level() == 2 ? 0xFFFF9F0A : RED;
		Ui.fill(g, lx, py + 12, lw, 12, 6, Look.alpha(lc, 0x38));
		Ui.textScaled(g, font, lv, Ui.REG, lx + 6, py + 15, lc, 0.8f);
		vy = para(g, l.what(), vx, py + 28, vw, Ui.DIM) + 4;
		List<Integer> used = new ArrayList<>();
		for (Skills.Hold h : l.keys()) {
			if (!used.contains(h.key())) {
				used.add(h.key());
			}
		}
		int rest = Math.max(used.size() * 10, l.steps().size() * 11 + (vw < 330 ? 22 : 11)) + 8;
		vh = Math.max(50, Math.min(Math.round(vw * 9 / 16f), py + ph - 36 - rest - vy));
		double at = Math.min(t, l.length());
		boolean own = eyes;
		Ui.fill(g, vx, vy, vw, vh, 12, 0xFF7FB4EE);
		video.draw(g, vx, vy, vw, vh, 640, (w, h) -> SkillStage.paint(l, at, w, h, 12f * w / vw, own));
		hit(vx, vy, vw, vh, () -> paused = !paused);
		// Blick, Tempo
		pill(g, vx + 6, vy + 6, own ? "View: your eyes" : "View: from the side", false, () -> eyes = !eyes);
		int bx = vx + vw - 6;
		for (int i = SPEEDS.length - 1; i >= 0; i--) {
			String s = SPEEDS[i] == 1 ? "1x" : SPEEDS[i] == 0.5 ? "0.5x" : "0.25x";
			int n = i;
			bx -= Math.round(Ui.width(font, s) * 0.85f) + 12;
			pill(g, bx, vy + 6, s, speed == i, () -> speed = n);
			bx -= 3;
		}
		caps(g, used);
		if (paused) {
			Ui.fill(g, vx + vw / 2 - 15, vy + vh / 2 - 15, 30, 30, 15, 0xA0101014);
			Ui.icon(g, "play", vx + vw / 2 - 6, vy + vh / 2 - 7, 14, 0xFFFFFFFF);
		}
		int y = vy + vh + 8, left = Math.min(200, Math.round(vw * 0.42f));
		lanes(g, used, vx, y, left);
		steps(g, vx + left + 14, y, vw - left - 14);
		// Medaillen
		int x = vx, my2 = py + ph - 26, room = vw - 96 - (SkillPractice.now() != null ? 88 : 0), have = SkillPractice.medal(l);
		for (int m = 1; m <= 3; m++) {
			String s = SkillPractice.goalText(l, m);
			int w = 15 + Math.round(Ui.width(font, s) * 0.85f) + 10;
			if (x - vx + w > room) {
				break;
			}
			SkillPractice.medal(g, x, my2, 12, m, have >= m);
			Ui.textScaled(g, font, s, Ui.REG, x + 15, my2 + 2.8f, have >= m ? Ui.TEXT : Ui.MUTE, 0.85f);
			x += w;
		}
	}

	/** Knopf auf dem Video. */
	private void pill(GuiGraphicsExtractor g, int x, int y, String s, boolean on, Runnable r) {
		int w = Math.round(Ui.width(font, s) * 0.85f) + 12;
		Ui.fill(g, x, y, w, 14, 7, on ? 0xF0FFFFFF : 0x90101014);
		Ui.textScaled(g, font, s, Ui.REG, x + 6, y + 3.8f, on ? 0xFF101014 : 0xFFFFFFFF, 0.85f);
		hit(x, y, w, 14, r);
	}

	private boolean down(int k) {
		return lesson.keys().stream().anyMatch(h -> h.key() == k && t >= h.from() && t < h.to());
	}

	/** Gross im Video: was man genau jetzt drueckt. */
	private void caps(GuiGraphicsExtractor g, List<Integer> used) {
		int w = -5;
		for (int k : used) {
			w += down(k) ? width(k) + 11 : 0;
		}
		int x = vx + (vw - w) / 2, y = vy + vh - 26;
		for (int k : used) {
			if (!down(k)) {
				continue;
			}
			int kw = width(k) + 6;
			Ui.fill(g, x, y + 2, kw, 20, 6, 0x70000000);
			Ui.fill(g, x, y, kw, 20, 6, 0xF4FFFFFF);
			String s = name(k);
			Ui.text(g, font, s, Ui.BOLD, x + (kw - Ui.width(font, s, Ui.BOLD)) / 2, y + 6, 0xFF101014);
			x += kw + 5;
		}
	}

	/** Zeitleiste: jede Taste hat ihre Zeile, ein Balken heisst gedrueckt. */
	private void lanes(GuiGraphicsExtractor g, List<Integer> used, int x, int y, int w) {
		int name = 46, bar = w - name;
		double len = lesson.length();
		for (int i = 0; i < used.size(); i++) {
			int k = used.get(i), ly = y + i * 10;
			boolean on = down(k);
			Ui.textScaled(g, font, Ui.fit(font, name(k), (int) ((name - 4) / 0.75f)), on ? Ui.BOLD : Ui.REG, x, ly + 1.2f, on ? Ui.TEXT : Ui.MUTE, 0.75f);
			Ui.fill(g, x + name, ly + 1, bar, 6, 3, Ui.TILE);
			for (Skills.Hold h : lesson.keys()) {
				if (h.key() == k) {
					int a = x + name + (int) Math.round(bar * h.from() / len), b = x + name + (int) Math.round(bar * Math.min(len, h.to()) / len);
					boolean lit = t >= h.from() && t < h.to();
					Ui.fill(g, a, ly + 1, Math.max(5, b - a), 6, 3, lit ? Ui.BLUE : Look.alpha(Ui.TEXT, 0x60));
				}
			}
		}
		int tall = used.size() * 10 - 2, now = x + name + (int) Math.round(bar * Math.min(1, t / len));
		Ui.fill(g, now, y - 1, 1, tall + 2, 0, Ui.TEXT);
		hit(x + name, y - 2, bar, tall + 4, () -> t = len * Math.max(0, Math.min(1, (mouse - x - name) / (double) bar)));
	}

	/** Schritte: der aktuelle ganz, die anderen in einer Zeile. */
	private void steps(GuiGraphicsExtractor g, int x, int y, int w) {
		int cur = 0, n = lesson.steps().size();
		for (int i = 0; i < n; i++) {
			if (t >= lesson.steps().get(i).at()) {
				cur = i;
			}
		}
		for (int i = 0; i < n; i++) {
			boolean on = i == cur;
			Ui.fill(g, x, y, 9, 9, 4, on ? Ui.BLUE : Ui.TILE);
			String s = String.valueOf(i + 1), text = lesson.steps().get(i).text();
			Ui.textScaled(g, font, s, Ui.BOLD, x + 4.5f - Ui.width(font, s, Ui.BOLD) * 0.35f, y + 1.8f, on ? Ui.ON_ACCENT : Ui.DIM, 0.7f);
			int top = y;
			if (on) {
				y = para(g, text, x + 14, y + 1, w - 14, Ui.TEXT);
			} else {
				small(g, text, x + 14, y + 1, Ui.MUTE, w - 14);
				y += 11;
			}
			double jump = lesson.steps().get(i).at();
			hit(x, top, w, y - top, () -> t = jump);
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
