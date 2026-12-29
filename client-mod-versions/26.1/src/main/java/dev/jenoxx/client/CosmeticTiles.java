package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.RemotePlayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lebende Kacheln im Cosmetics-Menue: jedes Teil haengt an einer unsichtbaren Figur und bewegt sich mit der echten
 * Physik (Fluegel klappen, Umhaenge wehen, Haustiere laufen). Die Groesse passt sich dem Teil an.
 */
final class CosmeticTiles {
	private static final float PX = 1f / 16f;
	/** Mitte der Figur im Bild (Pixel im Modell, von oben). */
	private static final float MIDDLE = 7.6f;

	/** Was die Figur zeigt. */
	static final class Show {
		Cosmetics.Item item;
		Map<Cosmetics.Slot, String> wears = Map.of();
		float yaw, spin, zoom = 1, size = 1;
		float[] fit;
		long last;

		/** Dreht das Teil um seine Mitte und setzt es ins Bild. */
		void place(PoseStack pose) {
			pose.translate(0, MIDDLE * PX, 0);
			pose.mulPose(Axis.XP.rotationDegrees(9));
			pose.mulPose(Axis.YP.rotationDegrees(yaw + spin));
			pose.scale(size, size, size);
			pose.translate(-fit[0] * PX, -fit[1] * PX, -fit[2] * PX);
		}
	}

	private static final Map<Integer, Show> SHOWING = new ConcurrentHashMap<>();
	private static final List<RemotePlayer> POOL = new ArrayList<>();
	/** Teil -> Mitte x/y/z, halbe Breite, halbe Hoehe (Pixel). */
	private static final Map<String, float[]> FIT = new HashMap<>();
	private static Object level;
	private static long measured;

	private CosmeticTiles() {}

	static Show of(int entityId) {
		return SHOWING.isEmpty() ? null : SHOWING.get(entityId);
	}

	/** Eigene Zeit in Ticks: die Figuren stehen in keiner Welt und altern nicht. */
	static float time() {
		return (System.nanoTime() / 1_000_000L % 7_200_000L) / 50f;
	}

	/** Von welcher Seite man das Teil zuerst sieht (Grad; 180 = von hinten). */
	private static float side(Cosmetics.Slot s) {
		return switch (s) {
			case WINGS -> 168;
			case CAPE -> 158;
			case BACK -> 152;
			case PET -> 28;
			case SHOES -> 34;
			default -> 18;
		};
	}

	/** Zeichnet das Teil bewegt in den Bereich. false = noch nicht bereit, dann das feste Bild nehmen. */
	static boolean draw(GuiGraphicsExtractor g, int place, Cosmetics.Item it, int x1, int y1, int x2, int y2, float hover) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || it.slot() == Cosmetics.Slot.MINIME || !Settings.CO_LIVE_TILES.bool()) {
			return false;
		}
		if (level != mc.level) {
			clear();
			POOL.clear();
			level = mc.level;
		}
		while (POOL.size() <= place) {
			RemotePlayer p = new RemotePlayer(mc.level, mc.player.getGameProfile());
			p.setId(-2000 - POOL.size()); // ab 26.2 vergibt erst die Welt Nummern
			p.setInvisible(true); // nur das Teil, kein Koerper
			POOL.add(p);
		}
		RemotePlayer p = POOL.get(place);
		Show s = SHOWING.computeIfAbsent(p.getId(), k -> new Show());
		if (s.item != it) {
			s.item = it;
			s.spin = 0;
			s.wears = new EnumMap<>(Map.of(it.slot(), it.id()));
		}
		boolean block = Cosmetics.isBlock(it.id());
		s.fit = FIT.get(it.id() + block);
		if (s.fit == null) {
			s.fit = measure(p.getId(), it, block);
			if (s.fit == null) {
				return false;
			}
		}
		p.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ());
		p.xo = p.getX();
		p.yo = p.getY();
		p.zo = p.getZ();
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - s.last) / 1e9f);
		s.last = now;
		// unter der Maus dreht es sich ganz herum, sonst schwenkt es hin und her. Umhaenge schwenken nur weiter: hinten ist nur Futter.
		boolean cape = it.slot() == Cosmetics.Slot.CAPE;
		s.spin += hover > 0.4f && !cape ? dt * 110 : -s.spin * Math.min(1, dt * 5);
		s.spin = s.spin > 180 ? s.spin - 360 : s.spin;
		s.yaw = side(it.slot()) + (cape ? 14 + 22 * hover : 26) * (float) Math.sin(now / 1e9 % 3600 * 0.9 + place * 0.8);
		int w = x2 - x1, h = y2 - y1, scale = Math.max(8, h / 2);
		float units = 0.9375f * PX * scale; // Bildpunkte je Modell-Pixel
		s.size = Math.min(4.5f, Math.min(w * 0.45f / (s.fit[3] * units), h * 0.44f / (s.fit[4] * units))) * (1 + 0.09f * hover);
		Gfx.figure(g, x1, y1, x2, y2, scale, 0, p);
		return true;
	}

	/** Wie gross ist das Teil in Bewegung? Einmal je Teil, hoechstens eins je Bild. */
	private static float[] measure(int entityId, Cosmetics.Item it, boolean block) {
		long now = System.nanoTime();
		if (now - measured < 4_000_000L) {
			return null;
		}
		Cosmetics.tiled = true;
		float[] v;
		try {
			v = PreviewExport.shape(entityId, it, block);
		} finally {
			Cosmetics.tiled = false;
		}
		measured = System.nanoTime();
		int n = v.length / 3;
		if (n < 8) {
			return null; // Textur wird noch gemalt
		}
		float[][] a = new float[3][n];
		for (int i = 0; i < n; i++) {
			for (int k = 0; k < 3; k++) {
				a[k][i] = v[i * 3 + k] * 16;
			}
		}
		float[] c = new float[5];
		// einzelne Funken am Rand zaehlen nicht mit
		float cut = it.slot() == Cosmetics.Slot.AURA ? 0.04f : 0.004f;
		for (int k = 0; k < 3; k++) {
			float[] t = a[k].clone();
			Arrays.sort(t);
			float lo = t[(int) (cut * (n - 1))], hi = t[(int) ((1 - cut) * (n - 1))];
			c[k] = (lo + hi) / 2;
			if (k == 1) {
				c[4] = Math.max(2, (hi - lo) / 2);
			}
		}
		float[] r = new float[n];
		for (int i = 0; i < n; i++) {
			float dx = a[0][i] - c[0], dz = a[2][i] - c[2];
			r[i] = (float) Math.sqrt(dx * dx + dz * dz);
		}
		Arrays.sort(r);
		c[3] = Math.max(2, r[(int) ((1 - cut * 2) * (n - 1))]);
		FIT.put(it.id() + block, c);
		return c;
	}

	static void clear() {
		SHOWING.clear();
	}
}
