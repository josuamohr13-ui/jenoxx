package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.ShieldStatus;
import dev.jenoxx.client.TintBuffers;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shield Status (bis 1.21.3): eingefaerbte Schild-Kopien beim Zeichnen einfaerben. */
@Mixin(BlockEntityWithoutLevelRenderer.class)
public abstract class ItemStackRenderStateMixin {
	@Unique
	private static int jx$tint;

	@Inject(method = "renderByItem", at = @At("HEAD"))
	private void jx$find(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
						 CallbackInfo ci) {
		Integer c = ShieldStatus.TINTED.get(stack);
		jx$tint = c == null ? 0 : c;
	}

	@ModifyVariable(method = "renderByItem", at = @At("HEAD"), argsOnly = true)
	private MultiBufferSource jx$tintBuffers(MultiBufferSource buffers) {
		return jx$tint != 0 ? TintBuffers.wrap(buffers, jx$tint) : buffers;
	}
}
