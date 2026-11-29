package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.WavyCape;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Wavy Capes: eigener, wehender Umhang statt des starren Vanilla-Modells (ab 1.21.9 ueber den Submit-Collector). */
@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {
	private static final String SUBMIT = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I"
			+ "Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V";

	@Redirect(method = SUBMIT, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"),
			require = 0)
	private <S> void jenoxx$submit(SubmitNodeCollector collector, Model<? super S> model, S state, PoseStack pose, RenderType type,
								   int light, int overlay, int outline, ModelFeatureRenderer.CrumblingOverlay crumbling) {
		if (!(state instanceof AvatarRenderState avatar) || !WavyCape.submit(model, avatar, pose, collector, type, light, overlay)) {
			collector.submitModel(model, state, pose, type, light, overlay, outline, crumbling);
		}
	}

	/** JenoXx-Umhang (Cosmetics) ersetzt den normalen Umhang. */
	@org.spongepowered.asm.mixin.injection.Inject(method = SUBMIT, at = @org.spongepowered.asm.mixin.injection.At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$customCape(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector,
			int light, net.minecraft.client.renderer.entity.state.AvatarRenderState state, float yRot, float xRot, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (dev.jenoxx.client.Cosmetics.hidesVanillaCape(state.id)) {
			ci.cancel();
		}
	}
}
