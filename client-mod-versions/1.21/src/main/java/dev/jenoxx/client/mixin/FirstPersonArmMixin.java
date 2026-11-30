package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jenoxx.client.Cosmetics;
import dev.jenoxx.client.SkinLayers3D;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Armband auch in der ersten Person am rechten Arm zeigen; 3D-Aermel (3D Skin Layers) an der Hand. */
@Mixin(PlayerRenderer.class)
public abstract class FirstPersonArmMixin {
	@Unique
	private static final ResourceLocation JX_WHITE = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/white.png");

	/** Der flache Aermel (zweiter render-Aufruf) wird durch den 3D-Aermel ersetzt, wenn 3D Skin Layers das will. */
	@org.spongepowered.asm.mixin.injection.Redirect(method = "renderHand", at = @At(value = "INVOKE", ordinal = 1,
			target = "Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"))
	private void jx$sleeve(ModelPart sleeve, PoseStack pose, VertexConsumer vc, int light, int overlay,
						   PoseStack pose0, MultiBufferSource buffers, int light0, AbstractClientPlayer player, ModelPart arm, ModelPart sleeve0) {
		ResourceLocation tex = player.getSkin().texture();
		if (SkinLayers3D.firstPersonReady(tex)) {
			SkinLayers3D.firstPersonSleeve(pose, buffers, light, tex, arm, arm == ((PlayerRenderer) (Object) this).getModel().rightArm);
		} else {
			sleeve.render(pose, vc, light, overlay);
		}
	}

	@Inject(method = "renderRightHand", at = @At("TAIL"))
	private void jx$armband(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, CallbackInfo ci) {
		VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(JX_WHITE));
		Cosmetics.firstPersonArm(pose, (p, geo) -> geo.draw(p.last(), vc), ((PlayerRenderer) (Object) this).getModel().rightArm, light);
	}
}
