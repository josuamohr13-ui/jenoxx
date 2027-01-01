package dev.jenoxx.client;

import dev.jenoxx.client.SkillStage.Body;

import java.util.List;

/** Die Uebungen vom Skill Trainer: Erklaerung, Tasten mit Zeitpunkt, kleine Szene und was beim Ueben gezaehlt wird. */
final class Skills {
	static final String[] CATS = {"PvP", "Movement", "Building"};
	/** Tasten in der Anzeige. */
	static final int W = 0, A = 1, S = 2, D = 3, JUMP = 4, SNEAK = 5, SPRINT = 6, HIT = 7, USE = 8, SWAP = 9, SLOT = 10;

	interface Scene {
		void draw(SkillStage s, double t);
	}

	record Hold(int key, double from, double to) {}

	record Step(double at, String text) {}

	/** needs: gibt es den Gegenstand in dieser Version? practice: Ablauf aus {@link SkillPractice}; fast: so schnell soll er am Ende sein (ms). */
	record Lesson(String id, int cat, int level, String title, String what, double length, List<Hold> keys, List<Step> steps, Scene scene, String needs, int fast, String... practice) {}

	private Skills() {}

	// ---------- Bewegung ----------

	/** 0 vor a, 1 nach b, dazwischen weich. */
	static double go(double t, double a, double b) {
		double k = Math.max(0, Math.min(1, (t - a) / (b - a)));
		return k * k * (3 - 2 * k);
	}

	static double line(double t, double a, double b) {
		return Math.max(0, Math.min(1, (t - a) / (b - a)));
	}

	/** Sprungbogen. */
	static double hop(double t, double a, double d, double h) {
		double k = (t - a) / d;
		return k <= 0 || k >= 1 ? 0 : 4 * h * k * (1 - k);
	}

	/** Armwinkel beim Schlag. */
	private static void hit(Body b, double t, double at) {
		double k = (t - at) / 0.32;
		if (k > 0 && k < 1) {
			double s = Math.sin(Math.sqrt(k) * Math.PI);
			b.rArm = (float) (-18 - 95 * s);
			b.twist = (float) (-22 * s);
		}
	}

	private static float red(double t, double at) {
		return (float) (t < at ? 0 : Math.max(0, 1 - (t - at) / 0.45));
	}

	private static Body me(double x, double y, String item) {
		Body b = new Body(x, y, 0, -90);
		b.item = item;
		return b;
	}

	private static Body foe(double x, double y, String item) {
		Body b = new Body(x, y, 0, 90);
		b.look = 1;
		b.item = item;
		return b;
	}

	private static void run(Body b, double way, double amount) {
		b.walk = (float) (way * 4.2);
		b.step = (float) amount;
	}

	private static List<Hold> keys(double... k) {
		Hold[] h = new Hold[k.length / 3];
		for (int i = 0; i < h.length; i++) {
			h[i] = new Hold((int) k[i * 3], k[i * 3 + 1], k[i * 3 + 2]);
		}
		return List.of(h);
	}

	private static Step at(double t, String s) {
		return new Step(t, s);
	}

	/** Kamera so nah, dass beide gerade gut zu sehen sind. */
	private static void duel(SkillStage s, double ax, double ay, double bx) {
		double mid = (ax + bx) / 2, d = Math.max(Math.max(4.9, Math.abs(bx - ax) * 0.95 + 2.9), ay * 1.5 + 3.6), up = 1.05 + Math.max(0, ay - 0.6) * 0.5;
		s.view(mid - d * 0.12, up + d * 0.24, d, mid, up, 0);
		s.ground(-10, 11, -6, 4);
	}

	static final List<Lesson> ALL = List.of(
			new Lesson("crit", 0, 1, "Critical hits", "A hit while you are falling does 50 % more damage. You see it by the small stars.", 3.2,
					keys(W, 0, 0.9, JUMP, 0.8, 1.0, HIT, 1.32, 1.47),
					List.of(at(0, "Walk up to the other player. Do not sprint for the hit, or it is no crit."), at(0.8, "Jump."), at(1.25, "Hit on the way DOWN, when your sword is fully charged.")),
					(s, t) -> {
						double x = -3 + 2.3 * go(t, 0, 1.5);
						duel(s, x, 0, 1.2);
						Body a = me(x, hop(t, 0.85, 0.75, 1.2), "diamond_sword"), b = foe(1.2 + 0.5 * go(t, 1.45, 1.8), 0, "diamond_sword");
						run(a, x, t < 0.85 ? 0.8 : 0.25);
						hit(a, t, 1.3);
						b.hurt = red(t, 1.42);
						s.body(a);
						s.body(b);
						s.burst(1.2, 1.3, 0.2, line(t, 1.42, 2.1), 0xFFFFE27A);
					}, null, 420, "JUMP", "FALLHIT"),
			new Lesson("wtap", 0, 1, "W-tap", "Let go of W for a moment after each hit. Then the next hit is a sprint hit again and knocks the other player back further.", 4,
					keys(W, 0, 1.2, SPRINT, 0, 0.3, HIT, 1.1, 1.25, W, 1.45, 2.6, SPRINT, 1.45, 1.75, HIT, 2.5, 2.65, W, 2.85, 3.6),
					List.of(at(0, "Sprint towards the other player."), at(1.1, "Hit."), at(1.2, "Let go of W very shortly."), at(1.45, "Press W again at once: you sprint again."), at(2.5, "Hit again. Repeat this on every hit.")),
					(s, t) -> {
						double x = -4 + 3.1 * line(t, 0, 1.15) + 2.0 * line(t, 1.45, 2.55) + 1.2 * line(t, 2.85, 3.6), bx = 0.6 + 1.9 * go(t, 1.18, 1.8) + 1.7 * go(t, 2.58, 3.2);
						duel(s, x, 0, bx);
						Body a = me(x, 0, "diamond_sword"), b = foe(bx, hop(t, 1.18, 0.5, 0.4) + hop(t, 2.58, 0.5, 0.4), null);
						run(a, x, t > 1.2 && t < 1.45 ? 0.2 : 1);
						hit(a, t, 1.05);
						hit(a, t, 2.45);
						b.hurt = Math.max(red(t, 1.18), red(t, 2.58));
						s.body(a);
						s.body(b);
					}, null, 300, "HIT", "W-", "W+"),
			new Lesson("stap", 0, 2, "S-tap", "Step back for a moment after each hit. You can still reach the other player, but they can hardly reach you.", 4,
					keys(W, 0, 1.15, HIT, 1.1, 1.25, S, 1.3, 1.6, W, 1.75, 2.75, HIT, 2.6, 2.75, S, 2.85, 3.15, W, 3.3, 4),
					List.of(at(0, "Sprint towards the other player."), at(1.1, "Hit as soon as they are close enough."), at(1.3, "Tap S very shortly: you step back."), at(1.75, "Press W again and get the next hit.")),
					(s, t) -> {
						double x = -4 + 3.2 * line(t, 0, 1.15) - 0.7 * go(t, 1.28, 1.7) + 2.0 * line(t, 1.75, 2.65) - 0.7 * go(t, 2.83, 3.25) + 0.9 * line(t, 3.3, 4), bx = 1.2 + 0.9 * go(t, 1.18, 1.7) + 0.9 * go(t, 2.68, 3.2);
						duel(s, x, 0, bx);
						Body a = me(x, 0, "diamond_sword"), b = foe(bx, hop(t, 1.18, 0.45, 0.35) + hop(t, 2.68, 0.45, 0.35), "diamond_sword");
						run(a, x, t > 1.68 && t < 1.75 ? 0.1 : 0.8);
						hit(a, t, 1.05);
						hit(a, t, 2.55);
						hit(b, t, 1.55);
						b.hurt = Math.max(red(t, 1.18), red(t, 2.68));
						s.body(a);
						s.body(b);
					}, null, 450, "HIT", "S+", "W+"),
			new Lesson("jumpreset", 0, 2, "Jump reset", "Jump at the very moment you get hit. You are knocked back much less and can hit back at once.", 3.6,
					keys(W, 0, 3.6, JUMP, 1.2, 1.35, HIT, 1.85, 2.0),
					List.of(at(0, "Keep walking towards the other player."), at(1.15, "They hit you: jump at exactly this moment."), at(1.8, "You stay close and hit back.")),
					(s, t) -> {
						double x = -3 + 2.2 * line(t, 0, 1.15) - 0.35 * go(t, 1.18, 1.5) + 0.75 * line(t, 1.55, 2.0), bx = 1.1 + 0.9 * go(t, 1.95, 2.5);
						duel(s, x, 0, bx);
						Body a = me(x, hop(t, 1.18, 0.6, 1.0), "diamond_sword"), b = foe(bx, hop(t, 1.95, 0.5, 0.4), "diamond_sword");
						run(a, x, t < 2 ? 0.7 : 0.15);
						hit(b, t, 1.03);
						hit(a, t, 1.8);
						a.hurt = red(t, 1.16);
						b.hurt = red(t, 1.95);
						s.body(a);
						s.body(b);
						for (int i = 0; i < 6; i++) {
							double k = line(t, 1.2, 1.7);
							if (k > 0 && k < 1) {
								s.dot(x - 0.3 - k * 0.6 + i % 3 * 0.2, 0.08 + k * 0.15, -0.3 + i * 0.12, 0.1 * (1 - k), 0xFFD8D2C4);
							}
						}
					}, null, 200, "HURT", "JUMP"),
			new Lesson("shield", 0, 1, "Break a shield", "A hit with an axe switches the other player's shield off for 5 seconds.", 3.4,
					keys(W, 0, 0.9, SLOT + 2, 0.9, 1.05, HIT, 1.3, 1.45, SLOT + 1, 1.75, 1.9, HIT, 2.3, 2.45),
					List.of(at(0, "Wait until the other player holds up the shield."), at(0.9, "Switch to your axe."), at(1.3, "Hit the shield: it is down now."), at(1.75, "Back to the sword and attack.")),
					(s, t) -> {
						double x = -3 + 2.2 * go(t, 0, 1);
						duel(s, x, 0, 1.3);
						Body a = me(x, 0, t > 0.95 && t < 1.8 ? "diamond_axe" : "diamond_sword"), b = foe(1.3 + 0.5 * go(t, 2.42, 2.8), 0, "diamond_sword");
						run(a, x, t < 1 ? 0.8 : 0);
						hit(a, t, 1.25);
						hit(a, t, 2.28);
						b.shield = t < 1.42;
						b.hurt = red(t, 2.42);
						s.body(a);
						s.body(b);
						s.burst(0.8, 1.2, 0.3, line(t, 1.4, 1.9), 0xFFB58A54);
					}, null, 500, "AXE", "HIT", "SWORD"),
			new Lesson("stunslam", 0, 3, "Stun slam", "For the mace: in one single fall you first break the shield with the axe and then smash with the mace at once. The higher you fall, the stronger the smash.", 4,
					keys(SLOT + 2, 0.7, 0.85, HIT, 1.72, 1.82, SLOT + 3, 1.86, 1.94, HIT, 1.98, 2.1),
					List.of(at(0, "Fall from above, for example after a wind charge. The shield is up."), at(0.7, "Take the axe in your hand in the air."), at(1.7, "Just above the player: hit with the axe, the shield breaks."), at(1.86, "Press the number of the mace IMMEDIATELY ..."), at(1.98, "... and hit again before you touch the ground.")),
					(s, t) -> {
						double y = t < 2.05 ? Math.max(0.9, 7 - 1.45 * t * t) : 0.9 + hop(t, 2.05, 1.1, 1.4) - 0.9 * line(t, 2.7, 3.15);
						duel(s, -0.5, y, 0.9);
						Body a = me(-0.5, y, t < 0.75 ? "diamond_sword" : t < 1.88 ? "diamond_axe" : "mace"), b = foe(0.9, 0, null);
						a.pitch = t < 2.2 ? 38 : 10;
						hit(a, t, 1.66);
						hit(a, t, 1.96);
						b.shield = t < 1.76;
						b.pitch = t < 2 ? -35 : 0;
						b.hurt = t < 2.08 ? 0 : (float) Math.max(0, 1 - (t - 2.08) / 1.2);
						s.body(a);
						s.body(b);
						s.burst(0.7, 1.5, 0.3, line(t, 1.74, 2.1), 0xFFB58A54);
						double k = line(t, 2.08, 2.9);
						if (k > 0 && k < 1) {
							for (int i = 0; i < 26; i++) {
								double w = i * Math.PI / 13;
								s.dot(0.9 + Math.cos(w) * (0.5 + 2.4 * k), 0.15 + Math.sin(k * Math.PI) * 0.5, Math.sin(w) * (0.5 + 2.4 * k), 0.16 * (1 - k * 0.6), 0xFFC9C2B4);
							}
						}
					}, "mace", 250, "AXE", "HIT", "MACE", "HIT"),
			new Lesson("spearswap", 0, 2, "Spear swap", "A jab with a Lunge spear throws you forward. Switch back right after it and you arrive with your sword ready.", 3.6,
					keys(SLOT + 4, 0.8, 0.9, HIT, 1.0, 1.12, SLOT + 1, 1.18, 1.28, W, 1.0, 2.0, HIT, 1.95, 2.1),
					List.of(at(0, "Keep your distance. Your spear needs the enchantment Lunge."), at(0.8, "Press the number of the spear."), at(1.0, "Jab once: you shoot forward."), at(1.18, "Switch back to the sword at once."), at(1.95, "Hit as soon as you are there. Every lunge costs hunger.")),
					(s, t) -> {
						double x = -5 + 4.3 * (1 - Math.pow(1 - line(t, 1.05, 2), 2.2));
						duel(s, x, 0, 0.9);
						String spear = SkillStage.has("iron_spear") ? "iron_spear" : "trident";
						Body a = me(x, hop(t, 1.05, 0.7, 0.35), t > 0.84 && t < 1.22 ? spear : "diamond_sword"), b = foe(0.9 + 0.7 * go(t, 2.05, 2.5), 0, "diamond_sword");
						run(a, x, t > 1.05 && t < 2 ? 0.9 : 0);
						if (t > 0.98 && t < 1.2) {
							a.rArm = -88;
							a.thrust = true;
						}
						hit(a, t, 1.92);
						b.hurt = red(t, 2.05);
						s.body(a);
						s.body(b);
						for (int i = 0; i < 6 && t > 1.1 && t < 2; i++) {
							s.dot(x - 0.5 - i * 0.35, 0.9 + (i % 3 - 1) * 0.35, 0.1, 0.07, 0xA0FFFFFF);
						}
					}, "iron_spear", 300, "SPEAR", "HIT", "NOSPEAR"),
			new Lesson("totem", 0, 2, "New totem in time", "With a second totem in your hotbar you are safe again at once after the first one is gone.", 3.2,
					keys(SLOT + 5, 1.35, 1.5, SWAP, 1.62, 1.77, SLOT + 1, 1.95, 2.1),
					List.of(at(0, "Put a spare totem into your hotbar, always on the same number."), at(1.0, "Your totem saves you and is used up."), at(1.35, "Press the number of the spare totem."), at(1.62, "Swap it into the other hand."), at(1.95, "Back to your weapon.")),
					(s, t) -> {
						duel(s, -0.4, 0, 1.5);
						Body a = me(-0.4, 0, t > 1.4 && t < 1.68 ? "totem_of_undying" : t >= 1.68 && t < 2 ? null : "diamond_sword"), b = foe(1.5, 0, "diamond_sword");
						a.off = t < 1 || t > 1.68 ? "totem_of_undying" : null;
						hit(b, t, 0.85);
						a.hurt = red(t, 0.98);
						s.body(a);
						s.body(b);
						s.burst(-0.4, 1.3, 0.2, line(t, 1, 1.9), 0xFF7BE36B);
						s.burst(-0.4, 1.6, 0.1, line(t, 1.05, 1.8), 0xFFFFD84A);
						if (t > 1 && t < 1.5) {
							s.item("totem_of_undying", -0.4, 2.5 + (t - 1) * 0.6, 0.2, (float) (0.9 * Math.sin((t - 1) * 2 * Math.PI)), (float) t * 500);
						}
					}, null, 600, "TOTEM", "OFFHAND", "WEAPON"),
			new Lesson("windmace", 0, 3, "Wind charge and mace", "Throw a wind charge at your own feet while you jump. It throws you up and the mace does a lot of damage on the way down.", 4.6,
					keys(SLOT + 6, 0.3, 0.45, JUMP, 0.8, 0.95, USE, 0.84, 1.0, SLOT + 3, 1.6, 1.75, HIT, 3.0, 3.15),
					List.of(at(0, "Take the wind charges and look straight down."), at(0.8, "Jump and throw at the same moment."), at(1.6, "Switch to the mace in the air."), at(3.0, "Hit shortly before you land. If you hit, you take no fall damage.")),
					(s, t) -> {
						double k = (t - 0.95) / 2.2, y = t < 0.95 ? hop(t, 0.82, 0.3, 0.25) : k < 1 ? Math.max(0, 24 * k * (1 - k) * 0.95) : hop(t, 3.15, 0.7, 0.7);
						double x = -2.4 + 1.9 * line(t, 1, 3.1);
						duel(s, x, y, 0.9);
						Body a = me(x, y, t < 1.68 ? t > 0.9 ? null : "wind_charge" : "mace"), b = foe(0.9, 0, "diamond_sword");
						a.pitch = t < 1.3 ? 70 : t > 2 && t < 3.2 ? 40 : 0;
						hit(a, t, 0.8);
						hit(a, t, 2.98);
						b.hurt = t < 3.12 ? 0 : (float) Math.max(0, 1 - (t - 3.12) / 1.2);
						s.body(a);
						s.body(b);
						s.burst(-2.4, 0.3, 0, line(t, 0.93, 1.6), 0xFFE9F4FF);
						s.burst(0.9, 0.5, 0.2, line(t, 3.12, 3.9), 0xFFC9C2B4);
					}, "wind_charge", 350, "JUMP", "USE", "MACE", "FALLHIT"),
			new Lesson("strafe", 0, 2, "Strafe around", "Do not run in a straight line. Walk sideways around the other player, so that you are hard to hit.", 4,
					keys(W, 0, 4, A, 0, 1.9, D, 2, 3.95, HIT, 0.9, 1.05, HIT, 2.9, 3.05),
					List.of(at(0, "Keep your crosshair on the other player all the time."), at(0.1, "Hold W and A: you run to the left around them."), at(2, "Switch to D without warning and go back.")),
					(s, t) -> {
						s.view(0, 4.4, 5.4, 0, 0.7, 0);
						s.ground(-6, 7, -5, 4);
						double w = (t < 2 ? go(t, 0, 2) : 1 - go(t, 2, 4)) * 2.6 + 0.3, x = Math.cos(w) * 2.1, z = Math.sin(w) * 1.9;
						Body a = new Body(x, 0, z, (float) Math.toDegrees(Math.atan2(x, -z))), b = new Body(0, 0, 0, (float) Math.toDegrees(Math.atan2(-x * 0.9 + 0.4, z)));
						a.item = b.item = "diamond_sword";
						b.look = 1;
						run(a, w * 2, 0.9);
						hit(a, t, 0.88);
						hit(a, t, 2.88);
						hit(b, t, 1.5);
						b.hurt = Math.max(red(t, 1), red(t, 3));
						s.body(a);
						s.body(b);
					}, null, 900, "A+", "D+", "A+", "D+"),
			new Lesson("rod", 0, 2, "Rod combo", "Hit the other player with the fishing rod first. They are pushed for a moment, and your sword hit comes right after it.", 3.4,
					keys(SLOT + 9, 0.4, 0.55, USE, 0.9, 1.05, SLOT + 1, 1.35, 1.5, W, 1.2, 2.2, HIT, 2.0, 2.15),
					List.of(at(0, "Keep a distance of about five blocks."), at(0.4, "Switch to the fishing rod."), at(0.9, "Right click: the hook pushes the other player."), at(1.35, "Back to the sword at once and run in."), at(2.0, "Hit while they are still off balance.")),
					(s, t) -> {
						double x = -3.4 + 3.0 * line(t, 1.2, 2.1), bx = 1.6 + 0.35 * go(t, 1.25, 1.5) + 0.9 * go(t, 2.1, 2.6);
						duel(s, x, 0, bx);
						Body a = me(x, 0, t < 0.45 ? "diamond_sword" : t < 1.4 ? t > 0.95 && SkillStage.has("fishing_rod_cast") ? "fishing_rod_cast" : "fishing_rod" : "diamond_sword"), b = foe(bx, hop(t, 2.1, 0.5, 0.4), "diamond_sword");
						run(a, x, t > 1.2 && t < 2.1 ? 1 : 0);
						hit(a, t, 0.86);
						hit(a, t, 1.96);
						b.hurt = Math.max(red(t, 1.25) * 0.7f, red(t, 2.1));
						s.body(a);
						s.body(b);
						double k = line(t, 0.95, 1.25);
						if (k > 0 && t < 1.4) {
							double hx = x + 0.7 + (bx - 0.3 - x - 0.7) * k, hy = 1.9 - 0.7 * k + 0.5 * Math.sin(k * Math.PI);
							s.line(x + 0.7, 1.75, 0.25, hx, hy, 0.15, 0.15 * k, 0xFF202024);
							s.dot(hx, hy, 0.15, 0.14, 0xFFE0483C);
						}
					}, null, 600, "ROD", "USE", "SWORD", "HIT"),
			new Lesson("crystal", 0, 3, "End crystal", "The fastest big damage: obsidian, crystal on top, hit it. Step back a little, the explosion also hurts you.", 3.8,
					keys(SLOT + 11, 0.4, 0.52, USE, 0.75, 0.87, SLOT + 10, 1.1, 1.22, USE, 1.45, 1.57, HIT, 1.8, 1.92, S, 1.6, 2.5),
					List.of(at(0, "Look at the ground next to the other player."), at(0.4, "Obsidian: place it."), at(1.1, "Switch to the crystal and right click on the obsidian."), at(1.8, "Hit the crystal at once: it explodes."), at(2.1, "Keep your distance and have a totem in your other hand.")),
					(s, t) -> {
						double x = -2.9 - 0.9 * go(t, 1.6, 2.3), bx = 1.5 + 2.2 * go(t, 1.9, 2.5);
						duel(s, x, 0, 1.9);
						Body a = me(x, 0, t < 0.45 ? "diamond_sword" : t < 1.15 ? t > 0.8 ? null : "obsidian" : "end_crystal"), b = foe(bx, hop(t, 1.9, 0.7, 1.5), "diamond_sword");
						a.off = "totem_of_undying";
						a.pitch = t < 2.2 ? 24 : 0;
						hit(a, t, 0.72);
						hit(a, t, 1.42);
						hit(a, t, 1.78);
						run(a, x, t > 1.6 && t < 2.3 ? 0.6 : 0);
						b.hurt = t < 1.9 ? 0 : (float) Math.max(0, 1 - (t - 1.9) / 1.1);
						if (t > 0.8) {
							s.block(-0.5, 0, -0.5, "obsidian");
						}
						s.body(a);
						s.body(b);
						if (t > 1.48 && t < 1.88) {
							s.item("end_crystal", 0, 1.75 + 0.1 * Math.sin(t * 9), 0, 1.3f, (float) t * 260);
						}
						double k = line(t, 1.88, 2.8);
						s.burst(0, 1.5, 0, k, 0xFFFFFFFF);
						s.burst(0.1, 1.4, 0.2, line(t, 1.92, 2.7), 0xFFFFB45A);
						for (int i = 0; i < 22 && k > 0 && k < 1; i++) {
							double w = i * 2.399, d = 0.4 + 2.3 * Math.sqrt(k);
							s.dot(Math.cos(w) * d, 1.5 + Math.sin(i * 1.7) * d * 0.7, Math.sin(w) * d * 0.6, 0.42 * (1 - k), i % 3 == 0 ? 0xFFE8E8EC : i % 3 == 1 ? 0xFFB9B9C2 : 0xFFFF9A4A);
						}
					}, null, 900, "OBSIDIAN", "USE", "CRYSTAL", "USE", "HIT"),
			new Lesson("shieldhit", 0, 2, "Shield and hit", "Hold your shield up while they swing and hit right after it. They cannot knock you back.", 3.4,
					keys(USE, 0.7, 1.45, HIT, 1.6, 1.75, USE, 2.1, 2.9),
					List.of(at(0, "Stand close and watch the other player's arm."), at(0.7, "Right click: shield up before the hit."), at(1.2, "Their hit bounces off."), at(1.5, "Shield down and hit back at once."), at(2.1, "Shield up again.")),
					(s, t) -> {
						duel(s, -0.9, 0, 1.1);
						Body a = me(-0.9, 0, "diamond_sword"), b = foe(1.1 + 0.7 * go(t, 1.72, 2.1), hop(t, 1.72, 0.45, 0.35), "diamond_sword");
						a.shield = t > 0.75 && t < 1.5 || t > 2.15 && t < 2.95;
						hit(b, t, 1.08);
						hit(a, t, 1.57);
						b.hurt = red(t, 1.72);
						s.body(a);
						s.body(b);
						s.burst(-0.2, 1.2, 0.3, line(t, 1.2, 1.6), 0xFFB9BDC6);
					}, null, 1200, "USE", "HIT", "USE"),

			new Lesson("four", 1, 1, "4-block jump", "The widest normal jump: four blocks of air. You need a run-up and have to jump at the very last moment.", 3,
					keys(W, 0, 2.3, SPRINT, 0, 0.3, JUMP, 1.12, 1.3),
					List.of(at(0, "Sprint straight towards the edge, at least two blocks of run-up."), at(1.1, "Jump only when your feet are right at the edge."), at(1.3, "Keep holding W until you land.")),
					(s, t) -> {
						double x = t < 1.15 ? -4.6 + 3.9 * t / 1.15 : t < 1.95 ? -0.7 + 4.75 * (t - 1.15) / 0.8 : 4.05 + 0.8 * go(t, 1.95, 2.4);
						s.view(1.6, 3.4, 8.8, 1.6, 0.7, 0);
						for (int i = -5; i < 0; i++) {
							s.block(i, -1, -0.5, "stone");
						}
						s.block(4 - 0.02, -1, -0.5, "smooth_stone");
						s.block(5, -1, -0.5, "smooth_stone");
						s.block(6, -1, -0.5, "smooth_stone");
						Body a = me(x, hop(t, 1.15, 0.8, 1.25), null);
						run(a, x, t > 2.3 ? 0.1 : 1);
						s.body(a);
					}, null, 0, "SPRINTJUMP", "FAR"),
			new Lesson("strafe45", 1, 2, "45 degree jump", "Turn 45 degrees in the jump and hold a side key too. You fly a little further than with W alone.", 3.2,
					keys(W, 0, 2.3, SPRINT, 0, 0.3, JUMP, 1.12, 1.3, A, 1.16, 2.1),
					List.of(at(0, "Sprint straight towards the edge."), at(1.1, "Jump at the edge ..."), at(1.16, "... press A at the same time and turn 45 degrees to the right."), at(1.7, "Hold W and A until you land.")),
					(s, t) -> {
						double x = t < 1.15 ? -4.6 + 3.9 * t / 1.15 : t < 1.95 ? -0.7 + 4.9 * (t - 1.15) / 0.8 : 4.2 + 0.5 * go(t, 1.95, 2.4), turn = go(t, 1.12, 1.32) - go(t, 2.2, 2.6);
						s.view(0.2, 5.4, 7.6, 1.5, 0.6, 0);
						for (int i = -5; i < 0; i++) {
							s.block(i, -1, -0.5, "stone");
						}
						for (int i = 4; i < 7; i++) {
							s.block(i, -1, -0.5, "smooth_stone");
						}
						Body a = me(x, hop(t, 1.15, 0.8, 1.25), null);
						a.yaw = (float) (-90 + 45 * turn);
						run(a, x, t > 2.3 ? 0.1 : 1);
						s.body(a);
					}, null, 160, "SPRINTJUMP", "A+"),
			new Lesson("neo", 1, 3, "Neo jump", "Jump around a wall without touching it: out to the side, past it, and back in.", 3.4,
					keys(W, 0, 2.2, SPRINT, 0, 0.3, JUMP, 0.85, 1.0, A, 0.85, 1.3, D, 1.35, 1.9),
					List.of(at(0, "Stand at the corner of the wall and sprint along it."), at(0.85, "Jump and steer outwards right away."), at(1.35, "In the middle of the jump: turn back in and steer behind the wall."), at(1.9, "Land behind it.")),
					(s, t) -> {
						s.view(-1.6, 5.2, 7.2, 0.3, 0.9, 0.2);
						for (int i = -4; i < 4; i++) {
							if (i != 0 && i != 1) {
								s.block(i, -1, -0.5, "stone");
							}
						}
						for (int y = -1; y < 3; y++) {
							s.block(0, y, -0.5, "oak_planks");
						}
						double k = line(t, 0.88, 1.75), x = t < 0.88 ? -3.5 + 2.9 * t / 0.88 : -0.6 + 3.1 * k + 0.4 * go(t, 1.75, 2.2), z = Math.sin(k * Math.PI) * 1.25;
						Body a = me(x, hop(t, 0.88, 0.87, 1.25), null);
						a.z = z;
						a.yaw = (float) (-90 + 34 * (k > 0 && k < 1 ? Math.cos(k * Math.PI) : 0));
						run(a, x, t > 2.2 ? 0 : 1);
						s.body(a);
					}, null, 700, "JUMP", "A+", "D+"),
			new Lesson("headhit", 1, 2, "Head hitter", "Below a low ceiling you get much faster: keep sprinting and jumping, your head bumps the ceiling and you land sooner.", 3,
					keys(W, 0, 3, SPRINT, 0, 0.3, JUMP, 0.3, 2.8),
					List.of(at(0, "Sprint into the tunnel, it is two blocks high."), at(0.3, "Hold the jump key and keep W pressed.")),
					(s, t) -> {
						double x = -5 + 3.6 * t;
						s.view(x - 0.6, 2.2, 5.2, x + 0.4, 1, 0);
						for (int i = -7; i < 8; i++) {
							s.block(i, -1, -0.5, "stone");
							if (i > -4) {
								s.block(i, 2.05, -0.5, "oak_planks");
							}
						}
						Body a = me(x, t < 0.3 ? 0 : Math.abs(Math.sin((t - 0.3) * 9)) * 0.17, null);
						run(a, x * 0.8, 1);
						s.body(a);
					}, null, 1400, "SPRINTJUMP", "JUMP", "JUMP"),
			new Lesson("mlg", 1, 2, "Water bucket clutch", "Falling from high up? A water bucket on the ground below you saves you from all fall damage.", 3.6,
					keys(SLOT + 7, 0.3, 0.45, USE, 1.66, 1.78, USE, 2.3, 2.42),
					List.of(at(0, "Take the water bucket and look straight down."), at(1.55, "About three blocks above the ground: right click."), at(2.3, "Right click again and take the water back.")),
					(s, t) -> {
						double y = Math.max(0, 8 - 2.58 * t * t);
						duel(s, -0.6, y, 0.6);
						boolean water = t > 1.7 && t < 2.36;
						if (water) {
							s.water(-0.5, 0.35, -0.5);
							s.water(-1.5, 0.2, -0.5);
							s.water(0.5, 0.2, -0.5);
							s.water(-0.5, 0.2, 0.5);
							s.water(-0.5, 0.2, -1.5);
						}
						Body a = me(0, y, water ? "bucket" : "water_bucket");
						a.pitch = t < 2.5 ? 75 : 0;
						a.rArm = -55;
						a.step = y > 0 ? 0.35f : 0;
						a.walk = (float) t * 9;
						s.body(a);
						s.burst(0, 0.5, 0, line(t, 1.76, 2.3), 0xFF7FA8FF);
					}, null, 1200, "WATER", "FALLUSE", "USE"),
			new Lesson("pearl", 1, 2, "Ender pearl escape", "Falling off or losing? A pearl brings you away at once. Aim a little above the spot where you want to land.", 3.6,
					keys(SLOT + 12, 0.55, 0.7, USE, 0.95, 1.1, SLOT + 1, 1.35, 1.5),
					List.of(at(0, "You are off the edge. Do not panic."), at(0.55, "Press the number of your pearls."), at(0.95, "Look up at the island and throw."), at(1.35, "Back to your weapon while the pearl flies."), at(2.0, "You are on top again. It costs you two and a half hearts.")),
					(s, t) -> {
						s.view(1.6, 3.0, 8.6, 0.6, 0.3, 0);
						for (int i = -5; i < 0; i++) {
							s.block(i, -1, -0.5, "stone");
							s.block(i, -2, -0.5, "dirt");
							s.block(i, -3, -0.5, "dirt");
						}
						boolean back = t > 2.05;
						double fall = Math.max(0, t - 0.1), x = back ? -2.2 : 0.9 + 0.5 * line(t, 0, 1.2), y = back ? 0 : 1.1 - 0.55 * fall * fall * 1.3;
						Body a = me(x, y, t < 0.6 ? "diamond_sword" : t < 0.98 ? "ender_pearl" : t < 1.4 ? null : "diamond_sword");
						a.yaw = back ? -90 : 90;
						a.pitch = back ? 0 : (float) (-38 * go(t, 0.6, 0.9));
						a.hurt = red(t, 2.05);
						hit(a, t, 0.92);
						s.body(a);
						double k = line(t, 0.98, 2.0);
						if (k > 0 && k < 1) {
							double ox = 1.3, oy = 1.7;
							s.item("ender_pearl", ox + (-2.2 - ox) * k, oy + (0.1 - oy) * k + 6.4 * k * (1 - k), 0.1, 0.5f, (float) t * 400);
						}
						s.burst(-2.2, 0.9, 0, line(t, 2.05, 2.8), 0xFFB04CFF);
						s.burst(1.4, -1.2, 0, line(t, 2.05, 2.6), 0xFF7A3CE0);
					}, null, 600, "PEARL", "USE", "WEAPON"),
			new Lesson("bunny", 1, 1, "Bunny hop", "The fastest way to run: sprint and jump again the moment you land. Short hops over flat ground keep your speed.", 3.2,
					keys(W, 0, 3.2, SPRINT, 0, 0.3, JUMP, 0.5, 0.65, JUMP, 1.15, 1.3, JUMP, 1.8, 1.95, JUMP, 2.45, 2.6),
					List.of(at(0, "Sprint straight ahead."), at(0.5, "Jump."), at(1.15, "Jump again in the moment you touch the ground. Keep W pressed the whole time.")),
					(s, t) -> {
						double x = -5 + 3.1 * t;
						s.view(x - 0.4, 2.4, 5.8, x + 0.4, 0.9, 0);
						s.ground(-10, 12, -5, 4);
						double y = 0;
						for (int i = 0; i < 4; i++) {
							y = Math.max(y, hop(t, 0.5 + i * 0.65, 0.63, 1.2));
						}
						Body a = me(x, y, null);
						run(a, x, 1);
						s.body(a);
						for (int i = 0; i < 3; i++) {
							double k = line(t, 1.13 + i * 0.65, 1.5 + i * 0.65);
							for (int j = 0; j < 5 && k > 0 && k < 1; j++) {
								s.dot(-5 + 3.1 * (1.13 + i * 0.65) - k * 0.5 + j * 0.12, 0.06 + k * 0.2, -0.25 + j * 0.12, 0.11 * (1 - k), 0xFFD8D2C4);
							}
						}
					}, null, 2000, "SPRINTJUMP", "JUMP", "JUMP", "JUMP"),

			new Lesson("speed", 2, 1, "Speed bridge", "Bridging without falling: sneak only for the moment in which you stand at the edge.", 4,
					keys(S, 0, 4, SNEAK, 0.25, 0.75, USE, 0.5, 0.62, SNEAK, 1.25, 1.75, USE, 1.5, 1.62, SNEAK, 2.25, 2.75, USE, 2.5, 2.62, SNEAK, 3.25, 3.75, USE, 3.5, 3.62),
					List.of(at(0, "Look back and down at the edge of your block and walk backwards."), at(0.25, "Sneak shortly before the edge ..."), at(0.5, "... place the next block ..."), at(0.75, "... and let go of sneak at once. Repeat.")),
					(s, t) -> {
						double x = -2.1 + t;
						s.view(x * 0.7 - 1.4, 2.7, 4.9, x * 0.7 + 0.1, 0.55, 0);
						for (int i = -6; i < -1; i++) {
							s.block(i, -1, -0.5, "white_wool");
						}
						for (int i = 0; i < 4; i++) {
							if (t > i + 0.55) {
								s.block(-1 + i, -1, -0.5, "white_wool");
							}
						}
						Body a = new Body(x + 0.35, 0, 0, 90);
						a.item = "white_wool";
						double k = t % 1;
						a.sneak = k > 0.25 && k < 0.75;
						a.pitch = 62;
						a.rArm = k > 0.48 && k < 0.7 ? -75 : -40;
						run(a, x * 0.6, 0.5);
						s.body(a);
					}, null, 700, "SNEAK+", "USE", "SNEAK-"),
			new Lesson("tower", 2, 1, "Tower up", "The fastest way up: jump and put a block under yourself each time.", 3.6,
					keys(JUMP, 0.1, 3.4, USE, 0.5, 0.65, USE, 1.35, 1.5, USE, 2.2, 2.35, USE, 3.05, 3.2),
					List.of(at(0, "Look straight down and hold the jump key."), at(0.45, "Right click at the highest point of each jump.")),
					(s, t) -> {
						int n = (int) (t / 0.85);
						double k = t - n * 0.85, y = n + Math.max(hop(k, 0.08, 0.72, 1.25), k > 0.5 ? 1 : 0);
						s.view(-0.8, 2.4 + y * 0.8, 5.6, 0, 0.8 + y * 0.8, 0);
						s.ground(-6, 7, -4, 3);
						for (int i = 0; i < n + (k > 0.5 ? 1 : 0); i++) {
							s.block(-0.5, i, -0.5, "white_wool");
						}
						Body a = me(0, y, "white_wool");
						a.pitch = 82;
						a.rArm = k > 0.42 && k < 0.66 ? -80 : -45;
						s.body(a);
					}, null, 500, "JUMP", "USE", "JUMP", "USE"),
			new Lesson("stairs", 2, 2, "Build upwards", "Get up to a higher player: jump forward and place a block below you each time, like stairs.", 3.8,
					keys(S, 0, 3.8, JUMP, 0.35, 0.5, USE, 0.72, 0.84, JUMP, 1.3, 1.45, USE, 1.67, 1.79, JUMP, 2.25, 2.4, USE, 2.62, 2.74),
					List.of(at(0, "Look back and down at the edge of your block and walk backwards."), at(0.35, "Jump ..."), at(0.72, "... and place the next block at the highest point."), at(1.3, "Repeat it. You get up one block with every jump.")),
					(s, t) -> {
						int n = (int) Math.max(0, Math.min(3, Math.floor((t - 0.3) / 0.95) + (t < 0.3 ? 0 : 0)));
						double k = t < 0.3 ? 0 : (t - 0.3) - n * 0.95, x = -2 + Math.min(3, n + line(k, 0.05, 0.6)), y = Math.min(3, n) + (n < 3 ? Math.max(hop(k, 0.05, 0.66, 1.3), k > 0.5 ? 1 : 0) : 0);
						s.view(-1.6 + t * 0.35, 2.9 + t * 0.35, 6.6, -0.4 + t * 0.2, 1.1 + t * 0.45, 0);
						s.ground(-7, 8, -5, 3);
						for (int i = 0; i < 3; i++) {
							if (t > 0.3 + i * 0.95 + 0.45) {
								s.block(-1.5 + i, i, -0.5, "white_wool");
							}
						}
						Body a = new Body(x, y, 0, 90);
						a.item = "white_wool";
						a.pitch = 64;
						a.rArm = k > 0.38 && k < 0.64 && n < 3 ? -78 : -42;
						run(a, x, 0.4);
						s.body(a);
					}, null, 1700, "JUMP", "USE", "JUMP", "USE"),
			new Lesson("wall", 2, 1, "Quick cover", "Someone shoots at you? Three fast blocks in front of you stop the arrows.", 3.4,
					keys(SLOT + 8, 0.5, 0.65, USE, 0.9, 1.0, USE, 1.2, 1.3, USE, 1.5, 1.6),
					List.of(at(0, "You see someone with a bow."), at(0.5, "Switch to your blocks."), at(0.9, "Place one block on the ground right in front of you."), at(1.2, "Move the crosshair up and place two more on top.")),
					(s, t) -> {
						duel(s, -2.6, 0, 3.4);
						Body a = me(-2.6, 0, t < 0.55 ? "diamond_sword" : "white_wool"), b = foe(3.4, 0, "bow");
						a.pitch = (float) (48 * go(t, 0.5, 0.85) - 30 * go(t, 1.05, 1.5) - 18 * go(t, 1.9, 2.3));
						b.rArm = b.lArm = -88;
						for (int i = 0; i < 3; i++) {
							if (t > 0.95 + i * 0.3) {
								s.block(-1.6, i, -0.5, "white_wool");
							}
							if (t > 0.88 + i * 0.3 && t < 1.06 + i * 0.3) {
								a.rArm = -78;
							}
						}
						s.body(a);
						s.body(b);
						double k = line(t, 2.1, 2.5);
						if (k > 0) {
							s.item("arrow", 3 - 3.55 * k, 1.45 - 0.1 * k, 0, 0.8f, 0);
						}
						s.burst(-0.5, 1.35, 0.2, line(t, 2.48, 2.9), 0xFFE8E8EC);
					}, null, 700, "USE", "USE", "USE"),
			new Lesson("clutch", 2, 3, "Block clutch", "You were hit off the edge? Turn around in the air and place blocks at the wall you fell from.", 3.4,
					keys(SLOT + 8, 0.75, 0.88, USE, 1.05, 1.15, S, 0.9, 2.2, USE, 1.25, 1.35),
					List.of(at(0, "You get hit and fly off the edge."), at(0.7, "Turn to the wall right away and switch to your blocks."), at(1.05, "Click quickly at the side of the last block."), at(1.4, "Land on it and walk back up.")),
					(s, t) -> {
						s.view(1.2, 2.4, 8.2, 0.6, 0.1, 0);
						for (int i = -5; i < 0; i++) {
							s.block(i, -1, -0.5, "stone");
							s.block(i, -2, -0.5, "dirt");
							s.block(i, -3, -0.5, "dirt");
						}
						if (t > 1.1) {
							s.block(0, -3, -0.5, "white_wool");
						}
						if (t > 1.3) {
							s.block(1, -3, -0.5, "white_wool");
						}
						double k = line(t, 0.4, 1.5), x = -0.7 + 2.0 * (1 - (1 - k) * (1 - k)) - 0.5 * go(t, 1.9, 2.5), y = t < 0.4 ? 0 : Math.max(-2, 1.3 * k * 1.6 - 5.2 * k * k);
						Body a = me(x, y, t < 0.8 ? "diamond_sword" : "white_wool"), b = new Body(-2.3, 0, 0, -90);
						b.look = 1;
						b.item = "diamond_sword";
						a.yaw = (float) (90 - 0 * go(t, 0.6, 0.9));
						a.pitch = (float) (55 * go(t, 0.6, 0.9));
						a.hurt = red(t, 0.38);
						a.rArm = t > 1.02 && t < 1.4 ? -78 : Float.NaN;
						hit(b, t, 0.25);
						s.body(a);
						s.body(b);
					}, null, 0, "BLOCKS", "FALLUSE"));

	static Lesson byId(String id) {
		return ALL.stream().filter(l -> l.id.equals(id)).findFirst().orElse(null);
	}
}
