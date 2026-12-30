package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Das eigene Pack teilen (auswaehlen, was mit soll) oder ein angebotenes Pack ansehen und holen. */
public class SharePackScreen extends PanelScreen {
	private final String to;
	private final Share.Offer offer;
	private volatile SharePack.Content have;
	private boolean settings = true, packs = true, shaders = true;
	private final Set<String> worlds = new LinkedHashSet<>();
	private String name;
	private SharePack.Job job;
	private int shownStep = -1;
	private GlassButton go;

	/** Schicken: offer = null. Empfangen: to = null. */
	public SharePackScreen(Screen parent, String to, Share.Offer offer) {
		super(parent, offer == null ? "Share your pack with " + to : "Pack from " + offer.from(), 380, 262);
		this.to = to;
		this.offer = offer;
		name = net.minecraft.client.Minecraft.getInstance().getUser().getName() + "'s pack";
		if (offer == null) {
			Thread t = new Thread(() -> have = SharePack.scan(), "JenoXx-Share-Scan");
			t.setDaemon(true);
			t.start();
		}
	}

	@Override
	protected void build() {
		int by = py + ph - 30, right = px + pw - 16;
		go = null;
		shownStep = job == null ? -1 : job.step;
		if (job == null) {
			if (offer == null) {
				FlatEditBox box = new FlatEditBox(font, px + 66, py + 34, pw - 82, 18, Component.literal("Name"));
				box.setMaxLength(40);
				box.setValue(name);
				box.setResponder(s -> name = s.trim());
				addRenderableWidget(box);
			}
			go = button(right - 110, by, 110, offer == null ? "Share pack" : "Get this pack", 1, () -> {
				if (offer != null) {
					job = SharePack.receive(offer);
				} else if (have != null) {
					job = SharePack.start(to, have, new SharePack.Choice(name.isBlank() ? "Shared pack" : name, settings, packs, shaders, Set.copyOf(worlds)));
				}
				rebuild();
			});
			button(right - 186, by, 70, offer == null ? "Cancel" : "No thanks", 0, () -> {
				if (offer != null) {
					Share.answer(offer, "no");
				}
				onClose();
			});
		} else if (job.step < 3) {
			button(right - 90, by, 90, "Cancel", 0, () -> {
				job.cancel();
				rebuild();
			});
			if (offer == null) {
				button(right - 212, by, 116, "Keep playing", 1, this::onClose);
			}
		} else {
			button(right - 90, by, 90, "Done", 1, this::onClose);
			if (job.step == 3 && offer != null) {
				button(right - 206, by, 110, "Open folder", 0, () -> net.minecraft.util.Util.getPlatform().openFile(job.file.getParent().toFile()));
			} else if (job.step == 4 && offer == null) {
				button(right - 186, by, 90, "Back", 0, () -> {
					job = null;
					rebuild();
				});
			}
		}
	}

	@Override
	public void tick() {
		if (job != null && job.step != shownStep) {
			rebuild();
		}
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		listH = content = 0;
		if (job != null) {
			progress(g);
		} else if (offer != null) {
			offered(g);
		} else {
			choose(g, mx, my);
		}
	}

	private void row(GuiGraphicsExtractor g, int y, String title, String sub, int state, boolean fixed, int mx, int my, Runnable r) {
		boolean hov = !fixed && Ui.in(mx, my, px + 6, listY, pw - 12, listH) && Ui.in(mx, my, px + 14, y, pw - 32, 24);
		Ui.box(g, px + 14, y, pw - 32, 24, 9, hov ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
		check(g, px + 21, y + 7, state, hov);
		Ui.text(g, font, Ui.fit(font, title, pw - 170), px + 40, y + 8, Ui.TEXT);
		small(g, sub, px + pw - 27 - Math.round(Ui.width(font, sub) * 0.85f), y + 9, Ui.DIM, 200);
		if (!fixed) {
			listHit(px + 14, y, pw - 32, 24, r);
		}
	}

	private static String count(int n, String one, String many) {
		return n + " " + (n == 1 ? one : many);
	}

	private void choose(GuiGraphicsExtractor g, int mx, int my) {
		Ui.text(g, font, "Name", px + 18, py + 39, Ui.DIM);
		listY = py + 60;
		listH = ph - 60 - 56;
		SharePack.Content c = have;
		go.active = c != null;
		if (c == null) {
			Ui.center(g, font, "Looking at your pack...", px + pw / 2, listY + 40, Ui.MUTE);
			return;
		}
		beginList(g);
		int start = listY - scroll(), y = start;
		row(g, y, "Mods", count(c.mods().size(), "mod", "mods"), 1, true, mx, my, () -> { });
		y += 27;
		row(g, y, "Settings and hotkeys", "options and mod settings", settings ? 1 : 0, false, mx, my, () -> settings = !settings);
		y += 27;
		if (!c.packs().isEmpty()) {
			row(g, y, "Resource packs", count(c.packs().size(), "pack", "packs"), packs ? 1 : 0, false, mx, my, () -> packs = !packs);
			y += 27;
		}
		if (!c.shaders().isEmpty()) {
			row(g, y, "Shaders", count(c.shaders().size(), "shader", "shaders"), shaders ? 1 : 0, false, mx, my, () -> shaders = !shaders);
			y += 27;
		}
		if (!c.worlds().isEmpty()) {
			Ui.textScaled(g, font, "Worlds", Ui.BOLD, px + 18, y + 5, Ui.DIM, 0.85f);
			y += 17;
			for (SharePack.World w : c.worlds()) {
				if (shown(y, 24)) {
					row(g, y, w.folder(), SharePack.size(w.size()), worlds.contains(w.folder()) ? 1 : 0, false, mx, my, () -> {
						if (!worlds.remove(w.folder())) {
							worlds.add(w.folder());
						}
					});
				}
				y += 27;
			}
		}
		content = y - start;
		endList(g);
		long size = c.worlds().stream().filter(w -> worlds.contains(w.folder())).mapToLong(SharePack.World::size).sum();
		boolean much = size > SharePack.MAX;
		small(g, much ? "These worlds are very big. Up to " + SharePack.size(SharePack.MAX) + " packed can be sent." : "Accounts, passwords, chats and waypoints are never sent along.", px + 18, py + ph - 49, much ? 0xFFFFB84D : Ui.MUTE, pw - 36);
	}

	private void offered(GuiGraphicsExtractor g) {
		var o = offer.data();
		int y = py + 40;
		Ui.box(g, px + 16, y, pw - 32, 128, 12, Ui.TILE, Ui.LINE);
		Ui.icon(g, "cube", px + 28, y + 12, 22, Ui.TEXT);
		Ui.text(g, font, Ui.fit(font, Share.clean(SharePack.str(o, "n"), 40), pw - 100), Ui.BOLD, px + 60, y + 12, Ui.TEXT);
		small(g, "Minecraft " + Share.clean(SharePack.str(o, "mc"), 12) + "  \u00b7  " + SharePack.size(Math.max(1, SharePack.num(o, "size"))), px + 60, y + 25, Ui.DIM, pw - 100);
		List<String> has = new ArrayList<>();
		has.add(count(SharePack.num(o, "mods"), "mod", "mods"));
		if (SharePack.num(o, "set") > 0) {
			has.add("settings and hotkeys");
		}
		if (SharePack.num(o, "rp") > 0) {
			has.add(count(SharePack.num(o, "rp"), "resource pack", "resource packs"));
		}
		if (SharePack.num(o, "sh") > 0) {
			has.add(count(SharePack.num(o, "sh"), "shader", "shaders"));
		}
		if (o.has("w") && o.get("w").isJsonArray()) {
			o.getAsJsonArray("w").forEach(w -> has.add("world \"" + Share.clean(w.getAsString(), 40) + "\""));
		}
		int ty = para(g, "Inside: " + String.join(", ", has), px + 28, y + 46, pw - 56, Ui.TEXT) + 4;
		if (SharePack.num(o, "missing") > 0) {
			para(g, count(SharePack.num(o, "missing"), "mod is", "mods are") + " not on Modrinth and cannot be shared.", px + 28, ty, pw - 56, Ui.MUTE);
		}
		para(g, SharePack.launcher() ? "Your own profile stays as it is. The JenoXx Launcher adds the pack as a new profile." : "Your game stays as it is. You get a file that every Minecraft launcher can import.", px + 18, y + 138, pw - 36, Ui.DIM);
	}

	private void progress(GuiGraphicsExtractor g) {
		int mid = px + pw / 2, y = py + ph / 2 - 40;
		if (job.step == 3) {
			Ui.icon(g, "check", mid - 12, y - 14, 24, OK);
			Ui.center(g, font, offer == null ? job.who + " got your pack" : "The pack is here", mid, y + 20, Ui.TEXT);
			if (offer != null) {
				para(g, SharePack.launcher() ? "Open the JenoXx Launcher. It asks if you want to add the pack as a new profile." : "Import the file \"" + job.file.getFileName() + "\" in your launcher.", px + 40, y + 36, pw - 80, Ui.DIM);
			}
			return;
		}
		if (job.step == 4) {
			Ui.icon(g, "close", mid - 10, y - 12, 20, RED);
			para(g, job.error, px + 40, y + 20, pw - 80, Ui.TEXT);
			return;
		}
		Ui.center(g, font, job.text, mid, y, Ui.TEXT);
		double k = job.total > 0 ? job.done / (double) job.total : 0;
		if (job.step == 1) {
			small(g, "They got a message in the chat. Stay online until it is done.", px + 40, y + 34, Ui.MUTE, pw - 80);
		} else {
			bar(g, px + 40, y + 18, pw - 80, k);
			small(g, job.total > 0 ? SharePack.size(job.done) + " of " + SharePack.size(job.total) : "", px + 40, y + 34, Ui.MUTE, pw - 80);
		}
		if (offer == null && !job.missing.isEmpty()) {
			para(g, "Not on Modrinth, so not included: " + String.join(", ", job.missing.subList(0, Math.min(4, job.missing.size()))) + (job.missing.size() > 4 ? " and " + (job.missing.size() - 4) + " more" : ""),
					px + 40, y + 52, pw - 80, 0xFFFFB84D);
		}
	}
}
