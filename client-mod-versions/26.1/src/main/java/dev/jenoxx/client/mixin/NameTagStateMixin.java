package dev.jenoxx.client.mixin;

import dev.jenoxx.client.NameIcon;
import dev.jenoxx.client.Nick;
import dev.jenoxx.client.Settings;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * JenoXx-Icon, Spezialname und Nick direkt in den Namen des Render-Zustands schreiben.
 * So zeigen auch andere Nametag-Mods (z. B. aus OneClient), die das Namensschild selbst zeichnen, beides an.
 */
@Mixin(EntityRenderer.class)
public abstract class NameTagStateMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V",
			at = @At("RETURN"), require = 0)
	private void jenoxx$nameTag(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
		if (dev.jenoxx.client.EmotePreview.isPreview(entity.getId())) {
			state.nameTag = null; // Emote-Vorschau im Menue: kein Namensschild
			return;
		}
		if (state.nameTag == null) {
			return;
		}
		if (dev.jenoxx.client.FarCull.hideName(entity)) {
			state.nameTag = null;
			return;
		}
		var c = NameIcon.apply(state.nameTag);
		state.nameTag = dev.jenoxx.client.TierTagger.nameTag(Settings.NK_TAGS.bool() ? Nick.apply(c) : c, entity);
	}
}
