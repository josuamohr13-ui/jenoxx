package dev.jenoxx.client.mixin;

import dev.jenoxx.client.CustomInventory;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Custom Inventory: Titel ("Inventar", "Truhe" ...) auf dunklen Themen hell. */
@Mixin({AbstractContainerScreen.class, CreativeModeInventoryScreen.class, net.minecraft.client.gui.screens.inventory.InventoryScreen.class})
public abstract class ContainerLabelMixin {
	@ModifyConstant(method = "extractLabels(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V",
			constant = {@Constant(intValue = 4210752), @Constant(intValue = -12566464)}, require = 0)
	private int jenoxx$labelColor(int original) {
		return CustomInventory.labelColor(original);
	}
}
