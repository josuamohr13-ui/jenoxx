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
 * Format (little endian): "JXC1", int16 Version (1), int16 Bilder, int16 ms je Bild, dann je Bild: int32 Anzahl
 * Vierecke, je Viereck 4 Ecken x/y/z als int16 (Pixel * 64, Modell-Raum: y nach unten, vorne = -z) und RGBA.
 */
public final class PreviewExport {
	private static final int FRAMES = 24;
	private static final float FRAME_TICKS = 2.5f;
	private static final int MAX_QUADS = 40000;

	static boolean exporting;
	private static String lastCode;
	private static String lastUuid;

	private PreviewExport() {}

	/** Von Cosmetics.render: nur fuer den eigenen Spieler und nur wenn sich die Auswahl geaendert hat. */
	static void maybe(int entityId, ModelPart root, ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm,
					  ModelPart rightLeg, ModelPart leftLeg) {
		Minecraft mc = Minecraft.getInstance();
		if (exporting || mc.player == null || entityId != mc.player.getId() || head == null || body == null) {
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
		if (base == null || base.isEmpty()) {
			return;
		}
		ModelPart[] parts = {head, body, rightArm, leftArm, rightLeg, leftLeg};
		float[] saved = new float[parts.length * 3];
		for (int i = 0; i < parts.length; i++) {
			if (parts[i] != null) {
				saved[i * 3] = parts[i].xRot;
				saved[i * 3 + 1] = parts[i].yRot;
				saved[i * 3 + 2] = parts[i].zRot;
				parts[i].xRot = 0;
				parts[i].yRot = 0;
				parts[i].zRot = 0;
			}
		}
		List<float[]> frames = new ArrayList<>();
		exporting = true;
		try {
			for (int f = 0; f < FRAMES; f++) {
				Capture cap = new Capture();
				// render() rechnet t = age + entityId * 7.3 - so beginnt die Animation bei 0
				Cosmetics.render(entityId, new PoseStack(), (ps, geo) -> geo.draw(ps.last(), cap), root, head, body,
						rightArm, leftArm, rightLeg, leftLeg, f * FRAME_TICKS - entityId * 7.3f, 0f, Cosmetics.CapeMotion.NONE, 0xF000F0);
				frames.add(cap.toArray());
			}
		} catch (Throwable t) {
			JenoXxClient.LOGGER.warn("Cosmetics-Vorschau fuer den Launcher fehlgeschlagen", t);
			return;
		} finally {
			exporting = false;
			for (int i = 0; i < parts.length; i++) {
				if (parts[i] != null) {
					parts[i].xRot = saved[i * 3];
					parts[i].yRot = saved[i * 3 + 1];
					parts[i].zRot = saved[i * 3 + 2];
				}
			}
		}
		Path dir = Path.of(base, "JenoXxClient", "cosmetics");
		Thread t = new Thread(() -> write(dir, uuid, frames), "JenoXx-Preview");
		t.setDaemon(true);
		t.start();
	}

	private static void write(Path dir, String uuid, List<float[]> frames) {
		int size = 10;
		for (float[] f : frames) {
			size += 4 + (f.length / 13) * 28;
		}
		ByteBuffer b = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
		b.put((byte) 'J').put((byte) 'X').put((byte) 'C').put((byte) '1');
		b.putShort((short) 1).putShort((short) frames.size()).putShort((short) (FRAME_TICKS * 50));
		for (float[] f : frames) {
			int quads = f.length / 13;
			b.putInt(quads);
			for (int q = 0; q < quads; q++) {
				for (int k = 0; k < 12; k++) {
					float px = f[q * 13 + k] * 16f * 64f;
					b.putShort((short) Math.max(-32767, Math.min(32767, Math.round(px))));
				}
				int c = Float.floatToRawIntBits(f[q * 13 + 12]);
				b.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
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
