package dev.jenoxx.client.mixin;

import dev.jenoxx.client.NoFog;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** No Fog: die berechneten Nebel-Abstaende anpassen, bevor sie an die GPU gehen (ab 1.21.6). */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	@ModifyArgs(method = "updateBuffer(Lnet/minecraft/client/renderer/fog/FogData;)V",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"),
			require = 0)
	private void jenoxx$noFog(Args args, net.minecraft.client.renderer.fog.FogData data) {
		NoFog.apply(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera(), args);
	}
}
