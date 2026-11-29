package dev.jenoxx.client.mixin;

import dev.jenoxx.client.InventoryTools;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Inventory: gesperrte Slots auch im Kreativ-Inventar (das hat eine eigene Klick-Methode). */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin {
	@Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$lockedClick(Slot slot, int slotId, int button, ContainerInput type, CallbackInfo ci) {
		if (InventoryTools.blockClick((AbstractContainerScreen<?>) (Object) this, slot, button, type)) {
			ci.cancel();
		}
	}
}
