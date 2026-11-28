package dev.jenoxx.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Inventory: Zugriff auf Position, Groesse und den Slot unter der Maus. */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
	@Accessor("leftPos")
	int jenoxx$left();

	@Accessor("topPos")
	int jenoxx$top();

	@Accessor("imageWidth")
	int jenoxx$width();

	@Accessor("imageHeight")
	int jenoxx$height();

	@Accessor("hoveredSlot")
	Slot jenoxx$hovered();
}
