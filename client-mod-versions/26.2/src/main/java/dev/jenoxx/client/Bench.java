package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;


/**
 * Parkbank fuer bis zu fuenf JenoXx-Spieler. Wer das Emote spielt, sitzt in der Mitte ("bench_12" = Bank schaut
 * nach 120 Grad); andere in der Naehe druecken G und setzen sich auf einen freien Platz ("seat_1" bis "seat_4").
 * Die Bank gibt es nur fuer JenoXx-Spieler; auf dem Server bleibt jeder dort stehen, wo er war.
 */
public final class Bench {
	/** Abstand der Plaetze in Modell-Pixeln und Reihenfolge, in der sie besetzt werden. */
	static final float STEP = 13;
	private static final int[] PLACE = {0, 1, -1, 2, -2};
	private static final double RANGE = 4.5;
	/** Modell-Pixel je Block. */
	private static final double PX = 16 / 0.9375;
	private static int resend;

	private Bench() {}

	static boolean isBench(String id) {
		return id.startsWith("bench");
	}

	static boolean isSeat(String id) {
		return id.startsWith("seat_");
	}

	private static int number(String id) {
		int i = id.lastIndexOf('_');
		try {
			return i < 0 ? 0 : Integer.parseInt(id.substring(i + 1));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** Emote zu "bench_12" bzw. "seat_2" (null, wenn es keins davon ist). */
	static Emotes.Emote find(String id) {
		if (id.matches("bench_([0-9]|[12][0-9]|3[0-5])")) {
			return new Emotes.Emote(id, "Park Bench", 0, EmotesNew::seated);
		}
		if (id.matches("seat_[1-4]")) {
			return new Emotes.Emote(id, "Park Bench", 0, EmotesNew::seated);
		}
		return null;
	}

	/** Emote-ID fuer eine neue Bank in Blickrichtung des Spielers. */
	static String start(Player p) {
		return "bench_" + Math.floorMod(Math.round(p.getYRot() / 10f), 36);
	}

	private static String emoteOf(Player p) {
		Emotes.View v = Emotes.view(p.getId());
		return v == null ? "" : v.id();
	}

	/** Bank, zu der ein Spieler gehoert bzw. an die er sich setzen koennte: der naechste Gastgeber. */
	private static Player host(Player of) {
		Player best = null;
		double d = RANGE * RANGE * 1.6;
		for (Player p : Minecraft.getInstance().level.players()) {
			if (p != of && isBench(emoteOf(p)) && p.distanceToSqr(of) < d) {
				d = p.distanceToSqr(of);
				best = p;
			}
		}
		return best;
	}

	/** Freier Platz (1..4) oder 0; ich selbst zaehle nicht. */
	private static int free(Player host, Player me) {
		boolean[] used = new boolean[5];
		for (Player p : Minecraft.getInstance().level.players()) {
			String e = emoteOf(p);
			if (p != me && p != host && isSeat(e) && host(p) == host) {
				used[Math.max(0, Math.min(4, number(e)))] = true;
			}
		}
		for (int i = 1; i < 5; i++) {
			if (!used[i]) {
				return i;
			}
		}
		return 0;
	}

	/** Bank in der Naehe mit einem freien Platz (null, wenn keine da ist oder man schon sitzt). */
	private static Player offer() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.player.isSpectator() || mc.player.isPassenger()) {
			return null;
		}
		Emotes.Emote cur = Emotes.current();
		if (cur != null && (isBench(cur.id()) || isSeat(cur.id()))) {
			return null;
		}
		Player h = host(mc.player);
		return h != null && h.distanceToSqr(mc.player) < RANGE * RANGE && free(h, mc.player) > 0 ? h : null;
	}

	/** Taste (Standard: G). Steht keine Bank da, passiert nichts. */
	public static void key() {
		Player h = offer();
		if (h != null) {
			Emotes.playDirect("seat_" + free(h, Minecraft.getInstance().player));
		}
	}

	/** Wird die Taste gerade fuer eine Bank gebraucht? Dann schaltet sie nicht zusaetzlich ein Modul um (G = Fullbright). */
	public static boolean wants(ClientModule m) {
		return m.key != null && m.key.equals(Settings.CO_BENCH_KEY.getKey()) && offer() != null;
	}

	/** Hinweis ueber der Schnellleiste. */
	public static void hint(GuiGraphicsExtractor g, Minecraft mc) {
		if (mc.gui.screen() != null || mc.gui.hud.isHidden()) {
			return;
		}
		Player h = offer();
		if (h == null) {
			return;
		}
		var f = mc.font;
		String key = Settings.CO_BENCH_KEY.isKeyBound() ? Settings.CO_BENCH_KEY.display() : "?";
		String text = "Sit down next to " + h.getName().getString();
		int kw = Math.max(16, Ui.width(f, key, Ui.BOLD) + 10), w = kw + Ui.width(f, text) + 20, x = (g.guiWidth() - w) / 2, y = g.guiHeight() - 84;
		Ui.box(g, x, y, w, 22, 11, Look.dark() ? 0xB0141417 : 0xD8FFFFFF, Ui.LINE);
		Ui.fill(g, x + 3, y + 3, kw, 16, 8, Ui.BLUE);
		Ui.text(g, f, key, Ui.BOLD, x + 3 + (kw - Ui.width(f, key, Ui.BOLD)) / 2, y + 7, Ui.ON_ACCENT);
		Ui.text(g, f, text, x + kw + 10, y + 7, Ui.TEXT);
	}

	/** Jeden Tick: alle Sitzenden zur Bank ausrichten, eigene Plaetze pflegen. */
	static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		for (Player p : mc.level.players()) {
			String e = emoteOf(p);
			Player h = isBench(e) ? p : isSeat(e) ? host(p) : null;
			if (h != null) {
				float yaw = number(emoteOf(h)) * 10f;
				p.yBodyRot = yaw;
				p.yBodyRotO = yaw;
			}
		}
		Emotes.Emote cur = Emotes.current();
		if (cur == null || !isBench(cur.id()) && !isSeat(cur.id())) {
			resend = 0;
			return;
		}
		if (isSeat(cur.id())) {
			Player h = host(mc.player);
			if (h == null) {
				Emotes.stop(); // Bank ist weg
				return;
			}
			// zwei auf demselben Platz (gleichzeitig gedrueckt): wer im Alphabet spaeter kommt, rueckt weiter
			for (Player p : mc.level.players()) {
				if (p != mc.player && emoteOf(p).equals(cur.id()) && host(p) == h
						&& p.getName().getString().compareToIgnoreCase(mc.player.getName().getString()) < 0) {
					int next = free(h, mc.player);
					if (next > 0) {
						Emotes.playDirect("seat_" + next);
					} else {
						Emotes.stop();
					}
					return;
				}
			}
		}
		// ab und zu wiederholen: wer spaeter dazukommt, sieht die Bank auch
		if (++resend >= 80) {
			resend = 0;
			FriendClient.sendEmote(cur.id());
		}
	}

	/** Verschiebt einen Gast auf seinen Platz: root[5] = zur Seite, [6] = nach hinten, [2] = hoeher. */
	static void place(int entityId, String id, float[] root) {
		if (!isSeat(id)) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || !(mc.level.getEntity(entityId) instanceof Player p)) {
			return;
		}
		Player h = host(p);
		if (h == null) {
			return;
		}
		double yaw = Math.toRadians(number(emoteOf(h)) * 10);
		double dx = h.getX() - p.getX(), dy = h.getY() - p.getY(), dz = h.getZ() - p.getZ();
		double rx = -Math.cos(yaw), rz = -Math.sin(yaw), fx = -Math.sin(yaw), fz = Math.cos(yaw);
		root[5] += (float) (-(dx * rx + dz * rz) * PX) + PLACE[number(id)] * STEP;
		root[6] += (float) (-(dx * fx + dz * fz) * PX);
		root[2] += (float) (dy * PX);
	}

	/** Kopf folgt auf der Bank dem Blick (man will ja die anderen anschauen). */
	static void look(int entityId, String id, net.minecraft.client.model.geom.ModelPart head) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || !isBench(id) && !isSeat(id) || EmotePreview.isPreview(entityId) || !(mc.level.getEntity(entityId) instanceof Player p)) {
			return;
		}
		float d = ((p.getYHeadRot() - p.yBodyRot) % 360 + 540) % 360 - 180;
		head.yRot = (float) Math.toRadians(Math.max(-75, Math.min(75, d)));
		head.xRot = (float) Math.toRadians(Math.max(-50, Math.min(50, p.getXRot())));
	}

	/** Die Bank selbst (Modell-Raum des Gastgebers). small = Menue-Vorschau, nur ein Platz. */
	static void draw(PoseStack pose, Cosmetics.Sink sink, float t, float w, int light, boolean small) {
		float grow = EmotesNew.in01(t / 7f), k = grow * w * (1 + 0.22f * EmotesNew.bell(t, 3, 12));
		float px = 1 / 16f, half = small ? 9.5f : STEP * 2.5f + 1;
		pose.pushPose();
		pose.translate(0, 24 * px, 0);
		pose.scale(0.4f + 0.6f * k, k, 0.4f + 0.6f * k);
		pose.translate(0, -24 * px, 0);
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		int wood = 0xFF9A6538, woodD = 0xFF7F5029, woodL = 0xFFB37A47, iron = 0xFF23252B, ironL = 0xFF3B3E48;
		// Sitzflaeche und Lehne aus Latten
		for (int i = 0; i < 4; i++) {
			float z = -8.6f + i * 2.9f;
			m.add(-half, 16.6f, z, half, 17.7f, z + 2.5f, i % 2 == 0 ? wood : woodL);
		}
		for (int i = 0; i < 4; i++) {
			float y = 6.2f + i * 2.5f, z = 3.6f - (y - 6.2f) * 0.12f;
			m.add(-half, y, z, half, y + 2f, z + 0.9f, i % 2 == 0 ? woodD : wood);
		}
		// Gestelle aus Gusseisen: aussen und (bei der grossen Bank) zwei in der Mitte
		int frames = small ? 2 : 4;
		for (int i = 0; i < frames; i++) {
			float x = -half + 1.6f + i * (2 * half - 3.2f) / (frames - 1);
			m.add(x - 0.6f, 17.6f, -7.6f, x + 0.6f, 24, -6.4f, iron);
			m.add(x - 0.6f, 17.6f, 1.8f, x + 0.6f, 24, 3f, iron);
			m.add(x - 0.9f, 23.4f, -8.4f, x + 0.9f, 24, -5.8f, ironL);
			m.add(x - 0.9f, 23.4f, 1.2f, x + 0.9f, 24, 3.8f, ironL);
			m.add(x - 0.55f, 17.5f, -8.2f, x + 0.55f, 18.4f, 3.2f, iron);
			m.add(x - 0.55f, 5.4f, 3.9f, x + 0.55f, 18, 4.9f, iron);
			if (i == 0 || i == frames - 1) { // Armlehnen
				m.add(x - 0.7f, 11.6f, -7.8f, x + 0.7f, 12.6f, 4.4f, woodD);
				m.add(x - 0.5f, 12.6f, -7.4f, x + 0.5f, 17, -6.4f, iron);
			}
		}
		if (!small) {
			// Laterne daneben: warmes Licht, das leicht flackert
			float lx = half + 7;
			m.add(lx - 1.6f, 22.8f, 1.2f, lx + 1.6f, 24, 4.4f, iron);
			m.add(lx - 0.6f, -10, 2.2f, lx + 0.6f, 23, 3.4f, iron);
			m.add(lx - 1.1f, 17.6f, 1.7f, lx + 1.1f, 18.4f, 3.9f, ironL);
			m.add(lx - 2.2f, -10.8f, 0.6f, lx + 2.2f, -10, 5f, iron);
			m.add(lx - 2.5f, -17.4f, 0.3f, lx + 2.5f, -16.4f, 5.3f, iron);
			m.add(lx - 1.3f, -18.4f, 1.5f, lx + 1.3f, -17.4f, 4.1f, ironL);
			float fl = 0.88f + 0.08f * EmotesNew.s(t * 0.9) + 0.04f * EmotesNew.s(t * 2.3);
			m.glow(lx - 1.7f, -16.4f, 1.1f, lx + 1.7f, -10.8f, 4.5f, Cosmetics.mix(0xFFE8A23C, 0xFFFFE9B0, fl));
		}
		m.submit(sink, pose);
		pose.popPose();
	}
}
