package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

/** Drop Stack: eine Taste wirft den ganzen Stapel (im Spiel: ausgewaehlter Slot, im Inventar: Slot unter der Maus). */
public final class DropStack {
	private DropStack() {}

	/** Hotkey im Spiel (kein Menue offen). */
	public static void inGame() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.isSpectator()) {
			return;
		}
		if (InventoryTools.blockDrop(mc.player)) {
			return; // gesperrter Slot
		}
		if (mc.player.drop(true)) {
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
		mc.gameMode.handleContainerInput(screen.getMenu().containerId, slot.index, 1, ContainerInput.THROW, mc.player);
		return true;
	}
}
