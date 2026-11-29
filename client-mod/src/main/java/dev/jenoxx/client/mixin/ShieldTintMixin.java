package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ShieldStatus;
import dev.jenoxx.client.ShieldTintHolder;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shield Status: Schild in der Hand gruen/rot - Farbe an den Render-State haengen, Vorderseite in Banner-Farbe. */
@Mixin(ItemModelResolver.class)
public abstract class ShieldTintMixin {
	@Unique
	private static boolean jx$busy;

	@Inject(method = "updateForTopItem", at = @At("HEAD"), cancellable = true)
	private void jx$tintShield(ItemStackRenderState state, ItemStack stack, ItemDisplayContext ctx, boolean left, Level level,
							   LivingEntity entity, int seed, CallbackInfo ci) {
		if (jx$busy) {
			return;
		}
		int color = ShieldStatus.tintColor(entity, stack, ctx);
		((ShieldTintHolder) state).jx$setTint(color);
		if (color != 0) {
			jx$busy = true;
			try {
				((ItemModelResolver) (Object) this).updateForTopItem(state, ShieldStatus.tinted(stack, color), ctx, left, level, entity, seed);
			} finally {
				jx$busy = false;
			}
			ci.cancel();
		}
	}
}
