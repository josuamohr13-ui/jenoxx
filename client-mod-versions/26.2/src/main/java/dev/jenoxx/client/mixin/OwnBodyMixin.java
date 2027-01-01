package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.jenoxx.client.FirstEmote;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Eigenes Emote in der Ich-Ansicht: den eigenen Koerper mitzeichnen, den laesst Minecraft dort sonst weg. */
@Mixin(net.minecraft.client.renderer.extract.LevelExtractor.class)
public abstract class OwnBodyMixin {
	@ModifyExpressionValue(method = "extractVisibleEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;isDetached()Z"), require = 0)
	private boolean jenoxx$ownBody(boolean detached) {
		return detached || FirstEmote.on();
	}
}
