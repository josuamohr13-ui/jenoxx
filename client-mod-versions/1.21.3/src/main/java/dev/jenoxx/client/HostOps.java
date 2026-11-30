package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

import java.util.ArrayList;
import java.util.List;

/** Gehostete Welt: wer OP-Rechte (Befehle) hat - auch waehrend die Welt laeuft. */
public final class HostOps {
	public record Entry(String name, boolean op, boolean host) {}

	private HostOps() {}

	/** Alle Spieler in deiner Welt (du zuerst). Leer, wenn du keine Einzelspieler-Welt offen hast. */
	public static List<Entry> list() {
		List<Entry> out = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		IntegratedServer s = mc.getSingleplayerServer();
		if (s == null || mc.player == null) {
			return out;
		}
		PlayerList pl = s.getPlayerList();
		for (ServerPlayer p : new ArrayList<>(pl.getPlayers())) {
			boolean host = p.getUUID().equals(mc.player.getUUID());
			Entry e = new Entry(p.getName().getString(), isOp(pl, p), host);
			if (host) {
				out.add(0, e);
			} else {
				out.add(e);
			}
		}
		return out;
	}

	/** OP an/aus (laeuft auf dem Server-Thread; der Spieler bekommt seine neuen Rechte sofort). */
	public static void set(String name, boolean op) {
		IntegratedServer s = Minecraft.getInstance().getSingleplayerServer();
		if (s == null) {
			return;
		}
		s.execute(() -> {
			PlayerList pl = s.getPlayerList();
			ServerPlayer p = pl.getPlayerByName(name);
			if (p == null) {
				return;
			}
			if (op) {
				op(pl, p);
			} else {
				deop(pl, p);
			}
		});
	}

	private static boolean isOp(PlayerList pl, ServerPlayer p) {
		return pl.isOp(p.getGameProfile());
	}

	private static void op(PlayerList pl, ServerPlayer p) {
		pl.op(p.getGameProfile());
	}

	private static void deop(PlayerList pl, ServerPlayer p) {
		pl.deop(p.getGameProfile());
	}
}
