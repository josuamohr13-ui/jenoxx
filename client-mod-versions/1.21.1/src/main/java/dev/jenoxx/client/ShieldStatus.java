package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Shield Status: kleines HUD mit deinem Schild, eingefaerbt nach Zustand (bereit, hebt sich, blockt,
 * ausgeschaltet) mit Abklingbalken. Dazu ein Hinweis am Fadenkreuz, wenn der anvisierte Spieler gerade blockt
 * (dann lohnt sich z. B. die Axt).
 */
public final class ShieldStatus {
	public enum State { NONE, READY, RAISING, BLOCKING, DISABLED }

	private static final String[] NAMES = {"", "Ready", "Raising", "Blocking", "Disabled"};
	/** Schild wird von einer Axt fuer 5 s (100 Ticks) ausgeschaltet. */
	private static final float DISABLE_SECONDS = 5f;
	private static State last = State.NONE;
	private static long flashUntil;

	private ShieldStatus() {}

	private static ItemStack shieldOf(Player p) {
		if (p.getMainHandItem().is(Items.SHIELD)) {
			return p.getMainHandItem();
		}
		if (p.getOffhandItem().is(Items.SHIELD)) {
			return p.getOffhandItem();
		}
		return ItemStack.EMPTY;
	}

	/** Anteil der restlichen Abklingzeit 0..1. */
	private static float cooldown(Player p, ItemStack s, float pt) {
		return p.getCooldowns().getCooldownPercent(s.getItem(), pt);
	}

	public static State state(Player p, float pt) {
		ItemStack s = shieldOf(p);
		if (s.isEmpty()) {
			return State.NONE;
		}
		if (cooldown(p, s, pt) > 0) {
			return State.DISABLED;
		}
		if (p.isUsingItem() && p.getUseItem().is(Items.SHIELD)) {
			return p.isBlocking() ? State.BLOCKING : State.RAISING;
		}
		return State.READY;
	}

	private static int colorOf(State s) {
		return 0xFF000000 | switch (s) {
			case RAISING -> Settings.SS_RAISE.rgb();
			case BLOCKING -> Settings.SS_BLOCK.rgb();
			case DISABLED -> Settings.SS_DISABLED.rgb();
			default -> Settings.SS_READY.rgb();
		};
	}

	public static void render(GuiGraphics g, Minecraft mc, float pt) {
		Player p = mc.player;
		if (p == null) {
			return;
		}
		State st = state(p, pt);
		if (st == State.DISABLED && last != State.DISABLED) {
			flashUntil = System.currentTimeMillis() + 600;
		}
		last = st;
		if (st != State.NONE || !Settings.SS_ONLY_HOLDING.bool()) {
			renderHud(g, mc, p, st, pt);
		}
		if (Settings.SS_ENEMY.bool()) {
			renderEnemy(g, mc, pt);
		}
	}

	private static void renderHud(GuiGraphics g, Minecraft mc, Player p, State st, float pt) {
		HudSettings h = Settings.SS_HUD;
		Font font = mc.font;
		boolean text = Settings.SS_TEXT.bool();
		ItemStack shield = shieldOf(p);
		float cd = shield.isEmpty() ? 0 : cooldown(p, shield, pt);
		String label = st == State.NONE ? "No shield" : st == State.DISABLED && cd > 0
				? String.format(java.util.Locale.ROOT, "%s %.1fs", NAMES[st.ordinal()], cd * DISABLE_SECONDS) : NAMES[st.ordinal()];
		int w = text ? 22 + font.width("Disabled 5.0s") + 4 : 22;
		int hgt = 22;
		int col = st == State.NONE ? 0xFF6E778B : colorOf(st);
		HudRenderer.begin(g, h, w, hgt);
		if (h.background.bool()) {
			Draw.roundedFill(g, 0, 0, w, hgt, h.cornerRadius(), h.backgroundColor());
		}
		// farbiger Rand links + Leuchten bei "ausgeschaltet"
		boolean flash = System.currentTimeMillis() < flashUntil && (System.currentTimeMillis() / 100) % 2 == 0;
		Draw.roundedFill(g, 0, 0, 3, hgt, Math.min(1, h.cornerRadius()), flash ? 0xFFFFFFFF : col);
		Draw.roundedFill(g, 4, 2, 18, 18, 4, (col & 0xFFFFFF) | 0x40000000);
		g.renderItem(shield.isEmpty() ? new ItemStack(Items.SHIELD) : shield, 5, 3);
		if (text) {
			int tc = h.color.rainbow() ? 0xFF000000 | Draw.rainbowRgb(0.5f) : 0xFF000000 | h.color.rgb();
			g.drawString(font, label, 25, 4, st == State.NONE ? 0xFF9AA3B5 : tc, h.shadow.bool());
			// Abklingbalken (bzw. "Heben" bis Blocken)
			float fill = st == State.DISABLED ? 1 - cd
					: st == State.RAISING ? Math.min(1f, p.getTicksUsingItem() / 5f)
					: st == State.NONE ? 0 : 1;
			g.fill(25, 15, w - 4, 17, 0x40FFFFFF);
			g.fill(25, 15, 25 + Math.round((w - 29) * fill), 17, col);
		}
		HudRenderer.end(g);
	}

	/** Kleines Schild-Symbol am Fadenkreuz, wenn der anvisierte Spieler blockt. */
	private static void renderEnemy(GuiGraphics g, Minecraft mc, float pt) {
		HitResult hit = mc.hitResult;
		if (!(hit instanceof EntityHitResult ehr) || hit.getType() != HitResult.Type.ENTITY
				|| !(ehr.getEntity() instanceof Player target) || target.isInvisible()) {
			return;
		}
		State st = target.isUsingItem() && target.getUseItem().is(Items.SHIELD)
				? (target.isBlocking() ? State.BLOCKING : State.RAISING) : State.NONE;
		if (st == State.NONE) {
			return;
		}
		int cx = g.guiWidth() / 2 + 9;
		int cy = g.guiHeight() / 2 + 5;
		int col = colorOf(st);
		Ui.fill(g, cx - 1, cy - 1, 18, 18, 9, 0xA0000000);
		Ui.ring(g, cx - 1, cy - 1, 18, 18, 9, col);
		// 16er-Symbol ohne Skalierung, damit es in allen Minecraft-Versionen gleich aussieht
		g.renderItem(new ItemStack(Items.SHIELD), cx, cy);
	}
}
