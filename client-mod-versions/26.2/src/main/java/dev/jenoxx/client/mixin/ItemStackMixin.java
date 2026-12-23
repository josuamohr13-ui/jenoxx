package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ShulkerPreview;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** Shulker Preview: Inhalts-Raster als Tooltip-Bild. */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
	@Inject(method = "getTooltipImage()Ljava/util/Optional;", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$shulkerImage(CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
		Optional<TooltipComponent> img = ShulkerPreview.imageFor((ItemStack) (Object) this);
		if (img != null) {
			cir.setReturnValue(img);
		}
	}

	/** Shiny Pots: Traenke glaenzen wie verzauberte Items. */
	@Inject(method = "hasFoil()Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$shinyPots(CallbackInfoReturnable<Boolean> cir) {
		if (dev.jenoxx.client.ShinyPots.foil((ItemStack) (Object) this)) {
			cir.setReturnValue(true);
		}
	}
}
