package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Block Overlay: eigener Umriss und eigene Fuellung fuer den angeschauten Block (ersetzt den Vanilla-Umriss). */
public final class BlockOverlay {
	private static final java.util.Map<Integer, RenderType> LINES = new java.util.HashMap<>();

	private BlockOverlay() {}

	/** Linien wie Vanilla, aber mit fester Dicke (in Pixeln). */
	private static RenderType lines(int width) {
		return LINES.computeIfAbsent(width, w -> RenderType.create("jenoxx_lines_" + w,
				com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR_NORMAL,
				com.mojang.blaze3d.vertex.VertexFormat.Mode.LINES, 1536,
				RenderType.CompositeState.builder()
						.setShaderState(net.minecraft.client.renderer.RenderStateShard.RENDERTYPE_LINES_SHADER)
						.setLineState(new net.minecraft.client.renderer.RenderStateShard.LineStateShard(java.util.OptionalDouble.of(w)))
						.setLayeringState(net.minecraft.client.renderer.RenderStateShard.VIEW_OFFSET_Z_LAYERING)
						.setTransparencyState(net.minecraft.client.renderer.RenderStateShard.TRANSLUCENT_TRANSPARENCY)
						.setOutputState(net.minecraft.client.renderer.RenderStateShard.ITEM_ENTITY_TARGET)
						.setWriteMaskState(net.minecraft.client.renderer.RenderStateShard.COLOR_DEPTH_WRITE)
						.setCullState(net.minecraft.client.renderer.RenderStateShard.NO_CULL)
						.createCompositeState(false)));
	}

	/** Fabric BLOCK_OUTLINE: false = Vanilla-Umriss nicht zeichnen. */
	public static boolean onOutline(WorldRenderContext ctx, WorldRenderContext.BlockOutlineContext o) {
		Hooks.blockOverlay = true;
		if (!Settings.BLOCK_OVERLAY.enabled) {
			return true;
		}
		Minecraft mc = Minecraft.getInstance();
		PoseStack pose = ctx.matrixStack();
		MultiBufferSource src = ctx.consumers();
		if (mc.level == null || pose == null || src == null) {
			return true;
		}
		BlockPos pos = o.blockPos();
		VoxelShape shape = o.blockState().getShape(mc.level, pos, CollisionContext.of(o.entity()));
		if (shape.isEmpty()) {
			return true;
		}
		pose.pushPose();
		pose.translate(pos.getX() - o.cameraX(), pos.getY() - o.cameraY(), pos.getZ() - o.cameraZ());
		boolean flush = false;

		if (Settings.BO_FILL.bool()) {
			int c = Settings.BO_FILL_COLOR.argb();
			float a = Settings.BO_FILL_ALPHA.get() / 100f;
			if (Settings.BO_PULSE.bool()) {
				a *= 0.6f + 0.4f * (float) Math.sin(System.currentTimeMillis() / 350.0);
			}
			float r = ((c >> 16) & 255) / 255f, g = ((c >> 8) & 255) / 255f, b = (c & 255) / 255f;
			Direction face = null;
			HitResult hit = mc.hitResult;
			if (Settings.BO_FACE.bool() && hit instanceof BlockHitResult bhr) {
				face = bhr.getDirection();
			}
			for (AABB box : shape.toAabbs()) {
				AABB bb = face == null ? box : faceOf(box, face);
				DebugRenderer.renderFilledBox(pose, src, bb.inflate(0.002), r, g, b, a);
			}
			flush = true;
		}
		if (Settings.BO_OUTLINE.bool()) {
			int c = Settings.BO_OUTLINE_COLOR.argb();
			int alpha = Math.round(Settings.BO_OUTLINE_ALPHA.get() * 2.55f);
			RenderType lt = lines(Math.max(1, Settings.BO_WIDTH.get()));
			VertexConsumer lines = src.getBuffer(lt);
			ShapeRenderer.renderShape(pose, lines, shape, 0, 0, 0, (alpha << 24) | (c & 0xFFFFFF));
			flush = true;
			pose.popPose();
			if (src instanceof MultiBufferSource.BufferSource buffer) {
				buffer.endBatch(RenderType.debugFilledBox());
				buffer.endBatch(lt);
			}
			return false;
		}
		pose.popPose();
		if (flush && src instanceof MultiBufferSource.BufferSource buffer) {
			buffer.endBatch(RenderType.debugFilledBox());
			buffer.endBatch(RenderType.lines());
		}
		return false;
	}

	/** Duenne Box auf einer Seite des Blocks. */
	private static AABB faceOf(AABB b, Direction d) {
		double t = 0.002;
		return switch (d) {
			case UP -> new AABB(b.minX, b.maxY - t, b.minZ, b.maxX, b.maxY, b.maxZ);
			case DOWN -> new AABB(b.minX, b.minY, b.minZ, b.maxX, b.minY + t, b.maxZ);
			case NORTH -> new AABB(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.minZ + t);
			case SOUTH -> new AABB(b.minX, b.minY, b.maxZ - t, b.maxX, b.maxY, b.maxZ);
			case WEST -> new AABB(b.minX, b.minY, b.minZ, b.minX + t, b.maxY, b.maxZ);
			default -> new AABB(b.maxX - t, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
		};
	}
}
