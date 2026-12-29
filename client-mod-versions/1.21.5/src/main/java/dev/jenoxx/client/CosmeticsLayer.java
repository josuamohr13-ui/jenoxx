package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** Haengt die JenoXx-Cosmetics an den Spieler-Renderer (die eigentliche Arbeit macht Cosmetics). */
public final class CosmeticsLayer extends RenderLayer<PlayerRenderState, PlayerModel> {
	private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/atlas.png");

	public CosmeticsLayer(RenderLayerParent<PlayerRenderState, PlayerModel> parent) {
		super(parent);
	}

	private static RenderType type(ResourceLocation texture, int kind) {
		ResourceLocation t = texture == null ? WHITE : texture;
		return kind == Take.GLOW ? RenderType.entityNoOutline(t) : RenderType.entityTranslucent(t);
	}

	@Override
	@SuppressWarnings("unchecked")
	public void render(PoseStack pose, MultiBufferSource buffers, int light, PlayerRenderState st, float yRot, float xRot) {
		if (st.isInvisible && CosmeticTiles.of(st.id) == null) {
			return;
		}
		PlayerModel m = getParentModel();
		List<Runnable>[] late = new List[]{null, null};
		Cosmetics.render(st.id, pose, new Cosmetics.Sink() {
			@Override
			public void submit(PoseStack ps, Cosmetics.Geometry geo) {
				geo.draw(ps.last(), buffers.getBuffer(RenderType.entityTranslucent(WHITE)));
			}

			@Override
			public void submit(PoseStack ps, ResourceLocation texture, Cosmetics.Geometry geo) {
				geo.draw(ps.last(), buffers.getBuffer(RenderType.entityTranslucent(texture)));
			}

			@Override
			public void layer(PoseStack ps, ResourceLocation texture, int kind, Cosmetics.Geometry geo) {
				if (kind == Take.SOLID) {
					geo.draw(ps.last(), buffers.getBuffer(type(texture, kind)));
					return;
				}
				PoseStack.Pose at = ps.last().copy();
				List<Runnable> l = late[kind - 1] == null ? late[kind - 1] = new ArrayList<>() : late[kind - 1];
				l.add(() -> geo.draw(at, buffers.getBuffer(type(texture, kind))));
			}

			@Override
			public void end() {
				for (List<Runnable> l : late) {
					if (l != null) {
						l.forEach(Runnable::run);
					}
				}
			}
		}, m.root(), m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg,
				st.ageInTicks, st.walkAnimationSpeed, new Cosmetics.CapeMotion(st.capeLean, st.capeFlap, st.capeLean2), light);
	}
}
