package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** JenoXx 2.0 (beta.75): FPS Boost, Low Health Warning, Memory, Durability Alert und Combo Counter. */
public final class ExtraMods {
	private ExtraMods() {}

	/** Mods, die im Menue ein "NEW"-Abzeichen bekommen. */
	public static final Set<String> NEW = Set.of("locator_bar", "minimap", "freecam", "voice_overlay", "action_bar", "shiny_pots");

	/** Ohne JenoXx-Launcher gestartet (JenoXx Mod in einem anderen Client, z. B. NoRisk)? */
	public static boolean standalone() {
		return System.getProperty("jenoxx.home", "").isEmpty();
	}

	/** Host World aus dem Mod-Menue: in der eigenen Welt das Hosting-Fenster, sonst ein Hinweis. */
	public static void openHost() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.hasSingleplayerServer()) {
			mc.setScreen(new HostWorldScreen(mc.screen));
		} else {
			FriendToasts.show("Host World", "Open one of your singleplayer worlds first.", "H", FriendToasts.BLUE);
		}
	}

	public static void tick(Minecraft mc) {
		Settings.HOST_WORLD.enabled = HostWorld.active();
		tickBoost(mc);
		tickHealth(mc);
		tickDurability(mc);
		tickCombo(mc);
	}

	// ---------------- FPS Boost ----------------

	private static int savedLimit = -1;

	private static void tickBoost(Minecraft mc) {
		boolean limit = Settings.FPS_BOOST.enabled && Settings.FB_BACKGROUND.bool() && !mc.isWindowActive();
		var opt = mc.options.framerateLimit();
		if (limit) {
			if (savedLimit < 0) {
				savedLimit = opt.get();
			}
			int want = Math.max(10, Settings.FB_BG_FPS.get() / 10 * 10);
			if (opt.get() != want) {
				opt.set(want);
			}
		} else {
			restore(mc);
		}
	}

	/** Alte FPS-Grenze zurueck (beim Fokus und beim Beenden). */
	public static void restore(Minecraft mc) {
		if (savedLimit >= 0) {
			mc.options.framerateLimit().set(savedLimit);
			savedLimit = -1;
		}
	}

	/** Optimierte Grafik-Einstellungen: Wolken aus, Schatten aus, Biom-Uebergang 0 (alte Werte werden gemerkt). */
	public static void applyPreset() {
		Minecraft mc = Minecraft.getInstance();
		var o = mc.options;
		if (Settings.FB_BACKUP.getText().isEmpty()) {
			Settings.FB_BACKUP.setText(o.cloudStatus().get().name() + "," + o.entityShadows().get() + "," + o.biomeBlendRadius().get());
		}
		o.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
		o.entityShadows().set(false);
		o.biomeBlendRadius().set(0);
		o.save();
		mc.levelRenderer.allChanged();
		Settings.save();
		message(mc, "FPS Boost: optimized video settings applied");
	}

	public static void undoPreset() {
		Minecraft mc = Minecraft.getInstance();
		String[] p = Settings.FB_BACKUP.getText().split(",");
		if (p.length != 3) {
			message(mc, "FPS Boost: nothing to undo");
			return;
		}
		var o = mc.options;
		try {
			o.cloudStatus().set(net.minecraft.client.CloudStatus.valueOf(p[0]));
			o.entityShadows().set(Boolean.parseBoolean(p[1]));
			o.biomeBlendRadius().set(Integer.parseInt(p[2]));
		} catch (RuntimeException ignored) {
			// alte Sicherung unlesbar: einfach verwerfen
		}
		o.save();
		mc.levelRenderer.allChanged();
		Settings.FB_BACKUP.setText("");
		Settings.save();
		message(mc, "FPS Boost: your old video settings are back");
	}

	private static void message(Minecraft mc, String text) {
		if (mc.player != null) {
			mc.gui.setOverlayMessage(Component.literal(text), false);
		}
	}

	private static void sound(Minecraft mc, float pitch) {
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS, pitch));
	}

	// ---------------- Low Health Warning ----------------

	private static boolean lowBefore;

	private static boolean lowHealth(Minecraft mc) {
		var p = mc.player;
		return p != null && p.isAlive() && !p.isCreative() && !p.isSpectator() && p.getHealth() <= Settings.LH_AT.get() * 2f;
	}

	private static void tickHealth(Minecraft mc) {
		boolean low = Settings.LOW_HP.enabled && lowHealth(mc);
		if (low && !lowBefore && Settings.LH_SOUND.bool()) {
			sound(mc, 0.6f);
		}
		lowBefore = low;
	}

	/** Rote, pulsierende Bildschirmraender (staerker, je weniger Leben). */
	public static void renderHealth(GuiGraphicsExtractor g, Minecraft mc) {
		if (!lowHealth(mc) || HudEditorScreen.active) {
			return;
		}
		float at = Settings.LH_AT.get() * 2f;
		float k = 0.7f + 0.3f * (1f - Math.max(0f, mc.player.getHealth() - 1f) / at);
		if (Settings.LH_PULSE.bool()) {
			k *= 0.78f + 0.22f * (float) Math.sin(System.currentTimeMillis() / 160.0);
		}
		int maxA = Math.round(Settings.LH_STRENGTH.get() * 2.3f * Math.min(1f, k));
		int w = g.guiWidth(), h = g.guiHeight();
		int depth = Math.max(16, Math.min(w, h) / 5);
		int steps = 14;
		int step = Math.max(1, depth / steps);
		for (int i = 0; i < steps; i++) {
			float t = 1f - i / (float) steps;
			int a = Math.round(maxA * t * t * 0.55f);
			if (a <= 0) {
				continue;
			}
			int c = (a << 24) | 0xC81E24;
			int o = i * step;
			g.fill(0, o, w, o + step, c);
			g.fill(0, h - o - step, w, h - o, c);
			g.fill(o, 0, o + step, h, c);
			g.fill(w - o - step, 0, w - o, h, c);
		}
	}

	// ---------------- Memory ----------------

	public static void renderMemory(GuiGraphicsExtractor g, Minecraft mc) {
		Runtime rt = Runtime.getRuntime();
		long used = rt.totalMemory() - rt.freeMemory();
		long max = Math.max(1, rt.maxMemory());
		int pct = (int) (used * 100 / max);
		String gb = String.format(Locale.ROOT, "%.1f / %.1f GB", used / 1073741824.0, max / 1073741824.0);
		String text = switch (Settings.MEM_FORMAT.get()) {
			case 1 -> gb;
			case 2 -> pct + "%";
			default -> "RAM " + pct + "%";
		};
		int col = -1;
		if (Settings.MEM_COLOR.bool()) {
			col = pct < 60 ? 0x5DE37A : pct < 85 ? 0xFFD166 : 0xFF6B6B;
		}
		HudRenderer.drawLines(g, mc, Settings.MEM_HUD, List.of(new HudRenderer.Line(text, col)));
	}

	// ---------------- Durability Alert ----------------

	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
			EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final Set<String> warned = new HashSet<>();
	private static final List<HudRenderer.Line> lowItems = new ArrayList<>();

	private static void tickDurability(Minecraft mc) {
		lowItems.clear();
		if (!Settings.DURABILITY.enabled || mc.player == null) {
			warned.clear();
			return;
		}
		Set<String> now = new HashSet<>();
		for (int i = 0; i < SLOTS.length; i++) {
			if (i >= 2 && !Settings.DA_ARMOR.bool()) {
				break;
			}
			ItemStack s = mc.player.getItemBySlot(SLOTS[i]);
			if (s.isEmpty() || !s.isDamageableItem() || s.getMaxDamage() <= 0) {
				continue;
			}
			int left = s.getMaxDamage() - s.getDamageValue();
			int pct = left * 100 / s.getMaxDamage();
			if (pct > Settings.DA_AT.get()) {
				continue;
			}
			String key = i + ":" + s.getItem();
			now.add(key);
			if (!warned.contains(key) && Settings.DA_SOUND.bool()) {
				sound(mc, 1.4f);
			}
			lowItems.add(new HudRenderer.Line(s.getHoverName().getString() + "  " + left + " left", pct <= 5 ? 0xFF5A5F : 0xFFB347));
		}
		warned.clear();
		warned.addAll(now);
	}

	public static void renderDurability(GuiGraphicsExtractor g, Minecraft mc) {
		List<HudRenderer.Line> lines = lowItems;
		if (lines.isEmpty()) {
			if (!HudEditorScreen.active) {
				return;
			}
			lines = List.of(new HudRenderer.Line("Diamond Sword  12 left", 0xFF5A5F));
		}
		HudRenderer.drawLines(g, mc, Settings.DA_HUD, lines);
	}

	// ---------------- Combo Counter ----------------

	private static int combo;
	private static long lastHit;
	private static int lastHurt;

	/** Vom Angriff (Fabric AttackEntityCallback im Client). */
	public static void onAttack() {
		long now = System.currentTimeMillis();
		combo = now - lastHit > Settings.CO_RESET.get() * 1000L ? 1 : combo + 1;
		lastHit = now;
	}

	private static void tickCombo(Minecraft mc) {
		if (mc.player == null) {
			combo = 0;
			return;
		}
		int hurt = mc.player.hurtTime;
		if (hurt > lastHurt) {
			combo = 0; // selbst getroffen
		}
		lastHurt = hurt;
		if (System.currentTimeMillis() - lastHit > Settings.CO_RESET.get() * 1000L) {
			combo = 0;
		}
	}

	public static void renderCombo(GuiGraphicsExtractor g, Minecraft mc) {
		int c = HudEditorScreen.active && combo == 0 ? 5 : combo;
		if (c == 0 && !Settings.CO_ZERO.bool()) {
			return;
		}
		String text = switch (Settings.CO_FORMAT.get()) {
			case 1 -> c + " Combo";
			case 2 -> String.valueOf(c);
			default -> "Combo: " + c;
		};
		HudRenderer.drawLines(g, mc, Settings.CO_HUD, List.of(new HudRenderer.Line(text, c >= 5 ? 0xFFD166 : -1)));
	}
}
