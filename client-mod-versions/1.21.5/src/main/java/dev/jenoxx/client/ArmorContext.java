package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.world.entity.EquipmentSlot;

/** Merkt sich waehrend des Renderns, welcher Spieler/welches Ruestungsteil gerade gezeichnet wird. */
public final class ArmorContext {
	/** Deckkraft des gerade gezeichneten Ruestungsteils (1 = normal). */
	public static float alpha = 1f;

	private static boolean player;
	private static boolean self;
	/** Bekommt gerade Schaden, und die Ruestung soll mitleuchten (Hit Colour). */
	private static boolean hurt;

	private ArmorContext() {}

	public static void beginEntity(HumanoidRenderState state) {
		alpha = 1f;
		hurt = Settings.HIT_COLOR.enabled && Settings.HC_ARMOR.bool() && state.hasRedOverlay;
		player = state instanceof PlayerRenderState;
		self = false;
		if (player) {
			Minecraft mc = Minecraft.getInstance();
			self = mc.player != null && ((PlayerRenderState) state).id == mc.player.getId();
		}
	}

	/** Ruestung mitfaerben? (durchsichtige Ruestung bleibt, wie sie ist) */
	public static boolean hurt() {
		return hurt && alpha >= 1f;
	}

	/** Stelle in der Treffer-Textur: die rote Zeile, solange das Teil mitleuchten soll. */
	public static int overlay(int overlay) {
		return hurt() ? net.minecraft.client.renderer.texture.OverlayTexture.pack(0, 3) : overlay;
	}

	/** Bei fast deckender Farbe wuerden Verzierungen als dunkle Flecken stehen bleiben. */
	public static boolean showTrim() {
		return alpha >= 1f && !(hurt && HitColor.wanted() >>> 24 < 90);
	}

	/** Verzierungen kennen die Treffer-Textur nicht: Farbe direkt hineinmischen. */
	public static int trim(int color) {
		if (!hurt()) {
			return color;
		}
		int c = HitColor.wanted(), a = c >>> 24, r = color & 0xFF000000;
		for (int s = 0; s < 24; s += 8) {
			r |= (color >>> s & 255) * (255 * a + (c >>> s & 255) * (255 - a)) / 65025 << s;
		}
		return r;
	}

	public static void endEntity() {
		hurt = false;
		alpha = 1f;
		player = false;
		self = false;
	}

	/** @return true, wenn das Ruestungsteil komplett ausgeblendet werden soll. */
	public static boolean beginPiece(EquipmentSlot slot) {
		alpha = 1f;
		if (slot == EquipmentSlot.HEAD && player && self && FirstEmote.hides(net.minecraft.client.Minecraft.getInstance().player.getId())) {
			return true;
		}
		if (!Settings.HIDE_ARMOR.enabled || !player) {
			return false;
		}
		int mode = Settings.ARMOR_TARGET.get(); // 0 nur ich, 1 nur andere, 2 alle
		boolean applies = mode == 2 || (mode == 0 && self) || (mode == 1 && !self);
		if (!applies) {
			return false;
		}
		boolean piece = switch (slot) {
			case HEAD -> Settings.ARMOR_HELMET.bool();
			case CHEST -> Settings.ARMOR_CHEST.bool();
			case LEGS -> Settings.ARMOR_LEGS.bool();
			case FEET -> Settings.ARMOR_BOOTS.bool();
			default -> false;
		};
		if (!piece) {
			return false;
		}
		float a = 1f - Settings.ARMOR_TRANSPARENCY.get() / 100f;
		if (a <= 0.03f) {
			return true;
		}
		alpha = a;
		return false;
	}

	public static void endPiece() {
		alpha = 1f;
	}
}
