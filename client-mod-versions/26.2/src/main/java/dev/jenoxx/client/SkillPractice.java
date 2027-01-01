package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Ueben im Spiel: schaut nur zu, welche Tasten man selbst drueckt, und sagt, ob der Ablauf stimmt und wie schnell er war. Drueckt nie etwas. */
final class SkillPractice {
	/** So oft hintereinander fuer eine Medaille. */
	static final int ROW = 5;
	static final int[] COLORS = {0xFFD08A4E, 0xFFD3D8E0, 0xFFFFCB45};
	static final String[] MEDALS = {"Bronze", "Silver", "Gold"};
	private static Skills.Lesson lesson;
	private static int at, row, medal;
	private static long first, last, flash, lastMs, jumpAt;
	private static String say = "";
	/** 0 = falsch, 1 = richtig, 2 = Medaille. */
	private static int mood;
	private static final java.util.ArrayDeque<Long> times = new java.util.ArrayDeque<>();
	/** Was letztes Mal gedrueckt war. */
	private static boolean[] was = new boolean[8];
	private static String held = "", off = "";
	private static int hurt;
	private static double fromX, fromY, fromZ;
	private static boolean air;
	/** Wie lange jeder Schritt gebraucht hat (ms); bleibt bis zum naechsten Versuch stehen. */
	private static long[] took = new long[0], shown = new long[0];

	private SkillPractice() {}

	static Skills.Lesson now() {
		return lesson;
	}

	static void start(Skills.Lesson l) {
		lesson = l;
		at = row = 0;
		lastMs = flash = 0;
		say = "";
		times.clear();
		took = new long[l.practice().length];
		shown = new long[0];
		medal = medal(l);
	}

	static void stop() {
		lesson = null;
	}

	/** Erreichte Medaille: 0 = keine, 1 Bronze, 2 Silber, 3 Gold. */
	static int medal(Skills.Lesson l) {
		for (String s : Settings.SK_DONE.getText().split(",")) {
			if (s.equals(l.id())) {
				return 1; // aus der ersten Version
			}
			if (s.startsWith(l.id() + ":")) {
				return Math.max(1, Math.min(3, s.charAt(s.length() - 1) - '0'));
			}
		}
		return 0;
	}

	private static void keep(Skills.Lesson l, int m) {
		StringBuilder b = new StringBuilder();
		for (String s : Settings.SK_DONE.getText().split(",")) {
			if (!s.isEmpty() && !s.equals(l.id()) && !s.startsWith(l.id() + ":")) {
				b.append(s).append(',');
			}
		}
		Settings.SK_DONE.setText(b.append(l.id()).append(':').append(m).toString());
		Settings.save();
	}

	/** Grenze einer Medaille (1..3): Millisekunden, ohne Zeit die Zahl hintereinander. */
	static int goal(Skills.Lesson l, int m) {
		return l.fast() > 0 ? Math.round(l.fast() * (m == 1 ? 1 : m == 2 ? 0.75f : 0.55f) / 5f) * 5 : m == 1 ? ROW : m == 2 ? 2 * ROW : 4 * ROW;
	}

	static String goalText(Skills.Lesson l, int m) {
		return l.fast() > 0 ? goal(l, m) + " ms" : goal(l, m) + " in a row";
	}

	// ---------- zuschauen ----------

	static void tick(Minecraft mc) {
		if (!Settings.SKILLS.enabled || mc.player == null) {
			lesson = null;
		}
	}

	/** In jedem Bild: 20-mal je Sekunde waere fuer schnelle Tasten zu selten. */
	static void frame(Minecraft mc) {
		Player p = mc.player;
		if (lesson == null || p == null) {
			return;
		}
		var o = mc.options;
		boolean[] now = {o.keyUp.isDown(), o.keyLeft.isDown(), o.keyRight.isDown(), o.keyJump.isDown(), o.keyShift.isDown(), o.keyAttack.isDown(), o.keyUse.isDown(), o.keyDown.isDown()};
		String h = name(p.getMainHandItem()), f = name(p.getOffhandItem());
		boolean play = mc.gui.screen() == null, ground = p.onGround(), falling = !ground && p.getDeltaMovement().y < -0.05;
		if (play) {
			if (ground) {
				if (air) {
					landed(Math.hypot(p.getX() - fromX, p.getZ() - fromZ), p.getY() - fromY);
				}
				fromX = p.getX();
				fromY = p.getY();
				fromZ = p.getZ();
			}
			if (p.hurtTime > hurt) {
				event("HURT");
				if (has("HURT") && System.currentTimeMillis() - jumpAt < 120) {
					event("JUMP"); // einen Hauch zu frueh gesprungen zaehlt auch
				}
			}
			edge(0, now, "W+", "W-");
			edge(1, now, "A+", "");
			edge(2, now, "D+", "");
			edge(7, now, "S+", "");
			if (now[3] && (!was[3] || ground && System.currentTimeMillis() - last > 120)) { // gehalten: naechster Sprung
				jumpAt = System.currentTimeMillis();
				event("JUMP");
				if (p.isSprinting()) {
					event("SPRINTJUMP");
				} else if (!was[3] && has("SPRINTJUMP")) {
					miss("You did not sprint. Press the sprint key too.");
				}
			}
			edge(4, now, "SNEAK+", "SNEAK-");
			if (now[5] && !was[5]) {
				event("HIT");
				if (has("FALLHIT") && !ground) {
					if (!falling) {
						miss("Too early: you were still going up.");
					} else if (p.isSprinting()) {
						miss("You were sprinting, so it is no crit.");
					} else if (p.getAttackStrengthScale(0.5f) < 0.9f) {
						miss("Your weapon was not charged yet.");
					} else {
						event("FALLHIT");
					}
				}
			}
			if (now[6] && !was[6]) {
				event("USE");
				if (!ground) {
					event("FALLUSE");
				}
			}
			if (!h.equals(held)) {
				String k = kind(p.getMainHandItem());
				event(k);
				if (k.matches("AXE|SWORD|MACE|SPEAR")) {
					event("WEAPON");
				}
				if (held.endsWith("spear") && !k.equals("SPEAR")) {
					event("NOSPEAR");
				}
			}
			if (!f.equals(off) && f.startsWith("totem")) {
				event("OFFHAND");
			}
			if (at > 0 && System.currentTimeMillis() - last > 2500) {
				at = 0; // abgebrochen
			}
		}
		air = play && !ground;
		hurt = p.hurtTime;
		was = now;
		held = h;
		off = f;
	}

	/** Gelandet: weit genug gesprungen? Von Blockrand zu Blockrand sind es 0,6 mehr, als die Figur fliegt. */
	private static void landed(double far, double up) {
		if (!has("FAR") || at == 0 || far < 0.5) {
			return;
		}
		String s = String.format(java.util.Locale.ROOT, "%.1f blocks", far + 0.6);
		if (up < -0.1) {
			miss("You landed too low.");
		} else if (far + 0.6 < 4) {
			miss("Only " + s + ". Jump later and keep W pressed.");
		} else {
			event("FAR");
			say = "Good! " + s;
		}
	}

	private static boolean has(String e) {
		return lesson != null && Arrays.asList(lesson.practice()).contains(e);
	}

	private static String name(ItemStack s) {
		String id = s.isEmpty() ? "" : ItemModel.idOf(s.getItem());
		return id.substring(id.indexOf(':') + 1);
	}

	private static String kind(ItemStack s) {
		String h = name(s);
		return h.endsWith("_axe") ? "AXE" : h.endsWith("sword") ? "SWORD" : h.equals("mace") ? "MACE" : h.endsWith("spear") ? "SPEAR" : h.startsWith("totem") ? "TOTEM" : h.equals("fishing_rod") ? "ROD" : h.equals("end_crystal") ? "CRYSTAL" : h.equals("obsidian") ? "OBSIDIAN" : h.equals("ender_pearl") ? "PEARL" : h.equals("water_bucket") ? "WATER"
				: s.getItem() instanceof net.minecraft.world.item.BlockItem ? "BLOCKS" : "";
	}

	/** Was fuer die Uebung noch in der Hotbar fehlt, sonst leer. */
	static String missing(Skills.Lesson l, Player p) {
		Set<String> need = new LinkedHashSet<>(Arrays.asList(l.practice()));
		need.retainAll(List.of("AXE", "SWORD", "MACE", "SPEAR", "TOTEM", "WATER", "BLOCKS", "ROD", "CRYSTAL", "OBSIDIAN", "PEARL"));
		if (need.isEmpty() || p == null) {
			return "";
		}
		for (int i = 0; i < 9; i++) {
			need.remove(kind(p.getInventory().getItem(i)));
		}
		StringBuilder b = new StringBuilder();
		for (String s : need) {
			b.append(b.isEmpty() ? "Put this into your hotbar: " : ", ").append(label(s).toLowerCase(java.util.Locale.ROOT));
		}
		return b.toString();
	}

	private static void edge(int i, boolean[] now, String down, String up) {
		if (now[i] != was[i]) {
			event(now[i] ? down : up);
		}
	}

	private static void miss(String why) {
		at = row = 0;
		times.clear();
		lastMs = 0;
		mood = 0;
		say = why;
		flash = System.currentTimeMillis();
	}

	private static void event(String e) {
		if (e.isEmpty() || lesson == null) {
			return;
		}
		String[] p = lesson.practice();
		long t = System.currentTimeMillis();
		if (!p[at].equals(e)) {
			if (at > 0 && e.equals(p[0]) && t - last > 30) { // von vorn angefangen
				at = 1;
				first = last = t;
				took = new long[p.length];
				shown = new long[0];
			} else if (at > 0 && !e.equals(p[at - 1]) && has(e)) {
				miss("Wrong order. Next was: " + label(p[at]));
			}
			return;
		}
		if (at > 0 && last == t && p[at].equals(p[at - 1])) {
			return;
		}
		if (at == 0) {
			first = t;
			took = new long[p.length];
			shown = new long[0];
		} else {
			took[at] = t - last;
		}
		last = t;
		if (++at < p.length) {
			return;
		}
		at = 0;
		shown = took;
		long ms = t - first;
		if (lesson.fast() > 0 && ms > lesson.fast()) {
			int slow = 1;
			for (int i = 2; i < p.length; i++) {
				slow = took[i] > took[slow] ? i : slow;
			}
			miss(p.length > 2 ? "Right, but slow: " + ms + " ms. Slowest: " + label(p[slow]) + "." : "Right, but slow: " + ms + " ms. Goal: under " + lesson.fast() + ".");
			lastMs = ms;
			return;
		}
		flash = t;
		lastMs = ms;
		row++;
		times.addLast(ms);
		if (times.size() > ROW) {
			times.removeFirst();
		}
		mood = 1;
		say = lesson.fast() == 0 ? "Good!" : "Good! " + ms + " ms";
		int got = 0;
		for (int m = 1; m <= 3; m++) {
			int goal = goal(lesson, m);
			if (lesson.fast() == 0 ? row >= goal : times.size() == ROW && times.stream().allMatch(x -> x <= goal)) {
				got = m;
			}
		}
		boolean up = got > medal;
		if (up) {
			medal = got;
			keep(lesson, got);
			mood = 2;
			say = MEDALS[got - 1] + " medal!";
		}
		Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(up ? net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP : net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, 1f + Math.min(row, 10) * 0.05f, 0.4f));
	}

	static String label(String e) {
		var o = Minecraft.getInstance().options;
		return switch (e) {
			case "W+" -> "Press " + key(o.keyUp);
			case "W-" -> "Let go of " + key(o.keyUp);
			case "A+" -> "Press " + key(o.keyLeft);
			case "D+" -> "Press " + key(o.keyRight);
			case "S+" -> "Press " + key(o.keyDown);
			case "HURT" -> "Get hit";
			case "FAR" -> "Land";
			case "JUMP" -> "Jump";
			case "SPRINTJUMP" -> "Sprint and jump";
			case "SNEAK+" -> "Sneak";
			case "SNEAK-" -> "Stop sneaking";
			case "HIT" -> "Hit";
			case "FALLHIT" -> "Hit while falling";
			case "USE" -> "Right click";
			case "FALLUSE" -> "Right click in the air";
			case "AXE" -> "Axe";
			case "SWORD" -> "Sword";
			case "MACE" -> "Mace";
			case "SPEAR" -> "Spear";
			case "NOSPEAR" -> "Switch back";
			case "TOTEM" -> "Totem";
			case "OFFHAND" -> "Swap hands";
			case "WEAPON" -> "Weapon";
			case "WATER" -> "Water bucket";
			case "ROD" -> "Fishing rod";
			case "CRYSTAL" -> "Crystal";
			case "OBSIDIAN" -> "Obsidian";
			case "PEARL" -> "Ender pearl";
			default -> "Blocks";
		};
	}

	static String key(net.minecraft.client.KeyMapping k) {
		return k.getTranslatedKeyMessage().getString();
	}

	// ---------- Anzeige ----------

	static void render(GuiGraphicsExtractor g, Minecraft mc) {
		boolean show = HudEditorScreen.active && Settings.SKILLS.enabled;
		Skills.Lesson lesson = SkillPractice.lesson == null && show ? Skills.byId("stunslam") : SkillPractice.lesson;
		if (lesson == null || !show && mc.gui.screen() != null && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen)) {
			return;
		}
		Font f = mc.font;
		String[] p = lesson.practice();
		int w = 10, tall = lesson.fast() > 0 && p.length > 2 ? 70 : 62, more = tall - 62;
		for (String e : p) {
			w += Ui.width(f, label(e)) + 20;
		}
		w = Math.max(w, 210);
		HudSettings h = Settings.SK_HUD;
		HudRenderer.begin(g, h, w, tall);
		HudRenderer.background(g, h, w, tall);
		long t = System.currentTimeMillis();
		int want = Math.min(3, medal + 1);
		medal(g, 9, 6, 10, want, medal == 3);
		Ui.text(g, f, lesson.title(), Ui.BOLD, 23, 7, 0xFFFFFFFF);
		// wie viele hintereinander
		int full = lesson.fast() > 0 ? ROW : goal(lesson, want), good = lesson.fast() > 0 ? (int) times.stream().filter(x -> x <= goal(lesson, want)).count() : Math.min(row, full);
		String n = good + " / " + full;
		Ui.text(g, f, n, Ui.BOLD, w - 9 - Ui.width(f, n, Ui.BOLD), 7, good >= full ? PanelScreen.OK : 0xFFC8C8D0);
		// Ablauf
		boolean just = t - flash < 700 && flash > 0;
		int cx = 8;
		for (int i = 0; i < p.length; i++) {
			String s = label(p[i]);
			int cw = Ui.width(f, s) + 14;
			boolean on = just || i < at;
			Ui.fill(g, cx, 20, cw, 14, 7, on ? just && mood == 0 ? 0xFFFF9F0A : PanelScreen.OK : i == at ? 0x70FFFFFF : 0x28FFFFFF);
			Ui.text(g, f, s, cx + 7, 23, on ? 0xFF0B0B0F : 0xFFFFFFFF);
			if (more > 0 && i > 0 && i < shown.length && shown[i] > 0) { // so lange hat dieser Schritt gedauert
				String ms = "+" + shown[i] + " ms";
				long fair = lesson.fast() / (p.length - 1);
				Ui.textScaled(g, f, ms, Ui.REG, cx + (cw - Ui.width(f, ms) * 0.7f) / 2, 36.5f, shown[i] <= fair * 3 / 4 ? 0xFF8CF5A8 : shown[i] <= fair * 5 / 4 ? 0xFFD3D8E0 : 0xFFFFB340, 0.7f);
			}
			cx += cw + 6;
		}
		// Zeit: Gold, Silber, Bronze, zu langsam
		int bw = w - 18;
		if (lesson.fast() > 0) {
			float end = lesson.fast() * 1.35f;
			int x = 9;
			for (int m = 3; m >= 0; m--) {
				int to = 9 + Math.round(bw * (m == 0 ? 1 : goal(lesson, m) / end));
				Ui.fill(g, x, 39 + more, to - x - 1, 4, 2, m == 0 ? 0x38FFFFFF : COLORS[m - 1]);
				x = to;
			}
			if (lastMs > 0) {
				int mark = 9 + Math.round(bw * Math.min(1, lastMs / end));
				Ui.fill(g, mark - 2, 36 + more, 4, 10, 2, 0xFF101014);
				Ui.fill(g, mark - 1, 37 + more, 2, 8, 1, 0xFFFFFFFF);
			}
		} else {
			Ui.fill(g, 9, 39, bw, 4, 2, 0x38FFFFFF);
			if (good > 0) {
				Ui.fill(g, 9, 39, Math.max(4, bw * good / full), 4, 2, COLORS[want - 1]);
			}
		}
		boolean talk = t - flash < 2600 && flash > 0;
		String miss = talk || show ? "" : missing(lesson, mc.player);
		String s = talk ? say : !miss.isEmpty() ? miss : medal == 3 ? "Gold! You have mastered this." : lesson.fast() == 0 ? MEDALS[want - 1] + ": " + goalText(lesson, want) : MEDALS[want - 1] + ": 5 in a row under " + goalText(lesson, want);
		Ui.textScaled(g, f, Ui.fit(f, s, (int) (bw / 0.85f)), Ui.REG, 9, 49 + more, talk ? mood == 0 ? 0xFFFFB340 : mood == 2 ? COLORS[medal - 1] : 0xFF8CF5A8 : miss.isEmpty() ? 0xFFB0B0BA : 0xFFFFB340, 0.85f);
		HudRenderer.end(g);
	}

	/** Kleine Medaille; m 1..3, hell = schon verdient. */
	static void medal(GuiGraphicsExtractor g, int x, int y, int size, int m, boolean got) {
		int c = got ? COLORS[m - 1] : Ui.pick(COLORS[m - 1], new int[] {0xFFA8642C, 0xFF7E8896, 0xFFC08A10}[m - 1]);
		Ui.fill(g, x, y, size, size, size / 2, got ? 0xFF000000 | (c >> 1 & 0x7F7F7F) + (c >> 2 & 0x3F3F3F) : Look.alpha(c, 0x70));
		Ui.fill(g, x + 1, y + 1, size - 2, size - 2, (size - 2) / 2, got ? c : Look.alpha(c, 0x48));
		if (got) {
			Ui.icon(g, "check", x + size / 4, y + size / 4, size - size / 2, 0xFF2A1C08);
		}
	}
}
