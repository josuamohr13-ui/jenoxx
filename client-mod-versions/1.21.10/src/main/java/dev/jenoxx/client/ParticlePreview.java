package dev.jenoxx.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Vorschaubild einer Partikel-Art: die Bilder aus assets/<ns>/particles/<id>.json (textures/particle/*.png),
 * bei mehreren Bildern als kleine Animation. Partikel ohne eigenes Bild (Bloecke, Items) zeigen ein Item.
 */
public final class ParticlePreview {
	private static final Map<String, List<ResourceLocation>> FRAMES = new HashMap<>();
	private static final ItemStack BLOCK = new ItemStack(Items.GRASS_BLOCK);
	private static final ItemStack ITEM = new ItemStack(Items.APPLE);

	private ParticlePreview() {}

	private static List<ResourceLocation> frames(String id) {
		return FRAMES.computeIfAbsent(id, k -> {
			List<ResourceLocation> out = new ArrayList<>();
			ResourceLocation pid = ResourceLocation.tryParse(k);
			if (pid == null) {
				return out;
			}
			ResourceLocation json = ResourceLocation.fromNamespaceAndPath(pid.getNamespace(), "particles/" + pid.getPath() + ".json");
			try {
				Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(json);
				if (res.isEmpty()) {
					return out;
				}
				try (Reader r = res.get().openAsReader()) {
					JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
					if (o.has("textures")) {
						for (JsonElement e : o.getAsJsonArray("textures")) {
							ResourceLocation t = ResourceLocation.tryParse(e.getAsString());
							if (t != null) {
								out.add(ResourceLocation.fromNamespaceAndPath(t.getNamespace(), "textures/particle/" + t.getPath() + ".png"));
							}
						}
					}
				}
			} catch (Exception ignored) {
				// kein Bild: Liste bleibt leer
			}
			return out;
		});
	}

	/** Zeichnet das Vorschaubild (size x size) an x/y. */
	public static void draw(GuiGraphics g, String id, int x, int y, int size) {
		if (id.equals(ParticleControl.BLOCK_BREAK) || id.equals(ParticleControl.BLOCK_CRACK)
				|| id.endsWith(":block") || id.endsWith("_dust") || id.endsWith(":block_marker") || id.endsWith(":dust_pillar")) {
			g.renderItem(BLOCK, x + (size - 16) / 2, y + (size - 16) / 2);
			return;
		}
		if (id.endsWith(":item")) {
			g.renderItem(ITEM, x + (size - 16) / 2, y + (size - 16) / 2);
			return;
		}
		List<ResourceLocation> f = frames(id);
		if (f.isEmpty()) {
			return;
		}
		ResourceLocation tex = f.get((int) ((System.currentTimeMillis() / 110) % f.size()));
		g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0f, 0f, size, size, size, size, size, size);
	}
}
