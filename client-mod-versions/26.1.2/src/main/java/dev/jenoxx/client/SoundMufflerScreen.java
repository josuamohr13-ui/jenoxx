package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Kleines Menue des Sound Mufflers: Bereiche anlegen, Groesse, Mob und Lautstaerke per Knopf einstellen. */
public class SoundMufflerScreen extends Screen {
	private static final int CARD_H = 50;
	private static final int TOP = 50;

	private final Screen parent;
	private final List<SoundMuffler.Zone> zones;
	private int offset;
	private int rows = 4;
	private int px, py, pw, ph;

	public SoundMufflerScreen(Screen parent) {
		super(Component.literal("Quiet Zones"));
		this.parent = parent;
		this.zones = new ArrayList<>(SoundMuffler.zones());
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new SoundMufflerScreen(mc.screen));
	}

	private void changed() {
		SoundMuffler.store(zones);
		rebuildWidgets();
	}

	@Override
	protected void init() {
		rows = Math.max(1, Math.min(5, (height - 20 - TOP - 44) / CARD_H));
		pw = Math.min(width - 20, 460);
		ph = TOP + rows * CARD_H + 40;
		px = (width - pw) / 2;
		py = Math.max(10, (height - ph) / 2);
		int max = Math.max(0, zones.size() - rows);
		offset = Math.max(0, Math.min(offset, max));
		for (int i = 0; i < rows; i++) {
			int idx = offset + i;
			if (idx >= zones.size()) {
				break;
			}
			SoundMuffler.Zone zn = zones.get(idx);
			int y = py + TOP + i * CARD_H + 18;
			int x = px + 14;
			// Groesse
			addRenderableWidget(new GlassButton(x + 62, y, 18, 18, "-", 0, b -> {
				zn.size = Math.max(3, zn.size - 2);
				changed();
			}));
			addRenderableWidget(new GlassButton(x + 82, y, 18, 18, "+", 0, b -> {
				zn.size = Math.min(63, zn.size + 2);
				changed();
			}));
			// Mob
			x += 108;
			addRenderableWidget(new GlassButton(x, y, 18, 18, "<", 0, b -> {
				zn.target = (zn.target - 1 + SoundMuffler.TARGETS.length) % SoundMuffler.TARGETS.length;
				changed();
			}));
			addRenderableWidget(new GlassButton(x + 118, y, 18, 18, ">", 0, b -> {
				zn.target = (zn.target + 1) % SoundMuffler.TARGETS.length;
				changed();
			}));
			// Lautstaerke
			x += 144;
			addRenderableWidget(new GlassButton(x + 46, y, 18, 18, "-", 0, b -> {
				zn.volume = Math.max(0, zn.volume - 10);
				changed();
			}));
			addRenderableWidget(new GlassButton(x + 66, y, 18, 18, "+", 0, b -> {
				zn.volume = Math.min(100, zn.volume + 10);
				changed();
			}));
			int hy = py + TOP + i * CARD_H + 1;
			addRenderableWidget(new GlassButton(px + pw - 14 - 18, hy, 18, 14, "x", 3, b -> {
				zones.remove(idx);
				changed();
			}));
			GlassButton here = new GlassButton(px + pw - 14 - 18 - 4 - 70, hy, 70, 14, "Move here", 0, b -> {
				Minecraft mc = Minecraft.getInstance();
				if (mc.player != null) {
					zn.x = mc.player.blockPosition().getX();
					zn.y = mc.player.blockPosition().getY();
					zn.z = mc.player.blockPosition().getZ();
					zn.dim = SoundMuffler.currentDim();
					changed();
				}
			});
			addRenderableWidget(here);
		}
		int by = py + ph - 30;
		GlassButton add = new GlassButton(px + 14, by, 150, 20, "+ New area where I stand", 2, b -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null) {
				return;
			}
			SoundMuffler.Zone zn = new SoundMuffler.Zone();
			zn.x = mc.player.blockPosition().getX();
			zn.y = mc.player.blockPosition().getY();
			zn.z = mc.player.blockPosition().getZ();
			zn.dim = SoundMuffler.currentDim();
			zones.add(zn);
			offset = Math.max(0, zones.size() - rows);
			changed();
		});
		add.active = Minecraft.getInstance().player != null;
		addRenderableWidget(add);
		addRenderableWidget(new GlassButton(px + 170, by, 110, 20,
				Settings.SM_SHOW.bool() ? "Show areas: On" : "Show areas: Off", 0, b -> {
			Settings.SM_SHOW.set(Settings.SM_SHOW.bool() ? 0 : 1);
			Settings.save();
			rebuildWidgets();
		}));
		addRenderableWidget(new GlassButton(px + pw - 14 - 80, by, 80, 20, "Done", 1, b -> onClose()));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Ui.fill(g, px + 16, py + 13, 3, 10, 1, Theme.ACCENT);
		Ui.text(g, font, "Quiet Zones", Ui.BOLD, px + 24, py + 13, Theme.TEXT);
		Txt.drawString(g, font, Settings.SOUND_MUFFLER.enabled
						? "Sounds of the chosen mob are quieter inside each area."
						: "The mod is off - turn it on in the mod menu for the areas to work.",
				px + 16, py + 28, Settings.SOUND_MUFFLER.enabled ? Theme.TEXT_MUTE : 0xFFFF7070, false);
		if (zones.isEmpty()) {
			Txt.drawCenteredString(g, font, "No zones yet. Stand in the middle of your farm and click \"+ New area\".",
					px + pw / 2, py + TOP + 14, Theme.TEXT_MUTE);
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		for (int i = 0; i < rows; i++) {
			int idx = offset + i;
			if (idx >= zones.size()) {
				break;
			}
			SoundMuffler.Zone zn = zones.get(idx);
			int top = py + TOP + i * CARD_H;
			Ui.fill(g, px + 8, top - 2, pw - 16, CARD_H - 6, 6, 0x22FFFFFF);
			String where = SoundMuffler.dimName(zn.dim) + " " + zn.x + " " + zn.y + " " + zn.z;
			if (mc.player != null && zn.dim.equals(SoundMuffler.currentDim())) {
				double d = Math.sqrt(mc.player.blockPosition().distSqr(new net.minecraft.core.BlockPos(zn.x, zn.y, zn.z)));
				where += "  (" + Math.round(d) + "m)";
			}
			Ui.text(g, font, "Zone " + (idx + 1), Ui.BOLD, px + 16, top + 4, Theme.ACCENT);
			Txt.drawString(g, font, where, px + 62, top + 4, Theme.TEXT_MUTE, false);
			int y = top + 23;
			int x = px + 14;
			Txt.drawString(g, font, zn.size + "x" + zn.size, x + 2, y, Theme.TEXT, false);
			x += 108;
			Txt.drawCenteredString(g, font, SoundMuffler.TARGETS[zn.target].name(), x + 68, y, Theme.TEXT);
			x += 144;
			Txt.drawString(g, font, zn.volume == 0 ? "Muted" : zn.volume + "%", x, y, zn.volume == 0 ? 0xFFFF8080 : Theme.TEXT, false);
		}
		if (zones.size() > rows) {
			Txt.drawString(g, font, (offset + 1) + "-" + Math.min(zones.size(), offset + rows) + " of " + zones.size()
					+ " (scroll)", px + pw - 120, py + 14, Theme.TEXT_MUTE, false);
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int max = Math.max(0, zones.size() - rows);
		int next = Math.max(0, Math.min(max, offset - (int) Math.signum(scrollY)));
		if (next != offset) {
			offset = next;
			rebuildWidgets();
		}
		return true;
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
