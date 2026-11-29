package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ShieldTintHolder;
import dev.jenoxx.client.TintBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Shield Status: traegt die Schild-Farbe und faerbt beim Zeichnen ein. */
@Mixin(ItemStackRenderState.class)
public abstract class ItemStackRenderStateMixin implements ShieldTintHolder {
	@Unique
	private int jx$tint;

	@Override
	public void jx$setTint(int argb) {
		jx$tint = argb;
	}

	@Override
	public int jx$getTint() {
		return jx$tint;
	}

	@ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true)
	private MultiBufferSource jx$tintBuffers(MultiBufferSource buffers) {
		return jx$tint != 0 ? TintBuffers.wrap(buffers, jx$tint) : buffers;
	}
}
