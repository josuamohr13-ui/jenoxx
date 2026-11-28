package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ersatz fuer Fabrics WorldRenderContext: in Fabric API fuer Minecraft 1.21.9 gibt es keine World-Render-Events.
 * Die Werte kommen aus dem LevelRenderer-Mixin (Kamera-relative Koordinaten, Identitaets-PoseStack wie bei Fabric).
 */
public record WorldCtx(PoseStack matrixStack, MultiBufferSource consumers) {
	public Camera camera() {
		return Minecraft.getInstance().gameRenderer.getMainCamera();
	}

	public DeltaTracker tickCounter() {
		return Minecraft.getInstance().getDeltaTracker();
	}

	public record BlockOutlineContext(BlockPos blockPos, BlockState blockState, Entity entity,
									  double cameraX, double cameraY, double cameraZ) {
	}
}
