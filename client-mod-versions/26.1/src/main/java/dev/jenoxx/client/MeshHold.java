package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.util.HashMap;
import java.util.Map;

/**
 * Viele Tiere, Monster und Spieler auf einmal: die fertigen Ecken eines Modells bleiben fuer ein paar Hundertstelsekunden liegen
 * und werden nur an die neue Stelle verschoben, statt in jedem Bild neu berechnet zu werden. Der Ort stimmt dadurch immer genau,
 * nur die Beine laufen weiter hinten mit weniger Bildern. Nahe Figuren und kleine Gruppen werden wie sonst gezeichnet.
 */
public final class MeshHold {
	/** Vom Mixin an den Zeichen-Zustand gehaengt: welches Tier das ist. */
	public interface Tag {
		int jenoxx$id();

		void jenoxx$id(int id);
	}

	/** Zugriff auf den Puffer, in den Minecraft die Ecken schreibt. */
	public interface Out {
		/** Platz fuer n Ecken anhaengen; gibt die Adresse zurueck. */
		long jenoxx$add(int n);

		/** Adresse der letzten n Ecken. */
		long jenoxx$last(int n);

		int jenoxx$count();

		int jenoxx$size();
	}

	private record Key(int id, Object model, Object type, int color, Object sprite, boolean shadow) {
		@Override
		public boolean equals(Object o) {
			return o instanceof Key k && k.id == id && k.model == model && k.type == type && k.color == color && k.sprite == sprite && k.shadow == shadow;
		}

		@Override
		public int hashCode() {
			return ((id * 31 + System.identityHashCode(model)) * 31 + System.identityHashCode(type)) * 31 + color + (shadow ? 1 : 0);
		}
	}

	private static final class Held {
		long at, room, until, used;
		int n, size, light, overlay;
		final Matrix4f pose = new Matrix4f();
	}

	/** Der letzte Zeichen-Zustand eines Wesens weiter hinten. */
	private static final class Pose {
		EntityRenderState state;
		long until;
	}

	private static final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<Pose> STATES = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();

	/** Ab so vielen Modellen im Bild lohnt es sich. */
	private static final int MANY = 50;
	private static final long LIMIT = 24L << 20;
	private static final boolean OTHER = loaded("entity_model_features") || loaded("entity_texture_features"); // die zeichnen nebenbei in andere Puffer
	private static final Map<Key, Held> KEPT = new HashMap<>();
	private static long now, bytes, swept;
	private static int seen, near = 256;
	private static boolean on;
	private static Key open;
	private static int from;
	private static long wait;

	private MeshHold() {}

	/** Shader zeichnen alles ein zweites Mal aus Sicht der Sonne. */
	private static java.util.function.BooleanSupplier shadowPass;

	private static boolean shadow() {
		if (shadowPass == null) {
			shadowPass = () -> false;
			if (loaded("iris")) {
				try {
					Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
					Object api = c.getMethod("getInstance").invoke(null);
					var call = java.lang.invoke.MethodHandles.publicLookup().findVirtual(c, "isRenderingShadowPass", java.lang.invoke.MethodType.methodType(boolean.class)).bindTo(api);
					shadowPass = () -> {
						try {
							return (boolean) call.invoke();
						} catch (Throwable e) {
							return false;
						}
					};
				} catch (ReflectiveOperationException | LinkageError e) {
					// andere Iris-Version: dann ohne Unterschied
				}
			}
		}
		return shadowPass.getAsBoolean();
	}

	private static boolean loaded(String mod) {
		return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(mod);
	}

	/** Nach jedem Bild. */
	static void frame() {
		now = System.nanoTime();
		on = !OTHER && Settings.FPS_BOOST.enabled && Settings.FB_HOLD.bool() && seen >= MANY;
		near = seen >= 120 ? 100 : 256; // im grossen Gedraenge schon ab 10 statt 16 Bloecken
		seen = 0;
		open = null;
		if (now - swept > 1_000_000_000L) {
			swept = now;
			STATES.values().removeIf(p -> !on || now - p.until > 1_500_000_000L);
			KEPT.values().removeIf(h -> {
				if (on && now - h.used < 1_500_000_000L) {
					return false;
				}
				free(h);
				return true;
			});
		}
	}

	private static void free(Held h) {
		if (h.at != 0) {
			MemoryUtil.nmemFree(h.at);
			bytes -= h.room;
			h.at = h.room = 0;
		}
	}

	private static long pace(double d2, int id) {
		// 60, 40, 25 und 15 Bilder je Sekunde fuer die Bewegung, je nach Entfernung; versetzt, damit nicht alle im selben Bild drankommen
		return (d2 < 256 ? 16_000_000L : d2 < 1024 ? 25_000_000L : d2 < 4096 ? 40_000_000L : 66_000_000L) * (90 + (id * 37 & 31)) / 100;
	}

	/** Zustand vom letzten Mal, nur mit dem neuen Ort; null = Minecraft soll ihn neu ausrechnen. */
	public static EntityRenderState state(Entity e, float partialTick) {
		if (!on) {
			return null;
		}
		Pose p = STATES.get(e.getId());
		if (p == null || now > p.until || e.isPassenger() || ((Tag) p.state).jenoxx$id() != e.getId()) {
			return null;
		}
		p.state.x = Mth.lerp(partialTick, e.xOld, e.getX());
		p.state.y = Mth.lerp(partialTick, e.yOld, e.getY());
		p.state.z = Mth.lerp(partialTick, e.zOld, e.getZ());
		return p.state;
	}

	/** Minecraft hat den Zustand gerade selbst ausgerechnet. */
	public static void took(Entity e, EntityRenderState s) {
		((Tag) s).jenoxx$id(e.getId());
		if (!on || !(e instanceof LivingEntity) || s.distanceToCameraSq < near) {
			return;
		}
		Pose p = STATES.get(e.getId());
		if (p == null) {
			STATES.put(e.getId(), p = new Pose());
		}
		p.state = s;
		p.until = now + pace(s.distanceToCameraSq, e.getId());
	}

	/** true = liegt schon fertig im Puffer, Minecraft muss nichts mehr tun. */
	public static boolean draw(Object state, Object model, Object type, VertexConsumer to, PoseStack.Pose at, int light, int overlay, int color, Object sprite, boolean plain) {
		open = null;
		if (!(state instanceof EntityRenderState s)) {
			return false;
		}
		seen++;
		int id = ((Tag) s).jenoxx$id();
		if (!on || !plain || id == 0 || s.distanceToCameraSq < near || !(to instanceof Out out)) {
			boolean far = on && plain && id != 0 && s.distanceToCameraSq >= 25 && to instanceof Out;
			if (!far || !shadow()) { // beim Schatten faellt es schon ab 5 Bloecken nicht auf
				return false;
			}
		}
		Out out = (Out) to;
		Key k = new Key(id, model, type, color, sprite, shadow());
		Held h = KEPT.get(k);
		if (h != null && h.at != 0 && now < h.until && h.light == light && h.overlay == overlay && h.size == out.jenoxx$size() && same(h.pose, at.pose())) {
			if (h.n > 0) {
				long p = out.jenoxx$add(h.n);
				MemoryUtil.memCopy(h.at, p, (long) h.n * h.size);
				float x = at.pose().m30() - h.pose.m30(), y = at.pose().m31() - h.pose.m31(), z = at.pose().m32() - h.pose.m32();
				for (int i = 0; i < h.n; i++, p += h.size) {
					MemoryUtil.memPutFloat(p, MemoryUtil.memGetFloat(p) + x);
					MemoryUtil.memPutFloat(p + 4, MemoryUtil.memGetFloat(p + 4) + y);
					MemoryUtil.memPutFloat(p + 8, MemoryUtil.memGetFloat(p + 8) + z);
				}
			}
			h.used = now;
			return true;
		}
		open = k;
		from = out.jenoxx$count();
		wait = pace(s.distanceToCameraSq, id);
		return false;
	}

	/** Minecraft hat das Modell gerade selbst gezeichnet: fuer die naechsten Bilder aufheben. */
	public static void keep(VertexConsumer to, PoseStack.Pose at, int light, int overlay) {
		Key k = open;
		open = null;
		if (k == null || !(to instanceof Out out)) {
			return;
		}
		int n = out.jenoxx$count() - from, size = out.jenoxx$size();
		if (n < 0) {
			return;
		}
		Held h = KEPT.computeIfAbsent(k, x -> new Held());
		long need = (long) n * size;
		if (need > h.room) {
			free(h);
			if (bytes + need > LIMIT) {
				return;
			}
			h.at = MemoryUtil.nmemAlloc(need);
			if (h.at == 0) {
				return;
			}
			h.room = need;
			bytes += need;
		}
		if (n > 0) {
			MemoryUtil.memCopy(out.jenoxx$last(n), h.at, need);
		}
		h.n = n;
		h.size = size;
		h.light = light;
		h.overlay = overlay;
		h.pose.set(at.pose());
		h.used = now;
		h.until = now + wait;
	}

	/** Gleiche Drehung und Groesse? Wer sich schnell dreht (oder dasselbe Modell zweimal traegt), wird neu berechnet. */
	private static boolean same(Matrix4f a, Matrix4f b) {
		return Math.abs(a.m00() - b.m00()) + Math.abs(a.m02() - b.m02()) + Math.abs(a.m11() - b.m11()) + Math.abs(a.m20() - b.m20()) + Math.abs(a.m22() - b.m22()) + Math.abs(a.m01() - b.m01()) + Math.abs(a.m21() - b.m21()) < 0.12f;
	}
}
