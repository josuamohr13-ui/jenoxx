package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/** Vorschaubilder der Cosmetics (assets/jenoxxclient/textures/cosmetic_thumbs/<id>.png, gleiche Bilder wie im Web-Shop). */
public final class CosmeticThumbs {
	private static final Map<String, ResourceLocation> CACHE = new HashMap<>();
	private static final ResourceLocation NONE = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "none");

	private CosmeticThumbs() {}

	private static ResourceLocation of(String id) {
		return CACHE.computeIfAbsent(id, k -> {
			ResourceLocation loc = ResourceLocation.tryParse(JenoXxClient.MOD_ID + ":textures/cosmetic_thumbs/" + k + ".png");
			if (loc == null || Minecraft.getInstance().getResourceManager().getResource(loc).isEmpty()) {
				return NONE;
			}
			return loc;
		});
	}

	/** Gibt es ein Bild fuer diese ID? */
	public static boolean has(String id) {
		return of(id) != NONE;
	}

	/** Zeichnet das Bild quadratisch (size x size); fehlt es, bleibt die Flaeche leer. */
	public static void draw(GuiGraphics g, String id, int x, int y, int size) {
		ResourceLocation loc = of(id);
		if (loc == NONE) {
			return;
		}
		g.blit(RenderPipelines.GUI_TEXTURED, loc, x, y, 0f, 0f, size, size, size, size, size, size);
	}
}
