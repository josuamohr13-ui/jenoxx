package dev.jenoxx.client;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * beta.69: Player Preview, Item Tracker, Reach Display, Shader- und Ressourcenpaket-Anzeige, No Clouds.
 * Alles ohne eigene Mixins, damit es in jeder Version gleich funktioniert.
 */
public final class JxHuds {
	private JxHuds() {}

	public static void tick(Minecraft mc) {
		trackerTick(mc);
		cloudsTick(mc);
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (Settings.PLAYER_PREVIEW.enabled) {
			renderPreview(g, mc);
		}
		if (Settings.ITEM_TRACKER.enabled) {
			renderTracker(g, mc);
		}
		if (Settings.REACH.enabled) {
			renderReach(g, mc);
		}
		if (Settings.SHADER_HUD.enabled) {
			renderShader(g, mc);
		}
		if (Settings.PACK_HUD.enabled) {
			renderPacks(g, mc);
		}
	}

	// ---------------- Player Preview ----------------

	private static void renderPreview(GuiGraphicsExtractor g, Minecraft mc) {
		if (mc.player == null || (Settings.PP_HIDE_SCREENS.bool() && !mc.options.getCameraType().isFirstPerson() && !HudEditorScreen.active)) {
			return;
		}
		int size = Settings.PP_SIZE.get();
		int w = Math.round(size * 1.5f);
		int h = Math.round(size * 2.35f);
		HudSettings hs = Settings.PP_HUD;
		HudRenderer.begin(g, hs, w, h);
		HudRenderer.background(g, hs, w, h);
		HudRenderer.end(g);
		// Modell in Bildschirm-Koordinaten (die 3D-Ansicht nimmt die Pose nicht in jeder Version mit)
		float s = hs.bs;
		int x1 = hs.bx, y1 = hs.by, x2 = hs.bx + hs.bw, y2 = hs.by + hs.bh;
		float cx = (x1 + x2) / 2f, cy = (y1 + y2) / 2f;
		// "Maus" so legen, dass Koerper und Kopf im eingestellten Winkel stehen (siehe extractEntityInInventoryFollowsMouse)
		float mx = (float) (cx - 40 * Math.tan(Settings.PP_TURN.get() / 20.0));
		float pitch = Settings.PP_LOOK.bool() ? Math.max(-30f, Math.min(30f, mc.player.getXRot())) : 0f;
		float my = (float) (cy + 40 * Math.tan(pitch / 20.0));
		int scale = Math.max(8, Math.round(size * s));
		PreviewDraw.draw(g, x1, y1, x2, y2, scale, 0.0625f, mx, my, mc.player);
	}

	// ---------------- Item Tracker ----------------

	private record Change(ItemStack icon, int delta, long at) {}

	private static Map<Item, Integer> last;
	private static Object lastPlayer;
	private static long armedAt;
	private static final LinkedHashMap<Item, Change> CHANGES = new LinkedHashMap<>();

	/** Zuletzt gesehenes Exemplar je Item (mit Komponenten, z. B. Trank-Art) fuer Name und Symbol. */
	private static final Map<Item, ItemStack> SAMPLE = new HashMap<>();

	private static Map<Item, Integer> snapshot(Inventory inv) {
		Map<Item, Integer> m = new HashMap<>();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty()) {
				m.merge(s.getItem(), s.getCount(), Integer::sum);
				SAMPLE.put(s.getItem(), s.copyWithCount(1));
			}
		}
		return m;
	}

	private static void trackerTick(Minecraft mc) {
		if (!Settings.ITEM_TRACKER.enabled || mc.player == null) {
			last = null;
			lastPlayer = null;
			if (mc.player == null) {
				CHANGES.clear();
			}
			return;
		}
		Map<Item, Integer> now = snapshot(mc.player.getInventory());
		if (last == null || lastPlayer != mc.player) {
			// neue Welt / Tod / Dimension: nur merken, nicht als Aenderung zaehlen
			last = now;
			lastPlayer = mc.player;
			armedAt = System.currentTimeMillis() + 2000;
			return;
		}
		long t = System.currentTimeMillis();
		if (t < armedAt) {
			last = now; // Inventar kommt nach dem Betreten erst vom Server
			return;
		}
		java.util.Set<Item> keys = new java.util.HashSet<>(now.keySet());
		keys.addAll(last.keySet());
		for (Item it : keys) {
			int d = now.getOrDefault(it, 0) - last.getOrDefault(it, 0);
			if (d == 0) {
				continue;
			}
			Change old = CHANGES.remove(it);
			int sum = d + (old != null && t - old.at < Settings.IT_TIME.get() * 1000L ? old.delta : 0);
			if (sum != 0) {
				CHANGES.put(it, new Change(SAMPLE.containsKey(it) ? SAMPLE.get(it) : new ItemStack(it), sum, t)); // neu einsortiert = ganz unten
			}
		}
		last = now;
		long keep = Settings.IT_TIME.get() * 1000L;
		CHANGES.values().removeIf(c -> t - c.at > keep);
	}

	private static void renderTracker(GuiGraphicsExtractor g, Minecraft mc) {
		List<Change> list = new ArrayList<>();
		int mode = Settings.IT_SHOW.get();
		for (Change c : CHANGES.values()) {
			if ((mode == 1 && c.delta < 0) || (mode == 2 && c.delta > 0) || Math.abs(c.delta) < Settings.IT_MIN.get()) {
				continue;
			}
			list.add(c);
		}
		long t = System.currentTimeMillis();
		if (list.isEmpty() && HudEditorScreen.active) {
			list.add(new Change(new ItemStack(Items.COBBLESTONE), 12, t));
			list.add(new Change(new ItemStack(Items.DIAMOND), 2, t));
			list.add(new Change(new ItemStack(Items.TORCH), -3, t));
		}
		if (list.isEmpty()) {
			return;
		}
		int max = Settings.IT_MAX.get();
		if (list.size() > max) {
			list = list.subList(list.size() - max, list.size());
		}
		Font font = mc.font;
		boolean names = Settings.IT_NAMES.bool();
		int textW = 0;
		List<String> texts = new ArrayList<>();
		for (Change c : list) {
			String s = (c.delta > 0 ? "+" : "") + c.delta + (names ? " " + c.icon.getHoverName().getString() : "");
			texts.add(s);
			textW = Math.max(textW, font.width(s));
		}
		int row = 18;
		int w = 3 + 16 + 4 + textW + 4;
		int h = list.size() * row + 4;
		HudSettings hs = Settings.IT_HUD;
		HudRenderer.begin(g, hs, w, h);
		HudRenderer.background(g, hs, w, h);
		boolean shadow = hs.shadow.bool();
		long keep = Settings.IT_TIME.get() * 1000L;
		for (int i = 0; i < list.size(); i++) {
			Change c = list.get(i);
			float left = (keep - (t - c.at)) / 500f; // letzte halbe Sekunde ausblenden
			int alpha = Math.max(24, Math.min(255, Math.round(255 * Math.min(1f, left))));
			int y = 2 + i * row;
			g.item(c.icon, 3, y + 1);
			int col = (c.delta > 0 ? Settings.IT_NEW_COLOR : Settings.IT_GONE_COLOR).argb() & 0xFFFFFF;
			Txt.drawString(g, font, texts.get(i), 3 + 16 + 4, y + 5, (alpha << 24) | col, shadow);
		}
		HudRenderer.end(g);
	}

	// ---------------- Reach Display ----------------

	private static final double[] REACHES = new double[10];
	private static int reachN;
	private static double lastReach = -1;
	private static long reachAt;

	/** Vom Angriff (Fabric AttackEntityCallback): Abstand Auge -> Trefferpunkt auf der Hitbox. */
	public static void onAttack(Minecraft mc) {
		if (mc.player == null || !(mc.hitResult instanceof EntityHitResult hit)) {
			return;
		}
		Vec3 eye = mc.player.getEyePosition();
		lastReach = eye.distanceTo(hit.getLocation());
		REACHES[reachN++ % REACHES.length] = lastReach;
		reachAt = System.currentTimeMillis();
	}

	private static void renderReach(GuiGraphicsExtractor g, Minecraft mc) {
		boolean fresh = lastReach >= 0 && System.currentTimeMillis() - reachAt < Settings.RD_RESET.get() * 1000L;
		double r = fresh ? lastReach : HudEditorScreen.active ? 2.87 : -1;
		String v = r < 0 ? "-" : String.format(Locale.ROOT, "%." + Settings.RD_DECIMALS.get() + (Settings.RD_UNIT.bool() ? "f blocks" : "f"), r);
		int col = -1;
		if (Settings.RD_COLOR.bool() && r >= 0) {
			col = r < 2.5 ? 0x5DE37A : r < 2.9 ? 0xFFD166 : 0xFF6B6B;
		}
		List<HudRenderer.Line> lines = new ArrayList<>();
		lines.add(new HudRenderer.Line((Settings.RD_LABEL.bool() ? "Reach: " : "") + v, col));
		int n = Math.min(reachN, REACHES.length);
		if (Settings.RD_AVERAGE.bool() && n > 0) {
			double sum = 0;
			for (int i = 0; i < n; i++) {
				sum += REACHES[i];
			}
			lines.add(new HudRenderer.Line(String.format(Locale.ROOT, "Average: %." + Settings.RD_DECIMALS.get() + "f", sum / n), 0xAAAAAA));
		}
		HudRenderer.drawLines(g, mc, Settings.RD_HUD, lines);
	}

	// ---------------- Shader ----------------

	private static String shaderName;
	/** Dateiname des Pakets (fuer das Bild). */
	private static String shaderFile = "";
	private static long shaderAt;

	/** Name des aktiven Shaderpakets (Iris-API ueber Reflection), "" = keins, null = kein Iris. */
	static String shader() {
		long t = System.currentTimeMillis();
		if (t - shaderAt < 1000) {
			return shaderName;
		}
		shaderAt = t;
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object inst = api.getMethod("getInstance").invoke(null);
			boolean on = (Boolean) api.getMethod("isShaderPackInUse").invoke(inst);
			String name = "";
			if (on) {
				Object cfg = api.getMethod("getConfig").invoke(inst);
				Object opt = cfg.getClass().getMethod("getShaderPackName").invoke(cfg);
				if (opt instanceof java.util.Optional<?> o && o.isPresent()) {
					name = String.valueOf(o.get());
				} else {
					name = "On";
				}
			}
			shaderFile = name;
			shaderName = cleanName(name);
		} catch (Throwable e) {
			shaderName = null;
		}
		return shaderName;
	}

	static String cleanName(String n) {
		n = n.replaceAll("§.", "");
		if (n.toLowerCase(Locale.ROOT).endsWith(".zip")) {
			n = n.substring(0, n.length() - 4);
		}
		if (n.startsWith("file/")) {
			n = n.substring(5);
		}
		return n.replace('_', ' ').trim();
	}

	private static void renderShader(GuiGraphicsExtractor g, Minecraft mc) {
		String s = shader();
		String text;
		if (s == null) {
			text = "None (Iris not installed)";
		} else if (s.isEmpty()) {
			text = "None";
		} else {
			text = s;
		}
		boolean none = s == null || s.isEmpty();
		if (none && Settings.SH_HIDE_OFF.bool() && !HudEditorScreen.active) {
			return;
		}
		if (none && HudEditorScreen.active) {
			text = "Complementary Reimagined";
		}
		var pic = !none ? ShaderIcons.get(shaderFile) : HudEditorScreen.active ? ShaderIcons.drawn(text) : null;
		HudRenderer.drawLines(g, mc, Settings.SH_HUD, List.of(new HudRenderer.Line(shorten(mc, text, Settings.SH_WIDTH.get()), -1, pic,
				Settings.SH_LABEL.bool() ? "Shader: " : "")), Settings.SH_ICONS.bool() ? Settings.SH_ICON_SIZE.get() : 0);
	}

	private static String shorten(Minecraft mc, String s, int max) {
		return mc.font.width(s) <= max ? s : mc.font.plainSubstrByWidth(s, max - 6).trim() + "...";
	}

	// ---------------- Ressourcenpakete ----------------

	private static boolean builtIn(Pack p) {
		String id = p.getId();
		return p.isRequired() || id.equals("vanilla") || id.equals("fabric") || id.startsWith("fabric-") || id.equals("programmer_art")
				|| id.equals("high_contrast") || id.startsWith("jenoxx");
	}

	private static void renderPacks(GuiGraphicsExtractor g, Minecraft mc) {
		List<HudRenderer.Line> lines = new ArrayList<>();
		List<Pack> sel = new ArrayList<>(mc.getResourcePackRepository().getSelectedPacks());
		java.util.Collections.reverse(sel); // oberstes Paket zuerst
		List<String> names = new ArrayList<>();
		List<net.minecraft.resources.Identifier> pics = new ArrayList<>();
		for (Pack p : sel) {
			if (!Settings.PK_BUILTIN.bool() && builtIn(p)) {
				continue;
			}
			names.add(cleanName(p.getTitle().getString()));
			pics.add(PackIcons.get(p));
		}
		boolean line = Settings.PK_STYLE.get() == 0;
		String label = line && Settings.PK_LABEL.bool() ? "Resource Pack: " : "";
		int size = Settings.PK_ICONS.bool() ? Settings.PK_ICON_SIZE.get() : 0;
		if (names.isEmpty()) {
			if (!HudEditorScreen.active) {
				if (line && !Settings.PK_HIDE_OFF.bool()) {
					HudRenderer.drawLines(g, mc, Settings.PK_HUD, List.of(new HudRenderer.Line("None", -1, null, label)));
				}
				return;
			}
			names.add("Faithful 32x");
			names.add("Fresh Animations");
			pics.add(PackIcons.none());
			pics.add(PackIcons.none());
		}
		if (line) { // wie die Shader-Anzeige: das oberste Paket in einer Zeile
			String more = names.size() > 1 && Settings.PK_MORE.bool() ? "  +" + (names.size() - 1) : "";
			HudRenderer.drawLines(g, mc, Settings.PK_HUD, List.of(new HudRenderer.Line(shorten(mc, names.get(0), Settings.PK_WIDTH.get()) + more, -1, pics.get(0), label)), size);
			return;
		}
		if (Settings.PK_TITLE.bool()) {
			lines.add(new HudRenderer.Line("Resource Packs", Settings.PK_TITLE_COLOR.rgb()));
		}
		int max = Settings.PK_MAX.get();
		for (int i = 0; i < names.size() && i < max; i++) {
			lines.add(new HudRenderer.Line(shorten(mc, names.get(i), Settings.PK_WIDTH.get()), -1, pics.get(i)));
		}
		if (names.size() > max && Settings.PK_MORE.bool()) {
			lines.add(new HudRenderer.Line("+" + (names.size() - max) + " more", 0xAAAAAA));
		}
		HudRenderer.drawLines(g, mc, Settings.PK_HUD, lines, size);
	}

	// ---------------- No Clouds ----------------

	private static void cloudsTick(Minecraft mc) {
		if (mc.options == null) {
			return;
		}
		var opt = mc.options.cloudStatus();
		if (Settings.NO_CLOUDS.enabled) {
			CloudStatus want = Settings.NCL_MODE.get() == 1 ? CloudStatus.FAST : CloudStatus.OFF;
			if (opt.get() != want) {
				if (Settings.NC_PREV.getText().isEmpty()) {
					Settings.NC_PREV.setText(opt.get().name());
				}
				opt.set(want);
				Settings.save();
			}
		} else if (!Settings.NC_PREV.getText().isEmpty()) {
			// Modul aus: vorherige Wolken-Einstellung zurueck
			try {
				opt.set(CloudStatus.valueOf(Settings.NC_PREV.getText()));
			} catch (IllegalArgumentException e) {
				opt.set(CloudStatus.FANCY);
			}
			Settings.NC_PREV.setText("");
			Settings.save();
			mc.options.save();
		}
	}
}
