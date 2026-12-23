package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Konto wechseln (Klick auf Kopf und Name unten links im Menue). */
public class AccountsScreen extends Screen {
	private static final int ROW = 34, MAX = 6;
	private final Screen parent;
	private List<AccountSwitch.Account> list;
	private String status = "";
	private boolean error, busy;
	private int px, py, pw, ph;

	public AccountsScreen(Screen parent) {
		super(Component.literal("Accounts"));
		this.parent = parent;
	}

	private void load() {
		if (!AccountSwitch.available()) {
			error = true;
			status = "Start the game from the JenoXx Client launcher to switch accounts.";
			list = List.of();
			return;
		}
		status = "Loading your accounts...";
		AccountSwitch.list().whenComplete((l, e) -> minecraft.execute(() -> {
			list = l == null ? List.of() : l;
			error = e != null;
			status = e != null ? message(e) : "";
			if (minecraft.gui.screen() == this) {
				rebuildWidgets();
			}
		}));
	}

	private static String message(Throwable e) {
		Throwable t = e.getCause() != null ? e.getCause() : e;
		return t instanceof IllegalStateException && t.getMessage() != null ? t.getMessage() : "That did not work (" + t.getClass().getSimpleName() + ").";
	}

	private int rows() {
		return Math.max(1, Math.min(MAX, list == null ? 1 : list.size()));
	}

	@Override
	protected void init() {
		if (list == null && status.isEmpty()) {
			load();
		}
		pw = Math.min(width - 20, 300);
		ph = 62 + rows() * (ROW + 4) + 40;
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		String me = minecraft.getUser().getName();
		for (int i = 0; list != null && i < Math.min(MAX, list.size()); i++) {
			AccountSwitch.Account a = list.get(i);
			if (a.name().equalsIgnoreCase(me)) {
				continue;
			}
			GlassButton b = new GlassButton(px + pw - 16 - 66, rowY(i) + 8, 58, 18, "Switch", 1, x -> change(a));
			b.active = !busy;
			addRenderableWidget(b);
		}
		if (AccountSwitch.available()) {
			addRenderableWidget(new GlassButton(px + 14, py + ph - 32, 120, 20, "Add account", 0, b -> {
				AccountSwitch.openLauncher();
				error = false;
				status = "Add the account in the launcher, then open this page again.";
			}));
		}
		addRenderableWidget(new GlassButton(px + pw - 14 - 80, py + ph - 32, 80, 20, "Done", 0, b -> onClose()));
	}

	private int rowY(int i) {
		return py + 56 + i * (ROW + 4);
	}

	private void change(AccountSwitch.Account a) {
		busy = true;
		error = false;
		status = "Signing in as " + a.name() + "...";
		rebuildWidgets();
		AccountSwitch.switchTo(a).whenComplete((v, e) -> minecraft.execute(() -> {
			busy = false;
			error = e != null;
			status = e != null ? message(e) : "You are now " + a.name() + ".";
			if (minecraft.gui.screen() == this) {
				rebuildWidgets();
			}
		}));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level == null) {
			super.extractBackground(g, mouseX, mouseY, partialTick);
		}
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Ui.text(g, font, "Accounts", Ui.BOLD, px + 18, py + 16, Ui.TEXT);
		String sub = !status.isEmpty() ? status : minecraft.level == null ? "Pick the account you want to play with."
				: minecraft.hasSingleplayerServer() ? "Switching closes this world (it is saved)." : "Switching leaves the server and joins again.";
		int line = 0;
		for (String part : wrap(sub, (int) ((pw - 36) / 0.8f))) { // hoechstens zwei Zeilen
			Ui.textScaled(g, font, part, Ui.REG, px + 18, py + 31 + 10 * line++, error ? Ui.RED : Ui.DIM, 0.8f);
		}
		String me = minecraft.getUser().getName();
		if (list == null || list.isEmpty()) {
			row(g, 0, me, true);
			return;
		}
		for (int i = 0; i < Math.min(MAX, list.size()); i++) {
			row(g, i, list.get(i).name(), list.get(i).name().equalsIgnoreCase(me));
		}
	}

	private List<String> wrap(String s, int w) {
		if (Ui.width(font, s) <= w) {
			return List.of(s);
		}
		int cut = s.length();
		while (cut > 0 && Ui.width(font, s.substring(0, cut)) > w) {
			cut = s.lastIndexOf(' ', cut - 1);
		}
		return cut <= 0 ? List.of(Ui.fit(font, s, w)) : List.of(s.substring(0, cut), Ui.fit(font, s.substring(cut + 1), w));
	}

	private void row(GuiGraphicsExtractor g, int i, String name, boolean active) {
		int x = px + 14, y = rowY(i), w = pw - 28;
		Ui.iosTile(g, x, y, w, ROW, 14, 0f, active ? 1f : 0f);
		SkinTools.Skin s = SkinGallery.get(name);
		if (s != null) {
			for (int v = 0; v < 8; v++) {
				for (int u = 0; u < 8; u++) {
					int hat = s.pixel(40 + u, 8 + v);
					int c = (hat >>> 24) > 16 ? hat : s.pixel(8 + u, 8 + v);
					g.fill(x + 8 + u * 2, y + 9 + v * 2, x + 10 + u * 2, y + 11 + v * 2, c | 0xFF000000);
				}
			}
		} else {
			Ui.fill(g, x + 8, y + 9, 16, 16, 5, Ui.SURFACE);
			Ui.center(g, font, name.isEmpty() ? "?" : name.substring(0, 1), x + 16, y + 13, Ui.TEXT);
		}
		Ui.text(g, font, name, Ui.BOLD, x + 32, y + 8, Ui.TEXT);
		Ui.textScaled(g, font, active ? "Playing now" : "Saved in your launcher", Ui.REG, x + 32, y + 20, active ? Ui.GREEN : Ui.MUTE, 0.78f);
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
