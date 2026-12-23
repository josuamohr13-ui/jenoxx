package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Kleines Fenster: einen Spielernamen eingeben (z. B. fuer den Mini Me). */
public class NamePromptScreen extends Screen {
	private final Screen parent;
	private final String head;
	private final String help;
	private final String start;
	private final Consumer<String> done;
	private FlatEditBox box;
	private int px, py, pw, ph;

	public NamePromptScreen(Screen parent, String head, String help, String start, Consumer<String> done) {
		super(Component.literal(head));
		this.parent = parent;
		this.head = head;
		this.help = help;
		this.start = start;
		this.done = done;
	}

	@Override
	protected void init() {
		pw = Math.min(width - 40, 300);
		ph = 110;
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		String keep = box != null ? box.getValue() : start;
		box = new FlatEditBox(font, px + 16, py + 46, pw - 32, 20, Component.literal("Player name"));
		box.setMaxLength(16);
		box.setValue(keep);
		addRenderableWidget(box);
		setInitialFocus(box);
		addRenderableWidget(new GlassButton(px + pw - 16 - 80, py + ph - 30, 80, 20, "Save", 1, b -> save()));
		addRenderableWidget(new GlassButton(px + pw - 16 - 80 - 86, py + ph - 30, 80, 20, "Cancel", 0, b -> onClose()));
	}

	private void save() {
		String v = box.getValue().trim();
		if (!v.isEmpty()) {
			done.accept(v);
		}
		onClose();
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int key = jxKey.key();
		if (key == 257 || key == 335) { // Enter
			save();
			return true;
		}
		return super.keyPressed(jxKey);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Ui.text(g, font, head, Ui.BOLD, px + 18, py + 14, Ui.TEXT);
		Ui.textScaled(g, font, Ui.fit(font, help, (int) ((pw - 36) / 0.85f)), Ui.REG, px + 18, py + 28, Ui.DIM, 0.85f);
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
