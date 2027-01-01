package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Sound Muffler: links die Bereiche, rechts was darin stumm oder leiser ist (gerade gehoert, Mobs, Gruppen). */
public class SoundMufflerScreen extends PanelScreen {
	private static final int LEFT = 132;
	private static final String[] TABS = {"Just heard", "Mobs", "More sounds"};
	private final List<SoundMuffler.Zone> zones = new ArrayList<>(SoundMuffler.zones());
	private int at, tab, first;
	private FlatEditBox find;
	private String query = "";
	private boolean sliding;
	private int barX, barW;

	public SoundMufflerScreen(Screen parent) {
		super(parent, "Sound Muffler", 470, 300);
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new SoundMufflerScreen(mc.gui.screen()));
	}

	private void save() {
		SoundMuffler.store(zones);
	}

	private static String title(SoundMuffler.Zone zn, int i) {
		return zn.name.isBlank() ? zn.size == 0 ? "Everywhere" : "Area " + (i + 1) : zn.name;
	}

	private void add(int size) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		SoundMuffler.Zone zn = new SoundMuffler.Zone();
		here(zn);
		zn.size = size;
		zones.add(zn);
		at = zones.size() - 1;
		if (!Settings.SOUND_MUFFLER.enabled) {
			Settings.SOUND_MUFFLER.enabled = true;
		}
		save();
		rebuild();
	}

	private static void here(SoundMuffler.Zone zn) {
		var p = Minecraft.getInstance().player.blockPosition();
		zn.x = p.getX();
		zn.y = p.getY();
		zn.z = p.getZ();
		zn.dim = SoundMuffler.currentDim();
	}

	@Override
	protected void build() {
		at = Math.max(0, Math.min(at, zones.size() - 1));
		button(px + 14, py + ph - 52, LEFT - 8, "+ Area around me", 1, () -> add(15)).active = minecraft.player != null;
		button(px + 14, py + ph - 28, LEFT - 8, "+ Everywhere", 0, () -> add(0)).active = minecraft.player != null;
		if (zones.isEmpty()) {
			return;
		}
		int x = px + LEFT + 18, w = pw - LEFT - 32;
		find = new FlatEditBox(font, x + w - 104, py + 108, 104, 17, Component.literal("Search")).icon("search");
		find.setValue(query);
		find.setResponder(v -> {
			query = v;
			scrollTop();
		});
		addRenderableWidget(find);
	}

	/** An = alle Anfaenge dieser Gruppe sind dabei. */
	private static boolean has(SoundMuffler.Zone zn, String... p) {
		return zn.sounds.containsAll(List.of(p));
	}

	private void flip(SoundMuffler.Zone zn, String... p) {
		if (has(zn, p)) {
			List.of(p).forEach(zn.sounds::remove);
		} else {
			zn.sounds.addAll(List.of(p));
		}
		save();
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		left(g, mx, my);
		Ui.fill(g, px + LEFT + 11, py + 38, 1, ph - 52, 0, Ui.LINE);
		int x = px + LEFT + 18, w = pw - LEFT - 32;
		if (zones.isEmpty()) {
			Ui.icon(g, "speaker_off", x + w / 2 - 12, py + ph / 2 - 44, 24, Ui.MUTE);
			int y = py + ph / 2 - 12;
			for (String s : new String[] {"Stand in the middle of your farm", "and press \"+ Area around me\".", "Then pick which mobs and sounds", "should be quiet there."}) {
				Ui.center(g, font, s, x + w / 2, y, Ui.DIM);
				y += 12;
			}
			return;
		}
		SoundMuffler.Zone zn = zones.get(at);
		// Kopf: Name, umbenennen, loeschen
		Ui.text(g, font, Ui.fit(font, title(zn, at), w - 120), Ui.BOLD, x, py + 41, Ui.TEXT);
		int r = x + w;
		r -= 46;
		chip(g, r, py + 37, "Delete", false, mx, my, () -> {
			zones.remove(zn);
			save();
			rebuild();
		});
		r -= 52;
		chip(g, r, py + 37, "Rename", false, mx, my, () -> minecraft.gui.setScreen(new NamePromptScreen(this, "Rename", "Name of this area", title(zn, at), v -> {
			zn.name = v.trim();
			save();
		})));
		// Groesse
		int y = py + 58, cx = x;
		if (zn.size == 0) {
			small(g, "Works in the whole world.", x, y + 4, Ui.DIM, w);
		} else {
			small(g, "Size", x, y + 4, Ui.DIM, 40);
			cx = x + 44;
			cx += chip(g, cx, y, "-", false, mx, my, () -> {
				zn.size = Math.max(3, zn.size - 2);
				save();
			}) + 3;
			String s = zn.size + " blocks";
			Ui.textScaled(g, font, s, Ui.BOLD, cx + 2, y + 4.2f, Ui.TEXT, 0.85f);
			cx += 48;
			cx += chip(g, cx, y, "+", false, mx, my, () -> {
				zn.size = Math.min(99, zn.size + 2);
				save();
			}) + 8;
			if (minecraft.player != null) {
				cx += chip(g, cx, y, "Move here", false, mx, my, () -> {
					here(zn);
					save();
				}) + 4;
			}
			chip(g, cx, y, "Show", Settings.SM_SHOW.bool(), mx, my, () -> {
				Settings.SM_SHOW.set(Settings.SM_SHOW.bool() ? 0 : 1);
				Settings.save();
			});
		}
		// Lautstaerke: ziehen oder Schnellwahl
		y += 22;
		small(g, "Volume", x, y + 4, Ui.DIM, 44);
		barX = x + 44;
		barW = Math.max(60, w - 44 - 52);
		int k = Math.round(barW * zn.volume / 100f);
		Ui.fill(g, barX, y + 5, barW, 5, 2, Ui.TRACK);
		Ui.fill(g, barX, y + 5, Math.max(5, k), 5, 2, Ui.BLUE);
		Ui.fill(g, barX + Math.max(0, Math.min(barW - 9, k - 4)), y + 3, 9, 9, 4, 0xFFFFFFFF);
		String v = zn.volume == 0 ? "Muted" : zn.volume + "%";
		Ui.textScaled(g, font, v, Ui.BOLD, x + w - Ui.width(font, v, Ui.BOLD) * 0.85f, y + 4.2f, zn.volume == 0 ? RED : Ui.TEXT, 0.85f);
		// Auswahl
		y = py + 109;
		cx = x;
		for (int i = 0; i < TABS.length; i++) {
			int t = i;
			cx += chip(g, cx, y, TABS[i], tab == i, mx, my, () -> {
				tab = t;
				scrollTop();
			}) + 4;
		}
		listY = y + 21;
		listH = py + ph - 14 - listY;
		beginList(g);
		int ly = listY - scroll();
		int start = ly;
		String q = query.trim().toLowerCase(Locale.ROOT);
		int col = (w - 10) / 2;
		int n = 0;
		if (tab == 0) {
			boolean any = false;
			for (String id : SoundMuffler.recent()) {
				String name = SoundMuffler.pretty(id);
				if (!q.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(q) && !id.contains(q)) {
					continue;
				}
				any = true;
				row(g, zn, x, ly, w - 6, name, null, mx, my, id);
				ly += 20;
			}
			if (!any) {
				small(g, Settings.SOUND_MUFFLER.enabled ? "Nothing heard yet. Play for a moment and come back." : "Turn the mod on first, then the last sounds show up here.", x, ly + 6, Ui.MUTE, w - 6);
				ly += 20;
			}
		} else if (tab == 1) {
			for (SoundMuffler.Mob m : SoundMuffler.mobs()) {
				if (q.isEmpty() || m.name().toLowerCase(Locale.ROOT).contains(q) || m.id().contains(q)) {
					row(g, zn, x + n % 2 * (col + 4), ly + n / 2 * 20, col, m.name(), m.egg() == null ? null : new ItemStack(m.egg()), mx, my, "entity." + m.id() + ".");
					n++;
				}
			}
			ly += (n + 1) / 2 * 20;
		} else {
			for (SoundMuffler.Target t : SoundMuffler.GROUPS) {
				if (q.isEmpty() || t.name().toLowerCase(Locale.ROOT).contains(q)) {
					row(g, zn, x + n % 2 * (col + 4), ly + n / 2 * 20, col, t.name(), null, mx, my, t.prefixes());
					n++;
				}
			}
			ly += (n + 1) / 2 * 20;
		}
		content = ly - start + 4;
		endList(g);
	}

	private void row(GuiGraphicsExtractor g, SoundMuffler.Zone zn, int x, int y, int w, String name, ItemStack icon, int mx, int my, String... p) {
		if (!shown(y, 20)) {
			return;
		}
		boolean own = has(zn, p), on = own || SoundMuffler.matches(zn.sounds, p[0].isEmpty() ? "?" : p[0]), h = my >= listY && my < listY + listH && Ui.in(mx, my, x, y, w, 18);
		Ui.fill(g, x, y, w, 18, 6, h ? Ui.TILE_HOVER : Ui.TILE);
		check(g, x + 5, y + 3, own ? 1 : on ? 2 : 0, h);
		int tx = x + 21;
		if (icon != null) {
			Gfx.item(g, icon, tx, y + 1);
			tx += 19;
		}
		small(g, name, tx, y + 6, on ? Ui.TEXT : Ui.DIM, x + w - tx - 4);
		listHit(x, y, w, 18, () -> flip(zn, p));
	}

	private void left(GuiGraphicsExtractor g, int mx, int my) {
		int y = py + 38, rows = Math.max(1, (ph - 38 - 60) / 32);
		first = Math.max(0, Math.min(first, zones.size() - rows));
		if (at < first) {
			first = at;
		} else if (at >= first + rows) {
			first = at - rows + 1;
		}
		for (int i = first; i < Math.min(zones.size(), first + rows); i++, y += 32) {
			SoundMuffler.Zone zn = zones.get(i);
			int n = i, x = px + 14, w = LEFT - 8;
			boolean h = Ui.in(mx, my, x, y, w, 29);
			Ui.box(g, x, y, w, 29, 9, i == at ? Ui.TILE_HOVER : h ? Ui.TILE_HOVER : Ui.TILE, i == at ? Ui.BLUE : Ui.LINE);
			Ui.textScaled(g, font, Ui.fit(font, title(zn, i), (int) ((w - 40) / 0.9f)), Ui.BOLD, x + 8, y + 5.5f, zn.on ? Ui.TEXT : Ui.MUTE, 0.9f);
			String s = zn.sounds.isEmpty() ? "nothing picked" : zn.sounds.size() == 1 ? SoundMuffler.pretty(zn.sounds.iterator().next()) : zn.sounds.size() + " sounds";
			Ui.textScaled(g, font, Ui.fit(font, s, (int) ((w - 40) / 0.75f)), Ui.REG, x + 8, y + 17.5f, Ui.MUTE, 0.75f);
			Ui.toggle(g, x + w - 27, y + 9, 20, 11, zn.on, false);
			hit(x + w - 30, y, 30, 29, () -> {
				zn.on = !zn.on;
				save();
			});
			hit(x, y, w, 29, () -> {
				at = n;
				scrollTop();
			});
		}
	}

	private boolean slide(double mx) {
		if (zones.isEmpty()) {
			return false;
		}
		zones.get(at).volume = (int) Math.round(Math.max(0, Math.min(1, (mx - barX) / barW)) * 20) * 5;
		return true;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		if (jxEvent.button() == 0 && !zones.isEmpty() && Ui.in(jxEvent.x(), jxEvent.y(), barX - 4, py + 80, barW + 8, 16)) {
			sliding = slide(jxEvent.x());
			return true;
		}
		return super.mouseClicked(jxEvent, jxDouble);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		return sliding ? slide(jxEvent.x()) : super.mouseDragged(jxEvent, dx, dy);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		if (sliding) {
			sliding = false;
			save();
			return true;
		}
		return super.mouseReleased(jxEvent);
	}
}
