package dev.jenoxx.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Mitspielen im Skill Trainer: man drueckt die Tasten selbst zur Vorfuehrung, jede wird danach bewertet, wie genau sie kam. Liest nur Tasten. */
final class SkillRun {
	/** So viele Millisekunden daneben sind noch perfekt, gut, gerade noch richtig. */
	static final int PERFECT = 80, GOOD = 160, LATE = 270;
	static final int[] COLORS = {0xFFFF6B63, 0xFFFFB340, 0xFF5AC8FA, 0xFF34C759};
	private static final int[] POINTS = {0, 55, 82, 100};

	static final class Note {
		final int key;
		final double at, to;
		/** -1 offen, 0 verpasst, 1 knapp, 2 gut, 3 perfekt. */
		int grade = -1;
		/** Millisekunden zu spaet (negativ = zu frueh). */
		int ms;

		Note(int key, double at, double to) {
			this.key = key;
			this.at = at;
			this.to = to;
		}
	}

	final Skills.Lesson lesson;
	final double speed;
	final List<Note> notes = new ArrayList<>();
	double t;
	boolean done, wheel;
	int percent, before, extra;
	String say = "";
	int mood;
	long said;
	private final List<KeyMapping> keys = new ArrayList<>();
	private final List<Integer> groups = new ArrayList<>();
	private final boolean[] was;
	private final boolean[] held = new boolean[Skills.SLOT + 1];
	private boolean first = true;

	SkillRun(Skills.Lesson lesson, double speed) {
		this.lesson = lesson;
		this.speed = speed;
		t = -2 * speed; // zwei Sekunden zum Bereitmachen
		for (Skills.Hold h : lesson.keys()) {
			if (h.key() != Skills.SPRINT) { // viele sprinten automatisch
				notes.add(new Note(h.key(), h.from(), h.to()));
			}
		}
		notes.sort(Comparator.comparingDouble(n -> n.at));
		var o = Minecraft.getInstance().options;
		add(Skills.W, o.keyUp);
		add(Skills.A, o.keyLeft);
		add(Skills.S, o.keyDown);
		add(Skills.D, o.keyRight);
		add(Skills.JUMP, o.keyJump);
		add(Skills.SNEAK, o.keyShift);
		add(Skills.HIT, o.keyAttack);
		add(Skills.USE, o.keyUse);
		add(Skills.SWAP, o.keySwapOffhand);
		for (KeyMapping k : o.keyHotbarSlots) {
			add(Skills.SLOT, k);
		}
		was = new boolean[keys.size()];
		before = best(lesson);
	}

	private void add(int group, KeyMapping k) {
		groups.add(group);
		keys.add(k);
	}

	private static int group(int key) {
		return Math.min(key, Skills.SLOT);
	}

	/** Welche Tasten sind gerade gedrueckt? Danach {@link #step}. */
	void poll(Minecraft mc, double seconds) {
		long win = mc.getWindow().getWindow();
		java.util.Arrays.fill(held, false);
		List<Integer> pressed = new ArrayList<>();
		for (int i = 0; i < was.length; i++) {
			boolean now = ClientModule.isDown(win, InputConstants.getKey(keys.get(i).saveString()));
			if (now) {
				held[groups.get(i)] = true;
				if (!was[i] && !first) {
					pressed.add(groups.get(i));
				}
			}
			was[i] = now;
		}
		first = false;
		if (wheel) { // Mausrad wechselt auch den Platz
			wheel = false;
			pressed.add(Skills.SLOT);
		}
		step(seconds, pressed);
	}

	boolean held(int key) {
		return held[group(key)];
	}

	/** Zeit weiterlaufen lassen und gedrueckte Tasten werten (ohne Spiel pruefbar). */
	void step(double seconds, List<Integer> pressed) {
		if (done) {
			return;
		}
		t += seconds * speed;
		for (int k : pressed) {
			press(k);
		}
		for (Note n : notes) {
			if (n.grade >= 0) {
				continue;
			}
			if (n.at < 0.05 && t > -0.2 && held[group(n.key)]) {
				grade(n, 3, 0); // von Anfang an gehalten
			} else if ((t - n.at) / speed * 1000 > (n.at < 0.05 ? 450 : LATE)) {
				grade(n, 0, 0);
			}
		}
		if (t > lesson.length() + 0.15) {
			finish();
		}
	}

	private void press(int k) {
		for (Note n : notes) {
			double off = (t - n.at) / speed * 1000;
			if (n.grade < 0 && group(n.key) == k && Math.abs(off) <= LATE) {
				int ms = (int) Math.round(off), a = Math.abs(ms);
				grade(n, n.at < 0.05 || a <= PERFECT ? 3 : a <= GOOD ? 2 : 1, ms);
				return;
			}
		}
		if (t > 0 && (k == Skills.HIT || k == Skills.USE || k == Skills.JUMP)) {
			extra++;
			tell("Too much", 0);
		}
	}

	private void grade(Note n, int grade, int ms) {
		n.grade = grade;
		n.ms = ms;
		tell(grade == 0 ? "Missed" : grade == 3 ? "Perfect" : (ms < 0 ? "Too early: " : "Too late: ") + Math.abs(ms) + " ms", grade);
	}

	private void tell(String s, int m) {
		say = s;
		mood = m;
		said = System.currentTimeMillis();
	}

	private void finish() {
		done = true;
		int sum = 0;
		for (Note n : notes) {
			sum += POINTS[Math.max(0, n.grade)];
		}
		percent = Math.max(0, notes.isEmpty() ? 0 : Math.round(sum / (float) notes.size()) - 5 * extra);
		if (percent > before) {
			keep();
		}
	}

	/** 0 nichts, 1 Bronze, 2 Silber, 3 Gold. */
	static int medal(int percent) {
		return percent >= 92 ? 3 : percent >= 78 ? 2 : percent >= 60 ? 1 : 0;
	}

	/** Was man als Naechstes besser machen kann. */
	String advice() {
		Note worst = null;
		for (Note n : notes) {
			if (worst == null || rank(n) > rank(worst)) {
				worst = n;
			}
		}
		if (extra > 1 && (worst == null || worst.grade > 0)) {
			return "Press less often: " + extra + " times too much.";
		}
		if (worst == null || worst.grade == 3) {
			return speed < 1 ? "Everything was right. Try it faster!" : "Everything was right!";
		}
		String k = SkillScreen.name(worst.key);
		return worst.grade == 0 ? "You missed " + k + "." : k + " was " + Math.abs(worst.ms) + " ms too " + (worst.ms < 0 ? "early." : "late.");
	}

	private static int rank(Note n) {
		return n.grade <= 0 ? 1000 : n.grade == 3 ? 0 : Math.abs(n.ms);
	}

	// ---------- bestes Ergebnis: steht als ~id:Prozent bei den Medaillen ----------

	static int best(Skills.Lesson l) {
		for (String s : Settings.SK_DONE.getText().split(",")) {
			if (s.startsWith("~" + l.id() + ":")) {
				try {
					return Integer.parseInt(s.substring(s.indexOf(':') + 1));
				} catch (NumberFormatException e) {
					return 0;
				}
			}
		}
		return 0;
	}

	private void keep() {
		StringBuilder b = new StringBuilder();
		for (String s : Settings.SK_DONE.getText().split(",")) {
			if (!s.isEmpty() && !s.startsWith("~" + lesson.id() + ":")) {
				b.append(s).append(',');
			}
		}
		Settings.SK_DONE.setText(b.append('~').append(lesson.id()).append(':').append(percent).toString());
		Settings.save();
	}
}
