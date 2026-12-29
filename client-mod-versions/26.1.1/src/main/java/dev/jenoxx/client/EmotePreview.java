package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.PlayerModelPart;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Animierte Emote-Vorschau in Menues: unsichtbare Doppelgaenger des eigenen Spielers (gleiches Profil = gleicher
 * Skin), die das Emote in Schleife vorfuehren. Sie stehen in keiner Welt, nur in der GUI.
 */
public final class EmotePreview {
	/** Entity-ID des Doppelgaengers -> Emote, das er gerade zeigt. */
	static final Map<Integer, Emotes.Emote> SHOWING = new ConcurrentHashMap<>();
	private static final List<RemotePlayer> POOL = new ArrayList<>();
	private static Object poolLevel;

	private EmotePreview() {}

	public static boolean isPreview(int entityId) {
		return SHOWING.containsKey(entityId) || CosmeticTiles.of(entityId) != null;
	}

	/** Pausenlaenge zwischen zwei Durchlaeufen (Ticks). */
	static final int GAP = 12;
	private static final java.util.Set<String> LOW = java.util.Set.of("bench", "throne", "campfire", "fishing", "anvil", "tornado");

	/** Emotes, die hoch hinausgehen: kleiner, damit oben nichts abgeschnitten wird. */
	private static final Map<String, Float> SMALLER = Map.of("tornado", 0.72f, "throne", 0.86f, "campfire", 0.92f, "rocket", 0.8f);

	private static RemotePlayer dummy(int slot) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			return null;
		}
		if (poolLevel != mc.level) {
			for (RemotePlayer p : POOL) {
				SHOWING.remove(p.getId());
			}
			POOL.clear();
			poolLevel = mc.level;
		}
		while (POOL.size() <= slot) {
			RemotePlayer p = new RemotePlayer(mc.level, mc.player.getGameProfile()) {
				/** Hut, Jacke, Aermel und Hose wie beim eigenen Spieler (ein neuer Doppelgaenger haette keine). */
				@Override
				public boolean isModelPartShown(PlayerModelPart part) {
					var me = Minecraft.getInstance().player;
					return part != PlayerModelPart.CAPE && me != null && me.isModelPartShown(part);
				}
			};
			p.setId(-1000 - POOL.size()); // ab 26.2 vergibt erst die Welt Nummern
			p.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ());
			POOL.add(p);
		}
		return POOL.get(slot);
	}

	/**
	 * Figur mit laufendem Emote in den Bereich zeichnen. slot = eigene Figur pro Platz (gleicher Slot = gleiche
	 * Figur, damit die Animation beim Bildwechsel weiterlaeuft). turn = Blickrichtung (-1 links .. 1 rechts).
	 */
	public static boolean draw(GuiGraphicsExtractor g, int slot, Emotes.Emote emote, int x1, int y1, int x2, int y2, int scale, float turn) {
		RemotePlayer p = dummy(slot);
		if (p == null || emote == null) {
			return false;
		}
		Emotes.Emote shown = Emotes.previewOf(emote);
		if (SHOWING.get(p.getId()) != shown) {
			SHOWING.put(p.getId(), shown);
			Emotes.restartPreview(p.getId(), shown);
		}
		Minecraft mc = Minecraft.getInstance();
		p.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ());
		p.xo = p.getX(); // steht still (sonst haelt die Fluegel-Physik das fuer eine rasende Bewegung)
		p.yo = p.getY();
		p.zo = p.getZ();
		int cx = (x1 + x2) / 2;
		int lookX = cx + Math.round(turn * 60);
		int lookY = (y1 + y2) / 2 - (y2 - y1) / 5;
		if (LOW.contains(shown.id())) {
			lookY = (y1 + y2) / 2 + 34; // von schraeg oben, sonst verdeckt die Requisite die Figur
		}
		int ly = lookY;
		// tief liegende Emotes (Sitzen, Liegen) etwas hoeher ins Bild
		float y = shown.id().equals("chill") ? -0.55f : shown.id().equals("sit") || shown.id().equals("campfire") ? -0.3f : 0.0625f;
		int size = Math.round(scale * SMALLER.getOrDefault(shown.id(), 1f));
		Gfx.lift(g, size, () -> InventoryScreen.extractEntityInInventoryFollowsMouse(g, x1, y1, x2, y2, size, y, lookX, ly, p));
		return true;
	}

	/** Vorschau nicht mehr sichtbar (Bildschirm geschlossen): Figuren vergessen. */
	public static void clear() {
		for (RemotePlayer p : POOL) {
			SHOWING.remove(p.getId());
			Emotes.restartPreview(p.getId(), null);
		}
	}
}
