package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Txt;
import dev.jenoxx.client.BetterF3;
import dev.jenoxx.client.Settings;
import dev.jenoxx.client.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Better F3: Zeilen filtern/sortieren und das Aussehen (Hintergrund, Farbe, Schatten) anpassen. */
@Mixin(DebugScreenOverlay.class)
public abstract class DebugScreenOverlayMixin {
	private static final String LINES = "renderLines(Lnet/minecraft/client/gui/GuiGraphics;Ljava/util/List;Z)V";

	@Inject(method = "getGameInformation()Ljava/util/List;", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$game(CallbackInfoReturnable<List<String>> cir) {
		cir.setReturnValue(BetterF3.filter(cir.getReturnValue(), true));
	}

	@Inject(method = "getSystemInformation()Ljava/util/List;", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$system(CallbackInfoReturnable<List<String>> cir) {
		cir.setReturnValue(BetterF3.filter(cir.getReturnValue(), false));
	}

	@Redirect(method = LINES, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"), require = 0)
	private void jenoxx$background(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
		if (!Settings.BETTER_F3.enabled) {
			g.fill(x0, y0, x1, y1, color);
			return;
		}
		int a = Math.round(Settings.BF_BG.get() * 2.55f);
		if (a <= 0) {
			return;
		}
		int c = (a << 24) | 0x101318;
		if (Settings.BF_ROUND.bool()) {
			Ui.fill(g, x0 - 1, y0, x1 - x0 + 2, y1 - y0, 3, c);
		} else {
			g.fill(x0, y0, x1, y1, c);
		}
	}

	@ModifyConstant(method = LINES, constant = @Constant(intValue = -2039584), require = 0)
	private int jenoxx$textColor(int color) {
		return Settings.BETTER_F3.enabled ? Settings.BF_COLOR.argb() : color;
	}

	@Redirect(method = LINES, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"), require = 0)
	private void jenoxx$text(GuiGraphics g, Font font, String text, int x, int y, int color, boolean shadow) {
		g.drawString(font, text, x, y, Txt.color(color), Settings.BETTER_F3.enabled ? Settings.BF_SHADOW.bool() : shadow);
	}
}
