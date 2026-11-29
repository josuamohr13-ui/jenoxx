package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Txt;
import dev.jenoxx.client.BetterF3;
import dev.jenoxx.client.Settings;
import dev.jenoxx.client.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
	private static final String LINES = "extractLines(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Ljava/util/List;Z)V";

	/** Ab 1.21.9 baut DebugScreenOverlay.render die Zeilen selbst zusammen: links (ordinal 0) und rechts (ordinal 1). */
	@org.spongepowered.asm.mixin.injection.ModifyArg(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;extractLines(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Ljava/util/List;Z)V",
			ordinal = 0), index = 1, require = 0)
	private List<String> jenoxx$game(List<String> lines) {
		return BetterF3.filter(lines, true);
	}

	@org.spongepowered.asm.mixin.injection.ModifyArg(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;extractLines(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Ljava/util/List;Z)V",
			ordinal = 1), index = 1, require = 0)
	private List<String> jenoxx$system(List<String> lines) {
		return BetterF3.filter(lines, false);
	}

	@Redirect(method = LINES, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), require = 0)
	private void jenoxx$background(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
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
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"), require = 0)
	private void jenoxx$text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, boolean shadow) {
		g.text(font, text, x, y, Txt.color(color), Settings.BETTER_F3.enabled ? Settings.BF_SHADOW.bool() : shadow);
	}
}
