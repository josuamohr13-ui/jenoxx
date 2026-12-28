package dev.jenoxx.client.mixin;

import dev.jenoxx.client.FarCull;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FPS Boost: Gegenstaende und Karten in Rahmen nur in der Naehe oder beim Hinschauen. */
@Mixin(ItemFrameRenderer.class)
public abstract class ItemFrameCullMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V",
			at = @At("RETURN"), require = 0)
	private void jenoxx$content(ItemFrame frame, ItemFrameRenderState state, float partialTick, CallbackInfo ci) {
		if (FarCull.hideFrameContent(frame)) {
			state.item.clear();
			state.mapId = null;
		}
	}
}
