package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Spieler ausserhalb der Sichtweite fuer die Locator Bar. Seit Minecraft 1.21.6 sagt der Server, wo sie sind. */
final class FarPlayers {
	private FarPlayers() {}

	static void add(Minecraft mc, List<LocatorBar.Target> out, int range) {
		if (mc.player == null || mc.player.connection == null) {
			return;
		}
		Set<UUID> seen = new HashSet<>();
		seen.add(mc.player.getUUID());
		for (LocatorBar.Target t : out) {
			seen.add(t.face());
		}
		for (var p : mc.level.players()) {
			seen.add(p.getUUID()); // in Sichtweite, aber unsichtbar oder zu weit weg: bleibt weg
		}
		mc.player.connection.getWaypointManager().forEachWaypoint(mc.player, w -> {
			UUID id = w.id().left().orElse(null); // nur Spieler, keine Wegpunkte
			if (id == null || !seen.add(id)) {
				return;
			}
			var info = mc.player.connection.getPlayerInfo(id);
			if (info == null) {
				return;
			}
			double d = Math.sqrt(w.distanceSquared(mc.player));
			float angle = (float) Mth.wrapDegrees(w.yawAngleToCamera(mc.level, mc.gameRenderer.getMainCamera(), e -> 1f));
			out.add(new LocatorBar.Target(angle, Double.isFinite(d) ? d : 1_000_000, 0, id, NameIcon.profileName(info)));
		});
	}
}
