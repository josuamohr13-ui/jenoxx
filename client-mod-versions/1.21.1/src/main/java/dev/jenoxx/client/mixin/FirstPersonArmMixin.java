package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jenoxx.client.Cosmetics;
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

/** Armband auch in der ersten Person am rechten Arm zeigen. */
@Mixin(PlayerRenderer.class)
public abstract class FirstPersonArmMixin {
	@Unique
	private static final ResourceLocation JX_WHITE = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/white.png");

	@Inject(method = "renderRightHand", at = @At("TAIL"))
	private void jx$armband(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, CallbackInfo ci) {
		VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(JX_WHITE));
		Cosmetics.firstPersonArm(pose, (p, geo) -> geo.draw(p.last(), vc), ((PlayerRenderer) (Object) this).getModel().rightArm, light);
	}
}
