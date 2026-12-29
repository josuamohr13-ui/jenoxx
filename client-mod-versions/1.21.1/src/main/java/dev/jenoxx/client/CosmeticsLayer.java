package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** Haengt die JenoXx-Cosmetics an den Spieler-Renderer (die eigentliche Arbeit macht Cosmetics). 1.21/1.21.1: direkt am Entity. */
public final class CosmeticsLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
	private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/atlas.png");

	public CosmeticsLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
		super(parent);
	}

	private static RenderType type(ResourceLocation texture, int kind) {
		ResourceLocation t = texture == null ? WHITE : texture;
		return kind == Take.GLOW ? RenderType.entityNoOutline(t) : RenderType.entityTranslucent(t);
	}

	@Override
	@SuppressWarnings("unchecked")
	public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float limbSwing,
					   float limbSwingAmount, float partialTick, float ageInTicks, float yRot, float xRot) {
		if (p.isInvisible() && CosmeticTiles.of(p.getId()) == null) {
			return;
		}
		PlayerModel<AbstractClientPlayer> m = getParentModel();
		List<Runnable>[] late = new List[]{null, null};
		Cosmetics.render(p.getId(), pose, new Cosmetics.Sink() {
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
		}, null, m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg,
				ageInTicks, limbSwingAmount, capeMotion(p, partialTick), light);
	}

	/** Umhang-Physik wie im Minecraft-CapeLayer von 1.21/1.21.1. */
	private static Cosmetics.CapeMotion capeMotion(AbstractClientPlayer p, float pt) {
		double dx = Mth.lerp(pt, p.xCloakO, p.xCloak) - Mth.lerp(pt, p.xo, p.getX());
		double dy = Mth.lerp(pt, p.yCloakO, p.yCloak) - Mth.lerp(pt, p.yo, p.getY());
		double dz = Mth.lerp(pt, p.zCloakO, p.zCloak) - Mth.lerp(pt, p.zo, p.getZ());
		float body = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);
		double sin = Mth.sin(body * ((float) Math.PI / 180F));
		double cos = -Mth.cos(body * ((float) Math.PI / 180F));
		float flap = Mth.clamp((float) dy * 10.0F, -6.0F, 32.0F);
		float lean = Mth.clamp((float) (dx * sin + dz * cos) * 100.0F, 0.0F, 150.0F);
		float lean2 = Mth.clamp((float) (dx * cos - dz * sin) * 100.0F, -20.0F, 20.0F);
		float bob = Mth.lerp(pt, p.oBob, p.bob);
		flap += Mth.sin(Mth.lerp(pt, p.walkDistO, p.walkDist) * 6.0F) * 32.0F * bob;
		if (p.isCrouching()) {
			flap += 25.0F;
		}
		return new Cosmetics.CapeMotion(lean, flap, lean2);
	}
}
