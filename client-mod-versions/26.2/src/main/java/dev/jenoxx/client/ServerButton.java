package dev.jenoxx.client;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.List;

/**
 * "Multiplayer" im Pausemenue: die Serverliste oeffnen, ohne die Welt oder den Server zu verlassen. Erst wenn man einen
 * Server auswaehlt, wird die Welt gespeichert und verlassen (ConnectScreenMixin). Der Knopf nimmt den Platz von "Mods"
 * (Mod Menu) ein, "Mods" wird ein kleiner Knopf rechts daneben. Ohne Mod Menu kommt eine eigene Zeile dazu.
 */
public final class ServerButton {
	private static final int SMALL = 20;
	private ServerButton() {}

	/** Nach allen anderen Mods (eigene, spaete Phase): dann stehen deren Knoepfe schon fest. */
	public static void onInit(Minecraft mc, Screen s) {
		if (!Settings.CL_SERVERS.bool() || !(s instanceof PauseScreen p) || !p.showsPauseMenu()) {
			return;
		}
		List<AbstractWidget> all = Screens.getWidgets(s);
		AbstractWidget modMenu = null, stats = null, options = null, back = null;
		for (AbstractWidget w : all) {
			if (w.getClass().getName().startsWith("com.terraformersmc.modmenu.")) {
				modMenu = w;
			} else if (w.getMessage().getContents() instanceof TranslatableContents tc) {
				switch (tc.getKey()) {
					case "gui.stats" -> stats = w;
					case "menu.options" -> options = w;
					case "menu.returnToGame" -> back = w;
					default -> { }
				}
			}
		}
		Component label = Component.translatable("menu.multiplayer");
		if (modMenu != null && modMenu.getWidth() >= 90) {
			AbstractWidget old = modMenu;
			int right = old.getX() + old.getWidth(), y = old.getY();
			all.remove(old);
			all.add(Button.builder(label, b -> open(mc, s)).bounds(old.getX(), y, old.getWidth(), old.getHeight()).build());
			// unter einen anderen kleinen Knopf rechts (z. B. Flashback), sonst direkt neben die Zeile
			int x = right + 4;
			for (AbstractWidget w : all) {
				if (w.visible && w.getX() >= right && w.getX() <= right + 12 && w.getWidth() <= 24 && w.getY() < y) {
					x = w.getX();
				}
			}
			for (int turn = 0; turn < 3 && taken(all, x, y); turn++) {
				x += SMALL + 4;
			}
			all.add(new ModsButton(x, y, b -> JenoMenus.press(old)));
		} else if (options != null && back != null) {
			int y = options.getY();
			for (AbstractWidget w : all) {
				if (w.getY() >= y && w.getX() < back.getX() + back.getWidth() && w.getX() + w.getWidth() > back.getX()) {
					w.setY(w.getY() + 24);
				}
			}
			all.add(Button.builder(label, b -> open(mc, s)).bounds(back.getX(), y, back.getWidth(), 20).build());
		}
	}

	private static boolean taken(List<AbstractWidget> all, int x, int y) {
		for (AbstractWidget w : all) {
			if (w.visible && w.getX() < x + SMALL && w.getX() + w.getWidth() > x && w.getY() < y + SMALL && w.getY() + w.getHeight() > y) {
				return true;
			}
		}
		return false;
	}

	/** Der kleine Mods-Knopf: blaues Feld mit der weissen Liste (16x16 Pixel). Zeichnet sich selbst, damit das Symbol immer da ist. */
	private static final class ModsButton extends Button {
		private static final int[][] LIST = {{2, 2, 10, 1}, {13, 2, 1, 1}, {2, 4, 2, 2}, {5, 4, 9, 2}, {2, 7, 2, 2}, {5, 7, 9, 2}, {2, 10, 2, 2}, {5, 10, 9, 2}, {2, 13, 5, 1}, {9, 13, 5, 1}};

		ModsButton(int x, int y, OnPress press) {
			super(x, y, SMALL, SMALL, Component.literal("Mods"), press, DEFAULT_NARRATION);
			setTooltip(Tooltip.create(Component.literal("Mods")));
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
			boolean hov = isHoveredOrFocused();
			int x = getX(), y = getY();
			Ui.fill(g, x, y, SMALL, SMALL, 5, hov ? 0xFFFFFFFF : 0xFF0B2FA8);
			Ui.fill(g, x + 1, y + 1, SMALL - 2, SMALL - 2, 4, hov ? 0xFF3C69FF : 0xFF134BFF);
			for (int[] r : LIST) {
				g.fill(x + 2 + r[0], y + 2 + r[1], x + 2 + r[0] + r[2], y + 2 + r[1] + r[3], 0xFFFFFFFF);
			}
		}
	}

	/** Serverliste oeffnen; "Zurueck" fuehrt wieder ins Pausemenue. */
	static void open(Minecraft mc, Screen back) {
		mc.gui.setScreen(mc.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(back) : new SafetyScreen(back));
	}

	/**
	 * Es wird mit einem Server verbunden, waehrend man noch in einer Welt ist: erst sauber verlassen (die eigene Welt wird
	 * gespeichert). Ergebnis: der Bildschirm, zu dem es bei einem Fehler zurueckgeht, oder null, wenn keine Welt offen war.
	 */
	public static Screen leaveFirst(Minecraft mc) {
		if (mc.level == null) {
			return null;
		}
		HostWorld.leave(mc);
		return new JoinMultiplayerScreen(new TitleScreen());
	}
}
