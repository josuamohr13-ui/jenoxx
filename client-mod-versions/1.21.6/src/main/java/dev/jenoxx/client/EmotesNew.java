package dev.jenoxx.client;

import java.util.List;

/** Emotes mit Requisiten: Bank fuer fuenf, Amboss, Lagerfeuer, Zaubertrick ... (Requisiten: {@link EmoteProps}). */
final class EmotesNew {
	private static final float PI = (float) Math.PI;
	/** Amboss: Aufschlag, Wegspringen (Ticks). */
	static final float ANVIL_HIT = 24, ANVIL_POP = 96;
	/** Zaubertrick: Knall, Hase wieder weg. */
	static final float MAGIC_POOF = 46, MAGIC_HIDE = 104;
	/** Basketball: eine Runde aus Dribbeln, Fingerdrehen und Hochwerfen. */
	static final float BALL_LOOP = 170, BALL_SPIN = 84, BALL_THROW = 134;
	/** Angeln: eine Runde; ab BITE zappelt es, ab PULL fliegt der Fisch. */
	static final float FISH_LOOP = 170, FISH_BITE = 104, FISH_PULL = 122;

	private EmotesNew() {}

	static final List<Emotes.Emote> LIST = List.of(
			new Emotes.Emote("bench", "Park Bench", 0, EmotesNew::seated),
			new Emotes.Emote("anvil", "Anvil Drop", 124, EmotesNew::anvil),
			new Emotes.Emote("campfire", "Campfire", 0, EmotesNew::campfire),
			new Emotes.Emote("magic", "Magic Trick", 128, EmotesNew::magic),
			new Emotes.Emote("light_blade", "Light Blade", 0, EmotesNew::blade),
			new Emotes.Emote("basketball", "Basketball", 0, EmotesNew::basketball),
			new Emotes.Emote("tornado", "Tornado", 104, EmotesNew::tornado),
			new Emotes.Emote("throne", "Throne", 0, EmotesNew::throne),
			new Emotes.Emote("juggle", "Juggle", 0, EmotesNew::juggle),
			new Emotes.Emote("fishing", "Fishing", 0, EmotesNew::fishing),
			new Emotes.Emote("book", "Read a Book", 0, EmotesNew::book),
			new Emotes.Emote("worm", "The Worm", 0, EmotesNew::worm));

	static float s(double x) {
		return (float) Math.sin(x);
	}

	static float in01(float x) {
		return Math.max(0, Math.min(1, x));
	}

	/** 0..1 weich zwischen a und b. */
	static float ramp(float t, float a, float b) {
		float x = in01((t - a) / (b - a));
		return x * x * x * (x * (x * 6 - 15) + 10);
	}

	/** 0..1..0 zwischen a und b. */
	static float bell(float t, float a, float b) {
		return t <= a || t >= b ? 0 : s(PI * (t - a) / (b - a));
	}

	/** Sitzen auf der Bank: Haende auf den Knien, Beine baumeln, umschauen. */
	static void seated(Emotes.Parts p, float t) {
		p.rightLeg().xRot = -1.42f + 0.10f * s(t * 0.13);
		p.leftLeg().xRot = -1.42f - 0.10f * s(t * 0.13);
		p.rightLeg().yRot = 0.1f;
		p.leftLeg().yRot = -0.1f;
		p.rightArm().xRot = -0.72f;
		p.leftArm().xRot = -0.72f;
		p.rightArm().zRot = -0.06f;
		p.leftArm().zRot = 0.06f;
		p.body().xRot = -0.07f + 0.02f * s(t * 0.09);
		p.head().xRot = 0.05f + 0.05f * s(t * 0.05);
		p.head().zRot = 0.05f * s(t * 0.043);
		p.root()[2] = -2.6f + 5f * bell(t, 0, 9);
	}

	/** Stauchung durch den Amboss: {Hoehe, Breite}. */
	static float[] squash(float t) {
		if (t < ANVIL_HIT || t > ANVIL_POP + 26) {
			return new float[]{1, 1};
		}
		float x = t - ANVIL_HIT, h;
		if (t < ANVIL_POP) {
			h = x < 1.6f ? 1 - 0.7f * (x / 1.6f) : 0.38f - 0.08f * (float) Math.exp(-(x - 1.6f) * 0.22f) * (float) Math.cos((x - 1.6f) * 0.95f);
			h += 0.02f * s(t * 0.4) * in01((x - 8) / 8f) + 0.03f * s(t * 2.6) * ramp(t, ANVIL_POP - 14, ANVIL_POP - 2); // zittert vor dem Wegspringen
		} else {
			float y = t - ANVIL_POP;
			h = 1 - 0.62f * (float) Math.exp(-y * 0.26f) * (float) Math.cos(y * 0.62f);
		}
		return new float[]{h, Math.min(1.7f, (float) Math.pow(1 / Math.max(0.2f, h), 0.62))};
	}

	private static void anvil(Emotes.Parts p, float t) {
		// ahnungslos, hoert etwas, schaut hoch, erschrickt
		float up = ramp(t, 9, 15) * (1 - ramp(t, 23, 25)), fear = ramp(t, 15, 21) * (1 - ramp(t, 24, 26));
		p.head().yRot = 0.4f * s(t * 0.3) * (1 - ramp(t, 7, 11));
		p.head().xRot = -0.85f * up;
		p.rightArm().zRot = 2.3f * fear;
		p.leftArm().zRot = -2.3f * fear;
		p.rightArm().xRot = -0.5f * fear;
		p.leftArm().xRot = -0.5f * fear;
		p.root()[2] = -0.8f * fear;
		if (t > ANVIL_HIT && t < ANVIL_POP) {
			// platt: watschelt benommen herum, der Amboss wackelt mit
			float k = ramp(t, ANVIL_HIT + 8, ANVIL_HIT + 18) * (1 - ramp(t, ANVIL_POP - 8, ANVIL_POP));
			float step = t * 0.42f;
			p.rightLeg().xRot = 0.6f * s(step) * k;
			p.leftLeg().xRot = -0.6f * s(step) * k;
			p.root()[1] = 0.12f * s(step) * k;
			p.root()[3] = 0.9f * s(t * 0.07) * k;
			p.rightArm().zRot = 0.75f + 0.3f * s(step * 2) * k;
			p.leftArm().zRot = -0.75f + 0.3f * s(step * 2) * k;
			p.head().zRot = 0.12f * s(t * 0.21) * k;
		} else if (t >= ANVIL_POP) {
			float j = bell(t, ANVIL_POP, ANVIL_POP + 13);
			p.root()[2] = 7 * j;
			p.rightArm().zRot = 2.5f * j;
			p.leftArm().zRot = -2.5f * j;
			// schuettelt sich und reibt sich den Kopf
			float rub = ramp(t, ANVIL_POP + 12, ANVIL_POP + 18);
			p.head().yRot = 0.5f * s(t * 1.1) * bell(t, ANVIL_POP + 10, ANVIL_POP + 22);
			p.rightArm().xRot = -2.7f * rub;
			p.rightArm().zRot += -0.25f * rub + 0.08f * s(t * 0.8) * rub;
			p.head().xRot = 0.2f * rub;
		}
	}

	private static void campfire(Emotes.Parts p, float t) {
		p.rightLeg().xRot = -1.45f;
		p.leftLeg().xRot = -1.45f;
		p.rightLeg().yRot = 0.35f;
		p.leftLeg().yRot = -0.35f;
		float turn = (t % 220) > 150 ? bell(t % 220, 150, 220) : 0; // schaut den Marshmallow an und pustet
		p.rightArm().xRot = -1.12f - 0.42f * turn + 0.05f * s(t * 0.11);
		p.rightArm().yRot = -0.22f - 0.25f * turn;
		p.leftArm().xRot = -1.05f + 0.1f * s(t * 0.09);
		p.leftArm().yRot = 0.35f;
		p.body().xRot = 0.12f + 0.02f * s(t * 0.08);
		p.head().xRot = 0.22f - 0.12f * turn + 0.03f * s(t * 0.06);
		p.head().yRot = 0.16f * s(t * 0.03) * (1 - turn) - 0.12f * turn;
		p.root()[2] = -10f;
	}

	private static void magic(Emotes.Parts p, float t) {
		float show = ramp(t, 0, 12) * (1 - ramp(t, 116, 126));
		// links der Zylinder, rechts der Stab: dreimal tippen
		p.leftArm().xRot = -0.86f * show;
		p.leftArm().yRot = 0.42f * show;
		float tap = t > 14 && t < MAGIC_POOF ? Math.max(0, s((t - 14) * 0.6)) : 0;
		float flourish = bell(t, MAGIC_POOF - 6, MAGIC_POOF + 16);
		p.rightArm().xRot = (-1.55f + 0.55f * tap) * show - 0.9f * flourish;
		p.rightArm().yRot = -0.55f * show + 0.5f * flourish;
		float proud = ramp(t, MAGIC_POOF + 10, MAGIC_POOF + 22) * (1 - ramp(t, MAGIC_HIDE, MAGIC_HIDE + 10));
		p.rightArm().xRot += 0.9f * proud;
		p.rightArm().zRot = 1.35f * proud;
		p.head().xRot = 0.3f * show - 0.28f * proud - 0.3f * bell(t, MAGIC_POOF, MAGIC_POOF + 12);
		p.head().yRot = 0.2f * show;
		p.head().zRot = 0.1f * s(t * 0.16) * proud;
		p.root()[2] = 0.7f * Math.abs(s(t * 0.24)) * proud;
	}

	private static void blade(Emotes.Parts p, float t) {
		float x = t % 120;
		float spin = ramp(x, 0, 8) * (1 - ramp(x, 58, 66)), slash = bell(x, 64, 84), pose = ramp(x, 82, 92) * (1 - ramp(x, 112, 120));
		p.rightLeg().xRot = -0.25f - 0.2f * pose;
		p.leftLeg().xRot = 0.3f + 0.15f * pose;
		p.rightLeg().zRot = 0.1f;
		p.leftLeg().zRot = -0.1f;
		p.rightArm().xRot = -1.45f + 0.18f * s(x * 0.3) * spin - 1.35f * ramp(x, 62, 70) * (1 - ramp(x, 72, 78)) + 0.5f * bell(x, 74, 92);
		p.rightArm().yRot = -0.15f + 0.4f * s(x * 0.15) * spin;
		p.leftArm().xRot = 0.5f * spin - 1.35f * pose;
		p.leftArm().zRot = -0.5f * spin;
		p.leftArm().yRot = 0.35f * pose;
		p.body().yRot = 0.22f * s(x * 0.15) * spin - 0.5f * slash + 0.4f * pose;
		p.body().xRot = 0.08f + 0.1f * slash;
		p.head().yRot = -0.15f * s(x * 0.15) * spin - 0.3f * pose;
		p.root()[2] = 1.2f * bell(x, 62, 76);
		p.root()[3] = 0.35f * slash;
	}

	/** Hoehe des Balls beim Dribbeln: 1 = in der Hand, 0 = am Boden. */
	static float dribble(float t) {
		float x = (t * 0.085f) % 1f;
		float y = 2 * x - 1;
		return y * y; // faellt und steigt wie unter Schwerkraft
	}

	private static void basketball(Emotes.Parts p, float t) {
		float x = t % BALL_LOOP;
		float drib = ramp(x, 0, 6) * (1 - ramp(x, BALL_SPIN - 8, BALL_SPIN));
		float spin = ramp(x, BALL_SPIN - 4, BALL_SPIN + 6) * (1 - ramp(x, BALL_THROW - 4, BALL_THROW + 3));
		float jump = bell(x, BALL_THROW + 2, BALL_THROW + 20);
		float h = dribble(x);
		p.body().xRot = 0.32f * drib;
		p.rightLeg().xRot = -0.35f * drib - 0.5f * jump;
		p.leftLeg().xRot = 0.25f * drib + 0.5f * jump;
		p.rightArm().xRot = (-0.75f - 0.35f * h) * drib - 2.95f * spin - 2.7f * jump;
		p.rightArm().zRot = 0.12f * drib;
		p.leftArm().xRot = -0.45f * drib - 0.2f * spin - 2.4f * jump;
		p.leftArm().zRot = -0.45f * drib - 0.4f * spin;
		p.head().xRot = -0.18f * drib - 0.45f * spin - 0.4f * jump;
		p.head().yRot = 0.3f * s(x * 0.12) * drib - 0.25f * spin;
		p.root()[2] = -0.8f * drib + 0.8f * Math.abs(s(x * 0.27)) * drib + 11 * jump;
	}

	private static void tornado(Emotes.Parts p, float t) {
		float k = ramp(t, 4, 34) * (1 - ramp(t, 72, 86));
		// dreht immer schneller, hebt ab, landet schwindelig
		double turn = t < 34 ? (t * t) * 0.0105 : t < 72 ? 34 * 34 * 0.0105 + (t - 34) * 0.72 : 34 * 34 * 0.0105 + 38 * 0.72 + (1 - Math.exp(-(t - 72) * 0.09)) * 8;
		p.root()[3] = (float) turn;
		p.root()[2] = 10 * k;
		p.rightArm().zRot = 1.75f * k;
		p.leftArm().zRot = -1.75f * k;
		p.rightLeg().zRot = 0.1f * k;
		p.leftLeg().zRot = -0.1f * k;
		p.leftLeg().xRot = 0.25f * k;
		float dizzy = ramp(t, 80, 88);
		p.root()[1] = 0.16f * s(t * 0.4) * dizzy;
		p.head().zRot = 0.3f * s(t * 0.45) * dizzy;
		p.head().xRot = 0.15f * dizzy;
		p.rightArm().zRot += 0.5f * dizzy;
		p.leftArm().zRot -= 0.5f * dizzy;
	}

	private static void throne(Emotes.Parts p, float t) {
		seated(p, t);
		p.root()[2] = 0.4f + 6f * bell(t, 0, 10);
		p.rightLeg().xRot = -1.5f;
		p.leftLeg().xRot = -1.42f;
		p.leftLeg().yRot = 0.32f; // Beine uebereinander
		p.rightArm().xRot = -0.85f;
		p.rightArm().zRot = 0.32f;
		p.rightArm().yRot = 0.1f;
		// winkt gnaedig, sonst liegt die Hand auf der Lehne
		float wave = bell(t % 190, 110, 170);
		p.leftArm().xRot = -0.85f - 1.3f * wave;
		p.leftArm().zRot = -0.32f - 0.25f * wave + 0.2f * s(t * 0.4) * wave;
		p.body().xRot = -0.1f;
		p.head().xRot = -0.12f;
		p.head().yRot = 0.22f * s(t * 0.03) - 0.25f * wave;
	}

	/** Tempo beim Jonglieren (Umlaeufe je Tick). */
	static final float JUGGLE = 0.034f;

	private static void juggle(Emotes.Parts p, float t) {
		float a = t * JUGGLE * 3 * PI; // jede Hand wirft abwechselnd
		p.rightArm().xRot = -1.05f - 0.34f * Math.max(0, s(a));
		p.leftArm().xRot = -1.05f - 0.34f * Math.max(0, -s(a));
		p.rightArm().yRot = -0.05f;
		p.leftArm().yRot = 0.05f;
		p.head().xRot = -0.25f + 0.05f * s(a * 2);
		p.head().yRot = 0.1f * s(a);
		p.body().yRot = 0.05f * s(a);
		p.root()[2] = 0.5f * Math.abs(s(a));
	}

	private static void fishing(Emotes.Parts p, float t) {
		float x = t % FISH_LOOP;
		float cast = bell(x, 0, 20), bite = bell(x, FISH_BITE, FISH_PULL + 2), pull = ramp(x, FISH_PULL, FISH_PULL + 5) * (1 - ramp(x, FISH_LOOP - 18, FISH_LOOP - 4));
		p.rightArm().xRot = -0.95f - 1.5f * cast + 0.12f * s(x * 1.9) * bite - 1.0f * pull;
		p.leftArm().xRot = -0.9f - 1.3f * cast + 0.12f * s(x * 1.9) * bite - 0.9f * pull;
		p.rightArm().yRot = -0.3f;
		p.leftArm().yRot = 0.55f;
		p.body().xRot = 0.05f + 0.16f * bite - 0.28f * pull;
		p.head().xRot = 0.25f - 0.5f * pull;
		p.head().zRot = 0.05f * s(x * 0.05);
		p.rightLeg().xRot = -0.2f * (bite + pull);
		p.leftLeg().xRot = 0.25f * (bite + pull);
		p.root()[0] = -0.06f * pull;
	}

	private static void book(Emotes.Parts p, float t) {
		float page = bell(t % 70, 48, 68);
		p.leftArm().xRot = -0.98f;
		p.leftArm().yRot = 0.38f;
		p.rightArm().xRot = -0.98f - 0.18f * page;
		p.rightArm().yRot = -0.38f - 0.3f * page;
		p.head().xRot = 0.48f + 0.05f * s(t * 0.02);
		p.head().yRot = 0.1f - 0.2f * ((t * 0.045f) % 1f); // liest Zeile fuer Zeile
		p.body().xRot = 0.03f * s(t * 0.07);
		p.rightLeg().xRot = -0.05f;
		p.leftLeg().xRot = 0.05f;
	}

	private static void worm(Emotes.Parts p, float t) {
		// Welle laeuft von den Haenden bis zu den Fuessen durch den liegenden Koerper
		float w = t * 0.36f, down = ramp(t, 0, 9);
		p.root()[0] = down * (1.42f + 0.17f * s(w));
		p.root()[4] = 12;
		p.root()[2] = down * (-7.4f + 1.9f * s(w + 0.8));
		p.root()[6] = down * -2.4f * s(w - 0.4);
		p.head().xRot = down * (-0.95f - 0.25f * s(w + 1.6));
		p.rightLeg().xRot = down * (0.1f + 0.5f * s(w - 1.7));
		p.leftLeg().xRot = p.rightLeg().xRot;
		p.rightArm().xRot = down * (-2.35f - 0.45f * s(w + 0.9));
		p.leftArm().xRot = p.rightArm().xRot;
		p.rightArm().zRot = 0.3f * down;
		p.leftArm().zRot = -0.3f * down;
	}
}
