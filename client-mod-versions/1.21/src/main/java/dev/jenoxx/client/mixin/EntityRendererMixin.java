package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Hooks;
import dev.jenoxx.client.Settings;
import dev.jenoxx.client.NameIcon;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Nametags: Groesse und Hintergrund der normalen Namensschilder anpassen. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	/** Breite/Tiefe der Text-Skalierung (Vanilla 0.025). */
	@ModifyConstant(method = "renderNameTag", constant = @Constant(floatValue = 0.025F), require = 0)
	private float jenoxx$tagScaleXZ(float original) {
		Hooks.nametag = true;
		return Settings.NAMETAGS.enabled ? original * Settings.NAME_SIZE.get() / 100F : original;
	}

	/** Hoehen-Skalierung (Vanilla -0.025, negativ wegen gespiegelter Achse). */
	@ModifyConstant(method = "renderNameTag", constant = @Constant(floatValue = -0.025F), require = 0)
	private float jenoxx$tagScaleY(float original) {
		return Settings.NAMETAGS.enabled ? original * Settings.NAME_SIZE.get() / 100F : original;
	}

	/** Deckkraft des Hintergrunds (Vanilla-Standard 0.25). */
	@ModifyConstant(method = "renderNameTag", constant = @Constant(floatValue = 0.25F), require = 0)
	private float jenoxx$tagBackground(float original) {
		return Settings.NAMETAGS.enabled ? Settings.NAME_BG.get() / 100F : original;
	}

	/** Emote-Vorschau im Menue: kein Namensschild. */
	@Inject(method = "renderNameTag", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$previewNoTag(net.minecraft.world.entity.Entity entity, Component name, com.mojang.blaze3d.vertex.PoseStack pose,
			net.minecraft.client.renderer.MultiBufferSource buffers, int light, float partialTick, CallbackInfo ci) {
		if (dev.jenoxx.client.EmotePreview.isPreview(entity.getId())) {
			ci.cancel();
		}
	}

	/** Setzt das JenoXx-Icon vor den Namen. */
	@ModifyVariable(method = "renderNameTag", at = @At("HEAD"), argsOnly = true, require = 0)
	private Component jenoxx$nameIcon(Component name, net.minecraft.world.entity.Entity entity) {
		Component c = NameIcon.apply(name);
		return dev.jenoxx.client.TierTagger.nameTag(dev.jenoxx.client.Settings.NK_TAGS.bool() ? dev.jenoxx.client.Nick.apply(c) : c, entity);
	}
}
