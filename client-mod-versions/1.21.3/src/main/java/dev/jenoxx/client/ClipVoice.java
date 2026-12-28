package dev.jenoxx.client;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Stimmen aus Simple Voice Chat fuer Clips: das eigene Mikrofon (genau das, was gesendet wird) und alle anderen
 * (genau das, was abgespielt wird) werden mit Zeitstempel gemerkt - nur solange Clips laufen, nur im Arbeitsspeicher
 * und nur so lange, wie ein Clip zurueckreicht. Ohne Simple Voice Chat passiert hier nichts.
 */
public final class ClipVoice {
	private ClipVoice() {}

	private static final int VOICE_RATE = 48000;
	private static final long GAP_NS = 160_000_000L;

	/** Ein Stueck Sprache am Stueck: 20-ms-Pakete, mono, 48 kHz. */
	private record Piece(long t, short[] pcm, float left, float right, boolean me) {}

	private static final ArrayDeque<Piece> PIECES = new ArrayDeque<>();
	/** Je Sprecher: wann das naechste Paket anfaengt, wenn ohne Pause weitergesprochen wird. */
	private static final Map<Object, Long> NEXT = new IdentityHashMap<>();
	private static final Object ME = new Object();

	private static boolean on(boolean me) {
		if (!Clips.recording()) {
			return false;
		}
		int mode = Settings.CLIP_VOICE.get();
		return mode == 0 || mode == (me ? 1 : 2);
	}

	/** Vom Mixin: dieses Paket geht gerade an den Server. */
	public static void sent(short[] pcm) {
		if (pcm != null && pcm.length > 0 && on(true)) {
			add(ME, pcm, 1f, 1f, true);
		}
	}

	/** Vom Mixin: dieses Paket wird gerade abgespielt (source = Lautsprecher des Sprechers). */
	public static void heard(Object source, short[] pcm, float volume, Vec3 pos, float maxDistance) {
		if (pcm == null || pcm.length == 0 || !on(false)) {
			return;
		}
		float gain = Math.max(0f, Math.min(4f, volume));
		float pan = 0f;
		var player = Minecraft.getInstance().player;
		if (pos != null && player != null) {
			Vec3 eye = player.getEyePosition();
			double dx = pos.x - eye.x;
			double dy = pos.y - eye.y;
			double dz = pos.z - eye.z;
			double flat = Math.sqrt(dx * dx + dz * dz);
			double dist = Math.sqrt(flat * flat + dy * dy);
			double max = Math.max(1, maxDistance);
			double near = max / 2; // wie Simple Voice Chat: bis zur halben Reichweite voll, dann leiser
			gain *= (float) Math.max(0, Math.min(1, 1 - (dist - near) / (max - near)));
			double yaw = Math.toRadians(player.getYRot());
			pan = (float) ((dx * -Math.cos(yaw) + dz * -Math.sin(yaw)) / Math.max(flat, 1e-3) * Math.min(1, flat / 1.5)) * 0.8f;
		}
		if (gain < 0.003f) {
			return;
		}
		double ang = (Math.max(-1, Math.min(1, pan)) + 1) * Math.PI / 4;
		add(source, pcm, (float) (Math.cos(ang) * Math.sqrt(2)) * gain, (float) (Math.sin(ang) * Math.sqrt(2)) * gain, false);
	}

	private static void add(Object source, short[] pcm, float left, float right, boolean me) {
		long now = System.nanoTime();
		long len = pcm.length * 1_000_000_000L / VOICE_RATE;
		synchronized (PIECES) {
			// Pakete kommen ungleichmaessig an: ohne Pause wird nahtlos angehaengt, sonst neu angesetzt
			Long next = NEXT.get(source);
			long t = next != null && Math.abs(now - next) < GAP_NS ? next : now;
			if (NEXT.size() > 64) {
				NEXT.clear();
			}
			NEXT.put(source, t + len);
			PIECES.add(new Piece(t, pcm.clone(), left, right, me));
			long keep = now - (Settings.CLIP_LENGTH.get() + 3) * 1_000_000_000L;
			while (!PIECES.isEmpty() && PIECES.peekFirst().t < keep) {
				PIECES.pollFirst();
			}
		}
	}

	static void clear() {
		synchronized (PIECES) {
			PIECES.clear();
			NEXT.clear();
		}
	}

	/** Stereo-Spur (interleaved, 44,1 kHz) fuer [t0, t0 + frames) - null, wenn niemand gesprochen hat. */
	static float[] mix(long t0, int frames, boolean me) {
		long t1 = t0 + frames * 1_000_000_000L / ClipAvi.RATE;
		Piece[] list;
		synchronized (PIECES) {
			ArrayDeque<Piece> hit = new ArrayDeque<>();
			for (Iterator<Piece> it = PIECES.iterator(); it.hasNext(); ) {
				Piece p = it.next();
				if (p.me == me && p.t < t1 && p.t + p.pcm.length * 1_000_000_000L / VOICE_RATE > t0) {
					hit.add(p);
				}
			}
			list = hit.toArray(new Piece[0]);
		}
		if (list.length == 0) {
			return null;
		}
		float[] out = new float[frames * 2];
		double step = VOICE_RATE / (double) ClipAvi.RATE;
		for (Piece p : list) {
			double start = (p.t - t0) * (double) ClipAvi.RATE / 1_000_000_000.0;
			int from = (int) Math.max(0, Math.ceil(start));
			int to = (int) Math.min(frames, Math.ceil(start + p.pcm.length / step));
			for (int i = from; i < to; i++) {
				double src = (i - start) * step;
				int a = (int) src;
				if (a >= p.pcm.length) {
					break;
				}
				float f = (float) (src - a);
				float v = (p.pcm[a] * (1 - f) + p.pcm[Math.min(a + 1, p.pcm.length - 1)] * f) / 32768f;
				out[i * 2] += v * p.left;
				out[i * 2 + 1] += v * p.right;
			}
		}
		return out;
	}
}
