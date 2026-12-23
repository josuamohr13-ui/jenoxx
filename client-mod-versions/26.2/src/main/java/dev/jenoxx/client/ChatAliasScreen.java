package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Editor fuer Command Aliase: links der Kurzname, rechts der echte Befehl. */
public class ChatAliasScreen extends Screen {
	private static final int ROWS = 6;
	private static final int ROW_H = 28;

	private final Screen parent;
	private final List<String[]> entries = ChatAliases.ENTRIES;
	private int offset;
	private int px, py, pw, ph;

	public ChatAliasScreen(Screen parent) {
		super(Component.literal("Command Aliases"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		pw = Math.min(width - 40, 420);
		ph = 66 + ROWS * ROW_H + 44;
		px = (width - pw) / 2;
		py = Math.max(10, (height - ph) / 2);

		int maxOffset = Math.max(0, entries.size() - ROWS);
		offset = Math.max(0, Math.min(offset, maxOffset));
		int nameW = 90;
		for (int i = 0; i < ROWS; i++) {
			int idx = offset + i;
			if (idx >= entries.size()) {
				break;
			}
			String[] e = entries.get(idx);
			int y = py + 56 + i * ROW_H;
			FlatEditBox name = new FlatEditBox(font, px + 14, y, nameW, 20, Component.literal("Alias"));
			name.setMaxLength(24);
			name.setValue(e[0]);
			name.setHint(Component.literal("alias").withStyle(s -> s.withColor(0x5F7090)));
			name.setResponder(v -> e[0] = v);
			addRenderableWidget(name);

			int cmdX = px + 14 + nameW + 22;
			int cmdW = pw - 28 - nameW - 22 - 26;
			FlatEditBox cmd = new FlatEditBox(font, cmdX, y, cmdW, 20, Component.literal("Command"));
			cmd.setMaxLength(200);
			cmd.setValue(e[1]);
			cmd.setHint(Component.literal("/home base").withStyle(s -> s.withColor(0x5F7090)));
			cmd.setResponder(v -> e[1] = v);
			addRenderableWidget(cmd);

			addRenderableWidget(new GlassButton(px + pw - 14 - 20, y, 20, 20, "x", 3, b -> {
				entries.remove(idx);
				rebuildWidgets();
			}));
		}
		int by = py + ph - 32;
		addRenderableWidget(new GlassButton(px + 14, by, 110, 20, "+ Add alias", 2, b -> {
			entries.add(new String[]{"", ""});
			offset = Math.max(0, entries.size() - ROWS);
			rebuildWidgets();
		}));
		addRenderableWidget(new GlassButton(px + pw - 14 - 90, by, 90, 20, "Done", 1, b -> onClose()));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Txt.drawString(g, font, "COMMAND ALIASES", px + 16, py + 14, Theme.TEXT, false);
		Txt.drawString(g, font, "Type the short name in chat, e.g. /h  ->  /home base. Extra words are added at the end.",
				px + 16, py + 28, Theme.TEXT_MUTE, false);
		Txt.drawString(g, font, "NAME", px + 16, py + 44, Theme.ACCENT, false);
		Txt.drawString(g, font, "COMMAND", px + 14 + 90 + 22 + 2, py + 44, Theme.ACCENT, false);
		int i = 0;
		for (; i < Math.min(ROWS, Math.max(0, entries.size() - offset)); i++) {
			Txt.drawString(g, font, "->", px + 14 + 90 + 6, py + 56 + i * ROW_H + 6, Theme.TEXT_DIM, false);
		}
		if (entries.isEmpty()) {
			Txt.drawCenteredString(g, font, "No aliases yet. Click \"+ Add alias\".", px + pw / 2, py + 100, Theme.TEXT_MUTE);
		}
		if (entries.size() > ROWS) {
			Txt.drawString(g, font, (offset + 1) + "-" + Math.min(entries.size(), offset + ROWS) + " of " + entries.size()
					+ "  (scroll)", px + 140, py + ph - 26, Theme.TEXT_MUTE, false);
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int max = Math.max(0, entries.size() - ROWS);
		int next = Math.max(0, Math.min(max, offset - (int) Math.signum(scrollY)));
		if (next != offset) {
			offset = next;
			rebuildWidgets();
		}
		return true;
	}

	@Override
	public void onClose() {
		ChatAliases.save();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
