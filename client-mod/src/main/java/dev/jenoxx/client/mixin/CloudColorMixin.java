package dev.jenoxx.client.mixin;

import dev.jenoxx.client.CustomSky;
import net.minecraft.client.renderer.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Custom Sky: Wolken in der Farbe der Himmels-Vorlage. */
@Mixin(CloudRenderer.class)
public abstract class CloudColorMixin {
	@ModifyVariable(method = "render(ILnet/minecraft/client/CloudStatus;FLorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/world/phys/Vec3;F)V", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private int jenoxx$cloudColor(int color) {
		return CustomSky.active() ? CustomSky.clouds(color) : color;
	}
}
