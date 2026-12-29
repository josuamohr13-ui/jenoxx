package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.textures.GpuTextureView;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Die Einzelbilder einer animierten Textur. */
@Mixin(SpriteContents.AnimationState.class)
public interface FluidFramesAccessor {
	@Accessor("frameTexturesByIndex")
	Int2ObjectMap<GpuTextureView> jenoxx$frames();
}
