package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.BlockOverlay;
import dev.jenoxx.client.HitboxRenderer;
import dev.jenoxx.client.LightOverlay;
import dev.jenoxx.client.WorldCtx;
import dev.jenoxx.client.PetWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.state.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Welt-Overlays fuer 1.21.9 (Fabric API hat hier keine WorldRenderEvents):
 * Hitboxen und Licht-Overlay nach den Entities, eigener Block-Umriss statt des Vanilla-Umrisses.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	/** Haupt-Durchgang (Lambda aus addMainPass, Name aus den Intermediary-Mappings). Ab 1.21.11 laufen Debug-Linien ueber Gizmos:
	 *  wir zeichnen direkt davor, nach Entities und Block-Umriss. */
	private static final String MAIN_PASS = "method_62214(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"
			+ "Lnet/minecraft/client/renderer/state/LevelRenderState;Lnet/minecraft/util/profiling/ProfilerFiller;Lorg/joml/Matrix4f;"
			+ "Lcom/mojang/blaze3d/resource/ResourceHandle;Lcom/mojang/blaze3d/resource/ResourceHandle;Z"
			+ "Lcom/mojang/blaze3d/resource/ResourceHandle;Lcom/mojang/blaze3d/resource/ResourceHandle;)V";

	@Inject(method = MAIN_PASS, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;finalizeGizmoCollection()V"),
			require = 0)
	private void jenoxx$afterEntities(CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		WorldCtx ctx = new WorldCtx(new PoseStack(), mc.renderBuffers().bufferSource());
		HitboxRenderer.render(ctx);
		PetWorld.render(ctx);
		LightOverlay.render(ctx);
	}

	@Inject(method = "renderBlockOutline(Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;ZLnet/minecraft/client/renderer/state/LevelRenderState;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$blockOutline(MultiBufferSource.BufferSource buffers, PoseStack pose, boolean translucentPass,
									 LevelRenderState state, CallbackInfo ci) {
		BlockOutlineRenderState o = state.blockOutlineRenderState;
		Minecraft mc = Minecraft.getInstance();
		if (o == null || o.isTranslucent() != translucentPass || mc.level == null) {
			return;
		}
		Vec3 cam = state.cameraRenderState.pos;
		WorldCtx.BlockOutlineContext oc = new WorldCtx.BlockOutlineContext(o.pos(), mc.level.getBlockState(o.pos()),
				mc.getCameraEntity(), cam.x, cam.y, cam.z);
		if (!BlockOverlay.onOutline(new WorldCtx(pose, buffers), oc)) {
			ci.cancel();
		}
	}
}
