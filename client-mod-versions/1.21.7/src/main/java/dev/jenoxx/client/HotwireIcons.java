package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Bilder der Mods und Packs von Modrinth, mit runden Ecken. */
final class HotwireIcons {
	private static final int SIZE = 64, MAX = 3 << 20;
	/** Viele eigene Verbindungen statt einer gemeinsamen: so kommen alle Bilder gleichzeitig. */
	static final HttpClient LINES = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(10)).build();
	private static final Map<String, int[]> PIXELS = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> ASKED = new ConcurrentHashMap<>();
	private static final Map<String, ResourceLocation> READY = new ConcurrentHashMap<>();
	private static final ExecutorService WORK = Executors.newFixedThreadPool(12, r -> {
		Thread t = new Thread(r, "JenoXx-Hotwire-Icons");
		t.setDaemon(true);
		return t;
	});
	private static int counter;

	private HotwireIcons() {}

	/** null = noch nicht da. Nur im Render-Thread. */
	static ResourceLocation get(String project) {
		ResourceLocation id = READY.get(project);
		if (id != null) {
			return id;
		}
		int[] px = PIXELS.remove(project);
		if (px == null) {
			return null;
		}
		DynamicTexture t = Gfx.picture(SIZE, SIZE);
		NativeImage img = t.getPixels();
		if (img == null) {
			return null;
		}
		for (int i = 0; i < px.length; i++) {
			Gfx.pixel(img, i % SIZE, i / SIZE, px[i]);
		}
		t.upload();
		id = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "dynamic/hotwire_" + counter++);
		Minecraft.getInstance().getTextureManager().register(id, t);
		READY.put(project, id);
		return id;
	}

	/** Gleich beim Suchen aufgerufen, damit die Bilder schon da sind, wenn die Liste erscheint. */
	static void want(String project, String url) {
		if (ASKED.putIfAbsent(project, true) == null) {
			WORK.execute(() -> load(project, url));
		}
	}

	/** Aus dem Speicher auf der Festplatte oder aus dem Netz. */
	private static byte[] bytes(String url) throws Exception {
		Path f = Hotwire.game().resolve(".jenoxx-hotwire").resolve("icons").resolve(UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8)) + ".img");
		if (Files.isRegularFile(f)) {
			return Files.readAllBytes(f);
		}
		HttpResponse<InputStream> r = LINES.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).header("User-Agent", "JenoXxClient").build(), HttpResponse.BodyHandlers.ofInputStream());
		try (InputStream in = r.body()) {
			byte[] b = in.readNBytes(MAX);
			if (r.statusCode() == 200 && b.length < 200_000) {
				Files.createDirectories(f.getParent());
				Path tmp = Files.createTempFile(f.getParent(), "i", ".part");
				Files.write(tmp, b);
				Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
			}
			return b;
		}
	}

	private static BufferedImage image(byte[] b) throws Exception {
		WebP.Image small = WebP.read(b, 1024);
		if (small != null) {
			BufferedImage i = new BufferedImage(small.width(), small.height(), BufferedImage.TYPE_INT_ARGB);
			i.setRGB(0, 0, small.width(), small.height(), small.argb(), 0, small.width());
			return i;
		}
		BufferedImage src = null;
		try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(b))) {
			var all = ImageIO.getImageReaders(in);
			if (all.hasNext()) {
				var r = all.next();
				r.setInput(in);
				int w = r.getWidth(0), h = r.getHeight(0);
				if (w > 0 && h > 0 && (long) w * h <= 2100L * 2100) { // keine Riesenbilder auspacken
					var p = r.getDefaultReadParam();
					int s = Math.max(1, Math.min(w, h) / (SIZE * 2));
					p.setSourceSubsampling(s, s, 0, 0);
					src = r.read(0, p);
				}
				r.dispose();
			}
		}
		return src;
	}

	private static void load(String project, String url) {
		try {
			BufferedImage src = image(bytes(url));
			if (src == null) {
				String full = Hotwire.original(project);
				src = full.isEmpty() ? null : image(bytes(full));
			}
			if (src == null) {
				return;
			}
			BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = out.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, src.getWidth() < SIZE ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(src, 0, 0, SIZE, SIZE, null);
			g.dispose();
			BufferedImage mask = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
			g = mask.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.fill(new RoundRectangle2D.Float(0, 0, SIZE, SIZE, 38, 38));
			g.dispose();
			int[] px = out.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE), m = mask.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
			for (int i = 0; i < px.length; i++) {
				px[i] = (px[i] >>> 24) * (m[i] >>> 24) / 255 << 24 | px[i] & 0xFFFFFF;
			}
			PIXELS.put(project, px);
		} catch (Exception e) {
			JenoXxClient.LOGGER.debug("Hotwire icon {}: {}", project, e.toString());
		}
	}
}
