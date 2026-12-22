package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;

/**
 * Light Overlay: markiert Felder, auf denen Monster spawnen koennen (rot) oder nicht (gruen).
 * Gelb = erst in der Nacht moeglich. Die Felder werden alle paar Ticks neu berechnet.
 */
public final class LightOverlay {
	public static boolean ran;

	private static final byte SAFE = 0;
	private static final byte SPAWN = 1;
	private static final byte NIGHT = 2;

	private static int[] xs = new int[0];
	private static int[] ys = new int[0];
	private static int[] zs = new int[0];
	private static byte[] kind = new byte[0];
	private static int count;
	private static int ticks;

	private LightOverlay() {}

	public static void tick(Minecraft mc) {
		if (!Settings.LIGHT_OVERLAY.enabled || mc.level == null || mc.player == null) {
			count = 0;
			return;
		}
		if (++ticks < Settings.LO_UPDATE.get()) {
			return;
		}
		ticks = 0;
		scan(mc);
	}

	private static boolean emptySpace(ClientLevel level, BlockPos pos, BlockState state) {
		return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
	}

	private static void scan(Minecraft mc) {
		ClientLevel level = mc.level;
		DimensionType dim = level.dimensionType();
		int blockLimit = dim.monsterSpawnBlockLightLimit();
		int maxTest = dim.monsterSpawnLightTest().maxInclusive();
		int skyDarken = level.getSkyDarken();
		boolean thunder = level.isThundering();
		boolean night = Settings.LO_NIGHT.bool();
		int r = Settings.LO_RADIUS.get();
		int vr = Settings.LO_HEIGHT.get();
		BlockPos center = mc.player.blockPosition();

		int cap = (2 * r + 1) * (2 * r + 1) * (2 * vr + 1);
		if (xs.length < cap) {
			xs = new int[cap];
			ys = new int[cap];
			zs = new int[cap];
			kind = new byte[cap];
		}
		int n = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (dx * dx + dz * dz > r * r) {
					continue;
				}
				for (int dy = -vr; dy <= vr; dy++) {
					int x = center.getX() + dx;
					int y = center.getY() + dy;
					int z = center.getZ() + dz;
					pos.set(x, y, z);
					BlockState state = level.getBlockState(pos);
					if (!emptySpace(level, pos, state)) {
						continue;
					}
					below.set(x, y - 1, z);
					BlockState floor = level.getBlockState(below);
					if (!floor.isFaceSturdy(level, below, Direction.UP) || floor.getLightEmission() >= 14
							|| floor.is(Blocks.BEDROCK) || floor.is(Blocks.BARRIER)) {
						continue;
					}
					above.set(x, y + 1, z);
					if (!emptySpace(level, above, level.getBlockState(above))) {
						continue;
					}
					int block = level.getBrightness(LightLayer.BLOCK, pos);
					int sky = level.getBrightness(LightLayer.SKY, pos);
					boolean blockOk = blockLimit >= 15 || block <= blockLimit;
					int raw = Math.max(block, sky - (thunder ? 10 : skyDarken));
					byte k;
					if (blockOk && raw <= maxTest) {
						k = SPAWN;
					} else if (night && blockOk && Math.max(block, sky - 11) <= maxTest) {
						k = NIGHT;
					} else {
						k = SAFE;
					}
					xs[n] = x;
					ys[n] = y;
					zs[n] = z;
					kind[n] = k;
					n++;
				}
			}
		}
		count = n;
	}

	private static float[] color(byte k) {
		boolean alt = Settings.LO_COLORS.get() == 1;
		return switch (k) {
			case SPAWN -> alt ? new float[]{1f, 0.55f, 0f} : new float[]{1f, 0.18f, 0.18f};
			case NIGHT -> new float[]{1f, 0.88f, 0.2f};
			default -> alt ? new float[]{0.25f, 0.55f, 1f} : new float[]{0.2f, 0.9f, 0.35f};
		};
	}

	public static void render(WorldCtx ctx) {
		if (ctx.matrixStack() != null && ctx.consumers() != null) {
			WorldBoxes.render(ctx.matrixStack(), ctx.consumers(), ctx.camera().position());
		}
		if (!Settings.LIGHT_OVERLAY.enabled || count == 0) {
			return;
		}
		PoseStack pose = ctx.matrixStack();
		MultiBufferSource src = ctx.consumers();
		if (pose == null || src == null) {
			return;
		}
		ran = true;
		Vec3 cam = ctx.camera().position();
		float alpha = Settings.LO_ALPHA.get() / 100f;
		int style = Settings.LO_STYLE.get();
		pose.pushPose();
		pose.translate(-cam.x, -cam.y, -cam.z);
		for (int i = 0; i < count; i++) {
			float[] c = color(kind[i]);
			double x = xs[i];
			double y = ys[i] + 0.02;
			double z = zs[i];
			if (style != 0) {
				Shapes.renderFilledBox(pose, src, x + 0.08, y - 0.01, z + 0.08, x + 0.92, y + 0.005, z + 0.92,
						c[0], c[1], c[2], alpha * (style == 2 ? 0.3f : 0.55f));
			}
			if (style != 1) {
				VertexConsumer lines = src.getBuffer(RenderTypes.lines()); // jedes Mal neu: die Flaeche beendet den Linien-Puffer
				line(pose, lines, x + 0.12, y + 0.01, z + 0.12, x + 0.88, y + 0.01, z + 0.88, c, alpha);
				line(pose, lines, x + 0.88, y + 0.01, z + 0.12, x + 0.12, y + 0.01, z + 0.88, c, alpha);
			}
		}
		pose.popPose();
		if (src instanceof MultiBufferSource.BufferSource buffer) {
			buffer.endBatch(RenderTypes.lines());
			buffer.endBatch(RenderTypes.debugQuads());
		}
	}

	/** Fuer andere Welt-Markierungen (Chest Item Search, Sound Muffler). */
	static void fill(PoseStack pose, MultiBufferSource src, double x1, double y1, double z1, double x2, double y2, double z2,
					 float r, float g, float b, float a) {
		Shapes.renderFilledBox(pose, src, x1, y1, z1, x2, y2, z2, r, g, b, a);
	}

	static VertexConsumer lines(MultiBufferSource src) {
		return src.getBuffer(RenderTypes.lines());
	}

	static void flush(MultiBufferSource src) {
		if (src instanceof MultiBufferSource.BufferSource buffer) {
			buffer.endBatch(RenderTypes.debugQuads());
			buffer.endBatch(RenderTypes.lines());
		}
	}

	static void line(PoseStack pose, VertexConsumer vc, double x1, double y1, double z1,
					 double x2, double y2, double z2, float[] c, float alpha) {
		float dx = (float) (x2 - x1);
		float dy = (float) (y2 - y1);
		float dz = (float) (z2 - z1);
		float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 1e-4f) {
			return;
		}
		dx /= len;
		dy /= len;
		dz /= len;
		PoseStack.Pose p = pose.last();
		vc.addVertex(p, (float) x1, (float) y1, (float) z1).setColor(c[0], c[1], c[2], alpha).setNormal(p, dx, dy, dz).setLineWidth(Shapes.width());
		vc.addVertex(p, (float) x2, (float) y2, (float) z2).setColor(c[0], c[1], c[2], alpha).setNormal(p, dx, dy, dz).setLineWidth(Shapes.width());
	}
}
