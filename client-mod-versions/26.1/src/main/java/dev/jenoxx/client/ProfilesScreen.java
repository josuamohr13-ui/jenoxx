package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Profile verwalten: wechseln, neu (Kopie vom aktuellen Stand), umbenennen, loeschen. Ein Profil merkt sich, welche
 * Mods an sind, ihre Einstellungen und HUD-Positionen - z. B. "Bauen" und "PvP" mit ganz anderen HUDs.
 */
public class ProfilesScreen extends Screen {
	private final Screen parent;
	private int px, py, pw, ph;
	private List<String> names;
	private static final int ROW = 24;
	private static final int MAX_ROWS = 8;

	public ProfilesScreen(Screen parent) {
		super(Component.literal("Profiles"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		names = Profiles.list();
		int rows = Math.min(MAX_ROWS, names.size());
		pw = Math.min(width - 30, 340);
		ph = 58 + rows * ROW + 34;
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		String cur = Profiles.current();
		for (int i = 0; i < rows; i++) {
			String n = names.get(i);
			int y = py + 52 + i * ROW;
			boolean active = n.equalsIgnoreCase(cur);
			int bx = px + pw - 14;
			if (!n.equalsIgnoreCase(Profiles.DEFAULT) && !active) {
				bx -= 52;
				addRenderableWidget(new GlassButton(bx, y, 52, 18, "Delete", 3, b -> {
					Profiles.delete(n);
					reopen();
				}));
				bx -= 4;
			}
			if (!n.equalsIgnoreCase(Profiles.DEFAULT)) {
				bx -= 56;
				addRenderableWidget(new GlassButton(bx, y, 56, 18, "Rename", 0, b ->
						minecraft.setScreen(new NamePromptScreen(this, "RENAME PROFILE", "New name for \"" + n + "\"", n, v -> {
							Profiles.rename(n, v);
							minecraft.execute(this::reopen);
						}))));
				bx -= 4;
			}
			if (!active) {
				bx -= 46;
				addRenderableWidget(new GlassButton(bx, y, 46, 18, "Use", 1, b -> {
					Profiles.switchTo(n);
					reopen();
				}));
			}
		}
		addRenderableWidget(new GlassButton(px + 14, py + ph - 30, 120, 20, "New profile", 2, b ->
				minecraft.setScreen(new NamePromptScreen(this, "NEW PROFILE",
						"Starts as a copy of your current mods and HUD.", "", v -> {
							Profiles.create(v);
							minecraft.execute(this::reopen);
						}))));
		addRenderableWidget(new GlassButton(px + pw - 14 - 80, py + ph - 30, 80, 20, "Done", 0, b -> onClose()));
	}

	private void reopen() {
		minecraft.setScreen(new ProfilesScreen(parent));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Gfx.text(g, font, "PROFILES", px + 16, py + 14, Theme.TEXT, false);
		Gfx.text(g, font, "Different mods and HUDs for building, PvP, ...", px + 16, py + 28, Theme.TEXT_MUTE, false);
		String cur = Profiles.current();
		int rows = Math.min(MAX_ROWS, names.size());
		for (int i = 0; i < rows; i++) {
			String n = names.get(i);
			int y = py + 52 + i * ROW;
			boolean active = n.equalsIgnoreCase(cur);
			Ui.box(g, px + 10, y - 3, pw - 20, ROW - 0, 6, active ? Ui.blue(0x26) : 0x0AFFFFFF, active ? Ui.blue(0x50) : 0x12FFFFFF);
			Ui.icon(g, active ? "check" : "layout", px + 18, y + 4, 9, active ? Ui.BLUE_TEXT : 0xFF8A919D);
			Gfx.text(g, font, n, px + 33, y + 5, active ? 0xFFFFFFFF : 0xFFC8CDD5, false);
			if (active) {
				Gfx.text(g, font, "active", px + 37 + font.width(n), y + 5, Ui.BLUE_TEXT, false);
			}
		}
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
