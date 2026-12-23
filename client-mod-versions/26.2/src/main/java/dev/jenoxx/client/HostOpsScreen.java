package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Gehostete Welt: OP-Rechte der Spieler an- und ausschalten (auch waehrend die Welt laeuft). */
public class HostOpsScreen extends Screen {
	private static final int ROW_H = 24;
	private static final int TOP = 50;

	private final Screen parent;
	private List<HostOps.Entry> shown = List.of();
	private int offset;
	private int rows = 6;
	private int px, py, pw, ph;
	private int tick;

	public HostOpsScreen(Screen parent) {
		super(Component.literal("Operators"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		shown = HostOps.list();
		rows = Math.max(2, Math.min(7, (height - 20 - TOP - 44) / ROW_H));
		pw = Math.min(width - 40, 340);
		ph = TOP + rows * ROW_H + 44;
		px = (width - pw) / 2;
		py = Math.max(10, (height - ph) / 2);
		int max = Math.max(0, shown.size() - rows);
		offset = Math.max(0, Math.min(offset, max));
		for (int i = 0; i < rows; i++) {
			int idx = offset + i;
			if (idx >= shown.size()) {
				break;
			}
			HostOps.Entry e = shown.get(idx);
			int y = py + TOP + i * ROW_H;
			if (e.host()) {
				continue; // der Host hat immer alle Rechte (wenn Befehle erlaubt sind)
			}
			addRenderableWidget(new GlassButton(px + pw - 14 - 90, y, 90, 20, e.op() ? "OP: On" : "OP: Off", e.op() ? 2 : 0, b -> {
				HostOps.set(e.name(), !e.op());
				MenuFrame.click();
				tick = 15; // kurz danach neu einlesen
			}));
		}
		addRenderableWidget(new GlassButton(px + pw - 14 - 90, py + ph - 32, 90, 20, "Done", 1, b -> onClose()));
	}

	@Override
	public void tick() {
		super.tick();
		if (++tick >= 20) {
			tick = 0;
			if (!HostOps.list().equals(shown)) {
				rebuildWidgets();
			}
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Txt.drawString(g, font, "OPERATORS", px + 16, py + 14, Theme.TEXT, false);
		Txt.drawString(g, font, "OP players can use commands (/gamemode, /tp ...).", px + 16, py + 28, Theme.TEXT_MUTE, false);
		if (shown.isEmpty()) {
			Txt.drawCenteredString(g, font, "Open a world first.", px + pw / 2, py + TOP + 6, Theme.TEXT_MUTE);
			return;
		}
		for (int i = 0; i < rows; i++) {
			int idx = offset + i;
			if (idx >= shown.size()) {
				break;
			}
			HostOps.Entry e = shown.get(idx);
			int y = py + TOP + i * ROW_H;
			Ui.fill(g, px + 14, y, pw - 28, 20, 6, 0x14FFFFFF);
			Txt.drawString(g, font, e.name(), px + 22, y + 6, Theme.TEXT, false);
			if (e.host()) {
				Txt.drawString(g, font, "You (host)", px + pw - 14 - 90, y + 6, Theme.ACCENT, false);
			}
		}
		if (shown.size() == 1) {
			Txt.drawCenteredString(g, font, "Nobody else is in your world yet.", px + pw / 2, py + TOP + ROW_H + 6, Theme.TEXT_MUTE);
		} else if (shown.size() > rows) {
			Txt.drawString(g, font, (offset + 1) + "-" + Math.min(shown.size(), offset + rows) + " of " + shown.size() + "  (scroll)",
					px + 16, py + ph - 26, Theme.TEXT_MUTE, false);
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int max = Math.max(0, shown.size() - rows);
		int next = Math.max(0, Math.min(max, offset - (int) Math.signum(scrollY)));
		if (next != offset) {
			offset = next;
			rebuildWidgets();
		}
		return true;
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
