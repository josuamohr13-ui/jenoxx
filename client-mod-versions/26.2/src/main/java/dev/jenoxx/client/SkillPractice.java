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
	static final int GOAL = 10;
	private static Skills.Lesson lesson;
	private static int at, good;
	private static long first, last, best, flash;
	private static String say = "";
	private static boolean ok;
	private static long[] when = new long[0];
	/** Was letztes Mal gedrueckt war. */
	private static boolean[] was = new boolean[8];
	private static String held = "", off = "";

	private SkillPractice() {}

	static Skills.Lesson now() {
		return lesson;
	}

	static void start(Skills.Lesson l) {
		lesson = l;
		good = 0;
		best = 0;
		say = "";
		reset();
	}

	static void stop() {
		lesson = null;
	}

	private static void reset() {
		at = 0;
		when = new long[lesson == null ? 0 : lesson.practice().length];
	}

	static Set<String> done() {
		return new LinkedHashSet<>(Arrays.asList(Settings.SK_DONE.getText().split(",")));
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
		boolean[] now = {o.keyUp.isDown(), o.keyLeft.isDown(), o.keyRight.isDown(), o.keyJump.isDown(), o.keyShift.isDown(), o.keyAttack.isDown(), o.keyUse.isDown(), false};
		String h = name(p.getMainHandItem()), f = name(p.getOffhandItem());
		boolean play = mc.gui.screen() == null, falling = !p.onGround() && p.getDeltaMovement().y < -0.05;
		if (play) {
			edge(0, now, "W+", "W-");
			edge(1, now, "A+", "");
			edge(2, now, "D+", "");
			if (now[3] && !was[3]) {
				event("JUMP");
				if (p.isSprinting()) {
					event("SPRINTJUMP");
				}
			} else if (now[3] && p.onGround() && System.currentTimeMillis() - last > 120) {
				event("JUMP"); // Taste gehalten: naechster Sprung
			}
			edge(4, now, "SNEAK+", "SNEAK-");
			if (now[5] && !was[5]) {
				event("HIT");
				if (falling) {
					event("FALLHIT");
				}
			}
			if (now[6] && !was[6]) {
				event("USE");
				if (!p.onGround()) {
					event("FALLUSE");
				}
			}
			if (!h.equals(held)) {
				String k = h.endsWith("_axe") ? "AXE" : h.endsWith("sword") ? "SWORD" : h.equals("mace") ? "MACE" : h.endsWith("spear") ? "SPEAR" : h.startsWith("totem") ? "TOTEM" : h.equals("water_bucket") ? "WATER" : p.getMainHandItem().getItem() instanceof net.minecraft.world.item.BlockItem ? "BLOCKS" : "";
				if (!k.isEmpty()) {
					event(k);
				}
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
		was = now;
		held = h;
		off = f;
	}

	private static String name(ItemStack s) {
		String id = s.isEmpty() ? "" : ItemModel.idOf(s.getItem());
		return id.substring(id.indexOf(':') + 1);
	}

	private static void edge(int i, boolean[] now, String down, String up) {
		if (now[i] != was[i]) {
			event(now[i] ? down : up);
		}
	}

	private static void event(String e) {
		String[] p = lesson.practice();
		long t = System.currentTimeMillis();
		if (e.isEmpty()) {
			return;
		}
		if (!p[at].equals(e)) {
			if (at > 0 && e.equals(p[0]) && t - last > 30) { // von vorn angefangen
				at = 1;
				first = last = when[0] = t;
			}
			return;
		}
		if (at > 0 && last == t && p[at].equals(p[at - 1])) {
			return;
		}
		if (at == 0) {
			first = t;
			Arrays.fill(when, 0);
		}
		when[at] = last = t;
		if (++at < p.length) {
			return;
		}
		at = 0;
		long ms = t - first;
		flash = t;
		ok = lesson.fast() == 0 || ms <= lesson.fast();
		if (ok) {
			good++;
			best = best == 0 ? ms : Math.min(best, ms);
			say = lesson.fast() == 0 ? "Good!" : "Good! " + ms + " ms";
			Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, 1f + good * 0.05f, 0.4f));
			if (good == GOAL) {
				Set<String> d = done();
				if (d.add(lesson.id())) {
					d.remove("");
					Settings.SK_DONE.setText(String.join(",", d));
					Settings.save();
				}
				say = "Lesson done!";
			}
		} else {
			say = "Right, but slow: " + ms + " ms (goal: under " + lesson.fast() + ")";
		}
	}

	static String label(String e) {
		var o = Minecraft.getInstance().options;
		return switch (e) {
			case "W+" -> "Press " + key(o.keyUp);
			case "W-" -> "Let go of " + key(o.keyUp);
			case "A+" -> "Press " + key(o.keyLeft);
			case "D+" -> "Press " + key(o.keyRight);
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
			default -> "Blocks";
		};
	}

	static String key(net.minecraft.client.KeyMapping k) {
		return k.getTranslatedKeyMessage().getString();
	}

	// ---------- Anzeige ----------

	static void render(GuiGraphicsExtractor g, Minecraft mc) {
		boolean show = HudEditorScreen.active && Settings.SKILLS.enabled;
		Skills.Lesson lesson = SkillPractice.lesson == null && show ? Skills.ALL.get(3) : SkillPractice.lesson;
		if (lesson == null || !show && mc.gui.screen() != null && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen)) {
			return;
		}
		Font f = mc.font;
		String[] p = lesson.practice();
		int w = 12;
		for (String e : p) {
			w += Ui.width(f, label(e)) + 20;
		}
		w = Math.max(w, 170);
		int x = 0, y = 0, cx = 8;
		HudSettings h = Settings.SK_HUD;
		HudRenderer.begin(g, h, w, 50);
		HudRenderer.background(g, h, w, 50);
		Ui.text(g, f, lesson.title(), Ui.BOLD, x + 9, y + 7, 0xFFFFFFFF);
		String n = Math.min(good, GOAL) + " / " + GOAL;
		Ui.text(g, f, n, Ui.BOLD, x + w - 9 - Ui.width(f, n, Ui.BOLD), y + 7, good >= GOAL ? PanelScreen.OK : 0xFFC8C8D0);
		long t = System.currentTimeMillis();
		boolean just = t - flash < 900;
		for (int i = 0; i < p.length; i++) {
			String s = label(p[i]);
			int cw = Ui.width(f, s) + 14;
			boolean on = just ? true : i < at;
			Ui.fill(g, cx, y + 20, cw, 14, 7, on ? just && !ok ? 0xFFFF9F0A : PanelScreen.OK : i == at ? 0x60FFFFFF : 0x28FFFFFF);
			Ui.text(g, f, s, cx + 7, y + 23, on ? 0xFF0B0B0F : 0xFFFFFFFF);
			cx += cw + 6;
		}
		String s = t - flash < 2500 ? say : best > 0 ? "Best: " + best + " ms" : lesson.fast() == 0 ? "Do it 10 times" : "Do it 10 times, each under " + lesson.fast() + " ms";
		Ui.textScaled(g, f, Ui.fit(f, s, (int) ((w - 18) / 0.85f)), Ui.REG, x + 9, y + 39, t - flash < 2500 ? ok ? PanelScreen.OK : 0xFFFF9F0A : 0xFFB0B0BA, 0.85f);
		HudRenderer.end(g);
	}
}
