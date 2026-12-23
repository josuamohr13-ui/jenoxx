package dev.jenoxx.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Shield Status: faerbt Schilde in der Hand ein - gruen, wenn das Schild bereit ist, rot, solange es von einer Axt
 * ausgeschaltet wurde. Gilt fuer dein eigenes Schild (echte Abklingzeit) und fuer andere Spieler (erkannt am
 * Schild-Bruch-Ereignis bzw. -Geraeusch, danach 5 s).
 */
public final class ShieldStatus {
	/** Eine Axt schaltet das Schild fuer 5 s (100 Ticks) aus. */
	private static final long DISABLE_TICKS = 100;
	private static final Map<Integer, Long> DISABLED_UNTIL = new HashMap<>();

	private ShieldStatus() {}

	/** Ein anderer Spieler hat sein Schild verloren (Ereignis 30 bis 1.21.4). */
	public static void markDisabled(Entity e) {
		Minecraft mc = Minecraft.getInstance();
		if (e instanceof Player && mc.level != null) {
			DISABLED_UNTIL.put(e.getId(), mc.level.getGameTime() + DISABLE_TICKS);
		}
	}

	/** Schild-Bruch-Geraeusch (ab 1.21.5 der einzige Hinweis): dem naechsten Spieler zuordnen. */
	public static void onSound(Holder<SoundEvent> sound, double x, double y, double z) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || !"item.shield.break".equals(sound.value().location().getPath())) {
			return;
		}
		Player best = null;
		double bestD = 4.0;
		for (Player p : mc.level.players()) {
			double d = p.distanceToSqr(x, y, z);
			if (d < bestD) {
				bestD = d;
				best = p;
			}
		}
		if (best != null) {
			markDisabled(best);
		}
	}

	public static boolean disabled(Player p) {
		Minecraft mc = Minecraft.getInstance();
		if (p == mc.player) {
			return p.getCooldowns().getCooldownPercent(new ItemStack(Items.SHIELD), 0) > 0;
		}
		Long until = DISABLED_UNTIL.get(p.getId());
		if (until == null || mc.level == null) {
			return false;
		}
		if (mc.level.getGameTime() >= until) {
			DISABLED_UNTIL.remove(p.getId());
			return false;
		}
		return true;
	}

	private static boolean inHand(ItemDisplayContext c) {
		return c == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || c == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
				|| c == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || c == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
	}

	/** Farbe, mit der das Schild beim Zeichnen eingefaerbt wird (ARGB), 0 = nicht einfaerben. */
	public static int tintColor(Object holder, ItemStack s, ItemDisplayContext ctx) {
		if (!Settings.SHIELD_STATUS.enabled || s == null || !s.is(Items.SHIELD) || !inHand(ctx) || !(holder instanceof Player p)) {
			return 0;
		}
		boolean self = p == Minecraft.getInstance().player;
		if (self ? !Settings.SS_SELF.bool() : !Settings.SS_OTHERS.bool()) {
			return 0;
		}
		return 0xFF000000 | (disabled(p) ? Settings.SS_DISABLED.rgb() : Settings.SS_READY.rgb());
	}

	/** Kopie mit passender Banner-Grundfarbe (die Vorderseite leuchtet dann in der Farbe). */
	public static ItemStack tinted(ItemStack s, int color) {
		ItemStack copy = s.copy();
		copy.set(DataComponents.BASE_COLOR, nearest(color));
		TINTED.put(copy, color);
		return copy;
	}

	/** Fuer Versionen ohne Render-State: eingefaerbte Kopien und ihre Farbe. */
	public static final Map<ItemStack, Integer> TINTED = new java.util.WeakHashMap<>();
	/** Ab 1.21.9: eingefaerbtes Schild leuchtet (volle Helligkeit). */
	public static int light(int light) {
		return renderTint != 0 ? 0xF000F0 : light;
	}

	/** Ab 1.21.9: Farbe des Schildes, das gerade eingereicht wird (0 = keins). */
	public static int renderTint;

	/** Faktor fuer die Vertex-Farben: Wunschfarbe, etwas aufgehellt, damit das Holz noch erkennbar ist. */
	public static int multiplier(int color) {
		int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
		r = r + (255 - r) * 12 / 100;
		g = g + (255 - g) * 12 / 100;
		b = b + (255 - b) * 12 / 100;
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	private static final Map<Integer, DyeColor> NEAREST = new HashMap<>();

	/** Banner-Farben gibt es nur 16 - die naechste zur gewaehlten Farbe. */
	static DyeColor nearest(int rgb) {
		return NEAREST.computeIfAbsent(rgb & 0xFFFFFF, c -> {
			DyeColor best = DyeColor.WHITE;
			long bestD = Long.MAX_VALUE;
			for (DyeColor d : DyeColor.values()) {
				int o = d.getTextureDiffuseColor();
				long dr = ((o >> 16) & 0xFF) - ((c >> 16) & 0xFF);
				long dg = ((o >> 8) & 0xFF) - ((c >> 8) & 0xFF);
				long db = (o & 0xFF) - (c & 0xFF);
				long dist = dr * dr * 3 + dg * dg * 4 + db * db * 2;
				if (dist < bestD) {
					bestD = dist;
					best = d;
				}
			}
			return best;
		});
	}

	/** Beim Verlassen einer Welt vergessen. */
	public static void clear() {
		DISABLED_UNTIL.clear();
	}

}
