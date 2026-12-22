package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Albumbilder zu "Titel + Saenger" (fuer das Musik-Schild ueber den Koepfen). Gesucht wird ohne Konto bei iTunes,
 * jedes Lied nur einmal; behalten werden die letzten 24 Bilder.
 */
final class Covers {
	private static final class Entry {
		ResourceLocation tex;
		volatile byte[] data;
		volatile boolean done;
	}

	private static final int KEEP = 24;
	private static final Map<String, Entry> MAP = new LinkedHashMap<>(32, 0.75f, true);
	private static int counter;

	private Covers() {}

	/** Bild zum Lied oder null, solange es laedt bzw. wenn es keins gibt. */
	static ResourceLocation get(String title, String artist) {
		if (title.isBlank() || !Settings.MUSIC_ONLINE.bool()) {
			return null;
		}
		String key = title + "|" + artist;
		Entry e = MAP.get(key);
		if (e == null) {
			Entry n = e = new Entry();
			MAP.put(key, e);
			trim();
			Thread t = new Thread(() -> {
				try {
					n.data = MusicHud.findCover(title, artist);
				} catch (Exception ex) {
					// kein Bild: das Schild zeigt dann eine Note
				}
				n.done = true;
			}, "JenoXx-Covers");
			t.setDaemon(true);
			t.start();
		}
		if (e.done && e.data != null) {
			byte[] d = e.data;
			e.data = null;
			try {
				NativeImage img = MusicHud.decode(d);
				e.tex = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "song_cover_" + (counter++));
				Minecraft.getInstance().getTextureManager().register(e.tex, new DynamicTexture(() -> "jenoxx cover", img));
			} catch (Throwable ex) {
				e.tex = null;
			}
		}
		return e.tex;
	}

	private static void trim() {
		Iterator<Entry> it = MAP.values().iterator();
		while (MAP.size() > KEEP && it.hasNext()) {
			Entry old = it.next();
			if (!old.done) {
				continue;
			}
			if (old.tex != null) {
				Minecraft.getInstance().getTextureManager().release(old.tex);
			}
			it.remove();
		}
	}
}
