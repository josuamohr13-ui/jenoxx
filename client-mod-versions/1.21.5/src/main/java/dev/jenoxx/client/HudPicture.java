package dev.jenoxx.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/**
 * FPS Boost: Das ganze HUD (von Minecraft, JenoXx und anderen Mods) wird nur so oft gemalt, wie man es sehen kann, und
 * zwar in ein eigenes Bild. Dieses Bild kommt in jedem Frame auf den Schirm - das ist ein einziges Rechteck statt
 * hunderter. Fadenkreuz und Vignette mischen sich mit der Welt dahinter und werden deshalb immer frisch gezeichnet.
 */
public final class HudPicture {
	private static boolean painting;
	private static boolean failed;
	private static long paintedAt;
	private static float yaw, pitch;
	private static long busyAt;
	private static int w, h, scaled;
	/** So oft je Sekunde: in Bewegung, wenn man etwas tut, sonst (oefter als 20 mal aendert Minecraft die Hotbar nicht). */
	static int moveRate = 60, busyRate = 40, idleRate = 20;
	private static ItemStack held = ItemStack.EMPTY;
	private static float health;
	private static int slot;
	/** Fadenkreuz liegt als Bild bereit; direct: HUD an Minecrafts Werkzeug vorbei zeichnen (abschaltbar zum Vergleichen). */
	private static boolean crossed;
	public static boolean direct = HudCanvas.DIRECT;
	/** Staerke vom dunklen Rand: zuletzt gewuenscht und gerade im Bild. */
	private static int edge, painted;
	private static boolean framing;

	/** Vom Gui-Mixin umgesetzt: die Teile, die nicht ins Bild gehoeren. */
	public interface Parts {
		void jenoxx$overlays(GuiGraphics g, DeltaTracker delta);

		void jenoxx$crosshair(GuiGraphics g, DeltaTracker delta);
	}

	private HudPicture() {}

	/** Wird gerade ins Bild gemalt (statt auf den Schirm)? */
	public static boolean painting() {
		return painting;
	}

	/** Minecraft will den dunklen Rand zeichnen. true = nicht noetig (unsichtbar oder schon im HUD-Bild). */
	public static boolean vignette(int color) {
		int r = color >> 16 & 255, gr = color >> 8 & 255, b = color & 255;
		if (!direct) {
			return false;
		}
		boolean grey = r == gr && gr == b;
		if (framing) {
			edge = grey ? r : 0;
			return grey;
		}
		return (color & 0xFFFFFF) == 0;
	}

	static boolean active(Minecraft mc) {
		return HudCanvas.WORKS && !failed && Settings.FPS_BOOST.enabled && Settings.FB_HUD_DRAW.get() > 0 && (mc.screen == null || FpsCheck.running()) && mc.getOverlay() == null
				&& mc.player != null && !mc.options.hideGui && !Settings.MOTION_BLUR.enabled && HudOverlay.fps() > moveRate * 3 / 2;
	}

	private static boolean due(Minecraft mc) {
		var win = mc.getWindow();
		var p = mc.player;
		if (win.getWidth() != w || win.getHeight() != h || win.getGuiScaledWidth() != scaled) {
			return true;
		}
		// Anderer Platz, anderes Item oder Schaden: sofort zeigen
		if (p.getMainHandItem() != held || p.getHealth() != health || p.getInventory().getSelectedSlot() != slot) {
			held = p.getMainHandItem();
			health = p.getHealth();
			slot = p.getInventory().getSelectedSlot();
			busyAt = System.nanoTime();
			return true;
		}
		// Kompass, Karte und Wegpunkte anderer Mods drehen sich mit: beim Bewegen oefter malen
		boolean moving = p.getYRot() != yaw || p.getXRot() != pitch || p.getX() != p.xo || p.getY() != p.yo || p.getZ() != p.zo;
		long now = System.nanoTime();
		if (moving || p.swinging || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown() || mc.options.keyJump.isDown() || mc.options.keyShift.isDown()) {
			busyAt = now;
		}
		int r = SmoothHotbar.moving() ? 165 : moving ? moveRate : now - busyAt < 700_000_000L ? busyRate : idleRate;
		return now - paintedAt >= 1_000_000_000L / r;
	}

	/** Statt Gui.render; original = das HUD ganz normal zeichnen. */
	public static void frame(Gui gui, GuiGraphics g, DeltaTracker delta, Runnable original) {
		Minecraft mc = Minecraft.getInstance();
		if (!active(mc) || !(gui instanceof Parts parts)) {
			original.run();
			return;
		}
		HudOverlay.everyFrame(g);
		if (due(mc)) {
			var win = mc.getWindow();
			w = win.getWidth();
			h = win.getHeight();
			scaled = win.getGuiScaledWidth();
			yaw = mc.player.getYRot();
			pitch = mc.player.getXRot();
			paintedAt = System.nanoTime();
			boolean begun = false;
			try {
				HudCanvas.begin(g, w, h);
				begun = true;
				painted = direct ? edge : 0;
				if (painted > 0) {
					HudCanvas.edge(painted);
				}
				painting = true;
				original.run();
				HudCanvas.rest(gui);
				HudCanvas.finish(g);
				painting = false;
				crossed = direct && HudCanvas.cross(g, () -> parts.jenoxx$crosshair(g, delta));
			} catch (RuntimeException | LinkageError e) {
				failed = true; // dann eben wie immer in jedem Frame
				JenoXxClient.LOGGER.error("HUD-Bild wurde wegen eines Fehlers abgeschaltet", e);
			} finally {
				painting = false;
				if (begun) {
					HudCanvas.leave();
				}
			}
			if (failed) {
				return;
			}
		}
		framing = true;
		try {
			parts.jenoxx$overlays(g, delta);
		} finally {
			framing = false;
		}
		HudOverlay.labels(g, delta);
		if (direct && crossed && HudCanvas.empty(g)) {
			HudCanvas.direct();
			if (Settings.TV.enabled) {
				HudOverlay.tv(g, mc);
			}
			return;
		}
		HudCanvas.draw(g);
		if (Settings.TV.enabled) {
			HudOverlay.tv(g, mc); // Video: jedes Bild neu
		}
		parts.jenoxx$crosshair(g, delta);
	}
}
