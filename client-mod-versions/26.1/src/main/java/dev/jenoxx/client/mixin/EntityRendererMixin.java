package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Hooks;
import dev.jenoxx.client.Settings;
import dev.jenoxx.client.NameIcon;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Nametags: Groesse und Hintergrund der normalen Namensschilder anpassen. */
@Mixin(NameTagFeatureRenderer.Storage.class)
public abstract class EntityRendererMixin {
	/** Ab 1.21.9 werden Namensschilder gesammelt und in NameTagFeatureRenderer.Storage.add aufbereitet. */
	private static final String TAG = "add(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/phys/Vec3;I"
			+ "Lnet/minecraft/network/chat/Component;ZIDLnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

	/** Breite/Tiefe der Text-Skalierung (Vanilla 0.025). */
	@ModifyConstant(method = TAG, constant = @Constant(floatValue = 0.025F), require = 0)
	private float jenoxx$tagScaleXZ(float original) {
		Hooks.nametag = true;
		return Settings.NAMETAGS.enabled ? original * Settings.NAME_SIZE.get() / 100F : original;
	}

	/** Hoehen-Skalierung (Vanilla -0.025, negativ wegen gespiegelter Achse). */
	@ModifyConstant(method = TAG, constant = @Constant(floatValue = -0.025F), require = 0)
	private float jenoxx$tagScaleY(float original) {
		return Settings.NAMETAGS.enabled ? original * Settings.NAME_SIZE.get() / 100F : original;
	}

	/** Deckkraft des Hintergrunds (Vanilla-Standard 0.25). */
	@ModifyConstant(method = TAG, constant = @Constant(floatValue = 0.25F), require = 0)
	private float jenoxx$tagBackground(float original) {
		return Settings.NAMETAGS.enabled ? Settings.NAME_BG.get() / 100F : original;
	}

	/** Setzt das JenoXx-Icon vor den Namen. */
	@ModifyVariable(method = TAG, at = @At("HEAD"), argsOnly = true, require = 0)
	private Component jenoxx$nameIcon(Component name) {
		Component c = NameIcon.apply(name);
		return dev.jenoxx.client.Settings.NK_TAGS.bool() ? dev.jenoxx.client.Nick.apply(c) : c;
	}
}
