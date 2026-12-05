package dev.jenoxx.client;

import net.minecraft.client.model.geom.ModelPart;

/**
 * Spielt eine Blockbench-Animation (Bedrock-Format, Grad und Pixel) auf dem Spielermodell ab: Keyframes werden wie in
 * Blockbench linear verbunden, nach dem letzten Keyframe geht es weich zum ersten zurueck (Schleife).
 */
final class BlockbenchAnim {
	static final int HEAD = 0, BODY = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5;
	private static final float RAD = (float) Math.PI / 180f;

	/** Eine Spur: Zeiten (s) und je drei Werte pro Keyframe. */
	record Track(int part, boolean rotation, float[] times, float[] values) {}

	static Track track(int part, boolean rotation, float[] times, float[] values) {
		return new Track(part, rotation, times, values);
	}

	private final float length;
	private final Track[] tracks;

	BlockbenchAnim(float length, Track... tracks) {
		this.length = length;
		this.tracks = tracks;
	}

	/** Pose zur Zeit t (Ticks) setzen. */
	void apply(Emotes.Parts p, float ticks) {
		float t = (ticks / 20f) % length;
		ModelPart[] parts = {p.head(), p.body(), p.rightArm(), p.leftArm(), p.rightLeg(), p.leftLeg()};
		float[] v = new float[3];
		for (Track tr : tracks) {
			sample(tr, t, v);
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
				lerp(out, vs, i, i + 1, (t - ts[i]) / (ts[i + 1] - ts[i]));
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

	private static void lerp(float[] out, float[] vs, int a, int b, float k) {
		for (int c = 0; c < 3; c++) {
			out[c] = vs[a * 3 + c] + (vs[b * 3 + c] - vs[a * 3 + c]) * k;
		}
	}

	// ---------- Animationen ----------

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
