package dev.jenoxx.client.mixin;

import dev.jenoxx.client.InventoryTools;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Inventory: Suche abdunkeln, Schloss-Symbole und gesperrte Slots nicht anklickbar. */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
	/** Shiny Pots: Hintergrund in Trankfarbe hinter dem Item. */
	@Inject(method = "extractSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/inventory/Slot;II)V",
			at = @At("HEAD"), require = 0)
	private void jenoxx$shinyPots(GuiGraphicsExtractor g, Slot slot, int mx, int my, CallbackInfo ci) {
		dev.jenoxx.client.ShinyPots.slot(g, slot);
	}

	@Inject(method = "extractSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/inventory/Slot;II)V",
			at = @At("TAIL"), require = 0)
	private void jenoxx$slotOverlay(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		InventoryTools.slotOverlay((AbstractContainerScreen<?>) (Object) this, g, slot);
		dev.jenoxx.client.ChestSearch.slotOverlay((AbstractContainerScreen<?>) (Object) this, g, slot);
	}

	@Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$lockedClick(Slot slot, int slotId, int button, ContainerInput type, CallbackInfo ci) {
		if (InventoryTools.blockClick((AbstractContainerScreen<?>) (Object) this, slot, button, type)) {
			ci.cancel();
		}
	}
}
