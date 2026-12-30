package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Tasten teilen: ganze Kategorien oder einzelne Tasten ankreuzen und schicken. Beim Empfaenger dieselbe Liste mit
 * "jetzt -> neu"; er kreuzt an, was er haben will, und kann es danach zuruecknehmen.
 */
public class ShareKeysScreen extends PanelScreen {
	private static final int ROW = 17, HEAD = 21;
	private final String to;
	private final Share.Offer offer;
	private final List<Share.Key> all;
	private final Set<String> picked = new HashSet<>();
	private final Set<String> closed = new HashSet<>();
	private String find = "", error = "";
	private Map<String, String> undo;
	private GlassButton go;

	/** Schicken: offer = null. Empfangen: to = null. */
	public ShareKeysScreen(Screen parent, String to, Share.Offer offer) {
		super(parent, offer == null ? "Share hotkeys with " + to : "Hotkeys from " + offer.from(), 400, 280);
		this.to = to;
		this.offer = offer;
		all = offer == null ? Share.mine() : Share.keys(offer);
		for (Share.Key k : all) {
			if (offer != null && differs(k)) {
				picked.add(k.id());
			} else if (offer == null) {
				closed.add(k.group()); // erst nur die Kategorien zeigen
			}
		}
	}

	/** Gibt es die Taste hier, und waere sie anders? */
	private boolean differs(Share.Key k) {
		String now = Share.current(k.id());
		return now != null && !now.equals(k.key());
	}

	private boolean usable(Share.Key k) {
		return offer == null || differs(k);
	}

	@Override
	protected void build() {
		if (undo != null) {
			button(px + pw - 16 - 90, py + ph - 30, 90, "Done", 1, this::onClose);
			button(px + pw - 16 - 90 - 96, py + ph - 30, 90, "Undo", 0, () -> {
				Share.apply(undo);
				undo = null;
				rebuild();
			});
			return;
		}
		FlatEditBox box = new FlatEditBox(font, px + 16, py + 33, 150, 18, Component.literal("Search"));
		box.icon("search");
		box.setHint(Component.literal("Search hotkeys"));
		box.setValue(find);
		box.setResponder(s -> find = s.trim().toLowerCase(Locale.ROOT));
		addRenderableWidget(box);
		go = button(px + pw - 16 - 130, py + ph - 30, 130, "", 1, this::go);
		button(px + pw - 16 - 130 - 76, py + ph - 30, 70, offer == null ? "Cancel" : "No thanks", 0, () -> {
			if (offer != null) {
				Share.answer(offer, "no");
			}
			onClose();
		});
	}

	private void go() {
		if (picked.isEmpty()) {
			return;
		}
		List<Share.Key> chosen = all.stream().filter(k -> picked.contains(k.id())).toList();
		if (offer == null) {
			if (Share.sendKeys(to, chosen)) {
				onClose();
				FriendToasts.show("Hotkeys sent", to + " can take them over now.", to, FriendToasts.BLUE);
			} else {
				error = "Too many at once. Pick fewer.";
			}
			return;
		}
		Map<String, String> m = new LinkedHashMap<>();
		chosen.forEach(k -> m.put(k.id(), k.key()));
		undo = Share.apply(m);
		Share.answer(offer, "done");
		rebuild();
	}

	private boolean match(Share.Key k) {
		return find.isEmpty() || (k.label() + " " + k.group() + " " + Share.show(k.key())).toLowerCase(Locale.ROOT).contains(find);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		if (undo != null) {
			listH = content = 0;
			Ui.icon(g, "check", px + pw / 2 - 12, py + ph / 2 - 44, 24, OK);
			Ui.center(g, font, undo.size() == 1 ? "1 hotkey changed" : undo.size() + " hotkeys changed", px + pw / 2, py + ph / 2 - 8, Ui.TEXT);
			Ui.center(g, font, "You can take it back with Undo.", px + pw / 2, py + ph / 2 + 8, Ui.DIM);
			return;
		}
		int x = px + 174, y = py + 34;
		x += chip(g, x, y, "All", false, mx, my, () -> all.stream().filter(k -> match(k) && usable(k)).forEach(k -> picked.add(k.id()))) + 4;
		x += chip(g, x, y, "None", false, mx, my, picked::clear) + 4;
		if (offer == null) {
			chip(g, x, y, "Only what I changed", false, mx, my, () -> {
				picked.clear();
				all.stream().filter(Share.Key::changed).forEach(k -> picked.add(k.id()));
			});
		}
		listY = py + 58;
		listH = ph - 58 - 40;
		Map<String, List<Share.Key>> groups = new LinkedHashMap<>();
		for (Share.Key k : all) {
			if (match(k)) {
				groups.computeIfAbsent(k.group(), n -> new ArrayList<>()).add(k);
			}
		}
		beginList(g);
		int start = listY - scroll();
		y = start;
		for (var e : groups.entrySet()) {
			List<Share.Key> keys = e.getValue();
			boolean open = !find.isEmpty() || !closed.contains(e.getKey());
			if (shown(y, HEAD)) {
				group(g, e.getKey(), keys, open, y, mx, my);
			}
			y += HEAD;
			if (open) {
				for (Share.Key k : keys) {
					if (shown(y, ROW)) {
						row(g, k, y, mx, my);
					}
					y += ROW;
				}
			}
			y += 3;
		}
		content = y - start;
		endList(g);
		if (groups.isEmpty()) {
			Ui.center(g, font, "Nothing found", px + pw / 2, listY + 20, Ui.MUTE);
		}
		int n = (int) all.stream().filter(k -> picked.contains(k.id())).count();
		go.active = n > 0;
		go.setLabel(n == 0 ? "Choose hotkeys" : (offer == null ? "Share " : "Use ") + n + (n == 1 ? " hotkey" : " hotkeys"));
		small(g, error.isEmpty() ? offer == null ? "Click a category or single keys." : "Nothing changes until you click Use." : error, px + 18, py + ph - 23, error.isEmpty() ? Ui.MUTE : RED, pw - 250);
	}

	private void group(GuiGraphicsExtractor g, String name, List<Share.Key> keys, boolean open, int y, int mx, int my) {
		List<Share.Key> can = keys.stream().filter(this::usable).toList();
		long on = can.stream().filter(k -> picked.contains(k.id())).count();
		boolean inList = Ui.in(mx, my, px + 6, listY, pw - 12, listH), hov = inList && Ui.in(mx, my, px + 14, y, pw - 32, HEAD - 2);
		Ui.box(g, px + 14, y, pw - 32, HEAD - 2, 8, hov ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
		check(g, px + 20, y + 4, can.isEmpty() || on == 0 ? 0 : on == can.size() ? 1 : 2, hov);
		Ui.text(g, font, name, Ui.BOLD, px + 37, y + 6, Ui.TEXT);
		String count = on + " / " + can.size();
		small(g, count, px + pw - 40 - Math.round(Ui.width(font, count) * 0.85f), y + 6, Ui.DIM, 60);
		Ui.icon(g, open ? "chevron_down" : "chevron_right", px + pw - 33, y + 5, 9, Ui.DIM);
		listHit(px + 14, y, 22, HEAD - 2, () -> {
			if (on == can.size()) {
				can.forEach(k -> picked.remove(k.id()));
			} else {
				can.forEach(k -> picked.add(k.id()));
			}
		});
		listHit(px + 36, y, pw - 54, HEAD - 2, () -> {
			if (!closed.remove(name)) {
				closed.add(name);
			}
		});
	}

	private void row(GuiGraphicsExtractor g, Share.Key k, int y, int mx, int my) {
		boolean can = usable(k), on = picked.contains(k.id()), hov = can && Ui.in(mx, my, px + 6, listY, pw - 12, listH) && Ui.in(mx, my, px + 22, y, pw - 42, ROW);
		if (hov) {
			Ui.fill(g, px + 22, y, pw - 42, ROW, 6, Ui.TILE);
		}
		if (can) {
			check(g, px + 27, y + 3, on ? 1 : 0, hov);
		}
		String now = offer == null ? null : Share.current(k.id()), key = Share.show(k.key());
		String right = offer != null && now == null ? "not available here" : offer != null && !differs(k) ? "same as yours" : key;
		int c = can ? Ui.TEXT : Ui.MUTE, rw = Math.round(Ui.width(font, right) * 0.85f), rx = px + pw - 30 - rw;
		if (can) {
			Ui.box(g, rx - 5, y + 2, rw + 10, ROW - 4, 5, Ui.FIELD, Ui.LINE);
		}
		small(g, right, rx, y + 5, c, 200);
		if (offer != null && can) {
			String was = Share.show(now) + "  \u2192";
			int ww = Math.round(Ui.width(font, was) * 0.85f);
			rx -= ww + 11;
			small(g, was, rx, y + 5, Ui.MUTE, 200);
		}
		small(g, k.label(), px + 43, y + 5, c, rx - px - 53);
		if (can) {
			listHit(px + 22, y, pw - 42, ROW, () -> {
				if (!picked.remove(k.id())) {
					picked.add(k.id());
				}
			});
		}
	}
}
