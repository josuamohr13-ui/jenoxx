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

	private ArmorContext() {}

	public static void beginEntity(HumanoidRenderState state) {
		alpha = 1f;
		player = state instanceof PlayerRenderState;
		self = false;
		if (player) {
			Minecraft mc = Minecraft.getInstance();
			self = mc.player != null && ((PlayerRenderState) state).id == mc.player.getId();
		}
	}

	public static void endEntity() {
		alpha = 1f;
		player = false;
		self = false;
	}

	/** @return true, wenn das Ruestungsteil komplett ausgeblendet werden soll. */
	public static boolean beginPiece(EquipmentSlot slot) {
		alpha = 1f;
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
