package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.resources.ResourceLocation;

/** Haengt die JenoXx-Cosmetics an den Spieler-Renderer (die eigentliche Arbeit macht Cosmetics). */
public final class CosmeticsLayer extends RenderLayer<PlayerRenderState, PlayerModel> {
	private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/white.png");

	public CosmeticsLayer(RenderLayerParent<PlayerRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void render(PoseStack pose, MultiBufferSource buffers, int light, PlayerRenderState st, float yRot, float xRot) {
		if (st.isInvisible) {
			return;
		}
		PlayerModel m = getParentModel();
		VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
		Cosmetics.render(st.id, pose, (p, geo) -> geo.draw(p.last(), vc), m.root(), m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg,
				st.ageInTicks, st.walkAnimationSpeed, new Cosmetics.CapeMotion(st.capeLean, st.capeFlap, st.capeLean2), light);
	}
}
