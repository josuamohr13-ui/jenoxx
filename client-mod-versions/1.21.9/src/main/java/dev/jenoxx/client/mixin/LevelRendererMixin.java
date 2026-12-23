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
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.client.renderer.state.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Welt-Overlays fuer 1.21.9 (Fabric API hat hier keine WorldRenderEvents):
 * Hitboxen und Licht-Overlay nach den Entities, eigener Block-Umriss statt des Vanilla-Umrisses.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	/** Haupt-Durchgang (Lambda aus addMainPass, Name aus den Intermediary-Mappings): Debug-Renderer laeuft direkt nach den Entities. */
	private static final String MAIN_PASS = "method_62214(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"
			+ "Lnet/minecraft/client/renderer/state/LevelRenderState;Lnet/minecraft/util/profiling/ProfilerFiller;Lorg/joml/Matrix4f;"
			+ "Lcom/mojang/blaze3d/resource/ResourceHandle;Lcom/mojang/blaze3d/resource/ResourceHandle;Z"
			+ "Lnet/minecraft/client/renderer/culling/Frustum;Lcom/mojang/blaze3d/resource/ResourceHandle;Lcom/mojang/blaze3d/resource/ResourceHandle;)V";

	@Redirect(method = MAIN_PASS, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/debug/DebugRenderer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/culling/Frustum;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;DDDZ)V"),
			require = 0)
	private void jenoxx$afterEntities(DebugRenderer debug, PoseStack pose, Frustum frustum, MultiBufferSource.BufferSource buffers,
									  double x, double y, double z, boolean translucentPass) {
		debug.render(pose, frustum, buffers, x, y, z, translucentPass);
		if (!translucentPass) {
			WorldCtx ctx = new WorldCtx(pose, buffers);
			HitboxRenderer.render(ctx);
			PetWorld.render(ctx);
			LightOverlay.render(ctx);
		}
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
