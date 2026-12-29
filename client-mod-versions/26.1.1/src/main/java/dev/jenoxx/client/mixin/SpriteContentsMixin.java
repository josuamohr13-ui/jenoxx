package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.jenoxx.client.ClearFluids;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Optional;

/** Clear Water / Clear Lava: Zugriff auf die geladenen Wasser- und Lava-Bilder. */
@Mixin(SpriteContents.class)
public abstract class SpriteContentsMixin implements ClearFluids.Sprite {
	@Shadow
	private NativeImage[] byMipLevel;

	@Shadow
	public abstract int width();

	@Shadow
	public abstract int height();

	@Unique
	private SpriteContents.AnimationState jenoxx$state;

	@Inject(method = "createAnimationState", at = @At("RETURN"), require = 0)
	private void jenoxx$keep(GpuBufferSlice ubo, int size, CallbackInfoReturnable<SpriteContents.AnimationState> cir) {
		jenoxx$state = cir.getReturnValue();
	}

	@Inject(method = "<init>(Lnet/minecraft/resources/Identifier;Lnet/minecraft/client/resources/metadata/animation/FrameSize;Lcom/mojang/blaze3d/platform/NativeImage;Ljava/util/Optional;Ljava/util/List;Ljava/util/Optional;)V",
			at = @At("RETURN"), require = 0)
	private void jenoxx$fluid(Identifier id, FrameSize size, NativeImage image, Optional<?> animation, List<?> more, Optional<?> texture, CallbackInfo ci) {
		if (id.getNamespace().equals("minecraft")) {
			ClearFluids.loaded(id.getPath(), this);
		}
	}

	@Override
	public NativeImage[] jenoxx$images() {
		return byMipLevel;
	}

	@Override
	public void jenoxx$push() {
		if (jenoxx$state == null) {
			return;
		}
		int row = Math.max(1, byMipLevel[0].getWidth() / width()); // hier liegt jedes Einzelbild als eigene Textur auf der Grafikkarte
		((FluidFramesAccessor) jenoxx$state).jenoxx$frames().forEach((index, view) -> {
			for (int m = 0; m < byMipLevel.length; m++) {
				int w = width() >> m, h = height() >> m, x0 = index % row * w, y0 = index / row * h;
				if (w < 1 || h < 1) {
					break;
				}
				try (NativeImage part = new NativeImage(w, h, false)) {
					for (int y = 0; y < h; y++) {
						for (int x = 0; x < w; x++) {
							part.setPixel(x, y, byMipLevel[m].getPixel(x0 + x, y0 + y));
						}
					}
					RenderSystem.getDevice().createCommandEncoder().writeToTexture(view.texture(), part, m, 0, 0, 0, w, h, 0, 0);
				}
			}
		});
	}
}
