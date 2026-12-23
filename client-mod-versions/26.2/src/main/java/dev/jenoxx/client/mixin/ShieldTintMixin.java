package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ShieldStatus;
import dev.jenoxx.client.ShieldTintHolder;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shield Status (ab 1.21.9): Farbe an den Render-State haengen; der Schild-Renderer faerbt damit das ganze Modell ein
 * (ohne Banner-Farbe, sonst liefe die Platte ueber den Banner-Renderer und bliebe ungefaerbt).
 */
@Mixin(ItemModelResolver.class)
public abstract class ShieldTintMixin {
	@Inject(method = "updateForTopItem", at = @At("HEAD"))
	private void jx$tintShield(ItemStackRenderState state, ItemStack stack, ItemDisplayContext ctx, Level level, ItemOwner entity,
							   int seed, CallbackInfo ci) {
		((ShieldTintHolder) state).jx$setTint(ShieldStatus.tintColor(entity, stack, ctx));
	}
}
