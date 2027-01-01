package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.jenoxx.client.HudPicture;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FPS Boost: leuchtet gerade niemand, ist das Bild mit den Umrissen leer und muss nicht ueber den ganzen Schirm gelegt werden. */
@Mixin(LevelRenderer.class)
public abstract class OutlineSkipMixin {
	@Unique
	private boolean jenoxx$glow = true;

	@Inject(method = "extractVisibleEntities", at = @At("RETURN"), require = 0)
	private void jenoxx$glowing(Camera camera, Frustum frustum, DeltaTracker delta, LevelRenderState state, CallbackInfo ci) {
		jenoxx$glow = state.haveGlowingEntities;
	}

	@WrapOperation(method = "doEntityOutline", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitAndBlendToTexture(Lcom/mojang/blaze3d/textures/GpuTextureView;)V"), require = 0)
	private void jenoxx$outline(RenderTarget t, GpuTextureView to, Operation<Void> original) {
		if (jenoxx$glow || !HudPicture.direct) {
			original.call(t, to);
		}
	}
}
