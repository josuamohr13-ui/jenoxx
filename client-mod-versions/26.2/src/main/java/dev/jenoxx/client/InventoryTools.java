package dev.jenoxx.client;

import dev.jenoxx.client.mixin.AbstractContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.WeakHashMap;

/**
 * Inventory-Mod: Suchleiste unter Inventaren/Kisten (andere Items werden grau), Inventar-HUD und gesperrte Slots
 * (koennen weder verschoben noch gedroppt werden; Taste ueber einem Slot druecken = sperren / entsperren).
 */
public final class InventoryTools {
	private static final Map<Screen, EditBox> BOXES = new WeakHashMap<>();
	private static final TreeSet<Integer> LOCKED = new TreeSet<>();
	private static String lockedFrom = null;
	private static String lastQuery = "";

	private InventoryTools() {}

	// ---------------- Gesperrte Slots ----------------

	private static void ensureLocks() {
		String d = Settings.INV_LOCKED.getText();
		if (d.equals(lockedFrom)) {
			return;
		}
		lockedFrom = d;
		LOCKED.clear();
		for (String s : d.split(",")) {
			try {
				if (!s.isBlank()) {
					LOCKED.add(Integer.parseInt(s.trim()));
				}
			} catch (NumberFormatException ignored) {
				// ignorieren
			}
		}
	}

	private static void saveLocks() {
		StringBuilder sb = new StringBuilder();
		for (int i : LOCKED) {
			if (sb.length() > 0) {
				sb.append(',');
			}
			sb.append(i);
		}
		lockedFrom = sb.toString();
		Settings.INV_LOCKED.setText(lockedFrom);
		Settings.save();
	}

	public static void unlockAll() {
		LOCKED.clear();
		saveLocks();
	}

	private static boolean locksOn() {
		return Settings.INVENTORY.enabled && Settings.INV_LOCK.bool();
	}

	public static boolean isLocked(int inventoryIndex) {
		if (!locksOn()) {
			return false;
		}
		ensureLocks();
		return LOCKED.contains(inventoryIndex);
	}

	/** Slot gehoert zum eigenen Inventar und ist gesperrt? */
	public static boolean isLocked(Slot slot) {
		return slot != null && slot.container instanceof Inventory && isLocked(slot.getContainerSlot());
	}

	public static boolean blockClick(AbstractContainerScreen<?> screen, Slot slot, int button, ContainerInput type) {
		Hooks.inventory = true;
		if (!locksOn()) {
			return false;
		}
		if (isLocked(slot)) {
			return true;
		}
		if (type == ContainerInput.SWAP && button >= 0 && button < 9 && isLocked(button)) {
			return true; // Zahlentaste auf gesperrten Hotbar-Slot
		}
		if (type == ContainerInput.SWAP && button == 40 && isLocked(40)) {
			return true;
		}
		if (type == ContainerInput.PICKUP_ALL) {
			ItemStack carried = screen.getMenu().getCarried();
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null && !carried.isEmpty()) {
				ensureLocks();
				for (int i : LOCKED) {
					ItemStack s = mc.player.getInventory().getItem(i);
					if (ItemStack.isSameItemSameComponents(s, carried)) {
						return true; // Doppelklick wuerde aus einem gesperrten Slot einsammeln
					}
				}
			}
		}
		return false;
	}

	public static boolean blockDrop(LocalPlayer player) {
		return locksOn() && isLocked(player.getInventory().getSelectedSlot());
	}

	// ---------------- Suche ----------------

	/** ScreenEvents.AFTER_INIT: Suchleiste und Tasten fuer Container-Bildschirme. */
	public static void onScreenInit(Minecraft mc, Screen screen) {
		if (!(screen instanceof AbstractContainerScreen<?> acs)) {
			return;
		}
		Hooks.inventory = true;
		AbstractContainerScreenAccessor a = (AbstractContainerScreenAccessor) acs;
		boolean creative = screen instanceof CreativeModeInventoryScreen; // hat eine eigene Suche
		if (!creative && Settings.INVENTORY.enabled && Settings.INV_SEARCH.bool()) {
			int w = Math.min(a.jenoxx$width() - 8, 150);
			int x = a.jenoxx$left() + (a.jenoxx$width() - w) / 2;
			int y = a.jenoxx$top() + a.jenoxx$height() + 4;
			if (y + 18 > screen.height) {
				y = Math.max(2, a.jenoxx$top() - 22);
			}
			EditBox box = new FlatEditBox(mc.font, x, y, w, 18, Component.literal("Search")).icon("search");
			box.setMaxLength(40);
			box.setHint(Component.literal("Search items...").withStyle(st -> st.withColor(0x6E778B)));
			if (Settings.INV_KEEP.bool()) {
				box.setValue(lastQuery);
			}
			box.setResponder(v -> lastQuery = v);
			BOXES.put(screen, box);
			Screens.getWidgets(screen).add(box);
		}
		ScreenKeyboardEvents.allowKeyPress(screen).register((s, ev) -> allowKey(s, ev.key(), ev.scancode(), ev.modifiers()));
		ScreenMouseEvents.beforeMouseClick(screen).register((s, ev) -> {
			EditBox box = BOXES.get(s);
			if (box != null && !box.isMouseOver(ev.x(), ev.y())) {
				box.setFocused(false);
			}
		});
	}

	private static boolean allowKey(Screen s, int key, int scan, int mods) {
		EditBox box = BOXES.get(s);
		if (box != null && box.isFocused() && key != GLFW.GLFW_KEY_ESCAPE) {
			box.keyPressed(new net.minecraft.client.input.KeyEvent(key, scan, mods));
			return false; // nichts anderes (z. B. "E" schliesst sonst das Inventar)
		}
		if (Settings.DROP_STACK.enabled && Settings.DS_KEY.isKeyBound() && Settings.DS_KEY.getKey().getValue() == key
				&& s instanceof AbstractContainerScreen<?> dsc && !creativeSearchFocused(s)) {
			if (DropStack.inInventory(dsc, ((AbstractContainerScreenAccessor) dsc).jenoxx$hovered())) {
				return false;
			}
		}
		if (locksOn() && Settings.INV_LOCK_KEY.isKeyBound() && !creativeSearchFocused(s)
				&& Settings.INV_LOCK_KEY.getKey().getValue() == key && s instanceof AbstractContainerScreen<?> acs) {
			Slot hovered = ((AbstractContainerScreenAccessor) acs).jenoxx$hovered();
			if (hovered != null && hovered.container instanceof Inventory) {
				ensureLocks();
				int idx = hovered.getContainerSlot();
				if (!LOCKED.remove(idx)) {
					LOCKED.add(idx);
				}
				saveLocks();
				MenuFrame.click();
				return false;
			}
		}
		return true;
	}

	/** Im Kreativ-Inventar tippt man in der Suche: dann keine Tasten abfangen. */
	private static boolean creativeSearchFocused(Screen s) {
		return s instanceof CreativeModeInventoryScreen && s.getFocused() instanceof EditBox eb && eb.isFocused();
	}

	private static String query(Screen s) {
		EditBox box = BOXES.get(s);
		return box == null ? "" : box.getValue().trim().toLowerCase(Locale.ROOT);
	}

	static boolean matches(ItemStack stack, String q) {
		if (q.isEmpty()) {
			return true;
		}
		if (stack.isEmpty()) {
			return false;
		}
		if (stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)) {
			return true;
		}
		var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return key != null && key.getPath().replace('_', ' ').contains(q);
	}

	/** Nach jedem Slot: nicht passende Items abdunkeln, Schloss auf gesperrten Slots. */
	public static void slotOverlay(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, Slot slot) {
		if (!Settings.INVENTORY.enabled) {
			return;
		}
		String q = query(screen);
		boolean dim = !q.isEmpty() && !matches(slot.getItem(), q);
		boolean locked = isLocked(slot);
		if (!dim && !locked) {
			return;
		}
		g.pose().pushMatrix();
		g.nextStratum();
		if (dim) {
			int a = Math.round(Settings.INV_DIM.get() * 2.55f);
			g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, (a << 24) | 0x0B0E16);
		}
		if (locked) {
			g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, Look.alpha(Ui.BLUE, 0x30));
			Ui.icon(g, "lock", slot.x + 9, slot.y, 7, 0xFFFFD25A);
		}
		g.pose().popMatrix();
	}

	public static void tick(Minecraft mc) {
		if (mc.gui.screen() == null && !Settings.INV_KEEP.bool()) {
			lastQuery = "";
		}
	}

	// ---------------- HUD ----------------

	public static void renderHotbarLocks(GuiGraphicsExtractor g, Minecraft mc) {
		if (mc.player == null || mc.player.isSpectator()) {
			return;
		}
		ensureLocks();
		if (LOCKED.isEmpty()) {
			return;
		}
		int x0 = g.guiWidth() / 2 - 90;
		int y = g.guiHeight() - 19;
		for (int i = 0; i < 9; i++) {
			if (LOCKED.contains(i)) {
				Ui.icon(g, "lock", x0 + i * 20 + 12, y - 2, 6, 0xFFFFD25A);
			}
		}
	}

	public static void renderHud(GuiGraphicsExtractor g, Minecraft mc) {
		if (mc.player == null) {
			return;
		}
		Inventory inv = mc.player.getInventory();
		boolean hotbar = Settings.INV_HUD_HOTBAR.bool();
		int rows = hotbar ? 4 : 3;
		int w = 9 * 18 + 4;
		int h = rows * 18 + 4 + (hotbar ? 3 : 0);
		HudSettings hud = Settings.INV_HUD_SET;
		HudRenderer.begin(g, hud, w, h);
		HudRenderer.background(g, hud, w, h);
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < 9; c++) {
				int idx = r < 3 ? 9 + r * 9 + c : c;
				int x = 2 + c * 18;
				int y = 2 + r * 18 + (r == 3 ? 3 : 0);
				g.fill(x + 1, y + 1, x + 17, y + 17, 0x22FFFFFF);
				ItemStack s = inv.getItem(idx);
				if (!s.isEmpty()) {
					g.item(s, x + 1, y + 1);
					g.itemDecorations(mc.font, s, x + 1, y + 1);
				}
			}
		}
		HudRenderer.end(g);
	}
}
