package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.ResourceLocation;

/** Haengt die JenoXx-Cosmetics an den Spieler-Renderer (die eigentliche Arbeit macht Cosmetics). Ab 1.21.9: Geometrie wird eingereicht. */
public final class CosmeticsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/atlas.png");

	public CosmeticsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	private static RenderType type(ResourceLocation texture, int kind) {
		ResourceLocation t = texture == null ? WHITE : texture;
		return kind == Take.GLOW ? RenderType.entityNoOutline(t) : RenderType.entityTranslucent(t);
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
				collector.submitCustomGeometry(ps, RenderType.entityTranslucent(WHITE), geo::draw);
			}

			@Override
			public void submit(PoseStack ps, ResourceLocation texture, Cosmetics.Geometry geo) {
				collector.submitCustomGeometry(ps, RenderType.entityTranslucent(texture), geo::draw);
			}

			@Override
			public void layer(PoseStack ps, ResourceLocation texture, int kind, Cosmetics.Geometry geo) {
				collector.order(kind == Take.SOLID ? 0 : kind + 8).submitCustomGeometry(ps, type(texture, kind), geo::draw);
			}
		}, m.root(), m.head, m.body,
				m.rightArm, m.leftArm, m.rightLeg, m.leftLeg, st.ageInTicks, st.walkAnimationSpeed,
				new Cosmetics.CapeMotion(st.capeLean, st.capeFlap, st.capeLean2), light);
	}
}
