package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ShieldStatus;
import net.minecraft.client.renderer.special.ShieldSpecialRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Shield Status: Farbe des Schild-Modells (Argument "Tint" beim Einreichen, -1 = weiss). */
@Mixin(ShieldSpecialRenderer.class)
public abstract class ShieldRendererMixin {
	@ModifyArg(method = "submit(Lnet/minecraft/core/component/DataComponentMap;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IIZI)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart"), index = 8)
	private int jx$tint(int tint) {
		return ShieldStatus.renderTint != 0 ? ShieldStatus.multiplier(ShieldStatus.renderTint) : tint;
	}

	@ModifyArg(method = "submit(Lnet/minecraft/core/component/DataComponentMap;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IIZI)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart"), index = 3)
	private int jx$light(int light) {
		return ShieldStatus.light(light); // eingefaerbt: leuchtet
	}
}
