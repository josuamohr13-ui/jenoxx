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
	/** Mitspielen; null = nur zuschauen. */
	private SkillRun run;
	private long ended;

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
		run = null;
		lesson = l;
		chosen = l.id();
		t = 0;
		paused = false;
	}

	@Override
	protected void build() {
		if (playing()) {
			return; // die Maus gehoert gerade der Uebung
		}
		button(px + pw - 14 - 92 - 88, py + ph - 30, 84, "Play along", 1, this::play);
		button(px + pw - 14 - 92, py + ph - 30, 92, "Practice in game", 0, () -> {
			Settings.SKILLS.enabled = true;
			SkillPractice.start(lesson);
			minecraft.gui.setScreen(null);
		}).active = minecraft.player != null;
		if (SkillPractice.now() != null) {
			button(px + pw - 14 - 92 - 88 - 84, py + ph - 30, 80, "Stop practice", 0, () -> {
				SkillPractice.stop();
				rebuild();
			});
		}
	}

	private boolean playing() {
		return run != null && !run.done;
	}

	/** Mitspielen: 3, 2, 1 und dann selbst druecken. */
	private void play() {
		run = new SkillRun(lesson, SPEEDS[speed]);
		paused = false;
		rebuild();
		setFocused(null); // sonst drueckt die Leertaste den Knopf
	}

	@Override
	public void onClose() {
		if (run != null) { // Esc beendet erst das Mitspielen
			run = null;
			t = 0;
			rebuild();
			return;
		}
		super.onClose();
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (playing()) {
			run.wheel = true;
			return true;
		}
		return super.mouseScrolled(mx, my, dx, dy);
	}

	@Override
	protected void hit(int x, int y, int w, int h, Runnable r) {
		if (!playing()) {
			super.hit(x, y, w, h, r);
		}
	}

	@Override
	protected void listHit(int x, int y, int w, int h, Runnable r) {
		if (!playing()) {
			super.listHit(x, y, w, h, () -> {
				r.run();
				rebuild();
			});
		}
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		long now = System.nanoTime();
		if (run != null) {
			if (!run.done && last != 0) {
				run.poll(minecraft, Math.min(0.1, (now - last) / 1e9));
				if (run.done) {
					ended = System.currentTimeMillis();
					int m = SkillRun.medal(run.percent);
					minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(m == 3 ? net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP : net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, 1f, 0.4f));
					rebuild();
				}
			}
			t = Math.max(0, Math.min(lesson.length(), run.t));
		} else if (last != 0 && !paused) {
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
		int best = SkillRun.best(l);
		if (best > 0) {
			String s = "Best: " + best + " %";
			Ui.textScaled(g, font, s, Ui.REG, vx + vw - Ui.width(font, s) * 0.85f, py + 15, best >= 92 ? SkillPractice.COLORS[2] : Ui.DIM, 0.85f);
		}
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
		hit(vx, vy, vw, vh, () -> {
			if (run == null) {
				paused = !paused;
			}
		});
		// Blick, Tempo
		if (run == null) pill(g, vx + 6, vy + 6, own ? "View: your eyes" : "View: from the side", false, () -> eyes = !eyes);
		int bx = vx + vw - 6;
		for (int i = SPEEDS.length - 1; i >= 0 && run == null; i--) {
			String s = SPEEDS[i] == 1 ? "1x" : SPEEDS[i] == 0.5 ? "0.5x" : "0.25x";
			int n = i;
			bx -= Math.round(Ui.width(font, s) * 0.85f) + 12;
			pill(g, bx, vy + 6, s, speed == i, () -> speed = n);
			bx -= 3;
		}
		if (run != null) {
			road(g, used);
		} else {
			caps(g, used);
		}
		if (paused) {
			Ui.fill(g, vx + vw / 2 - 15, vy + vh / 2 - 15, 30, 30, 15, 0xA0101014);
			Ui.icon(g, "play", vx + vw / 2 - 6, vy + vh / 2 - 7, 14, 0xFFFFFFFF);
		}
		int y = vy + vh + 8, left = Math.min(200, Math.round(vw * 0.42f));
		lanes(g, used, vx, y, left);
		steps(g, vx + left + 14, y, vw - left - 14);
		// Medaillen
		int x = vx, my2 = py + ph - 26, room = vw - 184 - (SkillPractice.now() != null ? 84 : 0), have = SkillPractice.medal(l);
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

	/** Mitspielen: die Tasten kommen von rechts; an der Linie muss man druecken. */
	private void road(GuiGraphicsExtractor g, List<Integer> used) {
		List<Integer> rows = new ArrayList<>(used);
		rows.remove((Integer) Skills.SPRINT);
		int line = rows.size() > 4 ? 13 : 15, tall = rows.size() * line + 6, x = vx + 6, y = vy + vh - tall - 6, w = vw - 12, name = 58, zero = x + name + 26;
		if (run.done) {
			result(g);
			return;
		}
		Ui.fill(g, x, y, w, tall, 9, 0xC0101014);
		double px = (w - name - 30) / (2.6 * run.speed); // Punkte je Sekunde der Uebung
		for (int i = 0; i < rows.size(); i++) {
			int k = rows.get(i), ry = y + 3 + i * line, h = line - 4;
			boolean down = run.held(k);
			String s = Ui.fit(font, name(k), (int) ((name - 10) / 0.8f));
			Ui.textScaled(g, font, s, down ? Ui.BOLD : Ui.REG, x + 7, ry + (line - 7) / 2f, down ? 0xFFFFFFFF : 0xFFB0B0BA, 0.8f);
			Ui.fill(g, x + name, ry + line / 2, w - name - 6, 1, 0, 0x28FFFFFF);
		}
		g.enableScissor(x + name, y, x + w - 4, y + tall);
		for (SkillRun.Note n : run.notes) {
			int ry = y + 3 + rows.indexOf(n.key) * line + 2, h = line - 4;
			int a = zero + (int) Math.round((n.at - run.t) * px), b = zero + (int) Math.round((n.to - run.t) * px), c = n.grade < 0 ? 0xF0FFFFFF : SkillRun.COLORS[n.grade];
			if (b > x + name - 20 && a < x + w) {
				Ui.fill(g, a - h / 2, ry, Math.max(h, b - a), h, h / 2, Look.alpha(c, n.grade < 0 ? 0x66 : 0x70)); // so lange halten
				Ui.fill(g, a - h / 2, ry, h, h, h / 2, c); // genau hier druecken
			}
		}
		g.disableScissor();
		Ui.fill(g, zero - 1, y + 2, 2, tall - 4, 1, 0xFFFFFFFF);
		for (int i = 0; i < rows.size(); i++) {
			if (run.held(rows.get(i))) {
				int h = line - 2;
				Ui.box(g, zero - h / 2, y + 4 + i * line, h, h, h / 2, 0x50FFFFFF, 0xFFFFFFFF);
			}
		}
		// Rueckmeldung und Countdown
		long ago = System.currentTimeMillis() - run.said;
		if (run.t < 0) {
			String s = run.t > -0.35 * run.speed ? "Go!" : String.valueOf((int) Math.ceil(-run.t / run.speed * 1.5));
			big(g, s, 0xFFFFFFFF, 2.6f, vy + (vh - tall) / 2 - 12);
			Ui.textScaled(g, font, "Press each key when it reaches the line", Ui.REG, vx + 10, y - 11, 0xFFFFFFFF, 0.8f);
		} else if (ago < 650 && !run.say.isEmpty()) {
			big(g, run.say, Look.alpha(SkillRun.COLORS[run.mood], (int) Math.min(255, (650 - ago) * 1.2)), 1.25f, vy + 28 - (int) (ago / 120));
		}
		String esc = "Esc: stop";
		Ui.textScaled(g, font, esc, Ui.REG, vx + vw - 10 - Ui.width(font, esc) * 0.8f, y - 11, 0xD0FFFFFF, 0.8f);
	}

	private void big(GuiGraphicsExtractor g, String s, int color, float size, int y) {
		float x = vx + (vw - Ui.width(font, s, Ui.BOLD) * size) / 2;
		int back = Math.round(Ui.width(font, s, Ui.BOLD) * size) + 16;
		Ui.fill(g, vx + (vw - back) / 2, y - 5, back, Math.round(8 * size) + 9, 8, Look.alpha(0xFF101014, (color >>> 24) * 3 / 5));
		Ui.textScaled(g, font, s, Ui.BOLD, x, y, color, size);
	}

	/** Ergebnis nach dem Mitspielen. */
	private void result(GuiGraphicsExtractor g) {
		int w = 210, h = 96, x = vx + (vw - w) / 2, y = vy + (vh - h) / 2 + 6, m = SkillRun.medal(run.percent);
		Ui.fill(g, x, y, w, h, 14, 0xE8141418);
		String p = run.percent + " %";
		float k = (float) Math.min(1, (System.currentTimeMillis() - ended) / 500.0);
		if (m > 0) {
			SkillPractice.medal(g, x + 16, y + 14, 24, m, true);
		} else {
			Ui.fill(g, x + 16, y + 14, 24, 24, 12, 0x30FFFFFF);
		}
		Ui.textScaled(g, font, p, Ui.BOLD, x + 50, y + 13, m > 0 ? SkillPractice.COLORS[m - 1] : 0xFFFFFFFF, 1.7f);
		String title = run.percent > run.before && run.before > 0 ? "New best!" : m == 3 ? "Gold!" : m == 2 ? "Very good" : m == 1 ? "Good start" : "Try it again";
		Ui.textScaled(g, font, title, Ui.REG, x + 50, y + 30, 0xFFC8C8D0, 0.9f);
		// jede Taste ein Punkt
		int n = run.notes.size(), step = Math.min(15, (w - 32) / Math.max(1, n)), dx = x + 16;
		for (int i = 0; i < n * k; i++) {
			SkillRun.Note note = run.notes.get(i);
			Ui.fill(g, dx + i * step, y + 47, Math.max(4, step - 3), 5, 2, SkillRun.COLORS[Math.max(0, note.grade)]);
		}
		Ui.textScaled(g, font, Ui.fit(font, run.advice(), (int) ((w - 32) / 0.85f)), Ui.REG, x + 16, y + 58, 0xFFFFFFFF, 0.85f);
		if (System.currentTimeMillis() - ended > 350) { // nicht aus Versehen weiterklicken
			pill(g, x + 16, y + 74, "Again", true, this::play);
			int next = speed + 1;
			if (next < SPEEDS.length && run.percent >= 60) {
				pill(g, x + 62, y + 74, "Faster", false, () -> {
					speed = next;
					play();
				});
			}
			int cw = Math.round(Ui.width(font, "Done") * 0.85f) + 12;
			pill(g, x + w - 16 - cw, y + 74, "Done", false, () -> {
				run = null;
				t = 0;
				rebuild();
			});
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

	static String name(int k) {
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
			case Skills.SLOT + 9 -> "Fishing rod";
			case Skills.SLOT + 10 -> "Crystal";
			case Skills.SLOT + 11 -> "Obsidian";
			case Skills.SLOT + 12 -> "Ender pearl";
			default -> "Blocks";
		};
	}

	@Override
	public void removed() {
		video.close();
		super.removed();
	}
}
