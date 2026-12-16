package dev.jenoxx.client.mixin;

import dev.jenoxx.client.GlassButton;
import dev.jenoxx.client.VanillaStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.SpriteIconButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Normale Minecraft-Knoepfe im JenoXx-Design zeichnen (abschaltbar unter Design). */
@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin {
	@Inject(method = "extractWidgetRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$glass(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		Object self = this;
		if (!VanillaStyle.on() || self instanceof GlassButton || self instanceof ImageButton || self instanceof SpriteIconButton
				|| self instanceof PlainTextButton) {
			return;
		}
		if (self instanceof Button || self instanceof CycleButton) {
			VanillaStyle.button(g, (AbstractWidget) self, mouseX, mouseY);
			ci.cancel();
		}
	}
}
