package dev.jenoxx.client;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.LinkedBlockingQueue;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;

/**
 * Clips: Das Spiel haelt die letzten Sekunden (5 s bis 5 min) im Arbeitsspeicher bereit. Ein Druck auf die
 * Clip-Taste speichert sie samt Spielsound als .avi im Ordner "clips" des Profils - der Launcher zeigt sie
 * auf der Seite "Clips".
 *
 * Bild: am Ende jedes Frames (vor dem Tauschen der Puffer) wird das fertige Bild auf der Grafikkarte
 * verkleinert und ueber zwei Pixel-Buffer verzoegert gelesen - kein Warten der CPU auf die GPU. Ein eigener
 * Thread packt die Bilder als JPEG.
 */
public final class Clips {
	private Clips() {}

	private record Frame(long t, byte[] jpg) {}

	private static final ArrayDeque<Frame> RING = new ArrayDeque<>();
	private static long ringBytes;
	private static int frameW;
	private static int frameH;

	private static final ThreadPoolExecutor ENCODE = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> {
		Thread t = new Thread(r, "JenoXx Clips Encoder");
		t.setDaemon(true);
		t.setPriority(Thread.NORM_PRIORITY - 1);
		return t;
	});
	private static final ExecutorService SAVE = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx Clips Save");
		t.setDaemon(true);
		return t;
	});

	// GPU-Objekte
	private static final int SLOTS = 3;
	private static int fbo;
	private static int rbo;
	private static final int[] pbo = new int[SLOTS];
	private static final long[] pboTime = new long[SLOTS];
	private static final boolean[] pboFull = new boolean[SLOTS];
	private static int pboW;
	private static int pboH;
	private static int slot;
	private static long nextFrame;
	private static boolean failed;
	private static volatile boolean saving;
	private static long lastWarn;

	public static boolean recording() {
		return Settings.CLIPS.enabled && !failed;
	}

	private static int fps() {
		return switch (Settings.CLIP_FPS.get()) {
			case 0 -> 20;
			case 2 -> 60;
			default -> 30;
		};
	}

	private static int targetHeight() {
		return switch (Settings.CLIP_QUALITY.get()) {
			case 0 -> 480;
			case 2 -> 1080;
			default -> 720;
		};
	}

	public static String fmtLength(int s) {
		return s < 60 ? s + " s" : (s % 60 == 0 ? (s / 60) + " min" : (s / 60) + " min " + (s % 60) + " s");
	}

	// ---------- Aufnahme (Render-Thread) ----------

	/** Vom Mixin am Anfang von RenderSystem.flipFrame: das fertige Bild liegt im Back-Buffer. */
	public static void onFrameEnd() {
		if (!recording()) {
			if (fbo != 0) {
				release();
				ClipVoice.clear();
			}
			return;
		}
		try {
			capture();
		} catch (Throwable t) {
			failed = true;
			JenoXxClient.LOGGER.error("Clips: Aufnahme wurde wegen eines Fehlers abgeschaltet", t);
			try {
				release();
			} catch (Throwable ignored) {
				// egal
			}
		}
	}

	private static void capture() {
		long now = System.nanoTime();
		long interval = 1_000_000_000L / fps();
		if (now < nextFrame) {
			return;
		}
		nextFrame = Math.max(nextFrame + interval, now - interval);

		long win = GLFW.glfwGetCurrentContext();
		if (win == 0) {
			return;
		}
		int[] fw = new int[1];
		int[] fh = new int[1];
		GLFW.glfwGetFramebufferSize(win, fw, fh);
		int w = fw[0];
		int h = fh[0];
		if (w < 16 || h < 16) {
			return; // minimiert
		}
		int oh = Math.min(h, targetHeight());
		int ow = Math.max(16, Math.round(w * (oh / (float) h)) & ~1);
		oh &= ~1;

		// Zustand merken - Minecraft verfolgt seine Bindungen selbst
		int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
		int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
		int prevPack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
		int prevRbo = GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);
		int prevAlign = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
		// Minecraft laesst nach Screenshots seine Zeilenlaenge stehen - damit waere das Clip-Bild zerstueckelt
		int prevRow = GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH);
		int prevSkipR = GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS);
		int prevSkipP = GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS);
		boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		try {
			if (ow != pboW || oh != pboH || fbo == 0) {
				release();
				setup(ow, oh);
			}
			if (scissor) {
				GL11.glDisable(GL11.GL_SCISSOR_TEST);
			}
			GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
			GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fbo);
			GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, ow, oh, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
			GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fbo);
			GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
			GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
			GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
			GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);

			// aeltesten Slot abholen (ist inzwischen fertig), dann neu fuellen
			int s = slot;
			if (pboFull[s]) {
				collect(s);
			}
			GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[s]);
			GL11.glReadPixels(0, 0, ow, oh, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, 0L);
			pboTime[s] = now;
			pboFull[s] = true;
			slot = (s + 1) % SLOTS;
		} finally {
			GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, prevPack);
			GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
			GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
			GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, prevRbo);
			GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, prevAlign);
			GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, prevRow);
			GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, prevSkipR);
			GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, prevSkipP);
			if (scissor) {
				GL11.glEnable(GL11.GL_SCISSOR_TEST);
			}
		}
	}

	private static void setup(int w, int h) {
		rbo = GL30.glGenRenderbuffers();
		GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, rbo);
		GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL11.GL_RGBA8, w, h);
		fbo = GL30.glGenFramebuffers();
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fbo);
		GL30.glFramebufferRenderbuffer(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_RENDERBUFFER, rbo);
		for (int i = 0; i < SLOTS; i++) {
			pbo[i] = GL15.glGenBuffers();
			GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[i]);
			GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, (long) w * h * 4, GL15.GL_STREAM_READ);
			pboFull[i] = false;
		}
		pboW = w;
		pboH = h;
		slot = 0;
	}

	private static void release() {
		if (fbo != 0) {
			GL30.glDeleteFramebuffers(fbo);
			fbo = 0;
		}
		if (rbo != 0) {
			GL30.glDeleteRenderbuffers(rbo);
			rbo = 0;
		}
		for (int i = 0; i < SLOTS; i++) {
			if (pbo[i] != 0) {
				GL15.glDeleteBuffers(pbo[i]);
				pbo[i] = 0;
			}
			pboFull[i] = false;
		}
		pboW = pboH = 0;
	}

	private static void collect(int s) {
		pboFull[s] = false;
		if (ENCODE.getQueue().size() > 4) {
			return; // Encoder kommt nicht hinterher: Bild auslassen (die Zeitstempel halten den Clip im Takt)
		}
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[s]);
		ByteBuffer map = GL30.glMapBufferRange(GL21.GL_PIXEL_PACK_BUFFER, 0, (long) pboW * pboH * 4, GL30.GL_MAP_READ_BIT);
		if (map == null) {
			return;
		}
		int w = pboW;
		int h = pboH;
		int[] px = new int[w * h];
		IntBuffer ib = map.order(ByteOrder.nativeOrder()).asIntBuffer();
		// OpenGL liefert die Zeilen von unten nach oben
		for (int y = 0; y < h; y++) {
			ib.position((h - 1 - y) * w);
			ib.get(px, y * w, w);
		}
		GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER);
		long t = pboTime[s];
		ENCODE.execute(() -> encode(t, px, w, h));
	}

	// ---------- JPEG (Encoder-Thread) ----------

	private static ImageWriter writer;
	private static ImageWriteParam param;
	private static final ByteArrayOutputStream BOS = new ByteArrayOutputStream(1 << 18);

	private static void encode(long t, int[] px, int w, int h) {
		try {
			if (writer == null) {
				writer = ImageIO.getImageWritersByFormatName("jpeg").next();
				param = writer.getDefaultWriteParam();
				param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			}
			param.setCompressionQuality(h >= 1000 ? 0.80f : 0.86f);
			BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
			System.arraycopy(px, 0, ((DataBufferInt) img.getRaster().getDataBuffer()).getData(), 0, px.length);
			BOS.reset();
			try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(BOS)) {
				writer.setOutput(out);
				writer.write(null, new IIOImage(img, null, null), param);
			}
			byte[] jpg = BOS.toByteArray();
			synchronized (RING) {
				if (w != frameW || h != frameH) {
					RING.clear(); // Fenstergroesse geaendert: ein Clip hat immer eine Groesse
					ringBytes = 0;
					frameW = w;
					frameH = h;
				}
				RING.add(new Frame(t, jpg));
				ringBytes += jpg.length;
				long keep = (Settings.CLIP_LENGTH.get() + 2) * 1_000_000_000L;
				long cap = Math.min(Runtime.getRuntime().maxMemory() / 4, 1536L * 1024 * 1024);
				while (!RING.isEmpty() && (RING.peekFirst().t < t - keep || ringBytes > cap)) {
					ringBytes -= RING.pollFirst().jpg.length;
				}
			}
		} catch (Throwable e) {
			long now = System.currentTimeMillis();
			if (now - lastWarn > 60_000) {
				lastWarn = now;
				JenoXxClient.LOGGER.warn("Clips: Bild konnte nicht gepackt werden", e);
			}
		}
	}

	// ---------- Speichern ----------

	/** Clip-Taste. */
	public static void save() {
		Minecraft mc = Minecraft.getInstance();
		if (!recording()) {
			return;
		}
		if (saving) {
			say(mc, "Still saving the last clip ...");
			return;
		}
		long end = System.nanoTime();
		int len = Settings.CLIP_LENGTH.get();
		int fps = fps();
		File dir = new File(mc.gameDirectory, "clips");
		saving = true;
		say(mc, "● Saving clip (" + fmtLength(len) + ") ...");
		SAVE.execute(() -> {
			String msg;
			try {
				Thread.sleep(250); // die letzten Bilder sind noch unterwegs (GPU -> Encoder)
				ENCODE.submit(() -> {}).get(5, TimeUnit.SECONDS);
				msg = write(dir, end, len, fps);
			} catch (Throwable t) {
				JenoXxClient.LOGGER.error("Clips: Speichern fehlgeschlagen", t);
				msg = "The clip could not be saved: " + t.getMessage();
			} finally {
				saving = false;
			}
			String m = msg;
			mc.execute(() -> say(mc, m));
		});
	}

	private static String write(File dir, long end, int len, int fps) throws Exception {
		List<Frame> src = new ArrayList<>();
		int w;
		int h;
		synchronized (RING) {
			long from = end - len * 1_000_000_000L;
			for (Frame f : RING) {
				if (f.t >= from - 1_000_000_000L / fps && f.t <= end) {
					src.add(f);
				}
			}
			w = frameW;
			h = frameH;
		}
		if (src.size() < 2) {
			return "Nothing recorded yet - try again in a moment.";
		}
		long start = Math.max(src.get(0).t, end - len * 1_000_000_000L);
		long interval = 1_000_000_000L / fps;
		int n = (int) ((end - start) / interval);
		List<byte[]> out = new ArrayList<>(n);
		Iterator<Frame> it = src.iterator();
		Frame cur = it.next();
		Frame next = it.hasNext() ? it.next() : null;
		for (int i = 0; i < n; i++) {
			long ts = start + i * interval;
			while (next != null && next.t <= ts + interval / 2) {
				cur = next;
				next = it.hasNext() ? it.next() : null;
			}
			out.add(cur.jpg);
		}
		int frames = (int) ((long) n * ClipAvi.RATE / fps);
		float[] game = Settings.CLIP_SOUND.bool() ? ClipAudio.mix(start, frames) : null;
		float[] others = ClipVoice.mix(start, frames, false);
		float[] me = ClipVoice.mix(start, frames, true);
		float loud = Settings.CLIP_VOICE_VOL.get() / 100f;
		for (float[] v : new float[][] {others, me}) {
			for (int i = 0; v != null && loud != 1f && i < v.length; i++) {
				v[i] *= loud;
			}
		}
		short[] audio = ClipAudio.join(1f, game, others, me);
		// Mit Stimmen: alle Spuren auch einzeln ablegen, dann kann man sie im Launcher getrennt regeln
		Map<String, short[]> stems = new LinkedHashMap<>();
		if (others != null || me != null) {
			if (game != null) {
				stems.put("jxgm", ClipAudio.join(1f, game));
			}
			if (others != null) {
				stems.put("jxvo", ClipAudio.join(1f, others));
			}
			if (me != null) {
				stems.put("jxvm", ClipAudio.join(1f, me));
			}
		}
		dir.mkdirs();
		String name = "clip_" + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date()) + ".avi";
		File file = new File(dir, name);
		ClipAvi.write(file, out, fps, w, h, audio, stems);
		float secs = n / (float) fps;
		return "✔ Clip saved (" + fmtLength(Math.max(1, Math.round(secs))) + ") - find it in the JenoXx Launcher under \"Clips\"";
	}

	private static void say(Minecraft mc, String text) {
		if (mc.player != null && Settings.CLIP_MESSAGE.bool()) {
			mc.player.displayClientMessage(Component.literal(text), true);
		}
	}
}
