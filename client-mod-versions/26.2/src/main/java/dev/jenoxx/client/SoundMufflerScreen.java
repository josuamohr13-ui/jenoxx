package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Menue der Quiet Zones: jede Zone als Karte mit An/Aus, eigenem Namen, Ort und Entfernung. Mob per Auswahl-Liste,
 * Groesse und Lautstaerke per Schnellwahl (plus feines -/+).
 */
public class SoundMufflerScreen extends Screen {
	private static final int CARD_H = 74;
	private static final int TOP = 46;
	private static final int[] SIZES = {5, 7, 11, 15, 21, 31};
	private static final int[] VOLUMES = {0, 10, 25, 50, 75};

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
		mc.gui.setScreen(new SoundMufflerScreen(mc.gui.screen()));
	}

	private void changed() {
		SoundMuffler.store(zones);
		rebuildWidgets();
	}

	private static String title(SoundMuffler.Zone zn, int idx) {
		return zn.name == null || zn.name.isBlank() ? "Zone " + (idx + 1) : zn.name;
	}

	@Override
	protected void init() {
		pw = Math.min(width - 20, 520);
		rows = Math.max(1, Math.min(4, (height - 20 - TOP - 44) / CARD_H));
		ph = TOP + Math.max(1, Math.min(rows, Math.max(1, zones.size()))) * CARD_H + 40;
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
			int top = py + TOP + i * CARD_H;
			int x0 = px + 16;
			int right = px + pw - 16;
			// Kopfzeile: An/Aus, Name (umbenennen), Hierher, Loeschen
			addRenderableWidget(new GlassButton(x0, top + 3, 34, 14, zn.on ? "On" : "Off", zn.on ? 1 : 0, b -> {
				zn.on = !zn.on;
				changed();
			}));
			addRenderableWidget(new GlassButton(right - 18, top + 3, 18, 14, "x", 3, b -> {
				zones.remove(idx);
				changed();
			}));
			addRenderableWidget(new GlassButton(right - 18 - 4 - 70, top + 3, 70, 14, "Move here", 0, b -> {
				Minecraft mc = Minecraft.getInstance();
				if (mc.player != null) {
					zn.x = mc.player.blockPosition().getX();
					zn.y = mc.player.blockPosition().getY();
					zn.z = mc.player.blockPosition().getZ();
					zn.dim = SoundMuffler.currentDim();
					changed();
				}
			}));
			addRenderableWidget(new GlassButton(right - 18 - 4 - 70 - 4 - 54, top + 3, 54, 14, "Rename", 0, b ->
					minecraft.gui.setScreen(new NamePromptScreen(this, "Rename zone", "Name of this quiet zone", title(zn, idx), v -> {
						zn.name = v.trim();
						SoundMuffler.store(zones);
					}))));
			// Zeile 2: Mob (Auswahl-Liste) und Groesse
			int y2 = top + 24;
			int mx = x0 + 34;
			addRenderableWidget(new GlassButton(mx, y2, 110, 16, SoundMuffler.TARGETS[zn.target].name() + "  ▾", 4, b ->
					minecraft.gui.setScreen(new TargetPicker(this, zn.target, t -> {
						zn.target = t;
						SoundMuffler.store(zones);
					}))));
			int sx = mx + 110 + 46;
			for (int s : SIZES) {
				int sw = s >= 10 ? 22 : 18;
				addRenderableWidget(new GlassButton(sx, y2, sw, 16, String.valueOf(s), zn.size == s ? 1 : 0, b -> {
					zn.size = s;
					changed();
				}));
				sx += sw + 2;
			}
			addRenderableWidget(new GlassButton(sx + 4, y2, 16, 16, "-", 0, b -> {
				zn.size = Math.max(3, zn.size - 1);
				changed();
			}));
			addRenderableWidget(new GlassButton(sx + 22, y2, 16, 16, "+", 0, b -> {
				zn.size = Math.min(63, zn.size + 1);
				changed();
			}));
			// Zeile 3: Lautstaerke
			int y3 = top + 44;
			int vx = x0 + 52;
			for (int v : VOLUMES) {
				String l = v == 0 ? "Muted" : v + "%";
				int vw = v == 0 ? 50 : 30;
				addRenderableWidget(new GlassButton(vx, y3, vw, 16, l, zn.volume == v ? (v == 0 ? 3 : 1) : 0, b -> {
					zn.volume = v;
					changed();
				}));
				vx += vw + 2;
			}
			addRenderableWidget(new GlassButton(vx + 4, y3, 16, 16, "-", 0, b -> {
				zn.volume = Math.max(0, zn.volume - 5);
				changed();
			}));
			addRenderableWidget(new GlassButton(vx + 22, y3, 16, 16, "+", 0, b -> {
				zn.volume = Math.min(100, zn.volume + 5);
				changed();
			}));
		}
		int by = py + ph - 30;
		GlassButton add = new GlassButton(px + 16, by, 150, 20, "+ New area where I stand", 2, b -> {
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
		addRenderableWidget(new GlassButton(px + 172, by, 110, 20,
				Settings.SM_SHOW.bool() ? "Show areas: On" : "Show areas: Off", 0, b -> {
			Settings.SM_SHOW.set(Settings.SM_SHOW.bool() ? 0 : 1);
			Settings.save();
			rebuildWidgets();
		}));
		if (!Settings.SOUND_MUFFLER.enabled) {
			addRenderableWidget(new GlassButton(px + 288, by, 90, 20, "Turn mod on", 1, b -> {
				Settings.SOUND_MUFFLER.enabled = true;
				Settings.save();
				rebuildWidgets();
			}));
		}
		addRenderableWidget(new GlassButton(px + pw - 16 - 80, by, 80, 20, "Done", 1, b -> onClose()));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Ui.fill(g, px + 16, py + 13, 3, 10, 1, Theme.ACCENT);
		Ui.text(g, font, "Quiet Zones", Ui.BOLD, px + 24, py + 13, Theme.TEXT);
		Txt.drawString(g, font, Settings.SOUND_MUFFLER.enabled
						? "Mobs and sounds you pick are quieter inside each area."
						: "The mod is off - the areas only work when it is on.",
				px + 16, py + 28, Settings.SOUND_MUFFLER.enabled ? Theme.TEXT_MUTE : 0xFFFF7070, false);
		if (zones.size() > rows) {
			String p = (offset + 1) + "-" + Math.min(zones.size(), offset + rows) + " of " + zones.size() + "  (scroll)";
			Txt.drawString(g, font, p, px + pw - 16 - font.width(p), py + 14, Theme.TEXT_MUTE, false);
		}
		if (zones.isEmpty()) {
			Txt.drawCenteredString(g, font, "No zones yet. Stand in the middle of your farm and click \"+ New area\".",
					px + pw / 2, py + TOP + 22, Theme.TEXT_MUTE);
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
			Ui.box(g, px + 8, top - 3, pw - 16, CARD_H - 6, 8, zn.on ? 0x1CFFFFFF : 0x0CFFFFFF, zn.on ? 0x22FFFFFF : 0x12FFFFFF);
			int x0 = px + 16;
			Ui.text(g, font, Ui.fit(font, title(zn, idx), 110), Ui.BOLD, x0 + 40, top + 6, zn.on ? Theme.ACCENT : Theme.TEXT_MUTE);
			String where = SoundMuffler.dimName(zn.dim) + "  " + zn.x + " " + zn.y + " " + zn.z;
			if (mc.player != null && zn.dim.equals(SoundMuffler.currentDim())) {
				double d = Math.sqrt(mc.player.blockPosition().distSqr(new net.minecraft.core.BlockPos(zn.x, zn.y, zn.z)));
				where += "  · " + Math.round(d) + "m";
			}
			int wx = x0 + 156;
			int wmax = px + pw - 16 - 18 - 4 - 70 - 4 - 54 - 6 - wx;
			Ui.textScaled(g, font, Ui.fit(font, where, (int) (wmax / 0.8f)), Ui.REG, wx, top + 7, Theme.TEXT_MUTE, 0.8f);
			Txt.drawString(g, font, "Mob", x0, top + 28, Theme.TEXT_MUTE, false);
			int sizeX = x0 + 34 + 110 + 10;
			Txt.drawString(g, font, zn.size + "³", sizeX, top + 28, Theme.TEXT, false);
			Txt.drawString(g, font, "Volume", x0, top + 48, Theme.TEXT_MUTE, false);
			int vx = x0 + 52 + 52 + 4 * 32 + 4 + 38 + 8;
			Txt.drawString(g, font, zn.volume == 0 ? "Muted" : zn.volume + "%", vx, top + 48, zn.volume == 0 ? 0xFFFF8080 : Theme.TEXT, false);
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
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Auswahl-Liste aller Mobs / Geraeusche als Raster; die aktuelle Wahl ist hervorgehoben. */
	static final class TargetPicker extends Screen {
		private final Screen parent;
		private final int current;
		private final java.util.function.IntConsumer done;
		private int px, py, pw, ph;

		TargetPicker(Screen parent, int current, java.util.function.IntConsumer done) {
			super(Component.literal("Pick a mob"));
			this.parent = parent;
			this.current = current;
			this.done = done;
		}

		@Override
		protected void init() {
			int n = SoundMuffler.TARGETS.length;
			int cols = width >= 460 ? 3 : 2;
			int bw = 130;
			int rowsN = (n + cols - 1) / cols;
			pw = cols * (bw + 6) + 26;
			ph = 46 + rowsN * 20 + 36;
			px = (width - pw) / 2;
			py = Math.max(6, (height - ph) / 2);
			for (int i = 0; i < n; i++) {
				int t = i;
				int x = px + 16 + (i % cols) * (bw + 6);
				int y = py + 40 + (i / cols) * 20;
				addRenderableWidget(new GlassButton(x, y, bw, 17, SoundMuffler.TARGETS[i].name(), i == current ? 1 : 0, b -> {
					done.accept(t);
					onClose();
				}));
			}
			addRenderableWidget(new GlassButton(px + pw - 16 - 80, py + ph - 28, 80, 20, "Cancel", 0, b -> onClose()));
		}

		@Override
		public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
			Theme.dim(g, width, height);
			Theme.panel(g, px, py, pw, ph);
			Ui.fill(g, px + 16, py + 13, 3, 10, 1, Theme.ACCENT);
			Ui.text(g, font, "Which sounds should be quieter?", Ui.BOLD, px + 24, py + 13, Theme.TEXT);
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
}
