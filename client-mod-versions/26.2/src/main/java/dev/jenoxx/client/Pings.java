package dev.jenoxx.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pings: Mit der Ping-Taste (Standard: Mausrad zweimal schnell druecken) markierst du den Block oder das
 * Wesen, auf das du schaust - bis 256 Bloecke weit. Der Ping bleibt 1-90 Sekunden sichtbar, mit Entfernung.
 * JenoXx-Spieler in deiner Naehe sehen deine Pings auch (ueber den Freunde-Server), auf Wunsch nur Freunde.
 */
public final class Pings {
	private record Ping(String owner, int rgb, String dim, double x, double y, double z, int entityId, String label,
						long created, long lifeMs, boolean own) {
		float age() {
			return (System.currentTimeMillis() - created) / 1000f;
		}

		boolean expired() {
			return System.currentTimeMillis() - created > lifeMs;
		}
	}

	private static final List<Ping> PINGS = new CopyOnWriteArrayList<>();
	private static final double RANGE = 256;
	private static final int MAX_PER_PLAYER = 5;
	private static boolean wasDown;
	private static long lastPress;
	private static long lastSent;

	private Pings() {}

	/** Welt-Kennung: nur Pings aus derselben Dimension werden gezeigt. */
	private static String dimOf(Minecraft mc) {
		return mc.level == null ? "" : Integer.toHexString(String.valueOf(mc.level.dimension()).hashCode());
	}

	// ---------- Eingabe (jedes Bild, damit schnelle Doppelklicks nicht verloren gehen) ----------

	public static void frame(Minecraft mc) {
		if (!Settings.PINGS.enabled || mc.player == null) {
			wasDown = false;
			return;
		}
		boolean down = mc.gui.screen() == null && Settings.PG_KEY.isKeyBound()
				&& ClientModule.isDown(mc.getWindow().handle(), Settings.PG_KEY.getKey());
		if (down && !wasDown) {
			long now = System.currentTimeMillis();
			if (!Settings.PG_DOUBLE.bool()) {
				ping(mc);
			} else if (now - lastPress < 350) {
				lastPress = 0;
				ping(mc);
			} else {
				lastPress = now;
			}
		}
		wasDown = down;
	}

	public static void tick() {
		PINGS.removeIf(Ping::expired);
	}

	// ---------- Pingen ----------

	static void ping(Minecraft mc) {
		Hooks.pings = true;
		long now = System.currentTimeMillis();
		if (now - lastSent < 250) {
			return;
		}
		lastSent = now;
		Entity cam = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
		Vec3 eye = cam.getEyePosition(1f);
		Vec3 look = cam.getViewVector(1f);
		Vec3 end = eye.add(look.scale(RANGE));
		HitResult block = cam.pick(RANGE, 1f, false);
		double maxSq = block.getType() == HitResult.Type.MISS ? RANGE * RANGE : block.getLocation().distanceToSqr(eye);
		AABB box = cam.getBoundingBox().expandTowards(look.scale(RANGE)).inflate(1.0);
		EntityHitResult eh = ProjectileUtil.getEntityHitResult(cam, eye, end, box,
				e -> !e.isSpectator() && e.isPickable() && e != mc.player, maxSq);
		String label;
		double x, y, z;
		int entityId = -1;
		if (eh != null) {
			Entity e = eh.getEntity();
			entityId = e.getId();
			label = e.getName().getString();
			x = e.getX();
			y = e.getY() + e.getBbHeight() + 0.5;
			z = e.getZ();
		} else if (block instanceof BlockHitResult bh && block.getType() == HitResult.Type.BLOCK) {
			BlockPos pos = bh.getBlockPos();
			label = mc.level.getBlockState(pos).getBlock().getName().getString();
			x = pos.getX() + 0.5;
			y = pos.getY() + 1.3;
			z = pos.getZ() + 0.5;
		} else {
			mc.player.sendOverlayMessage(Component.literal("Nothing to ping there"));
			return;
		}
		int rgb = Settings.PG_COLOR.rgb();
		long life = Settings.PG_LIFETIME.get() * 1000L;
		add(new Ping(mc.player.getName().getString(), rgb, dimOf(mc), x, y, z, entityId, label, now, life, true));
		sound(mc);
		FriendClient.sendPing(dimOf(mc), x, y, z, entityId, label, Settings.PG_LIFETIME.get(), rgb, Settings.PG_SEND.get() == 1);
	}

	private static void add(Ping p) {
		List<Ping> mine = new ArrayList<>();
		for (Ping q : PINGS) {
			if (q.owner().equalsIgnoreCase(p.owner())) {
				mine.add(q);
			}
		}
		while (mine.size() >= MAX_PER_PLAYER) {
			PINGS.remove(mine.remove(0));
		}
		PINGS.add(p);
	}

	private static void sound(Minecraft mc) {
		float vol = Settings.PG_VOLUME.get() / 100f;
		if (vol > 0) {
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f, vol));
		}
	}

	/** Freunde-Server: Ping eines anderen JenoXx-Spielers in der Naehe. */
	public static void onRemote(String owner, String[] p) {
		Minecraft mc = Minecraft.getInstance();
		if (!Settings.PINGS.enabled || mc.level == null || p.length < 10) {
			return;
		}
		int recv = Settings.PG_RECEIVE.get();
		if (recv == 2 || (recv == 1 && !FriendClient.isFriend(owner))) {
			return;
		}
		try {
			if (!p[2].equals(dimOf(mc))) {
				return;
			}
			double x = Double.parseDouble(p[3]), y = Double.parseDouble(p[4]), z = Double.parseDouble(p[5]);
			int entityId = Integer.parseInt(p[6]);
			String label = FriendClient.unb64(p[7]);
			int life = Math.max(1, Math.min(90, Integer.parseInt(p[8])));
			int rgb = Integer.parseInt(p[9], 16) & 0xFFFFFF;
			add(new Ping(owner, rgb, p[2], x, y, z, entityId, label.length() > 40 ? label.substring(0, 40) : label,
					System.currentTimeMillis(), life * 1000L, false));
			sound(mc);
		} catch (RuntimeException ignored) {
			// kaputte Nachricht
		}
	}

	// ---------- Zeichnen ----------

	public static void render(GuiGraphicsExtractor g, Minecraft mc, Camera cam, float pt) {
		if (!Settings.PINGS.enabled || PINGS.isEmpty() || mc.level == null) {
			return;
		}
		String dim = dimOf(mc);
		Font font = mc.font;
		for (Ping p : PINGS) {
			if (!p.dim().equals(dim) || p.expired()) {
				continue;
			}
			double x = p.x(), y = p.y(), z = p.z();
			BlockState icon = null;
			if (p.entityId() >= 0) {
				Entity e = mc.level.getEntity(p.entityId());
				if (e != null) { // Wesen folgen
					Vec3 pos = e.getPosition(pt);
					x = pos.x;
					y = pos.y + e.getBbHeight() + 0.5;
					z = pos.z;
				}
			} else {
				icon = mc.level.getBlockState(BlockPos.containing(x, y - 1.3, z));
			}
			float[] s = WorldLabels.project(mc, cam, x, y, z, g.guiWidth(), g.guiHeight());
			if (s == null) {
				continue;
			}
			drawPing(g, font, p, icon, Math.round(s[0]), Math.round(s[1]), s[2]);
		}
	}

	/** Vorschau in den Einstellungen: ein Ping auf Diamanterz, alle paar Sekunden neu. */
	static void preview(GuiGraphicsExtractor g, Font font, int x, int y) {
		long now = System.currentTimeMillis();
		drawPing(g, font, new Ping("You", Settings.PG_COLOR.argb() & 0xFFFFFF, "", 0, 0, 0, -1, "Diamond Ore", now - now % 5000, 5000, true),
				net.minecraft.world.level.block.Blocks.DIAMOND_ORE.defaultBlockState(), x, y, 12);
	}

	private static void drawPing(GuiGraphicsExtractor g, Font font, Ping p, BlockState icon, int sx, int sy, float dist) {
		float age = p.age();
		float left = p.lifeMs() / 1000f - age;
		float a = Math.min(1f, Math.min(age / 0.15f, left / 0.8f)); // kurz einblenden, am Ende ausblenden
		if (a <= 0.02f) {
			return;
		}
		int col = 0xFF000000 | p.rgb();
		// Aufploppen: Ring, der sich in der ersten Sekunde ausbreitet
		if (age < 1f) {
			int r = Math.round(8 + age * 22);
			Ui.ring(g, sx - r, sy - r, r * 2, r * 2, r, Draw.withAlpha(col, (1 - age) * a));
		}
		// Marker: Block-Symbol bzw. Raute in der Ping-Farbe
		ItemStack stack = icon != null ? new ItemStack(icon.getBlock().asItem()) : ItemStack.EMPTY;
		Ui.fill(g, sx - 11, sy - 11, 22, 22, 7, Draw.withAlpha(0xFF0E141E, 0.75f * a));
		Ui.ring(g, sx - 11, sy - 11, 22, 22, 7, Draw.withAlpha(col, a));
		if (!stack.isEmpty() && a > 0.5f) {
			g.item(stack, sx - 8, sy - 8);
		} else {
			int c = Draw.withAlpha(col, a);
			for (int r = -5; r <= 5; r++) {
				int half = 5 - Math.abs(r);
				g.fill(sx - half, sy + r, sx + half + 1, sy + r + 1, c);
			}
		}
		// Text darunter: Entfernung (+ Name des Ziels / wer gepingt hat)
		String d = dist >= 1000 ? String.format(Locale.ROOT, "%.1fkm", dist / 1000f) : Math.round(dist) + "m";
		List<String> lines = new ArrayList<>();
		lines.add(d);
		if (Settings.PG_DETAILS.bool()) {
			lines.add(p.label());
			if (!p.own()) {
				lines.add("by " + p.owner());
			}
		}
		int y = sy + 14;
		for (int i = 0; i < lines.size(); i++) {
			String t = lines.get(i);
			int tw = font.width(t);
			g.fill(sx - tw / 2 - 3, y - 2, sx + tw / 2 + 3, y + 9, Draw.withAlpha(0xFF000000, 0.45f * a));
			g.text(font, t, sx - tw / 2, y, Draw.withAlpha(i == 0 ? col : 0xFFFFFFFF, a), false);
			y += 11;
		}
	}
}
