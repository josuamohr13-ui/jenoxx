package dev.jenoxx.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Shulker Preview: zeigt den Inhalt von Shulker-Kisten (und anderen Behaeltern mit Inhalt) als Raster im Tooltip. */
public final class ShulkerPreview {
	private ShulkerPreview() {}

	/** Daten fuer den Tooltip (Fabric wandelt sie ueber TooltipComponentCallback in die Anzeige um). */
	public record Data(List<ItemStack> items, int color, int columns) implements TooltipComponent {}

	public static boolean active() {
		return !PartnerMods.SHULKERBOX && Settings.SHULKER.enabled && (Settings.SH_MODE.get() == 0 || net.minecraft.client.Minecraft.getInstance().hasShiftDown());
	}

	/** Vanilla-Textliste ausblenden: immer, wenn der Mod an ist (und "Hide the text list" an). */
	public static boolean hideVanillaList() {
		return !PartnerMods.SHULKERBOX && Settings.SHULKER.enabled && Settings.SH_HIDE_TEXT.bool();
	}

	/**
	 * Fabric ItemTooltipCallback: entfernt die Vanilla-Inhaltszeilen (falls sie auf anderem Weg kommen)
	 * und zeigt im Shift-Modus einen Hinweis.
	 */
	public static void tooltip(ItemStack stack, List<net.minecraft.network.chat.Component> lines) {
		if (PartnerMods.SHULKERBOX || !Settings.SHULKER.enabled) {
			return;
		}
		ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
		if (contents == null || contents.nonEmptyItemCopyStream().findAny().isEmpty()) {
			return;
		}
		if (Settings.SH_HIDE_TEXT.bool()) {
			lines.removeIf(c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
					&& tc.getKey().startsWith("container.shulkerBox"));
		}
		if (!active()) {
			lines.add(net.minecraft.network.chat.Component.literal("Hold Shift to look inside")
					.withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
		}
	}

	/** Vom ItemStack-Mixin. */
	public static Optional<TooltipComponent> imageFor(ItemStack stack) {
		Hooks.shulker = true;
		if (!active() || stack.isEmpty()) {
			return null;
		}
		ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
		if (contents == null || contents.nonEmptyItemCopyStream().findAny().isEmpty()) {
			return null;
		}
		List<ItemStack> items = new ArrayList<>();
		if (Settings.SH_COMPACT.bool()) {
			for (ItemStack s : (Iterable<ItemStack>) contents.nonEmptyItemCopyStream()::iterator) {
				boolean merged = false;
				for (ItemStack m : items) {
					if (ItemStack.isSameItemSameComponents(m, s)) {
						m.grow(s.getCount());
						merged = true;
						break;
					}
				}
				if (!merged) {
					items.add(s.copy());
				}
			}
		} else {
			NonNullList<ItemStack> list = NonNullList.withSize(27, ItemStack.EMPTY);
			contents.copyInto(list);
			items.addAll(list);
		}
		int color = 0xFF8E6A9E; // normale (ungefaerbte) Shulker-Kiste
		if (stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock sb) {
			DyeColor dc = sb.getColor();
			if (dc != null) {
				color = 0xFF000000 | dc.getTextureDiffuseColor();
			}
		} else if (!(stack.getItem() instanceof BlockItem)) {
			color = 0xFF5A6476;
		}
		return Optional.of(new Data(items, color, 9));
	}

	/** Anzeige im Tooltip. */
	public static final class Client implements ClientTooltipComponent {
		private static final int CELL = 18;
		private final Data data;

		public Client(Data data) {
			this.data = data;
		}

		private int rows() {
			return Math.max(1, (data.items().size() + data.columns() - 1) / data.columns());
		}

		@Override
		public int getHeight(Font font) {
			return rows() * CELL + 8;
		}

		@Override
		public int getWidth(Font font) {
			int cols = Math.min(data.columns(), Math.max(1, data.items().size()));
			return cols * CELL + 6;
		}

		@Override
		public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
			int cols = Math.min(data.columns(), Math.max(1, data.items().size()));
			int bw = cols * CELL + 6;
			int bh = rows() * CELL + 6;
			int c = data.color();
			if (Settings.SH_COLOR.bool()) {
				int r = (c >> 16) & 255, gr = (c >> 8) & 255, b = c & 255;
				int dark = 0xE0000000 | ((r * 2 / 5) << 16) | ((gr * 2 / 5) << 8) | (b * 2 / 5);
				Ui.box(g, x, y + 1, bw, bh, 6, dark, (0x90 << 24) | (c & 0xFFFFFF));
			} else {
				Ui.box(g, x, y + 1, bw, bh, 6, 0xE0101420, 0x40FFFFFF);
			}
			for (int i = 0; i < data.items().size(); i++) {
				int sx = x + 3 + (i % data.columns()) * CELL;
				int sy = y + 4 + (i / data.columns()) * CELL;
				g.fill(sx + 1, sy + 1, sx + CELL - 1, sy + CELL - 1, 0x40000000);
				ItemStack s = data.items().get(i);
				if (!s.isEmpty()) {
					g.item(s, sx + 1, sy + 1);
					g.itemDecorations(font, s, sx + 1, sy + 1);
				}
			}
		}
	}
}
