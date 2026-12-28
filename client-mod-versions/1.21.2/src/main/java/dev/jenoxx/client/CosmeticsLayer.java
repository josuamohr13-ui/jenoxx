package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.resources.ResourceLocation;

/** Haengt die JenoXx-Cosmetics an den Spieler-Renderer (die eigentliche Arbeit macht Cosmetics). */
public final class CosmeticsLayer extends RenderLayer<PlayerRenderState, PlayerModel> {
	private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/atlas.png");

	public CosmeticsLayer(RenderLayerParent<PlayerRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void render(PoseStack pose, MultiBufferSource buffers, int light, PlayerRenderState st, float yRot, float xRot) {
		if (st.isInvisible && CosmeticTiles.of(st.id) == null) {
			return;
		}
		PlayerModel m = getParentModel();
		Cosmetics.render(st.id, pose, new Cosmetics.Sink() {
			@Override
			public void submit(PoseStack ps, Cosmetics.Geometry geo) {
				geo.draw(ps.last(), buffers.getBuffer(RenderType.entityTranslucent(WHITE)));
			}

			@Override
			public void submit(PoseStack ps, ResourceLocation texture, Cosmetics.Geometry geo) {
				geo.draw(ps.last(), buffers.getBuffer(RenderType.entityTranslucent(texture)));
			}
		}, m.root(), m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg,
				st.ageInTicks, st.walkAnimationSpeed, new Cosmetics.CapeMotion(st.capeLean, st.capeFlap, st.capeLean2), light);
	}
}
