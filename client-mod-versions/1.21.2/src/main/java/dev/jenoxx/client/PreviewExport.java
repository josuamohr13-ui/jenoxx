package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;

/**
 * Vorschau fuer den Launcher: wenn sich deine Cosmetics aendern, wird ihre 3D-Form (24 Bilder einer Animation)
 * nach %LOCALAPPDATA%\JenoXxClient\cosmetics\&lt;uuid&gt;.bin geschrieben. Der Launcher zeigt sie auf der Startseite
 * zusammen mit deinem Skin.
 * <p>
 * Format (little endian): "JXC1", int16 Version (2), int16 Bilder, int16 ms je Bild, dann je Bild: int32 Anzahl
 * Vierecke, je Viereck 4 Ecken x/y/z als int16 (Pixel * 64, Modell-Raum: y nach unten, vorne = -z), RGBA und ein
 * Byte Flags (Bit 0 = haengt am Kopf und dreht mit ihm). Version 1 hatte kein Flag-Byte.
 * <p>
 * Was am Kopf haengt, wird nicht geraten: jedes Bild wird ein zweites Mal mit gedrehtem Kopf aufgenommen - alles,
 * was sich dabei bewegt, gehoert zum Kopf. Fluegelspitzen ueber den Schultern bleiben so beim Koerper.
 */
public final class PreviewExport {
	private static final int FRAMES = 24;
	private static final float FRAME_TICKS = 2.5f;
	private static final int MAX_QUADS = 40000;

	static boolean exporting;
	/** Nur die Umrisse einer Form gesucht: Farben sind egal. */
	static boolean rough;
	private static String lastCode;
	private static String lastUuid;

	private PreviewExport() {}

	/** Teil des Spieler-Skeletts mit Drehpunkt (Pixel) wie im Spielermodell, ohne Wuerfel. */
	private static ModelPart part(float x, float y, float z) {
		ModelPart p = new ModelPart(java.util.List.of(), java.util.Map.of());
		p.x = x;
		p.y = y;
		p.z = z;
		return p;
	}

	/**
	 * Jeden Tick (ueber Emotes.tick): beim Betreten einer Welt und nach jeder Aenderung der Auswahl exportieren.
	 * Nutzt ein eigenes, gerade stehendes Skelett - so muss der Spieler dafuer nicht sichtbar sein.
	 */
	static void tick(Minecraft mc) {
		if (exporting || mc.player == null || mc.level == null) {
			return;
		}
		String code = Cosmetics.localCode();
		String uuid = mc.player.getUUID().toString().replace("-", "");
		if (code.equals(lastCode) && uuid.equals(lastUuid)) {
			return;
		}
		lastCode = code;
		lastUuid = uuid;
		String base = System.getenv("LOCALAPPDATA");
		if ((base == null || base.isEmpty()) && CloudSync.home() != null) {
			base = String.valueOf(CloudSync.home().getParent()); // Linux und Mac
		}
		if (base == null || base.isEmpty()) {
			return;
		}
		ModelPart head = part(0, 0, 0), body = part(0, 0, 0), rightArm = part(-5, 2, 0), leftArm = part(5, 2, 0);
		ModelPart rightLeg = part(-1.9f, 12, 0), leftLeg = part(1.9f, 12, 0);
		int id = mc.player.getId();
		List<float[]> frames = new ArrayList<>();
		List<boolean[]> heads = new ArrayList<>();
		exporting = true;
		try {
			for (int f = 0; f < FRAMES; f++) {
				// render() rechnet t = age + entityId * 7.3 - so beginnt die Animation bei 0
				float t = f * FRAME_TICKS - id * 7.3f;
				Motion.exportTime = 40 + f * FRAME_TICKS;
				Capture cap = new Capture();
				head.yRot = head.xRot = 0;
				Cosmetics.render(id, new PoseStack(), (ps, geo) -> geo.draw(ps.last(), cap), null, head, body,
						rightArm, leftArm, rightLeg, leftLeg, t, 0f, Cosmetics.CapeMotion.NONE, 0xF000F0);
				// gleiche Zeit, Kopf gedreht (Physik rechnet bei gleicher Zeit nicht weiter)
				Capture turned = new Capture();
				head.yRot = 0.7f;
				head.xRot = 0.4f;
				Cosmetics.render(id, new PoseStack(), (ps, geo) -> geo.draw(ps.last(), turned), null, head, body,
						rightArm, leftArm, rightLeg, leftLeg, t, 0f, Cosmetics.CapeMotion.NONE, 0xF000F0);
				head.yRot = head.xRot = 0;
				float[] a = cap.toArray(), b = turned.toArray();
				boolean[] onHead = new boolean[a.length / 13];
				if (a.length == b.length) {
					for (int q = 0; q < onHead.length; q++) {
						for (int k = 0; k < 12 && !onHead[q]; k++) {
							onHead[q] = Math.abs(a[q * 13 + k] - b[q * 13 + k]) > 1e-4f;
						}
					}
				}
				frames.add(a);
				heads.add(onHead);
			}
		} catch (Throwable t) {
			JenoXxClient.LOGGER.warn("Cosmetics-Vorschau fuer den Launcher fehlgeschlagen", t);
			return;
		} finally {
			exporting = false;
			Motion.endExport();
		}
		Path dir = Path.of(base, "JenoXxClient", "cosmetics");
		Thread t = new Thread(() -> write(dir, uuid, frames, heads), "JenoXx-Preview");
		t.setDaemon(true);
		t.start();
	}

	/** Alle Ecken eines einzelnen Teils ueber eine ganze Bewegung (x, y, z in Bloecken); leer = Textur fehlt noch. */
	static float[] shape(int entityId, Cosmetics.Item it, int style) {
		ModelPart head = part(0, 0, 0), body = part(0, 0, 0), rightArm = part(-5, 2, 0), leftArm = part(5, 2, 0);
		ModelPart rightLeg = part(-1.9f, 12, 0), leftLeg = part(1.9f, 12, 0);
		Capture cap = new Capture();
		boolean was = exporting;
		int before = Cosmetics.look();
		exporting = rough = true;
		Cosmetics.look(style);
		try {
			for (int f = 0; f < 8; f++) {
				Motion.exportTime = 40 + f * 7.5f;
				Cosmetics.render(entityId, new PoseStack(), (ps, geo) -> geo.draw(ps.last(), cap), null, head, body,
						rightArm, leftArm, rightLeg, leftLeg, f * 7.5f - entityId * 7.3f, 0f, Cosmetics.CapeMotion.NONE, 0xF000F0);
			}
		} catch (RuntimeException e) {
			return new float[0];
		} finally {
			exporting = was;
			rough = false;
			Cosmetics.look(before);
			Motion.endExport();
		}
		float[] a = cap.toArray(), out = new float[a.length / 13 * 12];
		for (int q = 0; q < a.length / 13; q++) {
			System.arraycopy(a, q * 13, out, q * 12, 12);
		}
		return out;
	}

	/** Vierecke einer Form (Modell-Pixel): 4 x x/y/z, Farbe, leuchtet. Wird mit Licht 0 gezeichnet, nur Leuchtendes ist hell. */
	static List<float[]> quads(PoseStack pose, Cosmetics.Geometry geo) {
		Capture cap = new Capture();
		geo.draw(pose.last(), cap);
		float[] a = cap.toArray();
		List<float[]> out = new ArrayList<>();
		for (int q = 0; q < a.length / 13; q++) {
			float[] f = new float[14];
			for (int i = 0; i < 12; i++) {
				f[i] = a[q * 13 + i] * 16;
			}
			f[12] = a[q * 13 + 12];
			f[13] = cap.glow.get(q) ? 1 : 0;
			out.add(f);
		}
		return out;
	}

	private static void write(Path dir, String uuid, List<float[]> frames, List<boolean[]> heads) {
		int size = 10;
		for (float[] f : frames) {
			size += 4 + (f.length / 13) * 29;
		}
		ByteBuffer b = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
		b.put((byte) 'J').put((byte) 'X').put((byte) 'C').put((byte) '1');
		b.putShort((short) 2).putShort((short) frames.size()).putShort((short) (FRAME_TICKS * 50));
		for (int fi = 0; fi < frames.size(); fi++) {
			float[] f = frames.get(fi);
			boolean[] onHead = heads.get(fi);
			int quads = f.length / 13;
			b.putInt(quads);
			for (int q = 0; q < quads; q++) {
				for (int k = 0; k < 12; k++) {
					float px = f[q * 13 + k] * 16f * 64f;
					b.putShort((short) Math.max(-32767, Math.min(32767, Math.round(px))));
				}
				int c = Float.floatToRawIntBits(f[q * 13 + 12]);
				b.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
				b.put((byte) (q < onHead.length && onHead[q] ? 1 : 0));
			}
		}
		try {
			Files.createDirectories(dir);
			Path tmp = dir.resolve(uuid + ".tmp");
			Files.write(tmp, b.array());
			Files.move(tmp, dir.resolve(uuid + ".bin"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Cosmetics-Vorschau nicht gespeichert: " + e.getMessage());
		}
	}

	/** Sammelt die Ecken (bereits mit der Matrix verrechnet) und Farben; je 4 Ecken = ein Viereck. */
	private static final class Capture implements VertexConsumer {
		private final List<Float> data = new ArrayList<>();
		private final java.util.BitSet glow = new java.util.BitSet();
		private int corner;
		private int quads;
		private int color = -1;

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			if (quads < MAX_QUADS) {
				data.add(x);
				data.add(y);
				data.add(z);
			}
			return this;
		}

		@Override
		public VertexConsumer setColor(int r, int g, int b, int a) {
			color = (a & 0xFF) << 24 | (r & 0xFF) << 16 | (g & 0xFF) << 8 | (b & 0xFF);
			endCorner();
			return this;
		}

		/** Ab 1.21.11 abstrakt, davor eine Standard-Methode (ohne @Override, damit es ueberall kompiliert). */
		public VertexConsumer setColor(int argb) {
			color = argb;
			endCorner();
			return this;
		}

		private void endCorner() {
			if (quads >= MAX_QUADS) {
				return;
			}
			if (++corner == 4) {
				corner = 0;
				quads++;
				data.add(Float.intBitsToFloat(color));
			}
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			if (corner == 0 && quads > 0 && u >= 200) {
				glow.set(quads - 1);
			}
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			return this;
		}

		/** Ab 1.21.11 abstrakt, davor nicht vorhanden (ohne @Override). */
		public VertexConsumer setLineWidth(float width) {
			return this;
		}

		float[] toArray() {
			int n = (data.size() / 13) * 13;
			float[] out = new float[n];
			for (int i = 0; i < n; i++) {
				out[i] = data.get(i);
			}
			return out;
		}
	}
}
