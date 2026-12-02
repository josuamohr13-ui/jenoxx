package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Item Radar: Kisten, Faesser, Shulker usw. in der Naehe, in denen ein gesuchtes Item liegt, werden markiert.
 * Einzelspieler: Inhalt direkt aus der Welt. Server schicken keine Inhalte - dort merken wir uns Kisten beim Oeffnen.
 */
public final class ChestSearch {
	private static volatile List<BlockPos> found = List.of();
	private static int ticks;
	private static boolean scanning;

	/** Gemerkte Inhalte (Server): "server|dimension" -> Position -> Item-IDs. */
	private static final Map<String, Map<Long, Set<String>>> MEMORY = new HashMap<>();
	private static boolean loaded;
	private static boolean dirty;
	private static int saveTimer;

	/** Zuletzt angeklickter Behaelter (bis sein Fenster zu ist). */
	private static BlockPos opened;
	private static long openedAt;

	private ChestSearch() {}

	public static String status() {
		if (!Settings.CHEST_SEARCH.enabled) {
			return "";
		}
		int n = found.size();
		return n == 0 ? "Nothing found nearby" : n + (n == 1 ? " container found" : " containers found");
	}

	// ---------- Suche ----------

	private static List<String> queries() {
		List<String> out = new ArrayList<>();
		for (String s : Settings.CS_ITEMS.getText().split(",")) {
			s = s.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
			if (!s.isEmpty()) {
				out.add(s);
			}
		}
		return out;
	}

	private static boolean matches(String id, List<String> q) {
		String path = id.startsWith("minecraft:") ? id.substring(10) : id;
		boolean exact = Settings.CS_EXACT.bool();
		for (String s : q) {
			if (s.contains(":") ? id.equals(s) : exact ? path.equals(s) : path.contains(s)) {
				return true;
			}
		}
		return false;
	}

	/** Item-IDs eines Stapels, mit Inhalt von Shulkerkisten. */
	private static void collect(ItemStack st, Set<String> out) {
		if (st.isEmpty()) {
			return;
		}
		out.add(ItemModel.idOf(st.getItem()));
		if (Settings.CS_SHULKER.bool()) {
			ItemContainerContents inner = st.get(DataComponents.CONTAINER);
			if (inner != null) {
				for (ItemStack s : inner.nonEmptyItems()) {
					out.add(ItemModel.idOf(s.getItem()));
				}
			}
		}
	}

	private static boolean containerHas(Container c, List<String> q) {
		Set<String> ids = new HashSet<>();
		for (int i = 0; i < c.getContainerSize(); i++) {
			collect(c.getItem(i), ids);
		}
		for (String id : ids) {
			if (matches(id, q)) {
				return true;
			}
		}
		return false;
	}

	public static void tick(Minecraft mc) {
		if (!Settings.CHEST_SEARCH.enabled || mc.level == null || mc.player == null) {
			found = List.of();
			opened = null;
			return;
		}
		rememberOpen(mc);
		if (dirty && ++saveTimer > 200) {
			save();
		}
		if (++ticks % 10 != 0) {
			return;
		}
		List<String> q = queries();
		if (q.isEmpty()) {
			found = List.of();
			return;
		}
		int range = Settings.CS_RANGE.get();
		BlockPos me = mc.player.blockPosition();
		MinecraftServer server = mc.getSingleplayerServer();
		if (server != null) {
			if (scanning) {
				return;
			}
			scanning = true;
			var dim = mc.level.dimension();
			server.execute(() -> {
				try {
					ServerLevel sl = server.getLevel(dim);
					found = sl == null ? List.of() : scan(sl, me, range, q);
				} catch (RuntimeException e) {
					found = List.of();
				} finally {
					scanning = false;
				}
			});
			return;
		}
		// Server: gemerkte Kisten
		List<BlockPos> out = new ArrayList<>();
		Map<Long, Set<String>> mem = memory(mc, false);
		if (mem != null) {
			long r2 = (long) range * range;
			List<Long> gone = new ArrayList<>();
			for (Map.Entry<Long, Set<String>> e : mem.entrySet()) {
				BlockPos p = BlockPos.of(e.getKey());
				if (p.distSqr(me) > r2) {
					continue;
				}
				if (mc.level.hasChunkAt(p) && !(mc.level.getBlockEntity(p) instanceof Container)) {
					gone.add(e.getKey()); // Kiste abgebaut
					continue;
				}
				for (String id : e.getValue()) {
					if (matches(id, q)) {
						out.add(p);
						break;
					}
				}
			}
			if (!gone.isEmpty()) {
				gone.forEach(mem::remove);
				dirty = true;
			}
		}
		found = out;
	}

	/** Einzelspieler: geladene Chunks um den Spieler durchsuchen (laeuft auf dem Server-Thread). */
	private static List<BlockPos> scan(ServerLevel sl, BlockPos me, int range, List<String> q) {
		List<BlockPos> out = new ArrayList<>();
		long r2 = (long) range * range;
		int c0x = (me.getX() - range) >> 4, c1x = (me.getX() + range) >> 4;
		int c0z = (me.getZ() - range) >> 4, c1z = (me.getZ() + range) >> 4;
		for (int cx = c0x; cx <= c1x; cx++) {
			for (int cz = c0z; cz <= c1z; cz++) {
				LevelChunk ch = sl.getChunkSource().getChunkNow(cx, cz);
				if (ch == null) {
					continue;
				}
				for (BlockEntity be : ch.getBlockEntities().values()) {
					if (be instanceof Container c && be.getBlockPos().distSqr(me) <= r2 && containerHas(c, q)) {
						out.add(be.getBlockPos().immutable());
					}
				}
			}
		}
		return out;
	}

	// ---------- Merken (Server) ----------

	/** Vom Rechtsklick auf einen Block (Client): merken, welcher Behaelter gleich geoeffnet wird. */
	public static void clicked(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (Settings.CHEST_SEARCH.enabled && mc.level != null && mc.level.getBlockEntity(pos) instanceof Container) {
			opened = pos.immutable();
			openedAt = System.currentTimeMillis();
		}
	}

	private static void rememberOpen(Minecraft mc) {
		if (opened == null || mc.getSingleplayerServer() != null) {
			return;
		}
		if (!(mc.screen instanceof AbstractContainerScreen<?> scr)) {
			if (System.currentTimeMillis() - openedAt > 3000) {
				opened = null; // Fenster wieder zu (oder nie aufgegangen)
			}
			return;
		}
		Set<String> ids = new HashSet<>();
		boolean any = false;
		for (Slot s : scr.getMenu().slots) {
			if (s.container == mc.player.getInventory()) {
				continue;
			}
			any = true;
			collect(s.getItem(), ids);
		}
		if (!any) {
			return;
		}
		openedAt = System.currentTimeMillis();
		Map<Long, Set<String>> mem = memory(mc, true);
		List<BlockPos> spots = new ArrayList<>();
		spots.add(opened);
		BlockState st = mc.level.getBlockState(opened);
		if (st.getBlock() instanceof ChestBlock && st.hasProperty(ChestBlock.TYPE) && st.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			spots.add(opened.relative(ChestBlock.getConnectedDirection(st)));
		}
		for (BlockPos p : spots) {
			Set<String> old = mem.get(p.asLong());
			if (!ids.equals(old)) {
				mem.put(p.asLong(), new HashSet<>(ids));
				dirty = true;
			}
		}
	}

	private static String worldKey(Minecraft mc) {
		var sd = mc.getCurrentServer();
		String server = sd != null ? sd.ip : "local";
		return server.toLowerCase(Locale.ROOT) + "|" + mc.level.dimension().identifier();
	}

	private static Map<Long, Set<String>> memory(Minecraft mc, boolean create) {
		load();
		String k = worldKey(mc);
		return create ? MEMORY.computeIfAbsent(k, x -> new HashMap<>()) : MEMORY.get(k);
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("jenoxx-chest-memory.txt");
	}

	private static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		try {
			Path f = file();
			if (!Files.exists(f)) {
				return;
			}
			for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
				String[] p = line.split("\t");
				if (p.length < 3) {
					continue;
				}
				try {
					Set<String> ids = new HashSet<>(List.of(p[2].split(" ")));
					ids.remove("");
					MEMORY.computeIfAbsent(p[0], x -> new HashMap<>()).put(Long.parseLong(p[1]), ids);
				} catch (NumberFormatException ignored) {
					// kaputte Zeile
				}
			}
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Chest memory could not be read", e);
		}
	}

	public static void save() {
		saveTimer = 0;
		if (!dirty) {
			return;
		}
		dirty = false;
		StringBuilder sb = new StringBuilder();
		for (var w : MEMORY.entrySet()) {
			for (var e : w.getValue().entrySet()) {
				sb.append(w.getKey()).append('\t').append(e.getKey()).append('\t').append(String.join(" ", e.getValue())).append('\n');
			}
		}
		try {
			Files.writeString(file(), sb.toString(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Chest memory could not be saved", e);
		}
	}

	public static void forget() {
		load();
		MEMORY.clear();
		dirty = true;
		save();
		found = List.of();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.player.displayClientMessage(Component.literal("Item Radar: remembered chests forgotten."), true);
		}
	}

	/** Knopf: Item in der Hand zur Suche hinzufuegen bzw. entfernen. */
	public static void toggleHeld() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.getMainHandItem().isEmpty()) {
			return;
		}
		String id = ItemModel.idOf(mc.player.getMainHandItem().getItem());
		String path = id.startsWith("minecraft:") ? id.substring(10) : id;
		List<String> q = queries();
		String msg;
		if (q.remove(path) | q.remove(id)) {
			msg = "Item Radar: no longer looking for " + path;
		} else {
			q.add(path);
			msg = "Item Radar: looking for " + path;
		}
		Settings.CS_ITEMS.setText(String.join(", ", q));
		Settings.save();
		ticks = 9; // gleich neu suchen
		mc.player.displayClientMessage(Component.literal(msg), true);
	}

	// ---------- Zeichnen ----------

	static boolean hasBoxes() {
		return Settings.CHEST_SEARCH.enabled && !found.isEmpty();
	}

	static void drawFill(PoseStack pose, MultiBufferSource src) {
		ClientLevel level = Minecraft.getInstance().level;
		float[] c = rgb(Settings.CS_COLOR.argb());
		// Item Radar: nur ein zarter, atmender Schimmer im Inneren (der Rahmen sind die Ecken-Klammern)
		float pulse = 0.08f + 0.07f * (float) Math.sin(System.currentTimeMillis() / 260.0);
		for (BlockPos p : found) {
			double[] b = bounds(level, p);
			LightOverlay.fill(pose, src, b[0], b[1], b[2], b[3], b[4], b[5], c[0], c[1], c[2], pulse);
		}
	}

	/** Ecken-Klammern um jeden Fund und ein kurzer Lichtstrahl nach oben, der langsam auf und ab laeuft. */
	static void drawLines(PoseStack pose, VertexConsumer lines) {
		ClientLevel level = Minecraft.getInstance().level;
		float[] c = rgb(Settings.CS_COLOR.argb());
		double t = System.currentTimeMillis() / 1000.0;
		for (BlockPos p : found) {
			double[] b = bounds(level, p);
			double k = Math.min(b[3] - b[0], b[4] - b[1]) * 0.28;
			for (int i = 0; i < 8; i++) {
				double x = (i & 1) == 0 ? b[0] : b[3], y = (i & 2) == 0 ? b[1] : b[4], z = (i & 4) == 0 ? b[2] : b[5];
				double sx = (i & 1) == 0 ? k : -k, sy = (i & 2) == 0 ? k : -k, sz = (i & 4) == 0 ? k : -k;
				LightOverlay.line(pose, lines, x, y, z, x + sx, y, z, c, 1f);
				LightOverlay.line(pose, lines, x, y, z, x, y + sy, z, c, 1f);
				LightOverlay.line(pose, lines, x, y, z, x, y, z + sz, c, 1f);
			}
			double cx = (b[0] + b[3]) / 2, cz = (b[2] + b[5]) / 2;
			double h = 0.6 + 0.25 * Math.sin(t * 2.2 + p.getX() * 0.7 + p.getZ() * 0.3);
			LightOverlay.line(pose, lines, cx, b[4] + 0.1, cz, cx, b[4] + 0.1 + h, cz, c, 0.85f);
		}
	}

	/** Kisten sind etwas kleiner als ein Block. */
	private static double[] bounds(ClientLevel level, BlockPos p) {
		double in = level != null && level.getBlockState(p).getBlock() instanceof ChestBlock ? 0.06 : 0;
		double e = 0.004;
		return new double[] {p.getX() + in - e, p.getY() - e, p.getZ() + in - e,
				p.getX() + 1 - in + e, p.getY() + 1 - in * 2 + e, p.getZ() + 1 - in + e};
	}

	static float[] rgb(int argb) {
		return new float[] {((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f};
	}
}
