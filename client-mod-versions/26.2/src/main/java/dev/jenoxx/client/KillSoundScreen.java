package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Alle Kill-Sounds: Klick = anhoeren und auswaehlen. */
public class KillSoundScreen extends Screen {
	private final Screen parent;
	private int px, py, pw, ph, cols, rowsN, visible, offset;

	public KillSoundScreen(Screen parent) {
		super(Component.literal("Kill Chime"));
		this.parent = parent;
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new KillSoundScreen(mc.gui.screen()));
	}

	@Override
	protected void init() {
		int n = KillSound.SOUNDS.length;
		pw = Math.min(width - 20, 520);
		cols = Math.max(2, Math.min(4, (pw - 28 + 6) / (96 + 6)));
		int bw = (pw - 28 - (cols - 1) * 6) / cols;
		rowsN = (n + cols - 1) / cols;
		int rowH = 20;
		visible = Math.max(2, Math.min(rowsN, (height - 16 - 50 - 40) / rowH));
		offset = Math.max(0, Math.min(offset, rowsN - visible));
		ph = 50 + visible * rowH + 40;
		px = (width - pw) / 2;
		py = Math.max(6, (height - ph) / 2);
		int sel = Settings.KS_CUSTOM.getText().isBlank() ? Settings.KS_SOUND.get() : -1;
		for (int i = offset * cols; i < Math.min(n, (offset + visible) * cols); i++) {
			int idx = i;
			int x = px + 14 + (i % cols) * (bw + 6);
			int y = py + 46 + (i / cols - offset) * rowH;
			addRenderableWidget(new GlassButton(x, y, bw, rowH - 3, KillSound.SOUNDS[i].name(), i == sel ? 1 : 0, b -> {
				Settings.KS_SOUND.set(idx);
				Settings.KS_CUSTOM.setText("");
				Settings.save();
				KillSound.preview(idx);
				rebuildWidgets();
			}));
		}
		addRenderableWidget(new GlassButton(px + pw - 14 - 80, py + ph - 30, 80, 20, "Done", 1, b -> onClose()));
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int next = Math.max(0, Math.min(rowsN - visible, offset - (int) Math.signum(scrollY)));
		if (next != offset) {
			offset = next;
			rebuildWidgets();
		}
		return true;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Ui.fill(g, px + 16, py + 13, 3, 10, 1, Theme.ACCENT);
		Ui.text(g, font, "Kill Chime", Ui.BOLD, px + 24, py + 13, Theme.TEXT);
		Txt.drawString(g, font, "Click a sound to hear it - the last one you click is used.", px + 16, py + 28, Theme.TEXT_MUTE, false);
		Txt.drawString(g, font, "Selected: " + KillSound.selected().name(), px + 16, py + ph - 24, Theme.ACCENT, false);
		if (visible < rowsN) {
			Txt.drawString(g, font, "Scroll for more (" + KillSound.SOUNDS.length + " sounds)", px + 150, py + ph - 24, Theme.TEXT_MUTE, false);
		}
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
