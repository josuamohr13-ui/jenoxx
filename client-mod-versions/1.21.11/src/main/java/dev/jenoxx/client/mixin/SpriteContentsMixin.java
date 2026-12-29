package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ClearFluids;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Optional;

/** Clear Water / Clear Lava: die Texturen gleich beim Laden durchsichtiger machen. */
@Mixin(SpriteContents.class)
public abstract class SpriteContentsMixin {
	@Inject(method = "<init>(Lnet/minecraft/resources/Identifier;Lnet/minecraft/client/resources/metadata/animation/FrameSize;Lcom/mojang/blaze3d/platform/NativeImage;Ljava/util/Optional;Ljava/util/List;Ljava/util/Optional;)V",
			at = @At("RETURN"), require = 0)
	private void jenoxx$clearFluid(Identifier id, FrameSize size, NativeImage image, Optional<?> animation, List<?> more, Optional<?> texture, CallbackInfo ci) {
		if (id.getNamespace().equals("minecraft")) {
			ClearFluids.loaded(id.getPath(), image);
		}
	}
}
