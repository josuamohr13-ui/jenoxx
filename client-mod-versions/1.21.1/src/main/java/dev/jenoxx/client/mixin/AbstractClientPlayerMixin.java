package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Settings;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** FOV Changer: wie stark Tempo-Effekte und Sprinten das Sichtfeld veraendern. */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
	@ModifyArg(method = "getFieldOfViewModifier()F", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F"), index = 0, require = 0)
	private float jenoxx$fovEffects(float scale) {
		if (!Settings.FOV_CHANGER.enabled) {
			return scale;
		}
		return Settings.FV_EFFECTS.get() / 100f;
	}
}
