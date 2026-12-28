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
	public static final Set<String> NEW = Set.of("tier_tagger", "text_box");

	/** Ohne JenoXx-Launcher gestartet (JenoXx Mod in einem anderen Client, z. B. NoRisk)? */
	public static boolean standalone() {
		return System.getProperty("jenoxx.home", "").isEmpty();
	}

	/** Host World aus dem Mod-Menue: in der eigenen Welt das Hosting-Fenster, sonst ein Hinweis. */
	public static void openHost() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.hasSingleplayerServer()) {
			mc.gui.setScreen(new HostWorldScreen(mc.gui.screen()));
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
	private static double idleMouse;
	private static long idleAt;

	private static void tickBoost(Minecraft mc) {
		syncVideo(mc);
		boolean away = Settings.FB_BACKGROUND.bool() && !mc.isWindowActive();
		double mx = mc.mouseHandler.xpos() + mc.mouseHandler.ypos();
		if (mx != idleMouse || mc.gui.screen() == null) {
			idleMouse = mx;
			idleAt = System.currentTimeMillis();
		}
		boolean idle = Settings.FB_MENU.get() > 0 && mc.gui.screen() != null && !HudEditorScreen.active && System.currentTimeMillis() - idleAt > 3000;
		boolean limit = Settings.FPS_BOOST.enabled && (away || idle);
		var opt = mc.options.framerateLimit();
		if (limit) {
			if (savedLimit < 0) {
				savedLimit = opt.get();
			}
			int want = Math.max(10, (away ? Settings.FB_BG_FPS : Settings.FB_MENU).get() / 10 * 10);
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

	/** Welche Video-Einstellungen gerade gelten sollen; leer = die eigenen. */
	private static String wanted() {
		int level = Settings.FPS_BOOST.enabled ? Settings.FB_LEVEL.get() : 0;
		return level == 0 ? "" : level < 3 ? "" + level : "3" + Settings.FB_P_CLOUDS.get() + Settings.FB_P_SHADOWS.get() + Settings.FB_P_BIOME.get()
				+ Settings.FB_P_PARTICLES.get() + Settings.FB_P_DISTANCE.get();
	}

	/** Stufe geaendert oder Mod aus: erst die eigenen Video-Einstellungen zurueck, dann die neue Stufe. */
	private static void syncVideo(Minecraft mc) {
		String want = wanted(), done = Settings.FB_DONE.getText();
		if (done.isEmpty() && !Settings.FB_BACKUP.getText().isEmpty()) {
			// bis beta.97 per Knopf eingeschaltet: als eigene Auswahl weiterfuehren
			Settings.FB_LEVEL.set(3);
			Settings.FB_DONE.setText(wanted());
			return;
		}
		if (want.equals(done)) {
			return;
		}
		var o = mc.options;
		undoVideo(o);
		if (!want.isEmpty()) {
			int level = Settings.FB_LEVEL.get();
			boolean own = level == 3;
			Settings.FB_BACKUP.setText(o.cloudStatus().get().name() + "," + o.entityShadows().get() + "," + o.biomeBlendRadius().get()
					+ "," + o.particles().get().name() + "," + o.renderDistance().get() + "," + o.entityDistanceScaling().get());
			if (!own || Settings.FB_P_CLOUDS.bool()) {
				o.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
			}
			if (!own || Settings.FB_P_SHADOWS.bool()) {
				o.entityShadows().set(false);
			}
			if (!own || Settings.FB_P_BIOME.bool()) {
				o.biomeBlendRadius().set(0);
			}
			if (level == 2) {
				o.particles().set(net.minecraft.server.level.ParticleStatus.MINIMAL);
				o.entityDistanceScaling().set(Math.min(0.5, o.entityDistanceScaling().get()));
			} else if ((!own || Settings.FB_P_PARTICLES.bool()) && o.particles().get() == net.minecraft.server.level.ParticleStatus.ALL) {
				o.particles().set(net.minecraft.server.level.ParticleStatus.DECREASED);
			}
			if (level == 2 || own && Settings.FB_P_DISTANCE.bool()) {
				o.renderDistance().set(Math.min(8, o.renderDistance().get()));
			}
		}
		Settings.FB_DONE.setText(want);
		o.save();
		mc.levelExtractor.allChanged();
		Settings.save();
	}

	private static void undoVideo(net.minecraft.client.Options o) {
		String[] p = Settings.FB_BACKUP.getText().split(",");
		Settings.FB_BACKUP.setText("");
		if (p.length < 3) {
			return;
		}
		try {
			o.cloudStatus().set(net.minecraft.client.CloudStatus.valueOf(p[0]));
			o.entityShadows().set(Boolean.parseBoolean(p[1]));
			o.biomeBlendRadius().set(Integer.parseInt(p[2]));
			if (p.length >= 5) {
				o.particles().set(net.minecraft.server.level.ParticleStatus.valueOf(p[3]));
				o.renderDistance().set(Integer.parseInt(p[4]));
			}
			if (p.length >= 6) {
				o.entityDistanceScaling().set(Double.parseDouble(p[5]));
			}
		} catch (RuntimeException ignored) {
			// alte Sicherung unlesbar: einfach verwerfen
		}
	}

	/** Grenze des Grafiktreibers, vom Launcher gelesen (0 = keine bekannt). */
	private static final int DRIVER_CAP = Integer.getInteger("jenoxx.fpscap", 0);

	private static int gameLimit() {
		int l = savedLimit >= 0 ? savedLimit : Minecraft.getInstance().options.framerateLimit().get();
		return l >= 260 ? 0 : l;
	}

	/** Begrenzt Minecraft selbst die FPS (VSync oder Regler)? */
	static boolean limited() {
		return Minecraft.getInstance().options.enableVsync().get() || gameLimit() > 0;
	}

	/** Was die FPS gerade nach oben begrenzt. */
	static String boostStatus() {
		if (Minecraft.getInstance().options.enableVsync().get()) {
			return "VSync is on: your FPS cannot go above your monitor";
		}
		if (gameLimit() > 0) {
			return "Minecraft is set to at most " + gameLimit() + " FPS";
		}
		return DRIVER_CAP > 0 && Minecraft.getInstance().getWindow().isFullscreen() ? "AMD stops fullscreen at " + DRIVER_CAP + " FPS: turn on Borderless" : "No FPS limit is active";
	}

	/** VSync aus und Regler auf "Unbegrenzt". */
	public static void unlimit() {
		Minecraft mc = Minecraft.getInstance();
		mc.options.enableVsync().set(false);
		mc.options.framerateLimit().set(260);
		if (savedLimit >= 0) {
			savedLimit = 260;
		}
		mc.options.save();
	}

	private static void message(Minecraft mc, String text) {
		if (mc.player != null) {
			mc.gui.hud.setOverlayMessage(Component.literal(text), false);
		}
	}

	private static void sound(Minecraft mc, float pitch) {
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS, pitch));
	}

	// ---------------- Low Health Warning ----------------

	private static boolean lowBefore;
	private static long lowSound;

	private static boolean lowHealth(Minecraft mc) {
		var p = mc.player;
		return p != null && p.isAlive() && !p.isCreative() && !p.isSpectator() && p.getHealth() <= Settings.LH_AT.get() * 2f;
	}

	private static void tickHealth(Minecraft mc) {
		boolean low = Settings.LOW_HP.enabled && lowHealth(mc);
		long now = System.currentTimeMillis();
		int every = Settings.LH_REPEAT.get();
		if (low && Settings.LH_SOUND.bool() && (!lowBefore || every > 0 && now - lowSound >= every * 1000L)) {
			lowSound = now;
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
		int depth = Math.max(16, Math.min(w, h) * Settings.LH_SIZE.get() / 500);
		int steps = 14;
		int step = Math.max(1, depth / steps);
		for (int i = 0; i < steps; i++) {
			float t = 1f - i / (float) steps;
			int a = Math.round(maxA * t * t * 0.55f);
			if (a <= 0) {
				continue;
			}
			int c = (a << 24) | (Settings.LH_COLOR.argb() & 0xFFFFFF);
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
			int red = Settings.MEM_WARN.get();
			col = pct < red - 25 ? 0x5DE37A : pct < red ? 0xFFD166 : 0xFF6B6B;
		}
		List<HudRenderer.Line> lines = new ArrayList<>();
		lines.add(new HudRenderer.Line(text, col));
		if (Settings.MEM_LABEL.bool()) {
			lines.add(new HudRenderer.Line(String.format(Locale.ROOT, "Reserved %.1f GB", rt.totalMemory() / 1073741824.0), 0xAAAAAA));
		}
		HudRenderer.drawLines(g, mc, Settings.MEM_HUD, lines);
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
				mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 1.4f, Settings.DA_VOLUME.get() / 100f));
			}
			lowItems.add(new HudRenderer.Line(s.getHoverName().getString() + "  " + switch (Settings.DA_FORMAT.get()) {
				case 1 -> pct + "%";
				case 2 -> left + " left (" + pct + "%)";
				default -> left + " left";
			}, pct <= 5 ? 0xFF5A5F : 0xFFB347));
		}
		warned.clear();
		warned.addAll(now);
	}

	public static void renderDurability(GuiGraphicsExtractor g, Minecraft mc) {
		if (!Settings.DA_HUD_ON.bool()) {
			return;
		}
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

	private static int combo, bestCombo;
	private static long lastHit;
	private static int lastHurt;

	/** Vom Angriff (Fabric AttackEntityCallback im Client). */
	public static void onAttack() {
		long now = System.currentTimeMillis();
		combo = now - lastHit > Settings.CO_RESET.get() * 1000L ? 1 : combo + 1;
		bestCombo = Math.max(bestCombo, combo);
		lastHit = now;
	}

	private static void tickCombo(Minecraft mc) {
		if (mc.player == null) {
			combo = 0;
			return;
		}
		int hurt = mc.player.hurtTime;
		if (hurt > lastHurt && Settings.CO_HIT_RESET.bool()) {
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
		List<HudRenderer.Line> lines = new ArrayList<>();
		lines.add(new HudRenderer.Line(text, c >= Settings.CO_GOLD.get() ? 0xFFD166 : -1));
		if (Settings.CO_BEST.bool()) {
			lines.add(new HudRenderer.Line("Best: " + bestCombo, 0xAAAAAA));
		}
		HudRenderer.drawLines(g, mc, Settings.CO_HUD, lines);
	}
}
