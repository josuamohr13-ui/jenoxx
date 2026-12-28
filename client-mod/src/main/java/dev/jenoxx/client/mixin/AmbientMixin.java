package dev.jenoxx.client.mixin;

import dev.jenoxx.client.FarCull;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** FPS Boost: seltener nach Fackeln, Blaettern und Tropfen suchen, die gerade Partikel machen koennten. */
@Mixin(ClientLevel.class)
public abstract class AmbientMixin {
	@ModifyConstant(method = "animateTick(III)V", constant = @Constant(intValue = 667), require = 0)
	private int jenoxx$ambient(int tries) {
		return FarCull.ambient(tries);
	}
}
