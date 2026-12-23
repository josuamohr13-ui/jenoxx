package dev.jenoxx.client;

import net.minecraft.client.model.geom.ModelPart;

/**
 * Spielt eine Blockbench-Animation (Bedrock-Format, Grad und Pixel) auf dem Spielermodell ab: Keyframes werden wie in
 * Blockbench linear verbunden, nach dem letzten Keyframe geht es weich zum ersten zurueck (Schleife).
 */
final class BlockbenchAnim {
	static final int HEAD = 0, BODY = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5;
	/** Ganzer Koerper: Drehung (x = vor/zurueck kippen, y = drehen, z = seitlich neigen) und Hoehe (y, Pixel nach oben). */
	static final int ROOT = 6;
	private static final float RAD = (float) Math.PI / 180f;

	/** Eine Spur: Zeiten (s) und je drei Werte pro Keyframe. */
	record Track(int part, boolean rotation, float[] times, float[] values) {}

	static Track track(int part, boolean rotation, float[] times, float[] values) {
		return new Track(part, rotation, times, values);
	}

	private final float length;
	private final boolean smooth;
	private final Track[] tracks;

	BlockbenchAnim(float length, Track... tracks) {
		this(length, false, tracks);
	}

	/** smooth = weiche Kurven durch die Keyframes (Catmull-Rom) statt gerader Linien. */
	BlockbenchAnim(float length, boolean smooth, Track... tracks) {
		this.length = length;
		this.smooth = smooth;
		this.tracks = tracks;
	}

	/** Pose zur Zeit t (Ticks) setzen. */
	void apply(Emotes.Parts p, float ticks) {
		float t = (ticks / 20f) % length;
		ModelPart[] parts = {p.head(), p.body(), p.rightArm(), p.leftArm(), p.rightLeg(), p.leftLeg()};
		float[] v = new float[3];
		for (Track tr : tracks) {
			sample(tr, t, v);
			if (tr.part() == ROOT) {
				if (tr.rotation()) {
					p.root()[0] = v[0] * RAD;
					p.root()[3] = (v[1] % 360f) * RAD; // volle Drehung = 0 (kein Zurueckdrehen beim Ausblenden)
					p.root()[1] = v[2] * RAD;
				} else {
					p.root()[2] = v[1];
				}
				continue;
			}
			ModelPart m = parts[tr.part()];
			if (tr.rotation()) {
				// Bedrock -> Java-Modell: gleiche Achsen, Grad -> Bogenmass
				m.xRot = v[0] * RAD;
				m.yRot = v[1] * RAD;
				m.zRot = v[2] * RAD;
			} else {
				// Bedrock: y nach oben, Java-Modell: y nach unten
				m.x += v[0];
				m.y -= v[1];
				m.z += v[2];
			}
		}
	}

	private void sample(Track tr, float t, float[] out) {
		float[] ts = tr.times();
		float[] vs = tr.values();
		int n = ts.length;
		if (t <= ts[0]) {
			set(out, vs, 0);
			return;
		}
		for (int i = 0; i < n - 1; i++) {
			if (t < ts[i + 1]) {
				float k = (t - ts[i]) / (ts[i + 1] - ts[i]);
				if (smooth) {
					catmull(out, vs, Math.max(0, i - 1), i, i + 1, Math.min(n - 1, i + 2), k);
				} else {
					lerp(out, vs, i, i + 1, k);
				}
				return;
			}
		}
		// nach dem letzten Keyframe: bis zum Schleifenende zum ersten zurueck
		float rest = length + ts[0] - ts[n - 1];
		lerp(out, vs, n - 1, 0, rest <= 0.0001f ? 1 : Math.min(1, (t - ts[n - 1]) / rest));
	}

	private static void set(float[] out, float[] vs, int i) {
		out[0] = vs[i * 3];
		out[1] = vs[i * 3 + 1];
		out[2] = vs[i * 3 + 2];
	}

	private static void catmull(float[] out, float[] vs, int a, int b, int c, int d, float k) {
		float k2 = k * k, k3 = k2 * k;
		for (int i = 0; i < 3; i++) {
			float p0 = vs[a * 3 + i], p1 = vs[b * 3 + i], p2 = vs[c * 3 + i], p3 = vs[d * 3 + i];
			out[i] = 0.5f * (2 * p1 + (-p0 + p2) * k + (2 * p0 - 5 * p1 + 4 * p2 - p3) * k2 + (-p0 + 3 * p1 - 3 * p2 + p3) * k3);
		}
	}

	private static void lerp(float[] out, float[] vs, int a, int b, float k) {
		for (int c = 0; c < 3; c++) {
			out[c] = vs[a * 3 + c] + (vs[b * 3 + c] - vs[a * 3 + c]) * k;
		}
	}

	// ---------- Animationen ----------

	/** Hype: Faeuste abwechselnd hoch, auf jeden Schlag federn (1 s, Schleife). */
	static final BlockbenchAnim HYPE = new BlockbenchAnim(1f, true,
				BlockbenchAnim.track(BlockbenchAnim.ROOT, false, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
						new float[]{0f, 0f, 0f,  0f, 1.6f, 0f,  0f, 0f, 0f,  0f, 1.6f, 0f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.RIGHT_ARM, true, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
						new float[]{-170f, 0f, 14f,  -118f, 0f, 26f,  -42f, 0f, 10f,  -118f, 0f, 26f,  -170f, 0f, 14f}),
				BlockbenchAnim.track(BlockbenchAnim.LEFT_ARM, true, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
						new float[]{-42f, 0f, -10f,  -118f, 0f, -26f,  -170f, 0f, -14f,  -118f, 0f, -26f,  -42f, 0f, -10f}),
				BlockbenchAnim.track(BlockbenchAnim.HEAD, true, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
						new float[]{-12f, -6f, 0f,  8f, 0f, 0f,  -12f, 6f, 0f,  8f, 0f, 0f,  -12f, -6f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.BODY, true, new float[]{0f, 0.5f, 1f},
						new float[]{0f, -9f, 0f,  0f, 9f, 0f,  0f, -9f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.RIGHT_LEG, true, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
						new float[]{0f, 0f, 0f,  -14f, 0f, 3f,  0f, 0f, 0f,  -4f, 0f, 2f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.LEFT_LEG, true, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
						new float[]{0f, 0f, 0f,  -4f, 0f, -2f,  0f, 0f, 0f,  -14f, 0f, -3f,  0f, 0f, 0f}));

	/** Groove: Schritt links/rechts mit Hueftschwung, Fingerschnipsen, Kopfnicken (2 s, Schleife). */
	static final BlockbenchAnim GROOVE = new BlockbenchAnim(2f, true,
				BlockbenchAnim.track(BlockbenchAnim.ROOT, true, new float[]{0f, 1f, 2f},
						new float[]{0f, 0f, -5f,  0f, 0f, 5f,  0f, 0f, -5f}),
				BlockbenchAnim.track(BlockbenchAnim.ROOT, false, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f},
						new float[]{0f, 0f, 0f,  0f, -0.7f, 0f,  0f, 0f, 0f,  0f, -0.7f, 0f,  0f, 0f, 0f,  0f, -0.7f, 0f,  0f, 0f, 0f,  0f, -0.7f, 0f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.BODY, true, new float[]{0f, 1f, 2f},
						new float[]{0f, -11f, 0f,  0f, 11f, 0f,  0f, -11f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.RIGHT_ARM, true, new float[]{0f, 0.5f, 1f, 1.5f, 2f},
						new float[]{-58f, 12f, 10f,  -34f, -10f, 26f,  -58f, 12f, 10f,  -34f, -10f, 26f,  -58f, 12f, 10f}),
				BlockbenchAnim.track(BlockbenchAnim.LEFT_ARM, true, new float[]{0f, 0.5f, 1f, 1.5f, 2f},
						new float[]{-34f, 10f, -26f,  -58f, -12f, -10f,  -34f, 10f, -26f,  -58f, -12f, -10f,  -34f, 10f, -26f}),
				BlockbenchAnim.track(BlockbenchAnim.RIGHT_LEG, true, new float[]{0f, 0.5f, 1f, 1.5f, 2f},
						new float[]{0f, 0f, 7f,  -10f, 0f, 3f,  0f, 0f, 0f,  -4f, 0f, 2f,  0f, 0f, 7f}),
				BlockbenchAnim.track(BlockbenchAnim.LEFT_LEG, true, new float[]{0f, 0.5f, 1f, 1.5f, 2f},
						new float[]{0f, 0f, 0f,  -4f, 0f, -2f,  0f, 0f, -7f,  -10f, 0f, -3f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.HEAD, true, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f},
						new float[]{6f, 0f, 4f,  -6f, 0f, 2f,  6f, 0f, 0f,  -6f, 0f, -2f,  6f, 0f, -4f,  -6f, 0f, -2f,  6f, 0f, 0f,  -6f, 0f, 2f,  6f, 0f, 4f}));

	/** Shuffle: Fersen-Kicks zur Seite, Arme pumpen im Takt (1 s, Schleife). */
	static final BlockbenchAnim SHUFFLE = new BlockbenchAnim(1f, true,
				BlockbenchAnim.track(BlockbenchAnim.ROOT, false, new float[]{0f, 0.125f, 0.25f, 0.375f, 0.5f, 0.625f, 0.75f, 0.875f, 1f},
						new float[]{0f, 0f, 0f,  0f, 0.9f, 0f,  0f, 0f, 0f,  0f, 0.9f, 0f,  0f, 0f, 0f,  0f, 0.9f, 0f,  0f, 0f, 0f,  0f, 0.9f, 0f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.RIGHT_LEG, true, new float[]{0f, 0.25f, 0.5f, 1f},
						new float[]{0f, 0f, 0f,  -22f, 0f, 26f,  0f, 0f, 0f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.LEFT_LEG, true, new float[]{0f, 0.5f, 0.75f, 1f},
						new float[]{0f, 0f, 0f,  0f, 0f, 0f,  -22f, 0f, -26f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.RIGHT_ARM, true, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
						new float[]{-62f, 0f, 8f,  -18f, 0f, 14f,  -62f, 0f, 8f,  -18f, 0f, 14f,  -62f, 0f, 8f}),
				BlockbenchAnim.track(BlockbenchAnim.LEFT_ARM, true, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
						new float[]{-18f, 0f, -14f,  -62f, 0f, -8f,  -18f, 0f, -14f,  -62f, 0f, -8f,  -18f, 0f, -14f}),
				BlockbenchAnim.track(BlockbenchAnim.BODY, true, new float[]{0f, 0.5f, 1f},
						new float[]{0f, 12f, 0f,  0f, -12f, 0f,  0f, 12f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.HEAD, true, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
						new float[]{4f, -8f, 0f,  -4f, 0f, 0f,  4f, 8f, 0f,  -4f, 0f, 0f,  4f, -8f, 0f}));

	/** Moonwalk: zurueckgelehnt, Beine gleiten im Wechsel, lockere Arme (1.2 s, Schleife). */
	static final BlockbenchAnim MOONWALK = new BlockbenchAnim(1.2f, true,
				BlockbenchAnim.track(BlockbenchAnim.ROOT, true, new float[]{0f, 1.2f},
						new float[]{-7f, 0f, 0f,  -7f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.ROOT, false, new float[]{0f, 0.3f, 0.6f, 0.9f, 1.2f},
						new float[]{0f, 0f, 0f,  0f, 0.6f, 0f,  0f, 0f, 0f,  0f, 0.6f, 0f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.RIGHT_LEG, true, new float[]{0f, 0.3f, 0.6f, 0.9f, 1.2f},
						new float[]{18f, 0f, 0f,  0f, 0f, 0f,  -14f, 0f, 0f,  4f, 0f, 0f,  18f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.LEFT_LEG, true, new float[]{0f, 0.3f, 0.6f, 0.9f, 1.2f},
						new float[]{-14f, 0f, 0f,  4f, 0f, 0f,  18f, 0f, 0f,  0f, 0f, 0f,  -14f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.RIGHT_ARM, true, new float[]{0f, 0.6f, 1.2f},
						new float[]{-16f, 0f, 9f,  12f, 0f, 6f,  -16f, 0f, 9f}),
				BlockbenchAnim.track(BlockbenchAnim.LEFT_ARM, true, new float[]{0f, 0.6f, 1.2f},
						new float[]{12f, 0f, -6f,  -16f, 0f, -9f,  12f, 0f, -6f}),
				BlockbenchAnim.track(BlockbenchAnim.BODY, true, new float[]{0f, 0.6f, 1.2f},
						new float[]{0f, 7f, 0f,  0f, -7f, 0f,  0f, 7f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.HEAD, true, new float[]{0f, 0.6f, 1.2f},
						new float[]{-4f, -12f, 3f,  -4f, 12f, -3f,  -4f, -12f, 3f}));

	/** Celebrate: in die Hocke, Sprung mit Drehung, Klatschen ueber dem Kopf (2.6 s, einmal). */
	static final BlockbenchAnim CELEBRATE = new BlockbenchAnim(2.6f, true,
				BlockbenchAnim.track(BlockbenchAnim.ROOT, false, new float[]{0f, 0.35f, 0.7f, 1f, 1.3f, 1.45f, 1.7f, 2.6f},
						new float[]{0f, 0f, 0f,  0f, -1.6f, 0f,  0f, 7f, 0f,  0f, 7.6f, 0f,  0f, 0f, 0f,  0f, -1.1f, 0f,  0f, 0f, 0f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.ROOT, true, new float[]{0f, 0.7f, 1.3f, 2.6f},
						new float[]{0f, 0f, 0f,  0f, 0f, 0f,  0f, 360f, 0f,  0f, 360f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.RIGHT_ARM, true, new float[]{0f, 0.35f, 0.7f, 1f, 1.3f, 1.6f, 1.75f, 1.9f, 2.05f, 2.2f, 2.6f},
						new float[]{0f, 0f, 8f,  32f, 0f, 10f,  -175f, 0f, 26f,  -180f, 0f, 20f,  -168f, 0f, 30f,  -160f, 0f, 14f,  -162f, 0f, 2f,  -160f, 0f, 22f,  -162f, 0f, 2f,  -150f, 0f, 20f,  0f, 0f, 4f}),
				BlockbenchAnim.track(BlockbenchAnim.LEFT_ARM, true, new float[]{0f, 0.35f, 0.7f, 1f, 1.3f, 1.6f, 1.75f, 1.9f, 2.05f, 2.2f, 2.6f},
						new float[]{0f, 0f, -8f,  32f, 0f, -10f,  -175f, 0f, -26f,  -180f, 0f, -20f,  -168f, 0f, -30f,  -160f, 0f, -14f,  -162f, 0f, -2f,  -160f, 0f, -22f,  -162f, 0f, -2f,  -150f, 0f, -20f,  0f, 0f, -4f}),
				BlockbenchAnim.track(BlockbenchAnim.RIGHT_LEG, true, new float[]{0f, 0.35f, 0.7f, 1f, 1.3f, 1.45f, 1.7f},
						new float[]{0f, 0f, 0f,  -20f, 0f, 4f,  -34f, 0f, 6f,  -42f, 0f, 6f,  0f, 0f, 2f,  -14f, 0f, 2f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.LEFT_LEG, true, new float[]{0f, 0.35f, 0.7f, 1f, 1.3f, 1.45f, 1.7f},
						new float[]{0f, 0f, 0f,  -20f, 0f, -4f,  -34f, 0f, -6f,  -42f, 0f, -6f,  0f, 0f, -2f,  -14f, 0f, -2f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.BODY, true, new float[]{0f, 0.35f, 0.7f, 1.45f, 1.7f, 2.6f},
						new float[]{0f, 0f, 0f,  14f, 0f, 0f,  -6f, 0f, 0f,  10f, 0f, 0f,  0f, 0f, 0f,  0f, 0f, 0f}),
				BlockbenchAnim.track(BlockbenchAnim.HEAD, true, new float[]{0f, 0.35f, 0.7f, 1.6f, 2.2f, 2.6f},
						new float[]{0f, 0f, 0f,  12f, 0f, 0f,  -26f, 0f, 0f,  -18f, 0f, 0f,  -10f, 0f, 0f,  0f, 0f, 0f}));

	/** "L-Dance" aus Blockbench (1.5417s, laeuft in Schleife). */
	static final BlockbenchAnim L_DANCE = new BlockbenchAnim(1.5417f,
			BlockbenchAnim.track(BlockbenchAnim.BODY, true, new float[]{0.0f, 0.7917f, 1.0f, 1.5f},
					new float[]{0.0f, 0.0f, 0.0f,  5.0f, 0.0f, 0.0f,  0.0f, 0.0f, 0.0f,  0.0f, -2.5f, 0.0f}),
			BlockbenchAnim.track(BlockbenchAnim.BODY, false, new float[]{0.0f, 0.5f, 0.6667f, 0.7917f, 1.0f, 1.2083f, 1.25f, 1.2917f, 1.3333f, 1.375f, 1.4167f, 1.4583f, 1.5f},
					new float[]{0.0f, 0.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 0.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, -1.0f, 0.0f,  0.0f, 3.0f, 0.0f,  0.0f, 0.0f, 0.0f,  0.0f, 1.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 3.0f, 0.0f,  0.0f, 4.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 1.0f, 0.0f}),
			BlockbenchAnim.track(BlockbenchAnim.HEAD, true, new float[]{0.0f, 1.5f},
					new float[]{0.0f, 0.0f, 0.0f,  2.5f, 0.0f, 0.0f}),
			BlockbenchAnim.track(BlockbenchAnim.HEAD, false, new float[]{0.0f, 0.5f, 0.6667f, 0.7917f, 1.0f, 1.2083f, 1.25f, 1.2917f, 1.3333f, 1.375f, 1.4167f, 1.4583f, 1.5f},
					new float[]{0.0f, 0.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 0.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, -1.0f, 0.0f,  0.0f, 3.0f, 0.0f,  0.0f, 0.0f, 0.0f,  0.0f, 1.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 3.0f, 0.0f,  0.0f, 4.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 1.0f, 0.0f}),
			BlockbenchAnim.track(BlockbenchAnim.RIGHT_ARM, true, new float[]{0.0f, 0.25f, 0.4583f, 0.7917f, 1.2083f, 1.5f},
					new float[]{0.0f, 0.0f, 0.0f,  -165.217f, -18.5206f, 24.5152f,  -169.6817f, -25.9059f, 23.1024f,  -169.8894f, 23.3966f, 31.7004f,  -164.2829f, 29.6189f, 27.954f,  -147.0296f, 64.3597f, 50.3551f}),
			BlockbenchAnim.track(BlockbenchAnim.RIGHT_ARM, false, new float[]{0.0f, 0.25f, 0.5f, 0.6667f, 0.7917f, 1.0f, 1.2083f, 1.25f, 1.2917f, 1.3333f, 1.375f, 1.4167f, 1.4583f, 1.5f},
					new float[]{0.0f, 0.0f, 0.0f,  0.0f, 0.0f, -5.0f,  0.0f, 1.0f, -5.0f,  0.0f, -1.0f, -5.0f,  0.0f, 1.0f, -5.0f,  0.0f, -3.0f, -5.0f,  -1.0f, 1.0f, -5.0f,  -1.0f, -2.0f, -5.0f,  -1.0f, -1.0f, -5.0f,  -1.0f, 0.0f, -5.0f,  -1.0f, 1.0f, -5.0f,  -1.0f, 2.0f, -5.0f,  -1.0f, 0.0f, -5.0f,  -1.0f, -1.0f, -5.0f}),
			BlockbenchAnim.track(BlockbenchAnim.LEFT_ARM, true, new float[]{0.0f, 0.25f, 0.4583f, 0.7917f},
					new float[]{0.0f, 0.0f, 0.0f,  0.0f, 0.0f, 25.0f,  0.0f, 0.0f, 27.5f,  2.3886f, -2.6066f, 30.0002f}),
			BlockbenchAnim.track(BlockbenchAnim.LEFT_ARM, false, new float[]{0.0f, 0.25f, 0.5f, 0.6667f, 0.7917f, 1.0f, 1.2083f, 1.25f, 1.2917f, 1.3333f, 1.375f, 1.4167f, 1.4583f, 1.5f},
					new float[]{0.0f, 0.0f, 0.0f,  -1.0f, 0.0f, -4.0f,  -1.0f, 2.0f, -4.0f,  -1.0f, 1.0f, -4.0f,  -1.0f, 3.0f, -4.0f,  -1.0f, -2.0f, -4.0f,  -1.0f, 3.0f, -4.0f,  -1.0f, 1.0f, -4.0f,  -1.0f, 2.0f, -4.0f,  -1.0f, 3.0f, -4.0f,  -1.0f, 4.0f, -4.0f,  -1.0f, 5.0f, -4.0f,  -1.0f, 3.0f, -4.0f,  -1.0f, 0.0f, -4.0f}),
			BlockbenchAnim.track(BlockbenchAnim.RIGHT_LEG, true, new float[]{0.0f, 0.375f, 0.75f, 1.0f, 1.25f, 1.5f},
					new float[]{0.0f, 0.0f, 0.0f,  0.0f, 0.0f, 75.0f,  0.0f, 0.0f, -5.0f,  0.0f, 0.0f, 65.0f,  0.0f, 0.0f, 0.0f,  0.0f, 0.0f, 77.5f}),
			BlockbenchAnim.track(BlockbenchAnim.RIGHT_LEG, false, new float[]{0.0f, 0.5f, 0.6667f, 0.7917f, 1.0f, 1.2083f, 1.25f, 1.2917f, 1.3333f, 1.375f, 1.4167f, 1.4583f, 1.5f},
					new float[]{0.0f, 0.0f, 0.0f,  0.0f, 1.0f, 0.0f,  0.0f, 0.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 0.0f, 0.0f,  0.0f, 3.0f, 0.0f,  0.0f, 0.0f, 0.0f,  0.0f, 1.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 3.0f, 0.0f,  0.0f, 4.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 1.0f, 0.0f}),
			BlockbenchAnim.track(BlockbenchAnim.LEFT_LEG, true, new float[]{0.0f, 0.4583f, 0.7083f, 1.0f, 1.25f, 1.5f},
					new float[]{0.0f, 0.0f, 0.0f,  0.0f, 0.0f, 9.56f,  0.0f, 0.0f, -75.0f,  0.0f, 0.0f, 2.5f,  0.0f, 0.0f, -75.0f,  0.0f, 0.0f, 0.0f}),
			BlockbenchAnim.track(BlockbenchAnim.LEFT_LEG, false, new float[]{0.0f, 0.5f, 0.6667f, 0.7917f, 1.0f, 1.2083f, 1.25f, 1.3333f, 1.375f, 1.4167f, 1.4583f, 1.5f},
					new float[]{0.0f, 0.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 1.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 0.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 0.0f, 0.0f,  0.0f, 1.0f, 0.0f,  0.0f, 2.0f, 0.0f,  0.0f, 3.0f, 0.0f,  0.0f, 1.0f, 0.0f,  0.0f, 0.0f, 0.0f}));
}
