package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.Cosmetics;
import dev.jenoxx.client.SkinLayers3D;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Armband auch in der ersten Person am rechten Arm zeigen; 3D-Aermel (3D Skin Layers) an der Hand. */
@Mixin(AvatarRenderer.class)
public abstract class FirstPersonArmMixin {
	@Unique
	private static final Identifier JX_WHITE = Identifier.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/white.png");

	@Unique
	private boolean jx$sleeve3d;

	/** Flachen Aermel ausblenden, wenn er gleich als 3D-Aermel gezeichnet wird. */
	@Inject(method = "renderHand", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart(Lnet/minecraft/client/model/geom/ModelPart;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IILnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V"))
	private void jx$flatSleeve(PoseStack pose, SubmitNodeCollector collector, int light, Identifier skin, ModelPart arm, boolean sleeve, CallbackInfo ci) {
		jx$sleeve3d = sleeve && SkinLayers3D.firstPersonReady(skin);
		if (jx$sleeve3d) {
			var m = ((AvatarRenderer<?>) (Object) this).getModel();
			m.leftSleeve.visible = false;
			m.rightSleeve.visible = false;
		}
	}

	@Inject(method = "renderHand", at = @At("TAIL"))
	private void jx$sleeve3d(PoseStack pose, SubmitNodeCollector collector, int light, Identifier skin, ModelPart arm, boolean sleeve, CallbackInfo ci) {
		if (jx$sleeve3d) {
			jx$sleeve3d = false;
			SkinLayers3D.firstPersonSleeve(pose, collector, light, skin, arm, arm == ((AvatarRenderer<?>) (Object) this).getModel().rightArm);
		}
	}

	@Inject(method = "renderRightHand", at = @At("TAIL"))
	private void jx$armband(PoseStack pose, SubmitNodeCollector collector, int light, Identifier skin, boolean sleeve, CallbackInfo ci) {
		RenderType type = RenderTypes.entityTranslucent(JX_WHITE);
		Cosmetics.firstPersonArm(pose, (p, geo) -> collector.submitCustomGeometry(p, type, geo::draw),
				((AvatarRenderer<?>) (Object) this).getModel().rightArm, light);
	}
}
