package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;

/** Item Model: Position, Groesse und Drehung des Items in der Hand (erste Person). */
public final class ItemModel {
	private ItemModel() {}

	/** Direkt bevor das Item gezeichnet wird (Pose steht schon an der Item-Position). */
	public static void apply(AbstractClientPlayer player, InteractionHand hand, PoseStack pose) {
		Hooks.itemModel = true;
		lowShield(player, hand, pose);
		if (!Settings.ITEM_MODEL.enabled) {
			return;
		}
		boolean main = hand == InteractionHand.MAIN_HAND;
		if (!main && !Settings.IM_OFFHAND.bool()) {
			return;
		}
		if (!appliesTo(player.getItemInHand(hand).getItem())) {
			return;
		}
		boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == main;
		float side = right ? 1f : -1f;
		pose.translate(side * Settings.IM_X.get() / 100f, Settings.IM_Y.get() / 100f, -Settings.IM_Z.get() / 100f);
		if (Settings.IM_RY.get() != 0) {
			pose.mulPose(Axis.YP.rotationDegrees(side * Settings.IM_RY.get()));
		}
		if (Settings.IM_RX.get() != 0) {
			pose.mulPose(Axis.XP.rotationDegrees(Settings.IM_RX.get()));
		}
		if (Settings.IM_RZ.get() != 0) {
			pose.mulPose(Axis.ZP.rotationDegrees(side * Settings.IM_RZ.get()));
		}
		float s = Settings.IM_SCALE.get() / 100f;
		if (s != 1f) {
			pose.scale(s, s, s);
		}
	}

	/** Low Shield: Schild in der ersten Person kleiner, tiefer und zur Seite. */
	private static void lowShield(AbstractClientPlayer player, InteractionHand hand, PoseStack pose) {
		if (!player.getItemInHand(hand).is(net.minecraft.world.item.Items.SHIELD)) {
			return;
		}
		Hooks.shield = true;
		int only = Settings.SHIELD_HAND.get();
		if (!Settings.LOW_SHIELD.enabled || only == 1 && hand == InteractionHand.MAIN_HAND || only == 2 && hand == InteractionHand.OFF_HAND
				|| Settings.SHIELD_BLOCK.bool() && player.isUsingItem() && player.getUsedItemHand() == hand) {
			return;
		}
		boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
		float side = right ? 1f : -1f;
		pose.translate(side * Settings.SHIELD_SIDE.get() / 100f, -Settings.SHIELD_LOWER.get() / 100f, 0f);
		float s = Settings.SHIELD_SIZE.get() / 100f;
		if (s != 1f) {
			pose.scale(s, s, s);
		}
	}

	// ---------- Nur fuer bestimmte Items ----------

	/** Item-ID wie "minecraft:diamond_sword" (gleich in allen Minecraft-Versionen). */
	public static String idOf(net.minecraft.world.item.Item item) {
		return String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item));
	}

	private static java.util.Set<String> listed() {
		java.util.Set<String> out = new java.util.LinkedHashSet<>();
		for (String s : Settings.IM_ITEMS.getText().split(",")) {
			s = s.trim().toLowerCase(java.util.Locale.ROOT);
			if (!s.isEmpty()) {
				out.add(s.contains(":") ? s : "minecraft:" + s);
			}
		}
		return out;
	}

	/** Gilt Item Model fuer dieses Item? (Alle / nur die Liste / alle ausser der Liste) */
	public static boolean appliesTo(net.minecraft.world.item.Item item) {
		int mode = Settings.IM_FILTER.get();
		if (mode == 0) {
			return true;
		}
		boolean in = listed().contains(idOf(item));
		return mode == 1 ? in : !in;
	}

	/** Knopf: Item in der Hand zur Liste hinzufuegen bzw. entfernen. */
	public static void toggleHeld() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.player == null || mc.player.getMainHandItem().isEmpty()) {
			return;
		}
		String id = idOf(mc.player.getMainHandItem().getItem());
		java.util.Set<String> set = listed();
		String msg;
		if (set.remove(id)) {
			msg = "Item Model: removed " + id;
		} else {
			set.add(id);
			msg = "Item Model: added " + id;
		}
		Settings.IM_ITEMS.setText(String.join(", ", set));
		Settings.save();
		mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(msg), true);
	}

	// ---------- Groesse von Items auf dem Boden ----------

	private static String groundText;
	private static java.util.Map<String, Integer> groundMap = new java.util.HashMap<>();

	private static java.util.Map<String, Integer> groundSizes() {
		String text = Settings.IM_GROUND_ITEMS.getText();
		if (!text.equals(groundText)) {
			java.util.Map<String, Integer> m = new java.util.LinkedHashMap<>();
			for (String part : text.split(",")) {
				String[] kv = part.split("=");
				String id = kv[0].trim().toLowerCase(java.util.Locale.ROOT);
				if (id.isEmpty()) {
					continue;
				}
				int pct = Settings.IM_GROUND_SIZE.get();
				if (kv.length > 1) {
					try {
						pct = Integer.parseInt(kv[1].trim().replace("%", ""));
					} catch (NumberFormatException ignored) {
						// keine Zahl: Standardgroesse
					}
				}
				m.put(id.contains(":") ? id : "minecraft:" + id, Math.max(10, Math.min(1000, pct)));
			}
			groundMap = m;
			groundText = text;
		}
		return groundMap;
	}

	/** Groesse eines Items auf dem Boden (1 = normal). */
	public static float groundScale(net.minecraft.world.item.ItemStack stack) {
		if (!Settings.ITEM_MODEL.enabled || !Settings.IM_GROUND.bool() || stack.isEmpty()) {
			return 1f;
		}
		Integer pct = groundSizes().get(idOf(stack.getItem()));
		return (pct != null ? pct : Settings.IM_GROUND_ALL.get()) / 100f;
	}

	/** Knopf: Item in der Hand mit der eingestellten Groesse zur Boden-Liste hinzufuegen bzw. entfernen. */
	public static void toggleGround() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.player == null || mc.player.getMainHandItem().isEmpty()) {
			return;
		}
		String id = idOf(mc.player.getMainHandItem().getItem());
		java.util.Map<String, Integer> m = new java.util.LinkedHashMap<>(groundSizes());
		String msg;
		if (m.remove(id) != null) {
			msg = "Item Model: " + id + " normal size on the ground";
		} else {
			m.put(id, Settings.IM_GROUND_SIZE.get());
			msg = "Item Model: " + id + " " + Settings.IM_GROUND_SIZE.get() + "% on the ground";
		}
		StringBuilder sb = new StringBuilder();
		for (var e : m.entrySet()) {
			if (sb.length() > 0) {
				sb.append(", ");
			}
			String k = e.getKey().startsWith("minecraft:") ? e.getKey().substring(10) : e.getKey();
			sb.append(k).append(" = ").append(e.getValue());
		}
		Settings.IM_GROUND_ITEMS.setText(sb.toString());
		Settings.save();
		mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(msg), true);
	}

	public static float equip(float progress) {
		return Settings.ITEM_MODEL.enabled && Settings.IM_NO_EQUIP.bool() ? 0f : progress;
	}
}
