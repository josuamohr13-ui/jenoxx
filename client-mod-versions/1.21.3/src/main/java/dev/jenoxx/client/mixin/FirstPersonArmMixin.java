package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jenoxx.client.Cosmetics;
import dev.jenoxx.client.SkinLayers3D;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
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

	@Unique
	private boolean jx$sleeve3d;

	/** Flachen Aermel ausblenden, wenn er gleich als 3D-Aermel gezeichnet wird. */
	@Inject(method = "renderHand", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"))
	private void jx$flatSleeve(PoseStack pose, MultiBufferSource buffers, int light, ResourceLocation skin, ModelPart arm, boolean sleeve, CallbackInfo ci) {
		jx$sleeve3d = sleeve && SkinLayers3D.firstPersonReady(skin);
		if (jx$sleeve3d) {
			PlayerModel m = ((PlayerRenderer) (Object) this).getModel();
			m.leftSleeve.visible = false;
			m.rightSleeve.visible = false;
		}
	}

	@Inject(method = "renderHand", at = @At("TAIL"))
	private void jx$sleeve3d(PoseStack pose, MultiBufferSource buffers, int light, ResourceLocation skin, ModelPart arm, boolean sleeve, CallbackInfo ci) {
		if (jx$sleeve3d) {
			jx$sleeve3d = false;
			SkinLayers3D.firstPersonSleeve(pose, buffers, light, skin, arm, arm == ((PlayerRenderer) (Object) this).getModel().rightArm);
		}
	}

	@Inject(method = "renderRightHand", at = @At("TAIL"))
	private void jx$armband(PoseStack pose, MultiBufferSource buffers, int light, ResourceLocation skin, boolean sleeve, CallbackInfo ci) {
		VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(JX_WHITE));
		Cosmetics.firstPersonArm(pose, (p, geo) -> geo.draw(p.last(), vc), ((PlayerRenderer) (Object) this).getModel().rightArm, light);
	}
}
