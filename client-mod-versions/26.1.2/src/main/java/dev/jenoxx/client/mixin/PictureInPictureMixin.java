package dev.jenoxx.client.mixin;

import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Figuren in unseren Menues (Cosmetics, Emotes) hoechstens 50-mal pro Sekunde neu malen, dazwischen das letzte Bild zeigen. */
@Mixin(PictureInPictureRenderer.class)
public abstract class PictureInPictureMixin {
	@Unique
	private int jenoxx$shown;
	@Unique
	private long jenoxx$at;

	@Inject(method = "textureIsReadyToBlit", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$keep(PictureInPictureRenderState state, CallbackInfoReturnable<Boolean> cir) {
		int id = state instanceof GuiEntityRenderState e && e.renderState() instanceof AvatarRenderState p && p.id <= -1000 ? p.id : 0;
		long now = System.nanoTime();
		if (id != 0 && id == jenoxx$shown && now - jenoxx$at < 20_000_000L) {
			cir.setReturnValue(true);
			return;
		}
		jenoxx$shown = id;
		jenoxx$at = now;
	}
}
