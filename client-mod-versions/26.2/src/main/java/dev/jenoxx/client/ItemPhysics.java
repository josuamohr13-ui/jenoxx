package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.state.ItemClusterRenderState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Item Physics: ersetzt beim Zeichnen eines Item-Entitys das Auf-und-ab-Schweben und die
 * Drehung. Flache Items liegen am Boden flach, Bloecke sitzen auf dem Boden, in der Luft taumeln sie.
 */
public final class ItemPhysics {
	/** Der gerade gezeichnete Item-Entity (der Renderer laeuft nur auf dem Render-Thread). */
	public static ItemEntityRenderState current;

	private ItemPhysics() {}

	/** Ab 1.21.5 kennt der Render-Zustand nur noch die Modell-Ausdehnung (mit Boden-Transform), keine Transform-Werte. */
	private static AABB box(ItemEntityRenderState st) {
		AABB.Builder b = new AABB.Builder();
		st.item.visitExtents(b::include);
		return b.build();
	}

	/** Blockartige Modelle (seitliches GUI-Licht) - entspricht isGui3d() bis 1.21.4. */
	private static boolean gui3d(ItemEntityRenderState st) {
		return st.item.usesBlockLight();
	}

	private static boolean active() {
		return current != null && Settings.ITEM_PHYSICS.enabled;
	}

	private static boolean lying(ItemEntityRenderState st) {
		ItemPhysicsExt ext = (ItemPhysicsExt) st;
		boolean rest = ext.jenoxx$onGround() || (Settings.IP_WATER.bool() && ext.jenoxx$inWater());
		return rest && !gui3d(st) && Settings.IP_FLAT.bool();
	}

	private static boolean sittingBlock(ItemEntityRenderState st) {
		ItemPhysicsExt ext = (ItemPhysicsExt) st;
		return ext.jenoxx$onGround() && gui3d(st) && Settings.IP_BLOCKS.bool();
	}

	private static boolean tumbling(ItemEntityRenderState st) {
		ItemPhysicsExt ext = (ItemPhysicsExt) st;
		boolean rest = ext.jenoxx$onGround() || (Settings.IP_WATER.bool() && ext.jenoxx$inWater());
		return !rest && Settings.IP_TUMBLE.bool();
	}

	/** Item Model: Groesse des gerade gezeichneten Items auf dem Boden (1 = normal). */
	private static float scaleNow() {
		return current == null ? 1f : ((ItemPhysicsExt) current).jenoxx$scale();
	}

	/** Ersatz fuer das "translate" des Renderers (Hoehe ueber dem Boden). */
	public static void translate(PoseStack pose, float x, float y, float z) {
		translateRaw(pose, x, y, z);
		float k = scaleNow();
		if (k != 1f && !(active() && lying(current))) {
			// groesser gezeichnet: so weit anheben, dass es nicht im Boden steckt
			pose.translate(0f, (k - 1f) * 0.125f, 0f);
		}
	}

	private static void translateRaw(PoseStack pose, float x, float y, float z) {
		if (!active()) {
			pose.translate(x, y, z);
			return;
		}
		ItemEntityRenderState st = current;
		Hooks.itemPhysics = true;
		AABB box = box(st);
		float scaleY = (float) box.getYsize();
		if (lying(st)) {
			float scaleZ = (float) box.getXsize();
			int layers = ItemClusterRenderState.getRenderedAmount(st.count);
			float lift = 0.02f + (layers - 1) * 0.5f * 0.09375f * scaleZ;
			if (((ItemPhysicsExt) st).jenoxx$inWater() && !((ItemPhysicsExt) st).jenoxx$onGround()) {
				lift += Mth.sin(st.ageInTicks / 10f + st.bobOffset) * 0.015f + 0.02f;
			}
			pose.translate(0f, lift, 0f);
		} else if (sittingBlock(st)) {
			float down = (float) -box.minY;
			pose.translate(0f, Mth.clamp(down, -0.3f, 0.3f), 0f);
		} else if (tumbling(st)) {
			pose.translate(0f, 0.25f * scaleY + 0.03f, 0f);
		} else {
			pose.translate(x, y, z);
		}
	}

	/** Ersatz fuer die Drehung des Renderers. */
	public static void rotate(PoseStack pose, org.joml.Quaternionfc vanillaSpin) {
		rotateRaw(pose, vanillaSpin);
		float k = scaleNow();
		if (k != 1f) {
			pose.scale(k, k, k);
		}
	}

	private static void rotateRaw(PoseStack pose, org.joml.Quaternionfc vanillaSpin) {
		if (!active()) {
			pose.mulPose(vanillaSpin);
			return;
		}
		ItemEntityRenderState st = current;
		float angle = Settings.IP_RANDOM.bool() ? st.bobOffset : 0f;
		if (lying(st)) {
			pose.mulPose(Axis.YP.rotation(angle));
			pose.mulPose(Axis.XP.rotationDegrees(-90f));
			// das Modell wird vom Item-Transform leicht versetzt - das gleichen wir hier aus
			Vector3f t = box(st).getCenter().toVector3f();
			pose.translate(-t.x, -t.y, -t.z);
		} else if (sittingBlock(st)) {
			pose.mulPose(Axis.YP.rotation(angle));
		} else if (tumbling(st)) {
			float speed = Settings.IP_TUMBLE_SPEED.get() / 100f;
			float t = st.ageInTicks * speed;
			pose.mulPose(Axis.YP.rotation(angle + t * 0.35f));
			pose.mulPose(Axis.XP.rotationDegrees(t * 17f));
			pose.mulPose(Axis.ZP.rotationDegrees(t * 11f));
		} else {
			pose.mulPose(vanillaSpin);
		}
	}
}
