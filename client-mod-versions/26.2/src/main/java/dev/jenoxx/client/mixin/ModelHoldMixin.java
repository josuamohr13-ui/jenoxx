package dev.jenoxx.client.mixin;

import dev.jenoxx.client.MeshHold;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FPS Boost: weiter entfernte Modelle nicht in jedem Bild neu berechnen (MeshHold). */
@Mixin(ModelFeatureRenderer.class)
public abstract class ModelHoldMixin extends RenderTypeFeatureRenderer<ModelFeatureRenderer.Submit<?>> {
	@Inject(method = "prepareModel", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$held(ModelFeatureRenderer.Submit<?> m, CallbackInfo ci) {
		if (MeshHold.draw(m.state(), m.model(), m.renderType(), getVertexBuilder(m.renderType()), m.pose(), m.lightCoords(), m.overlayCoords(), m.tintedColor(), m.sprite(), m.sheetedDecalPose() == null)) {
			ci.cancel();
		}
	}

	@Inject(method = "prepareModel", at = @At("RETURN"), require = 0)
	private void jenoxx$keep(ModelFeatureRenderer.Submit<?> m, CallbackInfo ci) {
		MeshHold.keep(getVertexBuilder(m.renderType()), m.pose(), m.lightCoords(), m.overlayCoords());
	}
}
