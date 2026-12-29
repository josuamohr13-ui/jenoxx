package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Bewegtes Bild, das nebenbei berechnet und nur noch als Textur gezeigt wird (hoechstens 40-mal je Sekunde). */
final class LiveImage {
	/** Malt ein Bild dieser Groesse (ARGB); laeuft in einem eigenen Thread. */
	interface Painter {
		int[] paint(int w, int h);
	}

	private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-LiveImage");
		t.setDaemon(true);
		return t;
	});
	private static int made;

	private Identifier id;
	private DynamicTexture texture;
	private int tw, th, jobW, jobH;
	private CompletableFuture<int[]> job;
	private long started;

	/** Zeigt das letzte fertige Bild und bestellt das naechste. false = noch keins fertig. */
	boolean draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int most, Painter painter) {
		if (w < 4 || h < 4) {
			return false;
		}
		if (job != null && job.isDone()) {
			if (!job.isCompletedExceptionally()) {
				show(job.join(), jobW, jobH);
			}
			job = null;
		}
		long now = System.nanoTime();
		if (job == null && now - started > 25_000_000L) {
			started = now;
			int pw = Preview.pixels(w, most), ph = Math.max(4, Math.round(h * pw / (float) w));
			jobW = pw;
			jobH = ph;
			job = CompletableFuture.supplyAsync(() -> {
				try {
					return painter.paint(pw, ph);
				} catch (RuntimeException e) {
					JenoXxClient.LOGGER.warn("Vorschau nicht gemalt", e);
					throw e;
				}
			}, WORK);
		}
		if (id == null) {
			return false;
		}
		Gfx.blit(g, id, x, y, w, h);
		return true;
	}

	private void show(int[] px, int w, int h) {
		if (texture == null || tw != w || th != h) {
			tw = w;
			th = h;
			texture = Gfx.texture(w, h);
			if (id == null) {
				id = Identifier.fromNamespaceAndPath("jenoxxclient", "dynamic/live_" + made++);
			}
			Minecraft.getInstance().getTextureManager().register(id, texture);
		}
		Preview.upload(texture, px, w);
	}

	/** Nicht mehr gebraucht: Speicher freigeben. */
	void close() {
		if (id != null) {
			Minecraft.getInstance().getTextureManager().release(id);
			id = null;
			texture = null;
		}
	}
}
