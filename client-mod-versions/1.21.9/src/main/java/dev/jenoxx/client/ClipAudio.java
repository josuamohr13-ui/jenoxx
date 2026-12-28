package dev.jenoxx.client;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * Spielsound fuer Clips: Jeder abgespielte Sound wird mit Zeit, Lautstaerke, Tonhoehe und Richtung gemerkt.
 * Beim Speichern werden die .ogg-Dateien dekodiert und zu einer Stereo-Spur gemischt - so klingt der Clip
 * wie im Spiel, ohne Windows-Aufnahme und ohne andere Programme (Discord, Musik) mitzuschneiden.
 */
final class ClipAudio {
	private ClipAudio() {}

	private static final class Event {
		final long t;
		final Object path; // ResourceLocation/Identifier der .ogg
		final float gain;
		final float pan;
		final float pitch;
		final boolean loop;
		final boolean positional;
		long stop = Long.MAX_VALUE;

		Event(long t, Object path, float gain, float pan, float pitch, boolean loop, boolean positional) {
			this.t = t;
			this.path = path;
			this.gain = gain;
			this.pan = pan;
			this.pitch = pitch;
			this.loop = loop;
			this.positional = positional;
		}
	}

	private static final ArrayDeque<Event> EVENTS = new ArrayDeque<>();
	private static final Map<SoundInstance, Event> PLAYING = new IdentityHashMap<>();
	private static final long KEEP_NS = 12L * 60 * 1_000_000_000L; // Musik kann Minuten vor dem Clip begonnen haben

	/** Vom SoundEngine-Mixin nach play(): der Sound ist jetzt aufgeloest. */
	static void played(SoundInstance s) {
		if (!Clips.recording() || !Settings.CLIP_SOUND.bool()) {
			return;
		}
		try {
			Sound snd = s.getSound();
			if (snd == null) {
				return;
			}
			Object path = snd.getPath();
			if (path == null || path.toString().endsWith("empty.ogg")) {
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			SoundSource src = s.getSource();
			float vol = s.getVolume();
			float cat = src == SoundSource.MASTER ? 1f : mc.options.getSoundSourceVolume(src);
			float gain = Math.min(1f, Math.max(0f, vol * cat)) * mc.options.getSoundSourceVolume(SoundSource.MASTER);
			boolean positional = !s.isRelative() && s.getAttenuation() != SoundInstance.Attenuation.NONE;
			float pan = 0f;
			if (positional && mc.player != null) {
				Vec3 eye = mc.player.getEyePosition();
				double dx = s.getX() - eye.x;
				double dy = s.getY() - eye.y;
				double dz = s.getZ() - eye.z;
				double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
				double max = Math.max(vol, 1f) * snd.getAttenuationDistance();
				gain *= (float) Math.max(0, 1 - dist / Math.max(1, max));
				if (dist > 0.3) {
					double yaw = Math.toRadians(mc.player.getYRot());
					double rx = -Math.cos(yaw);
					double rz = -Math.sin(yaw); // Rechts-Vektor des Spielers
					pan = (float) Math.max(-1, Math.min(1, (dx * rx + dz * rz) / Math.sqrt(dx * dx + dz * dz + 1e-6)));
					pan *= (float) Math.min(1, Math.sqrt(dx * dx + dz * dz) / 1.5); // direkt ueber/unter dir: Mitte
				}
			}
			if (gain < 0.002f) {
				return;
			}
			Event e = new Event(System.nanoTime(), path, gain, pan, s.getPitch(), s.isLooping(), positional);
			synchronized (EVENTS) {
				EVENTS.add(e);
				while (EVENTS.size() > 30000 || (!EVENTS.isEmpty() && EVENTS.peekFirst().t < e.t - KEEP_NS)) {
					EVENTS.pollFirst();
				}
				if (e.loop || snd.shouldStream()) {
					PLAYING.put(s, e);
					if (PLAYING.size() > 256) {
						PLAYING.clear();
					}
				}
			}
		} catch (Throwable t) {
			// nie das Spiel stoeren
		}
	}

	/** Vom SoundEngine-Mixin: Sound wurde angehalten (Musik aus, Lore faehrt weg ...). */
	static void stopped(SoundInstance s) {
		synchronized (EVENTS) {
			Event e = PLAYING.remove(s);
			if (e != null) {
				e.stop = System.nanoTime();
			}
		}
	}

	static void stopAll() {
		synchronized (EVENTS) {
			long now = System.nanoTime();
			for (Event e : PLAYING.values()) {
				e.stop = Math.min(e.stop, now);
			}
			PLAYING.clear();
		}
	}

	// ---------- Mischen (Hintergrund-Thread) ----------

	private record Pcm(short[] data, int channels, int rate) {}

	private static final Map<String, Pcm> CACHE = new LinkedHashMap<>(64, 0.75f, true);
	private static long cacheBytes;

	/** Spielsound als Stereo-Spur (interleaved L/R, 44,1 kHz) fuer [t0, t0 + frames). */
	static float[] mix(long t0, int frames) {
		List<Event> list = new ArrayList<>();
		synchronized (EVENTS) {
			long t1 = t0 + (long) frames * 1_000_000_000L / ClipAvi.RATE;
			for (Event e : EVENTS) {
				if (e.t < t1 && e.stop > t0) {
					list.add(e);
				}
			}
		}
		float[] l = new float[frames];
		float[] r = new float[frames];
		for (Event e : list) {
			Pcm p = load(e.path);
			if (p == null || p.data.length == 0) {
				continue;
			}
			int len = p.data.length / p.channels;
			double step = p.rate * (double) e.pitch / ClipAvi.RATE;
			double startOut = (e.t - t0) * (double) ClipAvi.RATE / 1_000_000_000.0; // kann negativ sein
			long stopOut = e.stop == Long.MAX_VALUE ? Long.MAX_VALUE : (long) ((e.stop - t0) * (double) ClipAvi.RATE / 1_000_000_000.0);
			int from = (int) Math.max(0, Math.ceil(startOut));
			int to = (int) Math.min(frames, stopOut);
			// Stereo-Dateien spielt OpenAL ohne Richtung - wie im Spiel
			float pan = p.channels == 1 ? e.pan : 0f;
			double ang = (pan + 1) * Math.PI / 4;
			float gl = (float) (Math.cos(ang) * Math.sqrt(2)) * e.gain;
			float gr = (float) (Math.sin(ang) * Math.sqrt(2)) * e.gain;
			if (p.channels != 1) {
				gl = gr = e.gain;
			}
			short[] d = p.data;
			int ch = p.channels;
			for (int i = from; i < to; i++) {
				double src = (i - startOut) * step;
				if (src >= len) {
					if (!e.loop) {
						break;
					}
					src %= len;
				}
				int a = (int) src;
				float f = (float) (src - a);
				int b = a + 1 < len ? a + 1 : (e.loop ? 0 : a);
				if (ch == 1) {
					float v = (d[a] * (1 - f) + d[b] * f) / 32768f;
					l[i] += v * gl;
					r[i] += v * gr;
				} else {
					l[i] += (d[a * ch] * (1 - f) + d[b * ch] * f) / 32768f * gl;
					r[i] += (d[a * ch + 1] * (1 - f) + d[b * ch + 1] * f) / 32768f * gr;
				}
			}
		}
		float[] out = new float[frames * 2];
		for (int i = 0; i < frames; i++) {
			out[i * 2] = l[i];
			out[i * 2 + 1] = r[i];
		}
		return out;
	}

	/** Spuren zusammenlegen (null = fehlt) und auf 16 Bit begrenzen; ganz ohne Spur: null. */
	static short[] join(float vol, float[]... tracks) {
		short[] out = null;
		for (float[] t : tracks) {
			if (t != null) {
				out = new short[t.length];
				break;
			}
		}
		if (out == null) {
			return null;
		}
		for (int i = 0; i < out.length; i++) {
			float v = 0;
			for (float[] t : tracks) {
				if (t != null) {
					v += t[i];
				}
			}
			out[i] = limit(v * vol);
		}
		return out;
	}

	/** Weiches Begrenzen statt hartem Knacken, wenn viele Sounds gleichzeitig laufen. */
	private static short limit(float x) {
		float a = Math.abs(x);
		if (a > 0.85f) {
			a = 0.85f + 0.15f * (float) Math.tanh((a - 0.85f) / 0.15f);
		}
		return (short) Math.round(Math.copySign(a, x) * 32767f);
	}

	private static Pcm load(Object path) {
		String key = path.toString();
		synchronized (CACHE) {
			Pcm c = CACHE.get(key);
			if (c != null) {
				return c;
			}
		}
		Pcm p = decode(path);
		if (p == null) {
			p = new Pcm(new short[0], 1, ClipAvi.RATE);
		}
		synchronized (CACHE) {
			CACHE.put(key, p);
			cacheBytes += p.data.length * 2L;
			Iterator<Map.Entry<String, Pcm>> it = CACHE.entrySet().iterator();
			while (cacheBytes > 160L * 1024 * 1024 && it.hasNext()) {
				Map.Entry<String, Pcm> old = it.next();
				if (old.getValue() == p) {
					continue;
				}
				cacheBytes -= old.getValue().data.length * 2L;
				it.remove();
			}
		}
		return p;
	}

	private static Pcm decode(Object path) {
		byte[] bytes;
		try {
			var res = Minecraft.getInstance().getResourceManager().getResource((ResourceLocation) path);
			if (res.isEmpty()) {
				return null;
			}
			try (InputStream in = res.get().open()) {
				bytes = in.readAllBytes();
			}
		} catch (Throwable t) {
			return null;
		}
		// Selbst Stueck fuer Stueck dekodieren: kein von stb belegter Speicher, den wir freigeben muessten
		ByteBuffer buf = MemoryUtil.memAlloc(bytes.length);
		long handle = 0;
		ShortBuffer chunk = null;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			buf.put(bytes).flip();
			IntBuffer err = stack.mallocInt(1);
			handle = STBVorbis.stb_vorbis_open_memory(buf, err, null);
			if (handle == 0) {
				return null;
			}
			STBVorbisInfo info = STBVorbisInfo.malloc(stack);
			STBVorbis.stb_vorbis_get_info(handle, info);
			int ch = Math.max(1, Math.min(2, info.channels()));
			int rate = Math.max(1, info.sample_rate());
			int total = STBVorbis.stb_vorbis_stream_length_in_samples(handle);
			if (total <= 0 || (long) total * ch > 60L * 1024 * 1024) {
				return null; // kaputt oder riesig
			}
			short[] out = new short[total * ch];
			chunk = MemoryUtil.memAllocShort(4096 * ch);
			int pos = 0;
			while (pos < total) {
				chunk.clear();
				int got = STBVorbis.stb_vorbis_get_samples_short_interleaved(handle, ch, chunk);
				if (got <= 0) {
					break;
				}
				got = Math.min(got, total - pos);
				chunk.get(out, pos * ch, got * ch);
				pos += got;
			}
			return new Pcm(pos == total ? out : java.util.Arrays.copyOf(out, pos * ch), ch, rate);
		} catch (Throwable t) {
			JenoXxClient.LOGGER.warn("Clip-Ton: {} nicht lesbar", path, t);
			return null;
		} finally {
			if (handle != 0) {
				STBVorbis.stb_vorbis_close(handle);
			}
			if (chunk != null) {
				MemoryUtil.memFree(chunk);
			}
			MemoryUtil.memFree(buf);
		}
	}
}
