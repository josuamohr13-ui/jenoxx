package dev.jenoxx.client;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.function.Consumer;

/**
 * Connected Textures: Glas ohne Rahmen zwischen gleichen Bloecken und Gras bis zum Boden.
 * Braucht keine eigenen Bilder: der Rand einer Seite zeigt einfach das Stueck Textur daneben. Dadurch passt es zu jedem Texture Pack.
 */
public final class ConnectedTextures {
	private static final int NONE = 0, GLASS = 1, PANE = 2, GRASS = 3, METAL = 4;
	private static final float EDGE = 1 / 16f, TINY = 0.002f;

	private ConnectedTextures() {}

	private static int kind(BlockState s) {
		Block b = s.getBlock();
		String id = ItemModel.idOf(b.asItem());
		id = id.substring(id.indexOf(':') + 1);
		if (id.endsWith("glass_pane")) {
			return PANE;
		}
		if (id.equals("glass") || id.equals("tinted_glass") || id.endsWith("stained_glass")) {
			return GLASS;
		}
		if (b == Blocks.GRASS_BLOCK || b == Blocks.MYCELIUM || b == Blocks.PODZOL || b == Blocks.CRIMSON_NYLIUM || b == Blocks.WARPED_NYLIUM) {
			return GRASS;
		}
		return b == Blocks.IRON_BLOCK || b == Blocks.GOLD_BLOCK || b == Blocks.DIAMOND_BLOCK || b == Blocks.EMERALD_BLOCK || b == Blocks.LAPIS_BLOCK || b == Blocks.REDSTONE_BLOCK || b == Blocks.NETHERITE_BLOCK ? METAL : NONE;
	}

	/** Bekommt dieser Block unser Modell? (beim Laden der Modelle) */
	public static boolean wants(BlockState s) {
		return kind(s) != NONE;
	}

	public static boolean active(BlockState s) {
		if (!Settings.CONNECTED.enabled) {
			return false;
		}
		return switch (kind(s)) {
			case GLASS, PANE -> Settings.CT_GLASS.bool();
			case GRASS -> Settings.CT_GRASS.get() > 0;
			case METAL -> Settings.CT_METAL.bool();
			default -> false;
		};
	}

	private static int last = -1;

	/** Umgeschaltet: Welt neu malen. */
	public static void tick(Minecraft mc) {
		int now = !Settings.CONNECTED.enabled ? 0 : 1 | (Settings.CT_GLASS.bool() ? 2 : 0) | (Settings.CT_METAL.bool() ? 4 : 0) | Settings.CT_GRASS.get() << 3;
		if (now != last) {
			if (last >= 0 && mc.level != null) {
				mc.levelExtractor.allChanged();
			}
			last = now;
		}
	}

	/** Alle Flaechen des Blocks nacheinander (immer dasselbe Objekt, nicht merken). */
	public interface Quads {
		void each(Consumer<QuadView> use);
	}

	/** Gibt die Flaechen des Blocks weiter, wo noetig geaendert. noTop: die Oberseite sieht man nicht. */
	public static void emit(Quads quads, boolean noTop, QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state) {
		int kind = kind(state);
		if (kind == GRASS) {
			grass(quads, noTop, out, level, pos, state);
			return;
		}
		quads.each(q -> {
			if (noTop && q.cullFace() == Direction.UP || kind == PANE && q.cullFace() == null && q.lightFace().getAxis() == Direction.Axis.Y && joined(level, pos, state, q.lightFace(), null, PANE)) {
				return; // Kante zwischen zwei Scheiben uebereinander
			}
			split(q, out, level, pos, state, kind);
		});
	}

	private static boolean joined(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction to, Direction face, int kind) {
		return same(level, pos.relative(to), state, face, kind, to.getAxis() == Direction.Axis.Y);
	}

	private static boolean same(BlockAndTintGetter level, BlockPos p, BlockState state, Direction face, int kind, boolean upright) {
		BlockState o = level.getBlockState(p);
		if (o.getBlock() != state.getBlock()) {
			return false;
		}
		if (kind == PANE) {
			return !upright || o.getValue(BlockStateProperties.NORTH) == state.getValue(BlockStateProperties.NORTH) && o.getValue(BlockStateProperties.SOUTH) == state.getValue(BlockStateProperties.SOUTH)
					&& o.getValue(BlockStateProperties.EAST) == state.getValue(BlockStateProperties.EAST) && o.getValue(BlockStateProperties.WEST) == state.getValue(BlockStateProperties.WEST);
		}
		return face == null || level.getBlockState(p.relative(face)).getBlock() != state.getBlock();
	}

	private static Direction along(float x, float y, float z) {
		float ax = Math.abs(x), ay = Math.abs(y), az = Math.abs(z);
		if ((ax > TINY ? 1 : 0) + (ay > TINY ? 1 : 0) + (az > TINY ? 1 : 0) != 1) {
			return null; // schraeg
		}
		return ax > TINY ? x > 0 ? Direction.EAST : Direction.WEST : ay > TINY ? y > 0 ? Direction.UP : Direction.DOWN : z > 0 ? Direction.SOUTH : Direction.NORTH;
	}

	private static float at(QuadView q, int i, Direction.Axis a) {
		return a == Direction.Axis.X ? q.x(i) : a == Direction.Axis.Y ? q.y(i) : q.z(i);
	}

	/** Liegt diese Ecke in Richtung d am Rand des Blocks? */
	private static boolean border(QuadView q, int i, Direction d) {
		return Math.abs(at(q, i, d.getAxis()) - (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0)) < TINY;
	}

	private static void split(QuadView q, QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state, int kind) {
		// s laeuft von Ecke 0 nach 3, t von Ecke 0 nach 1
		Direction s = along(q.x(3) - q.x(0), q.y(3) - q.y(0), q.z(3) - q.z(0)), t = along(q.x(1) - q.x(0), q.y(1) - q.y(0), q.z(1) - q.z(0));
		if (s == null || t == null || s.getAxis() == t.getAxis()) {
			out.copyFrom(q).emit();
			return;
		}
		Direction face = kind == PANE ? null : q.lightFace(), s0 = s.getOpposite(), t0 = t.getOpposite();
		boolean a = border(q, 0, s0) && joined(level, pos, state, s0, face, kind), b = border(q, 3, s) && joined(level, pos, state, s, face, kind);
		boolean c = border(q, 0, t0) && joined(level, pos, state, t0, face, kind), d = border(q, 1, t) && joined(level, pos, state, t, face, kind);
		if (!a && !b && !c && !d) {
			out.copyFrom(q).emit();
			return;
		}
		float ls = Math.abs(at(q, 3, s.getAxis()) - at(q, 0, s.getAxis())), lt = Math.abs(at(q, 1, t.getAxis()) - at(q, 0, t.getAxis()));
		float es = EDGE / ls, et = EDGE / lt;
		if (es > 0.45f || et > 0.45f) { // schmale Kante einer Scheibe: nichts zu teilen
			out.copyFrom(q).emit();
			return;
		}
		float[] sx = {0, a ? es : 0, b ? 1 - es : 1, 1}, ty = {0, c ? et : 0, d ? 1 - et : 1, 1};
		for (int i = 0; i < 3; i++) {
			for (int k = 0; k < 3; k++) {
				if (sx[i + 1] - sx[i] < 1e-5f || ty[k + 1] - ty[k] < 1e-5f) {
					continue;
				}
				float ms = i == 0 ? es : i == 2 ? -es : 0, mt = k == 0 ? et : k == 2 ? -et : 0;
				if (ms != 0 && mt != 0 && !same(level, pos.relative(i == 0 ? s0 : s).relative(k == 0 ? t0 : t), state, face, kind, false)) {
					ms = mt = 0; // Innenecke: der Eckpunkt des Rahmens bleibt
				}
				piece(q, out, sx[i], sx[i + 1], ty[k], ty[k + 1], ms, mt);
			}
		}
	}

	private static float mix(float a, float b, float c, float d, float s, float t) {
		return (a * (1 - t) + b * t) * (1 - s) + (d * (1 - t) + c * t) * s;
	}

	private static void piece(QuadView q, QuadEmitter out, float s0, float s1, float t0, float t1, float ms, float mt) {
		out.copyFrom(q);
		for (int i = 0; i < 4; i++) {
			float s = i < 2 ? s0 : s1, t = i == 0 || i == 3 ? t0 : t1;
			out.pos(i, mix(q.x(0), q.x(1), q.x(2), q.x(3), s, t), mix(q.y(0), q.y(1), q.y(2), q.y(3), s, t), mix(q.z(0), q.z(1), q.z(2), q.z(3), s, t));
			out.uv(i, mix(q.u(0), q.u(1), q.u(2), q.u(3), s + ms, t + mt), mix(q.v(0), q.v(1), q.v(2), q.v(3), s + ms, t + mt));
		}
		out.emit();
	}

	// ---------- Gras ----------

	private static void grass(Quads quads, boolean noTop, QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state) {
		float[] top = new float[8];
		int[] tint = {-2};
		quads.each(q -> {
			if (q.lightFace() == Direction.UP) {
				for (int i = 0; i < 4; i++) {
					top[i * 2] = q.u(i);
					top[i * 2 + 1] = q.v(i);
				}
				tint[0] = q.tintIndex();
			}
		});
		boolean snow = state.hasProperty(BlockStateProperties.SNOWY) && state.getValue(BlockStateProperties.SNOWY);
		TextureAtlasSprite white = snow ? Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.SNOW_BLOCK.defaultBlockState()).sprite() : null;
		int[] done = {0};
		quads.each(q -> {
			Direction f = q.lightFace();
			if (noTop && q.cullFace() == Direction.UP) {
				return;
			}
			if (f.getAxis() == Direction.Axis.Y || q.cullFace() == null || tint[0] == -2 && !snow || !reaches(level, pos, state, f)) {
				out.copyFrom(q).emit();
				return;
			}
			if ((done[0] & 1 << f.ordinal()) != 0) {
				return; // der farbige Streifen darueber ist nicht mehr noetig
			}
			done[0] |= 1 << f.ordinal();
			out.copyFrom(q);
			for (int i = 0; i < 4; i++) {
				if (snow) {
					out.uv(i, i < 2 ? white.getU0() : white.getU1(), i == 0 || i == 3 ? white.getV0() : white.getV1());
				} else {
					out.uv(i, top[i * 2], top[i * 2 + 1]);
				}
			}
			out.tintIndex(snow ? -1 : tint[0]);
			out.emit();
		});
	}

	/** Immer, oder nur wenn es unten am Nachbarn weitergeht. */
	private static boolean reaches(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction f) {
		return Settings.CT_GRASS.get() == 2 || level.getBlockState(pos.relative(f).below()).getBlock() == state.getBlock();
	}
}
