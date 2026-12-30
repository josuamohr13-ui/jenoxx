package dev.jenoxx.client.mixin;

import dev.jenoxx.client.NoFog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * No Fog, Clear Water und Clear Lava: die berechneten Nebel-Abstaende anpassen.
 * Niedrige Prioritaet = wir sind vor Sodium dran, das sich die Werte an derselben Stelle merkt.
 */
@Mixin(value = FogRenderer.class, priority = 500)
public abstract class FogRendererMixin {
	@ModifyVariable(method = "setupFog(Lnet/minecraft/client/Camera;IZLnet/minecraft/client/DeltaTracker;FLnet/minecraft/client/multiplayer/ClientLevel;)Lorg/joml/Vector4f;",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"),
			require = 0)
	private FogData jenoxx$noFog(FogData data) {
		NoFog.apply(Minecraft.getInstance().gameRenderer.getMainCamera(), data);
		return data;
	}
}
