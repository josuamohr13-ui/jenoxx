package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * Detaillierte Cosmetics (Rücken, neue Hüte, Schulter-Haustiere): viele kleine Teile mit Verlaeufen, Pixel-Art-Modelle
 * (Schwert) mit dunklen Kanten, leuchtende Details und eigene Animationen. Koordinaten in Modell-Pixeln:
 * Koerper x -4..4 (rechte Seite des Spielers = -x), y 0 (Hals) .. 12 (Huefte) nach unten, z -2 (vorne) .. 2 (hinten);
 * Kopf x -4..4, y -8..0, z -4..4.
 */
final class CosmeticsPlus {
	private static final float PX = 1f / 16f;
	private static final int FB = Cosmetics.FULL_BRIGHT;

	private CosmeticsPlus() {}

	// ================= Ruecken =================

	static void back(String id, PoseStack pose, Cosmetics.Sink sink, float t, float walk, int light) {
		// beim Laufen leicht mitschwingen
		pose.translate(0, 0, 0.35f * PX);
		pose.mulPose(Axis.XP.rotationDegrees(walk * 4 * (float) Math.sin(t * 0.66f)));
		switch (id) {
			case "explorer_pack" -> backpack(pose, sink, t, light);
			case "katana" -> katana(pose, sink, t, light);
			case "rune_blade" -> runeBlade(pose, sink, t, light);
			case "jetpack" -> jetpack(pose, sink, t, walk, light);
			case "guitar" -> guitar(pose, sink, t, light);
			default -> { }
		}
	}

	private static void backpack(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		int leather = 0xFF8A5A2E, dark = 0xFF5E3A1C, seam = 0xFF3E2612, gold = 0xFFE2B341, canvas = 0xFF4F6E43, canvasD = 0xFF3B5532;
		// Tasche mit abgerundeten Kanten (zwei versetzte Quader)
		m.add(-3.6f, 1.6f, 2.3f, 3.6f, 10.2f, 5.6f, leather);
		m.add(-3.2f, 1.2f, 2.5f, 3.2f, 10.6f, 5.4f, leather);
		// Naht rundherum
		m.add(-3.65f, 9.6f, 2.35f, 3.65f, 9.9f, 5.65f, seam);
		// Deckel mit Lasche
		m.add(-3.75f, 1.0f, 2.6f, 3.75f, 2.0f, 5.75f, dark);
		m.add(-3.4f, 1.9f, 5.55f, 3.4f, 5.8f, 6.0f, dark);
		m.add(-3.2f, 5.6f, 5.6f, 3.2f, 6.1f, 6.05f, seam);
		// Riemen und Schnallen auf dem Deckel
		for (int s = -1; s <= 1; s += 2) {
			m.add(s * 1.8f - 0.45f, 1.0f, 5.95f, s * 1.8f + 0.45f, 8.2f, 6.15f, seam);
			m.add(s * 1.8f - 0.75f, 5.1f, 6.05f, s * 1.8f + 0.75f, 6.2f, 6.35f, gold);
			m.add(s * 1.8f - 0.35f, 5.35f, 6.3f, s * 1.8f + 0.35f, 5.95f, 6.4f, 0xFF7A5A1A);
		}
		// Vordertasche unten
		m.add(-2.6f, 6.6f, 5.5f, 2.6f, 9.6f, 6.4f, dark);
		m.add(-2.6f, 6.6f, 6.35f, 2.6f, 7.0f, 6.5f, seam);
		m.add(-0.5f, 7.0f, 6.4f, 0.5f, 7.6f, 6.55f, gold);
		// Seitentaschen + Trinkflasche
		m.add(-4.6f, 5.2f, 3.0f, -3.5f, 9.4f, 5.0f, dark);
		m.add(3.5f, 4.4f, 3.1f, 4.9f, 9.4f, 4.7f, 0xFF7FB6D9);
		m.add(3.6f, 3.6f, 3.3f, 4.8f, 4.5f, 4.5f, 0xFF2E3F4C);
		m.add(3.45f, 6.0f, 3.0f, 5.0f, 6.6f, 4.8f, seam);
		// Schlafsack oben (gerollt, Streifen)
		for (int i = 0; i < 9; i++) {
			float x = -4.5f + i;
			int c = i == 1 || i == 7 ? 0xFF2A2A2A : (i % 2 == 0 ? canvas : canvasD);
			m.add(x, -0.4f, 3.0f, x + 1, 1.2f, 5.2f, c);
			m.add(x, -0.1f, 2.7f, x + 1, 0.9f, 5.5f, c);
		}
		m.add(-4.7f, -0.1f, 3.3f, -4.4f, 0.9f, 4.9f, 0xFF6F8E62);
		m.add(4.4f, -0.1f, 3.3f, 4.7f, 0.9f, 4.9f, 0xFF6F8E62);
		// Schultergurte nach vorn
		for (int s = -1; s <= 1; s += 2) {
			m.add(s * 2.3f - 0.55f, -0.35f, -2.35f, s * 2.3f + 0.55f, 0.0f, 2.6f, seam);
			m.add(s * 2.3f - 0.55f, 0.0f, -2.4f, s * 2.3f + 0.55f, 8.5f, -2.1f, seam);
			m.add(s * 2.3f - 0.6f, 4.0f, -2.5f, s * 2.3f + 0.6f, 4.7f, -2.3f, gold);
		}
		m.submit(sink, pose);
	}

	private static void katana(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		pose.pushPose();
		pose.translate(0, 6 * PX, 3.0f * PX);
		pose.mulPose(Axis.ZP.rotationDegrees(-38));
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		int lacquer = 0xFF1C1A24, lacquerHi = 0xFF2E2A3C, gold = 0xFFD9AE3F, silk = 0xFF22222C, ray = 0xFFE8E2D2;
		// Saya (Scheide)
		m.add(-0.55f, -2.0f, -0.45f, 0.55f, 11.5f, 0.45f, lacquer);
		m.add(-0.35f, -2.0f, -0.5f, -0.1f, 11.5f, -0.45f, lacquerHi); // Glanzstreifen
		m.add(-0.65f, 11.0f, -0.55f, 0.65f, 11.9f, 0.55f, gold);      // Kojiri
		m.add(-0.65f, -2.0f, -0.55f, 0.65f, -1.4f, 0.55f, gold);      // Koiguchi
		// Sageo (Kordel) haengt herunter und schwingt
		float sw = (float) Math.sin(t * 0.09f) * 0.4f;
		m.add(0.55f, 0.6f, -0.3f, 0.9f, 1.0f, 0.3f, 0xFFB3262E);
		m.add(0.7f + sw, 1.0f, -0.15f, 0.95f + sw, 4.2f, 0.15f, 0xFFB3262E);
		// Tsuba (Stichblatt)
		m.add(-1.3f, -2.6f, -1.1f, 1.3f, -2.0f, 1.1f, 0xFF2B2B2B);
		m.add(-1.0f, -2.65f, -0.8f, 1.0f, -1.95f, 0.8f, gold);
		// Tsuka (Griff) mit Rautenwicklung
		for (int i = 0; i < 7; i++) {
			float y0 = -2.6f - (i + 1) * 0.85f, y1 = y0 + 0.85f;
			m.add(-0.5f, y0, -0.42f, 0.5f, y1, 0.42f, ray);
			m.add(-0.56f, y0 + 0.1f, -0.48f, 0.56f, y1 - 0.38f, 0.48f, silk);
			m.add(-0.2f, y1 - 0.42f, -0.5f, 0.2f, y1 - 0.12f, 0.5f, i % 2 == 0 ? gold : silk);
		}
		m.add(-0.6f, -9.2f, -0.5f, 0.6f, -8.5f, 0.5f, gold); // Kashira
		m.submit(sink, pose);
		pose.popPose();
	}

	/** Grosses Netherit-Schwert als Pixel-Art mit leuchtenden Runen. */
	private static final String[] BLADE = {
			"     o     ",
			"    obo    ",
			"   olbdo   ",
			"   olbdo   ",
			"   olrdo   ",
			"   olbdo   ",
			"   olbdo   ",
			"   olrdo   ",
			"   olbdo   ",
			"   olbdo   ",
			"   olrdo   ",
			"   olbdo   ",
			"   olbdo   ",
			"   olrdo   ",
			"   olbdo   ",
			"   olbdo   ",
			"   olrdo   ",
			"   olbdo   ",
			"   olbdo   ",
			"   olbdo   ",
			" oGGGGGGGo ",
			"oggggpggggo",
			"   ohHho   ",
			"    hHh    ",
			"    HhH    ",
			"    hHh    ",
			"    HhH    ",
			"    opo    ",
			"     o     ",
	};

	private static void runeBlade(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		pose.pushPose();
		pose.translate(0, 6.5f * PX, 3.0f * PX);
		pose.mulPose(Axis.ZP.rotationDegrees(32));
		float pulse = 0.5f + 0.5f * (float) Math.sin(t * 0.12f);
		int rune = Cosmetics.mix(0xFF8A3CFF, 0xFFE2B8FF, pulse);
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		float px = 0.62f;
		sprite(m, BLADE, "olbdrgGhHp", new int[]{0xFF141114, 0xFF7A7078, 0xFF4C4449, 0xFF332D31, rune, 0xFF2A2427, 0xFF5E5058, 0xFF3A2416, 0xFF6B4528, rune},
				"rp", -BLADE[0].length() * px / 2, -BLADE.length * px / 2, -0.4f, px, 0.8f);
		m.submit(sink, pose);
		pose.popPose();
	}

	private static void jetpack(PoseStack pose, Cosmetics.Sink sink, float t, float walk, int light) {
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		int steel = 0xFFB9C2CC, steelD = 0xFF7D8894, orange = 0xFFF08A24, black = 0xFF23262B;
		// Traegerplatte
		m.add(-3.2f, 1.2f, 2.3f, 3.2f, 9.0f, 3.0f, black);
		for (int s = -1; s <= 1; s += 2) {
			float cx = s * 1.75f;
			// Tank (achteckig angenaehert)
			m.add(cx - 1.4f, 1.0f, 3.0f, cx + 1.4f, 9.6f, 5.8f, steel);
			m.add(cx - 1.0f, 0.6f, 3.4f, cx + 1.0f, 10.0f, 5.4f, steel);
			m.add(cx - 1.45f, 3.0f, 2.95f, cx + 1.45f, 3.6f, 5.85f, orange);
			m.add(cx - 1.45f, 7.2f, 2.95f, cx + 1.45f, 7.8f, 5.85f, orange);
			m.add(cx - 0.6f, 0.0f, 4.0f, cx + 0.6f, 0.7f, 4.8f, steelD); // Ventil
			// Duese
			m.add(cx - 0.9f, 10.0f, 3.5f, cx + 0.9f, 11.0f, 5.3f, steelD);
			m.add(cx - 0.6f, 11.0f, 3.8f, cx + 0.6f, 11.4f, 5.0f, black);
			// Flamme: flackert, beim Laufen laenger
			float len = 1.6f + walk * 3.2f + 0.6f * (float) Math.sin(t * 1.7f + s * 2);
			float flick = 0.5f + 0.5f * (float) Math.sin(t * 2.3f + s);
			m.glow(cx - 0.45f, 11.4f, 4.0f, cx + 0.45f, 11.4f + len * 0.45f, 4.8f, Cosmetics.mix(0xFFFFF4C2, 0xFFFFE070, flick));
			m.glow(cx - 0.6f, 11.4f, 3.85f, cx + 0.6f, 11.4f + len * 0.8f, 4.95f, 0xCCFFA028);
			m.glow(cx - 0.35f, 11.4f + len * 0.6f, 4.1f, cx + 0.35f, 11.4f + len, 4.7f, 0x99FF4A1A);
		}
		// Anzeige in der Mitte
		m.add(-0.6f, 4.0f, 3.0f, 0.6f, 6.4f, 3.6f, black);
		m.glow(-0.4f, 4.3f, 3.55f, 0.4f, 6.1f, 3.65f, Cosmetics.mix(0xFF2BD97A, 0xFFA8FFD0, 0.5f + 0.5f * (float) Math.sin(t * 0.3f)));
		// Gurte
		for (int s = -1; s <= 1; s += 2) {
			m.add(s * 2.3f - 0.5f, -0.3f, -2.35f, s * 2.3f + 0.5f, 0.0f, 2.4f, black);
			m.add(s * 2.3f - 0.5f, 0.0f, -2.4f, s * 2.3f + 0.5f, 7.0f, -2.1f, black);
		}
		m.add(-4.1f, 7.0f, -2.4f, 4.1f, 7.7f, 2.4f, black);
		m.submit(sink, pose);
	}

	private static void guitar(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		pose.pushPose();
		pose.translate(0.5f * PX, 6.5f * PX, 3.2f * PX);
		pose.mulPose(Axis.ZP.rotationDegrees(-30));
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		int top = 0xFFE3A963, side = 0xFF8C4E22, rim = 0xFF3B220F, neck = 0xFF5B3519, fret = 0xFF2B1709, metal = 0xFFDADDE2;
		// Korpus: untere und obere Rundung, Taille
		m.add(-3.4f, 3.2f, -0.9f, 3.4f, 8.6f, 0.9f, side);
		m.add(-2.9f, 2.4f, -0.9f, 2.9f, 9.3f, 0.9f, side);
		m.add(-2.5f, -1.8f, -0.9f, 2.5f, 2.6f, 0.9f, side);
		m.add(-2.1f, -2.4f, -0.9f, 2.1f, -1.6f, 0.9f, side);
		// Decke (Vorderseite = +z vom Ruecken weg)
		m.add(-3.3f, 3.3f, 0.9f, 3.3f, 8.5f, 1.0f, top);
		m.add(-2.8f, 2.5f, 0.9f, 2.8f, 9.2f, 1.0f, top);
		m.add(-2.4f, -1.7f, 0.9f, 2.4f, 2.6f, 1.0f, top);
		m.add(-2.0f, -2.3f, 0.9f, 2.0f, -1.6f, 1.0f, top);
		// Schallloch mit Rosette, Steg, Schlagbrett
		m.add(-1.15f, 0.5f, 1.0f, 1.15f, 2.7f, 1.05f, rim);
		m.add(-0.85f, 0.8f, 1.03f, 0.85f, 2.4f, 1.08f, 0xFF120904);
		m.add(-1.6f, 6.0f, 1.0f, 1.6f, 6.6f, 1.25f, rim);
		m.add(1.2f, 2.6f, 1.0f, 2.3f, 4.6f, 1.06f, 0xFF6E1A1A);
		// Hals mit Buenden und Kopf
		m.add(-0.55f, -11.0f, 0.45f, 0.55f, -1.8f, 1.15f, neck);
		for (int i = 0; i < 8; i++) {
			float y = -2.6f - i * 1.05f;
			m.add(-0.56f, y, 1.12f, 0.56f, y + 0.12f, 1.2f, metal);
		}
		m.add(-0.9f, -14.0f, 0.4f, 0.9f, -11.0f, 1.1f, fret);
		for (int i = 0; i < 3; i++) {
			float y = -13.5f + i * 0.95f;
			m.add(-1.5f, y, 0.6f, -0.9f, y + 0.45f, 0.9f, metal);
			m.add(0.9f, y, 0.6f, 1.5f, y + 0.45f, 0.9f, metal);
		}
		// Saiten
		for (int i = 0; i < 4; i++) {
			float x = -0.33f + i * 0.22f;
			m.add(x - 0.03f, -11.0f, 1.2f, x + 0.03f, 6.2f, 1.27f, 0xFFF2EEDC);
		}
		m.submit(sink, pose);
		pose.popPose();
		// Gurt quer ueber die Brust
		Cosmetics.Mesh strap = new Cosmetics.Mesh(light);
		for (int i = 0; i < 12; i++) {
			float x = -3.8f + i * 0.68f, y = 0.6f + i * 0.85f;
			strap.add(x, y, -2.38f, x + 0.9f, y + 0.95f, -2.12f, 0xFF7A1E1E);
		}
		strap.add(-4.3f, 0.0f, -2.2f, -3.4f, 0.8f, 3.0f, 0xFF7A1E1E);
		strap.submit(sink, pose);
	}

	// ================= Huete =================

	/** Neue Huete (Kopf-Raum). true = gezeichnet. */
	static boolean hat(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		switch (id) {
			case "headphones" -> headphones(pose, sink, t, light);
			case "straw_hat" -> strawHat(pose, sink, t, light);
			case "beanie" -> beanie(pose, sink, t, light);
			case "viking" -> viking(pose, sink, t, light);
			default -> {
				return false;
			}
		}
		return true;
	}

	private static void headphones(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		int body = 0xFF1D1F26, pad = 0xFF2C2F38, metal = 0xFFB8BEC8;
		// Buegel ueber dem Kopf (Halbkreis aus Segmenten)
		for (int i = 0; i <= 12; i++) {
			double a = Math.PI * i / 12;
			float x = (float) -Math.cos(a) * 4.9f, y = -4.6f - (float) Math.sin(a) * 4.6f;
			m.add(x - 0.6f, y - 0.6f, -0.9f, x + 0.6f, y + 0.6f, 0.9f, i == 6 ? metal : body);
		}
		// Polster unter dem Buegel
		m.add(-2.4f, -9.6f, -0.7f, 2.4f, -9.1f, 0.7f, pad);
		// Ohrmuscheln mit Leuchtring im Takt
		float beat = (float) Math.pow(Math.max(0, Math.sin(t * 0.42f)), 6);
		int ring = Cosmetics.mix(0xFF1FB6FF, 0xFFC4F0FF, beat);
		for (int s = -1; s <= 1; s += 2) {
			float x0 = s < 0 ? -5.6f : 4.1f, x1 = x0 + 1.5f;
			m.add(x0, -5.4f, -2.2f, x1, -1.2f, 2.2f, body);
			m.add(s < 0 ? -4.4f : 4.0f, -5.0f, -1.9f, s < 0 ? -4.0f : 4.4f, -1.6f, 1.9f, pad);
			float xo = s < 0 ? x0 - 0.1f : x1, xi = s < 0 ? x0 : x1 + 0.1f;
			m.glow(xo, -4.6f, -1.5f, xi, -2.0f, -1.2f, ring);
			m.glow(xo, -4.6f, 1.2f, xi, -2.0f, 1.5f, ring);
			m.glow(xo, -4.9f, -1.5f, xi, -4.6f, 1.5f, ring);
			m.glow(xo, -2.0f, -1.5f, xi, -1.7f, 1.5f, ring);
			m.add(s < 0 ? x0 - 0.2f : x1 - 0.0f, -3.6f, -0.5f, s < 0 ? x0 : x1 + 0.2f, -3.0f, 0.5f, metal);
		}
		m.submit(sink, pose);
	}

	private static void strawHat(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		int a = 0xFFE6C474, b = 0xFFCFA54E, band = 0xFFC4262E;
		// breite Krempe, geflochten (Ringe im Wechsel)
		for (int r = 0; r < 6; r++) {
			float r0 = 4.6f + r * 0.6f, r1 = r0 + 0.62f;
			for (int k = 0; k < 4; k++) {
				int c = (r + k) % 2 == 0 ? a : b;
				float y0 = -8.3f + r * 0.05f;
				switch (k) {
					case 0 -> m.add(-r1, y0, -r1, r1, y0 + 0.45f, -r0, c);
					case 1 -> m.add(-r1, y0, r0, r1, y0 + 0.45f, r1, c);
					case 2 -> m.add(-r1, y0, -r0, -r0, y0 + 0.45f, r0, c);
					default -> m.add(r0, y0, -r0, r1, y0 + 0.45f, r0, c);
				}
			}
		}
		m.add(-4.6f, -8.3f, -4.6f, 4.6f, -7.85f, 4.6f, b);
		// Krone mit Flechtmuster
		for (int y = 0; y < 5; y++) {
			float y0 = -11.0f + y * 0.55f;
			m.add(-4.3f, y0, -4.3f, 4.3f, y0 + 0.55f, 4.3f, y % 2 == 0 ? a : b);
		}
		m.add(-4.0f, -11.4f, -4.0f, 4.0f, -11.0f, 4.0f, a);
		// rotes Band mit Schleife
		m.add(-4.4f, -8.9f, -4.4f, 4.4f, -8.3f, 4.4f, band);
		m.add(-4.6f, -9.3f, 1.0f, -4.4f, -8.0f, 2.4f, band);
		m.add(-4.7f, -8.4f, 1.9f, -4.5f, -7.0f, 2.3f, band);
		m.submit(sink, pose);
	}

	private static void beanie(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		int c1 = 0xFF2E5FA8, c2 = 0xFF274F8C, white = 0xFFEDEFF3;
		// gerippte Strickmuetze
		for (int i = 0; i < 9; i++) {
			float x = -4.5f + i;
			int c = i % 2 == 0 ? c1 : c2;
			m.add(x, -9.0f, -4.5f, x + 1, -6.2f, -4.2f, c);
			m.add(x, -9.0f, 4.2f, x + 1, -6.2f, 4.5f, c);
			m.add(-4.5f, -9.0f, x, -4.2f, -6.2f, x + 1, c);
			m.add(4.2f, -9.0f, x, 4.5f, -6.2f, x + 1, c);
		}
		m.add(-4.2f, -9.6f, -4.2f, 4.2f, -9.0f, 4.2f, c1);
		m.add(-3.4f, -10.0f, -3.4f, 3.4f, -9.5f, 3.4f, c2);
		// Umschlag mit weissem Streifen
		m.add(-4.75f, -6.4f, -4.75f, 4.75f, -4.6f, 4.75f, c2);
		m.add(-4.8f, -5.8f, -4.8f, 4.8f, -5.3f, 4.8f, white);
		// Bommel wippt
		float bx = Cosmetics.motion.tipZ * 0.045f, bz = -Cosmetics.motion.tipX * 0.045f, b = Math.abs(Cosmetics.motion.tipX) * 0.015f;
		for (int i = 0; i < 7; i++) {
			float dx = (rnd(i) - 0.5f) * 1.6f, dz = (rnd(i + 9) - 0.5f) * 1.6f, dy = (rnd(i + 20) - 0.5f) * 1.2f;
			m.dot(dx + bx, -11.2f + dy + b, dz + bz, 0.9f, i % 2 == 0 ? white : 0xFFDCE0E8, false);
		}
		m.submit(sink, pose);
	}

	private static void viking(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		int iron = 0xFF8A9099, ironD = 0xFF5D636C, rivet = 0xFFC9CED6, horn = 0xFFEDE2C8, hornD = 0xFFB9A57E, leather = 0xFF5A3A22;
		// Kuppel
		m.add(-4.5f, -8.8f, -4.5f, 4.5f, -5.4f, 4.5f, iron);
		m.add(-3.8f, -9.8f, -3.8f, 3.8f, -8.8f, 3.8f, iron);
		m.add(-2.6f, -10.4f, -2.6f, 2.6f, -9.8f, 2.6f, iron);
		// Mittelgrat und Rand
		m.add(-0.4f, -10.6f, -4.6f, 0.4f, -5.4f, 4.6f, ironD);
		m.add(-4.7f, -6.0f, -4.7f, 4.7f, -5.2f, 4.7f, ironD);
		for (int i = 0; i < 8; i++) {
			float x = -3.9f + i * 1.12f;
			m.add(x - 0.2f, -5.85f, -4.85f, x + 0.2f, -5.45f, -4.7f, rivet);
			m.add(x - 0.2f, -5.85f, 4.7f, x + 0.2f, -5.45f, 4.85f, rivet);
		}
		// Nasenschutz
		m.add(-0.5f, -5.4f, -4.85f, 0.5f, -2.6f, -4.55f, ironD);
		m.add(-4.6f, -5.4f, -1.2f, -4.4f, -3.0f, 1.2f, leather);
		m.add(4.4f, -5.4f, -1.2f, 4.6f, -3.0f, 1.2f, leather);
		m.submit(sink, pose);
		// Hoerner: gebogen aus Segmenten, Spitze heller
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 4.4f * PX, -7.4f * PX, 0);
			Cosmetics.Mesh h = new Cosmetics.Mesh(light);
			for (int i = 0; i < 9; i++) {
				pose.mulPose(Axis.ZP.rotationDegrees(-s * (i < 4 ? 8 : 13)));
				float w = 1.05f - i * 0.1f;
				int c = Cosmetics.mix(hornD, horn, i / 8f);
				h.add(i == 0 ? -0.2f * s : 0, -w, -w, 1.25f * s, w, w, c);
				h.submit(sink, pose);
				h = new Cosmetics.Mesh(light);
				pose.translate(1.15f * s * PX, 0, 0);
			}
			pose.popPose();
		}
	}

	// ================= Schulter-Haustiere =================

	/** Sitzt auf der rechten Schulter (Koerper-Raum). true = gezeichnet. */
	static boolean shoulderPet(String id, PoseStack pose, Cosmetics.Sink sink, float t, float walk, int light) {
		if (!id.equals("parrot") && !id.equals("axolotl")) {
			return false;
		}
		pose.pushPose();
		float hop = Math.max(0, (float) Math.sin(t * 0.66f)) * walk * 0.6f;
		pose.translate(-6.0f * PX, (-0.1f - hop) * PX, 0.2f * PX);
		if (id.equals("parrot")) {
			parrot(pose, sink, t, light);
		} else {
			axolotl(pose, sink, t, light);
		}
		pose.popPose();
		return true;
	}

	/** Papagei und Axolotl, wenn sie nicht auf der Schulter sitzen (Platz ist schon gesetzt). */
	static boolean standingPet(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		if (id.equals("parrot")) {
			parrot(pose, sink, t, light);
		} else if (id.equals("axolotl")) {
			axolotl(pose, sink, t, light);
		} else {
			return false;
		}
		return true;
	}

	private static void parrot(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		int red = 0xFFD9302B, redD = 0xFFA3201C, blue = 0xFF2A62D8, yellow = 0xFFF4C430, white = 0xFFF3F1EA, beak = 0xFF2A2A2A;
		boolean blink = (t + 7) % 90 < 3;
		float flap = (t % 160) < 18 ? (float) Math.sin(t * 1.6f) : 0;
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		// Fuesse
		m.add(-0.9f, -0.3f, -0.4f, -0.3f, 0, 0.6f, 0xFF4A4A4A);
		m.add(0.3f, -0.3f, -0.4f, 0.9f, 0, 0.6f, 0xFF4A4A4A);
		// Koerper
		m.add(-1.4f, -4.2f, -1.2f, 1.4f, -0.3f, 1.4f, red);
		m.add(-1.2f, -4.5f, -1.0f, 1.2f, -3.9f, 1.2f, red);
		// Schwanz nach hinten unten
		m.add(-0.6f, -1.2f, 1.2f, 0.6f, 2.6f, 1.9f, blue);
		m.add(-0.4f, 2.6f, 1.4f, 0.4f, 3.4f, 1.8f, yellow);
		m.submit(sink, pose);
		// Fluegel (klappen ab und zu)
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 1.4f * PX, -3.8f * PX, 0);
			pose.mulPose(Axis.ZP.rotationDegrees(s * (8 + 50 * Math.abs(flap))));
			Cosmetics.Mesh w = new Cosmetics.Mesh(light);
			w.add(s < 0 ? -0.5f : 0, 0, -1.0f, s < 0 ? 0 : 0.5f, 3.2f, 1.3f, blue);
			w.add(s < 0 ? -0.55f : 0, 0, -1.05f, s < 0 ? 0 : 0.55f, 1.0f, 1.35f, yellow);
			w.add(s < 0 ? -0.5f : 0, 2.4f, 0.4f, s < 0 ? 0 : 0.5f, 3.4f, 1.3f, redD);
			w.submit(sink, pose);
			pose.popPose();
		}
		// Kopf nickt und schaut sich um
		pose.pushPose();
		pose.translate(0, -4.4f * PX, -0.2f * PX);
		pose.mulPose(Axis.YP.rotationDegrees((float) Math.sin(t * 0.04f) * 35));
		pose.mulPose(Axis.XP.rotationDegrees(Math.max(0, (float) Math.sin(t * 0.3f)) * 10));
		Cosmetics.Mesh h = new Cosmetics.Mesh(light);
		h.add(-1.2f, -2.4f, -1.4f, 1.2f, 0, 1.0f, red);
		h.add(-0.9f, -2.7f, -0.6f, 0.9f, -2.3f, 0.9f, redD);
		h.add(-1.25f, -1.7f, -1.2f, 1.25f, -0.9f, -0.2f, white);
		// Schnabel (gebogen)
		h.add(-0.45f, -1.6f, -2.2f, 0.45f, -0.6f, -1.4f, beak);
		h.add(-0.35f, -0.6f, -2.0f, 0.35f, -0.2f, -1.5f, beak);
		for (int s = -1; s <= 1; s += 2) {
			float x = s * 1.25f;
			h.add(x - 0.15f, -1.6f, -1.0f, x + 0.15f, blink ? -1.35f : -1.0f, -0.4f, 0xFF111111);
		}
		h.submit(sink, pose);
		pose.popPose();
	}

	private static void axolotl(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		int pink = 0xFFF5A6C6, pinkD = 0xFFE07AA6, gill = 0xFFC8457E, eye = 0xFF1A1A1A;
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		// liegt ueber der Schulter: Koerper laeuft von vorn nach hinten
		m.add(-1.3f, -1.6f, -2.6f, 1.3f, 0, 2.2f, pink);
		m.add(-1.1f, -1.7f, -2.0f, 1.1f, -1.5f, 1.8f, pinkD);
		// Beinchen haengen seitlich
		for (int s = -1; s <= 1; s += 2) {
			m.add(s * 1.3f - (s < 0 ? 0.6f : 0), -0.6f, -1.8f, s * 1.3f + (s > 0 ? 0.6f : 0), 1.0f, -1.2f, pinkD);
			m.add(s * 1.3f - (s < 0 ? 0.6f : 0), -0.6f, 1.0f, s * 1.3f + (s > 0 ? 0.6f : 0), 1.0f, 1.6f, pinkD);
		}
		m.submit(sink, pose);
		// Schwanz wedelt
		pose.pushPose();
		pose.translate(0, -0.8f * PX, 2.2f * PX);
		pose.mulPose(Axis.YP.rotationDegrees((float) Math.sin(t * 0.2f) * 25));
		Cosmetics.Mesh tail = new Cosmetics.Mesh(light);
		tail.add(-0.2f, -1.3f, 0, 0.2f, 0.4f, 2.8f, pinkD);
		tail.add(-0.4f, -0.9f, 0, 0.4f, 0.1f, 1.6f, pink);
		tail.submit(sink, pose);
		pose.popPose();
		// Kopf vorn mit Kiemen-Wedeln
		pose.pushPose();
		pose.translate(0, -0.6f * PX, -2.6f * PX);
		pose.mulPose(Axis.XP.rotationDegrees((float) Math.sin(t * 0.07f) * 8));
		Cosmetics.Mesh h = new Cosmetics.Mesh(light);
		h.add(-1.9f, -2.0f, -2.6f, 1.9f, 0.4f, 0, pink);
		h.add(-0.6f, -0.3f, -2.65f, 0.6f, -0.1f, -2.6f, pinkD); // Laecheln
		for (int s = -1; s <= 1; s += 2) {
			h.add(s * 1.2f - 0.3f, -1.4f, -2.65f, s * 1.2f + 0.3f, -0.8f, -2.6f, eye);
			float g = (float) Math.sin(t * 0.3f + s) * 0.25f;
			for (int k = 0; k < 3; k++) {
				float y = -2.0f + k * 0.8f;
				h.add(s < 0 ? -2.9f - g : 1.9f, y - 0.25f, -1.6f, s < 0 ? -1.9f : 2.9f + g, y + 0.25f, -0.9f, gill);
			}
			h.add(-1.3f, -2.7f - g, -1.6f, 1.3f, -2.0f, -0.9f, gill);
		}
		h.submit(sink, pose);
		pose.popPose();
	}

	// ================= Pixel-Art =================

	/**
	 * Pixel-Art als 3D-Modell: jedes Zeichen ein Pixel (Leerzeichen = leer), Farbe aus der Palette. Kanten-Pixel werden
	 * etwas dunkler (wie gezeichnete Umrisse), innere Seiten zwischen Nachbarn werden nicht erzeugt.
	 */
	static void sprite(Cosmetics.Mesh m, String[] rows, String chars, int[] colors, String glow,
					   float x0, float y0, float z0, float px, float depth) {
		for (int r = 0; r < rows.length; r++) {
			String row = rows[r];
			for (int c = 0; c < row.length(); c++) {
				char ch = row.charAt(c);
				int idx = chars.indexOf(ch);
				if (idx < 0) {
					continue;
				}
				boolean up = filled(rows, r - 1, c, chars), down = filled(rows, r + 1, c, chars);
				boolean left = filled(rows, r, c - 1, chars), right = filled(rows, r, c + 1, chars);
				int sides = (1 << 3) | (1 << 5);
				if (!up) {
					sides |= 1;
				}
				if (!down) {
					sides |= 1 << 1;
				}
				if (!left) {
					sides |= 1 << 2;
				}
				if (!right) {
					sides |= 1 << 4;
				}
				int col = colors[idx];
				boolean g = glow.indexOf(ch) >= 0;
				if (!g && (!up || !down || !left || !right)) {
					col = darken(col, 0.82f);
				}
				float x = x0 + c * px, y = y0 + r * px;
				m.box(x, y, z0, x + px, y + px, z0 + depth, col, g, sides);
			}
		}
	}

	private static boolean filled(String[] rows, int r, int c, String chars) {
		return r >= 0 && r < rows.length && c >= 0 && c < rows[r].length() && chars.indexOf(rows[r].charAt(c)) >= 0;
	}

	private static float rnd(int i) {
		int x = i * 374761393 + 668265263;
		x = (x ^ (x >>> 13)) * 1274126177;
		return ((x ^ (x >>> 16)) & 0xFFFF) / 65535f;
	}

	static int darken(int argb, float k) {
		int r = Math.round(((argb >> 16) & 255) * k), g = Math.round(((argb >> 8) & 255) * k), b = Math.round((argb & 255) * k);
		return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
	}
}
