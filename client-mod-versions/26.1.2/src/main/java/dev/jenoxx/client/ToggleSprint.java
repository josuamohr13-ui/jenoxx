package dev.jenoxx.client;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Toggle Sneak / Sprint: einmal druecken statt halten. Laeuft am Anfang jedes Ticks, vor der Spielereingabe. */
public final class ToggleSprint {
	private static boolean sneakOn;
	private static boolean sprintOn;
	private static boolean sneakWas;
	private static boolean sprintWas;
	private static boolean sneakMute;
	private static boolean sprintMute;
	private static boolean sneakHeld;
	private static boolean sprintHeld;

	private ToggleSprint() {}

	private static void reset() {
		sneakOn = sprintOn = sneakWas = sprintWas = sneakMute = sprintMute = sneakHeld = sprintHeld = false;
	}

	public static void tick(Minecraft mc) {
		if (!Settings.TOGGLE_SNEAK.enabled || mc.player == null) {
			reset();
			return;
		}
		boolean free = mc.screen == null;
		long window = mc.getWindow().handle();
		KeyMapping shift = mc.options.keyShift;
		KeyMapping sprint = mc.options.keySprint;

		boolean physSneak = free && ClientModule.isDown(window, KeyMappingHelper.getBoundKeyOf(shift));
		boolean physSprint = free && ClientModule.isDown(window, KeyMappingHelper.getBoundKeyOf(sprint));
		sneakHeld = physSneak;
		sprintHeld = physSprint;

		if (Settings.TS_SNEAK.bool()) {
			if (physSneak && !sneakWas) {
				sneakOn = !sneakOn;
				sneakMute = !sneakOn; // beim Ausschalten: Taste ignorieren, bis sie losgelassen wird
			}
			if (!physSneak) {
				sneakMute = false;
			}
			if (free || sneakOn) {
				shift.setDown(sneakOn || (physSneak && !sneakMute));
			}
		} else {
			sneakOn = false;
		}
		sneakWas = physSneak;

		boolean always = Settings.TS_SPRINT_MODE.get() == 1;
		if (Settings.TS_SPRINT.bool()) {
			if (always) {
				boolean moving = free && mc.options.keyUp.isDown() && !shift.isDown();
				sprint.setDown(moving || physSprint);
				sprintOn = moving;
			} else {
				if (physSprint && !sprintWas) {
					sprintOn = !sprintOn;
					sprintMute = !sprintOn;
				}
				if (!physSprint) {
					sprintMute = false;
				}
				if (free || sprintOn) {
					sprint.setDown(sprintOn || (physSprint && !sprintMute));
				}
			}
		} else {
			sprintOn = false;
		}
		sprintWas = physSprint;
	}

	public static void renderStatus(GuiGraphicsExtractor g, Minecraft mc) {
		if (!Settings.TS_STATUS.bool()) {
			return;
		}
		boolean editor = HudEditorScreen.active;
		boolean sneak = Settings.TS_SNEAK.bool() && (sneakOn || (sneakHeld && mc.player.isShiftKeyDown()));
		boolean sprint = Settings.TS_SPRINT.bool() && mc.player.isSprinting();
		String sneakHow = sneakOn ? "Toggled" : "Held";
		String sprintHow = Settings.TS_SPRINT_MODE.get() == 1 ? "Always" : (sprintOn ? "Toggled" : "Held");
		if (editor) {
			sneak = true;
			sprint = true;
			sneakHow = "Toggled";
			sprintHow = "Toggled";
		}
		List<HudRenderer.Line> lines = new ArrayList<>();
		int style = Settings.TS_STYLE.get();
		if (sneak) {
			lines.add(new HudRenderer.Line(switch (style) {
				case 1 -> "[Sneaking]";
				case 2 -> "S";
				default -> "Sneaking (" + sneakHow + ")";
			}));
		}
		if (sprint) {
			lines.add(new HudRenderer.Line(switch (style) {
				case 1 -> "[Sprinting]";
				case 2 -> "R";
				default -> "Sprinting (" + sprintHow + ")";
			}));
		}
		HudRenderer.drawLines(g, mc, Settings.TS_HUD, lines);
	}
}
