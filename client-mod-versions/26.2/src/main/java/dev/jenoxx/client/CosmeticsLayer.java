package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;

/** Haengt die JenoXx-Cosmetics an den Spieler-Renderer (die eigentliche Arbeit macht Cosmetics). Ab 1.21.9: Geometrie wird eingereicht. */
public final class CosmeticsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final Identifier WHITE = Identifier.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/white.png");

	public CosmeticsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState st, float yRot, float xRot) {
		if (st.isInvisible) {
			return;
		}
		PlayerModel m = getParentModel();
		RenderType type = RenderTypes.entityTranslucent(WHITE);
		Cosmetics.render(st.id, pose, (ps, geo) -> collector.submitCustomGeometry(ps, type, geo::draw), m.root(), m.head, m.body,
				m.rightArm, m.leftArm, m.rightLeg, m.leftLeg, st.ageInTicks, st.walkAnimationSpeed,
				new Cosmetics.CapeMotion(st.capeLean, st.capeFlap, st.capeLean2), light);
	}
}

