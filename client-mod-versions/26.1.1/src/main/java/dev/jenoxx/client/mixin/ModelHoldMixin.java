package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jenoxx.client.MeshHold;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FPS Boost: weiter entfernte Modelle nicht in jedem Bild neu berechnen (MeshHold). */
@Mixin(ModelFeatureRenderer.class)
public abstract class ModelHoldMixin {
	@Inject(method = "renderModel", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$held(SubmitNodeStorage.ModelSubmit<?> m, RenderType type, VertexConsumer to, OutlineBufferSource outline, MultiBufferSource.BufferSource crumbling, CallbackInfo ci) {
		if (MeshHold.draw(m.state(), m.model(), type, to, m.pose(), m.lightCoords(), m.overlayCoords(), m.tintedColor(), m.sprite(), m.outlineColor() == 0 && m.crumblingOverlay() == null)) {
			ci.cancel();
		}
	}

	@Inject(method = "renderModel", at = @At("RETURN"), require = 0)
	private void jenoxx$keep(SubmitNodeStorage.ModelSubmit<?> m, RenderType type, VertexConsumer to, OutlineBufferSource outline, MultiBufferSource.BufferSource crumbling, CallbackInfo ci) {
		MeshHold.keep(to, m.pose(), m.lightCoords(), m.overlayCoords());
	}
}
