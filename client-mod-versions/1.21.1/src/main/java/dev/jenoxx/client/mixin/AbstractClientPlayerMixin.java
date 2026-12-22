package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Settings;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FOV Changer: wie stark Tempo-Effekte und Sprinten das Sichtfeld veraendern. */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
	@ModifyArg(method = "getFieldOfViewModifier()F", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F"), index = 0, require = 0)
	private float jenoxx$fovEffects(float scale) {
		if (!Settings.FOV_CHANGER.enabled) {
			return scale;
		}
		AbstractClientPlayer p = (AbstractClientPlayer) (Object) this;
		if (p.isUsingItem() && p.getUseItem().is(net.minecraft.world.item.Items.BOW)) {
			return Settings.FV_BOW.get() / 100f;
		}
		return Settings.FV_FLY.bool() && p.getAbilities().flying ? 0f : Settings.FV_EFFECTS.get() / 100f;
	}

	/** Skin-Sync: neuer Skin eines JenoXx-Spielers sofort sichtbar (ohne neu beitreten). */
	@Inject(method = "getSkin()Lnet/minecraft/client/resources/PlayerSkin;", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$syncedSkin(CallbackInfoReturnable<net.minecraft.client.resources.PlayerSkin> cir) {
		var skin = dev.jenoxx.client.SkinSync.apply(((AbstractClientPlayer) (Object) this).getName().getString(), cir.getReturnValue());
		if (skin != null) {
			cir.setReturnValue(skin);
		}
	}
}
