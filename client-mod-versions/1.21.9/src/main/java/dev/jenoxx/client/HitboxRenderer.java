package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Hitbox: zeichnet die Hitboxen von Entitys - frei einstellbar. */
public final class HitboxRenderer {
	private static final float[] HOSTILE = {1f, 0.25f, 0.25f};
	private static final float[] PASSIVE = {0.3f, 1f, 0.4f};
	private static final float[] ITEM = {1f, 0.9f, 0.3f};
	private static final float[] PROJECTILE = {1f, 0.6f, 0.15f};
	private static final float[] OTHER = {0.75f, 0.75f, 0.8f};
	private static final float[] TARGET = {1f, 1f, 1f};

	private HitboxRenderer() {}

	/** 0 Spieler, 1 feindlich, 2 friedlich, 3 Items, 4 Geschosse, 5 Rest. */
	private static int category(Entity e) {
		if (e instanceof Player) {
			return 0;
		}
		if (e instanceof Enemy) {
			return 1;
		}
		if (e instanceof ItemEntity || e instanceof ExperienceOrb) {
			return 3;
		}
		if (e instanceof Projectile) {
			return 4;
		}
		if (e instanceof LivingEntity && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand)) {
			return 2;
		}
		return 5;
	}

	private static boolean wanted(int cat) {
		return switch (cat) {
			case 0 -> Settings.HB_PLAYERS.bool();
			case 1 -> Settings.HB_HOSTILE.bool();
			case 2 -> Settings.HB_PASSIVE.bool();
			case 3 -> Settings.HB_ITEMS.bool();
			case 4 -> Settings.HB_PROJECTILES.bool();
			default -> Settings.HB_OTHER.bool();
		};
	}

	private static float[] baseColor(int cat) {
		if (Settings.HB_COLOR_MODE.get() == 1) {
			int c = Settings.HB_COLOR.argb();
			return new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
		}
		return switch (cat) {
			case 0 -> rgb(Settings.HB_PLAYER_COLOR.argb());
			case 1 -> HOSTILE;
			case 2 -> PASSIVE;
			case 3 -> ITEM;
			case 4 -> PROJECTILE;
			default -> OTHER;
		};
	}

	private static float[] rgb(int c) {
		return new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
	}

	/** Team-Farbe des Spielers (Hitbox-Teams) oder null. */
	private static float[] teamColor(Entity e) {
		if (!(e instanceof Player) || !Settings.HB_TEAMS_ON.bool()) {
			return null;
		}
		int c = HitboxTeams.colorOf(e.getName().getString());
		return c < 0 ? null : rgb(c);
	}

	public static void render(WorldCtx ctx) {
		if (!Settings.HITBOX.enabled) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		PoseStack pose = ctx.matrixStack();
		MultiBufferSource src = ctx.consumers();
		if (pose == null || src == null || mc.level == null || mc.player == null) {
			return;
		}
		Hooks.hitbox = true;
		Vec3 cam = ctx.camera().getPosition();
		float pt = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
		boolean first = mc.options.getCameraType().isFirstPerson();
		double range = Settings.HB_RANGE.get();
		double range2 = range <= 0 ? Double.MAX_VALUE : range * range;
		if (Settings.HB_HIDE_VANILLA.bool()
				&& mc.debugEntries.isCurrentlyEnabled(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES)) {
			mc.debugEntries.toggleStatus(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES);
		}
		int style = Settings.HB_STYLE.get();
		float alpha = Settings.HB_ALPHA.get() / 100f;
		float fill = Settings.HB_FILL_ALPHA.get() / 100f;

		pose.pushPose();
		pose.translate(-cam.x, -cam.y, -cam.z);
		boolean any = false;
		Vec3 look = Vec3.directionFromRotation(ctx.camera().getXRot(), ctx.camera().getYRot());
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e == mc.player && (first || !Settings.HB_SELF.bool())) {
				continue;
			}
			if (e.isInvisible()) {
				continue; // unsichtbar bleibt unsichtbar
			}
			int cat = category(e);
			if (!wanted(cat) || FarCull.hideHitbox(e) || FarCull.covered(e.getId())) {
				continue;
			}
			double dx = Mth.lerp(pt, e.xOld, e.getX());
			double dy = Mth.lerp(pt, e.yOld, e.getY());
			double dz = Mth.lerp(pt, e.zOld, e.getZ());
			double ox = dx - cam.x, oy = dy - cam.y, oz = dz - cam.z, far = ox * ox + oy * oy + oz * oz;
			if (far > range2 || far > 256 && !e.shouldRenderAtSqrDistance(far)) {
				continue; // zu weit weg - auch Minecraft selbst zeichnet das Wesen dort nicht mehr
			}
			if (far > 64 && ox * look.x + oy * look.y + oz * look.z < 0.1 * Math.sqrt(far) - e.getBbWidth() - e.getBbHeight()) {
				continue; // hinter der Kamera
			}
			AABB box = e.getBoundingBox().move(dx - e.getX(), dy - e.getY(), dz - e.getZ());
			float[] c = baseColor(cat);
			float[] team = teamColor(e);
			if (team != null) {
				c = team;
			}
			if (Settings.HB_TARGET.bool() && e == mc.crosshairPickEntity) {
				int tc = Settings.HB_TARGET_COLOR.argb();
				c = new float[]{((tc >> 16) & 255) / 255f, ((tc >> 8) & 255) / 255f, (tc & 255) / 255f};
			}
			if (style != 0) {
				DebugRenderer.renderFilledBox(pose, src, box, c[0], c[1], c[2], fill);
			}
			// erst nach der Flaeche holen: die Flaeche beendet den Linien-Puffer (sonst Absturz ab dem 2. Wesen)
			VertexConsumer lines = src.getBuffer(RenderType.lines());
			if (style != 1) {
				LineBox.draw(pose.last(), lines, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, LineBox.argb(c[0], c[1], c[2], alpha));
			}
			if (Settings.HB_EYE.bool() && e instanceof LivingEntity) {
				double eye = box.minY + e.getEyeHeight();
				LineBox.draw(pose.last(), lines, box.minX, eye - 0.01, box.minZ, box.maxX, eye + 0.01, box.maxZ, LineBox.argb(1f, 0.1f, 0.1f, alpha));
			}
			if (Settings.HB_LOOK.bool() && e instanceof LivingEntity) {
				Vec3 view = e.getViewVector(pt);
				double eye = box.minY + e.getEyeHeight();
				double cx = (box.minX + box.maxX) / 2;
				double cz = (box.minZ + box.maxZ) / 2;
				LightOverlay.line(pose, lines, cx, eye, cz, cx + view.x * 2, eye + view.y * 2, cz + view.z * 2,
						new float[]{0.3f, 0.4f, 1f}, alpha);
			}
			any = true;
		}
		pose.popPose();
		if (any && src instanceof MultiBufferSource.BufferSource buffer) {
			buffer.endBatch(RenderType.lines());
			buffer.endBatch(RenderType.debugFilledBox());
		}
	}
}
