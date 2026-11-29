package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.Cosmetics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Armband auch in der ersten Person am rechten Arm zeigen. */
@Mixin(AvatarRenderer.class)
public abstract class FirstPersonArmMixin {
	@Unique
	private static final ResourceLocation JX_WHITE = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/white.png");

	@Inject(method = "renderRightHand", at = @At("TAIL"))
	private void jx$armband(PoseStack pose, SubmitNodeCollector collector, int light, ResourceLocation skin, boolean sleeve, CallbackInfo ci) {
		RenderType type = RenderType.entityTranslucent(JX_WHITE);
		Cosmetics.firstPersonArm(pose, (p, geo) -> collector.submitCustomGeometry(p, type, geo::draw),
				((AvatarRenderer<?>) (Object) this).getModel().rightArm, light);
	}
}
