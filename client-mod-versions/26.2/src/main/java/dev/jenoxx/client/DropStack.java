package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

/** Drop Stack: eine Taste wirft den ganzen Stapel (im Spiel: ausgewaehlter Slot, im Inventar: Slot unter der Maus). */
public final class DropStack {
	private DropStack() {}

	private static int askedSlot = -2;
	private static long askedAt;

	/** Werkzeug, Waffen und Ruestung erst beim zweiten Druck (innerhalb von 1,5 s) wegwerfen. */
	private static boolean sure(net.minecraft.world.item.ItemStack s, int slot) {
		if (!Settings.DS_SAFE.bool() || !s.isDamageableItem()) {
			return true;
		}
		long now = System.currentTimeMillis();
		if (askedSlot == slot && now - askedAt < 1500) {
			askedSlot = -2;
			return true;
		}
		askedSlot = slot;
		askedAt = now;
		Minecraft.getInstance().gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal("Press again to drop " + s.getHoverName().getString()), false);
		return false;
	}

	/** Hotkey im Spiel (kein Menue offen). */
	public static void inGame() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.isSpectator()) {
			return;
		}
		if (InventoryTools.blockDrop(mc.player)) {
			return; // gesperrter Slot
		}
		if (!sure(mc.player.getMainHandItem(), -1)) {
			return;
		}
		if (mc.player.drop(true) && Settings.DS_SWING.bool()) {
			mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
		}
	}

	/** Im Inventar: ganzen Stapel des Slots unter der Maus werfen. */
	public static boolean inInventory(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen, Slot slot) {
		Minecraft mc = Minecraft.getInstance();
		if (!Settings.DROP_STACK.enabled || !Settings.DS_INV.bool() || slot == null || !slot.hasItem()
				|| mc.player == null || mc.gameMode == null || InventoryTools.isLocked(slot)) {
			return false;
		}
		if (!sure(slot.getItem(), slot.index)) {
			return true;
		}
		mc.gameMode.handleContainerInput(screen.getMenu().containerId, slot.index, 1, ContainerInput.THROW, mc.player);
		return true;
	}
}
