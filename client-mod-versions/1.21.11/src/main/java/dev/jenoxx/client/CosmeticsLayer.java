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
	private static final Identifier WHITE = Identifier.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/atlas.png");

	public CosmeticsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	private static RenderType type(Identifier texture, int kind) {
		Identifier t = texture == null ? WHITE : texture;
		return kind == Take.GLOW ? RenderTypes.entityNoOutline(t) : RenderTypes.entityTranslucent(t);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState st, float yRot, float xRot) {
		if (st.isInvisible && CosmeticTiles.of(st.id) == null) {
			return;
		}
		PlayerModel m = getParentModel();
		Cosmetics.render(st.id, pose, new Cosmetics.Sink() {
			@Override
			public void submit(PoseStack ps, Cosmetics.Geometry geo) {
				collector.submitCustomGeometry(ps, RenderTypes.entityTranslucent(WHITE), geo::draw);
			}

			@Override
			public void submit(PoseStack ps, Identifier texture, Cosmetics.Geometry geo) {
				collector.submitCustomGeometry(ps, RenderTypes.entityTranslucent(texture), geo::draw);
			}

			@Override
			public void layer(PoseStack ps, Identifier texture, int kind, Cosmetics.Geometry geo) {
				collector.order(kind == Take.SOLID ? 0 : kind + 8).submitCustomGeometry(ps, type(texture, kind), geo::draw);
			}
		}, m.root(), m.head, m.body,
				m.rightArm, m.leftArm, m.rightLeg, m.leftLeg, st.ageInTicks, st.walkAnimationSpeed,
				new Cosmetics.CapeMotion(st.capeLean, st.capeFlap, st.capeLean2), light);
	}
}

