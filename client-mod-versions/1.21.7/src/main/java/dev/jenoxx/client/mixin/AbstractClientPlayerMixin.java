package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Settings;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** FOV Changer: wie stark Tempo-Effekte und Sprinten das Sichtfeld veraendern. */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
	@ModifyVariable(method = "getFieldOfViewModifier(ZF)F", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private float jenoxx$fovEffects(float scale) {
		if (!Settings.FOV_CHANGER.enabled) {
			return scale;
		}
		return Settings.FV_EFFECTS.get() / 100f;
	}
}
