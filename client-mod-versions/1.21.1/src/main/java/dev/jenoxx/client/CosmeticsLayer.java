package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/** Haengt die JenoXx-Cosmetics an den Spieler-Renderer (die eigentliche Arbeit macht Cosmetics). 1.21/1.21.1: direkt am Entity. */
public final class CosmeticsLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
	private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/white.png");

	public CosmeticsLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
		super(parent);
	}

	@Override
	public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float limbSwing,
					   float limbSwingAmount, float partialTick, float ageInTicks, float yRot, float xRot) {
		if (p.isInvisible()) {
			return;
		}
		PlayerModel<AbstractClientPlayer> m = getParentModel();
		VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
		Cosmetics.render(p.getId(), pose, (ps, geo) -> geo.draw(ps.last(), vc), null, m.head, m.body, m.rightArm, m.leftArm,
				ageInTicks, limbSwingAmount, light);
	}
}
