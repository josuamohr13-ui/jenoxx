package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.ShieldStatus;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shield Status (bis 1.21.3): Schild in der Hand gruen/rot - eingefaerbte Kopie zeichnen. */
@Mixin(ItemRenderer.class)
public abstract class ShieldTintMixin {
	@Unique
	private static boolean jx$busy;

	@Inject(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
			at = @At("HEAD"), cancellable = true)
	private void jx$tintShield(LivingEntity entity, ItemStack stack, ItemDisplayContext ctx, boolean left, PoseStack pose,
							   MultiBufferSource buffers, Level level, int light, int overlay, int seed, CallbackInfo ci) {
		if (jx$busy) {
			return;
		}
		int color = ShieldStatus.tintColor(entity, stack, ctx);
		if (color != 0) {
			jx$busy = true;
			try {
				((ItemRenderer) (Object) this).renderStatic(entity, ShieldStatus.tinted(stack, color), ctx, left, pose, buffers, level, light, overlay, seed);
			} finally {
				jx$busy = false;
			}
			ci.cancel();
		}
	}
}
