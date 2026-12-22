package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Die Bilder (pack.png) der Ressourcenpakete, jedes einmal geladen. */
final class PackIcons {
	private static final ResourceLocation NONE = ResourceLocation.withDefaultNamespace("textures/misc/unknown_pack.png");
	private static final Map<String, ResourceLocation> MAP = new HashMap<>();
	private static int counter;

	private PackIcons() {}

	static ResourceLocation none() {
		return NONE;
	}

	static ResourceLocation get(Pack p) {
		return MAP.computeIfAbsent(p.getId(), id -> load(p));
	}

	private static ResourceLocation load(Pack p) {
		try (PackResources res = p.open()) {
			var png = res.getRootResource("pack.png");
			if (png == null) {
				return NONE;
			}
			byte[] data;
			try (InputStream in = png.get()) {
				data = in.readNBytes(8 << 20);
			}
			NativeImage img = small(MusicHud.decode(data));
			ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "pack_icon_" + counter++);
			Minecraft.getInstance().getTextureManager().register(tex, new DynamicTexture(() -> "jenoxx pack icon", img));
			return tex;
		} catch (Exception e) {
			return NONE;
		}
	}

	/** Grosse Bilder auf 64 Pixel mitteln (sonst flimmern sie in der kleinen Anzeige). */
	private static NativeImage small(NativeImage src) {
		int w = src.getWidth(), h = src.getHeight(), n = 64;
		if (w <= n && h <= n) {
			return src;
		}
		NativeImage out = new NativeImage(n, n, false);
		for (int y = 0; y < n; y++) {
			for (int x = 0; x < n; x++) {
				int x0 = x * w / n, x1 = Math.max(x0 + 1, (x + 1) * w / n), y0 = y * h / n, y1 = Math.max(y0 + 1, (y + 1) * h / n);
				long a = 0, r = 0, g = 0, b = 0, c = 0;
				for (int j = y0; j < y1; j++) {
					for (int i = x0; i < x1; i++) {
						int v = src.getPixel(i, j), al = v >>> 24;
						a += al;
						r += (long) ((v >> 16) & 255) * al;
						g += (long) ((v >> 8) & 255) * al;
						b += (long) (v & 255) * al;
						c++;
					}
				}
				out.setPixel(x, y, a == 0 ? 0 : (int) (a / c) << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a));
			}
		}
		src.close();
		return out;
	}
}
