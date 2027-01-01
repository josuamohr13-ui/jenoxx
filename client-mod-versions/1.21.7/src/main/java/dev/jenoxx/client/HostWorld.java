package dev.jenoxx.client;

import com.mojang.authlib.GameProfile;
import dev.jenoxx.client.mixin.PlayerListAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;

import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Welt-Hosting: oeffnet die Einzelspieler-Welt fuer andere (statt "Open to LAN"), mit Plaetzen, Port, Public / nur Einladung
 * und automatischem Port-Oeffnen per UPnP. Jeder normale Minecraft-Client (auch Lunar, NoRisk ...) kann ueber die IP beitreten.
 */
public final class HostWorld {
	private static boolean active;
	private static boolean publicMode = true;
	private static int port;
	private static int slots = 8;
	private static volatile String externalIp;
	private static volatile String upnpStatus = "";
	private static boolean upnpOpen;
	private static final Set<String> INVITED = new TreeSet<>();
	private static long lastRelayRequest;
	/** Hosting beendet: die Welt bleibt offen (Minecraft kann das nicht zuruecknehmen), aber niemand kommt mehr rein. */
	private static boolean closed;

	private HostWorld() {}

	public static boolean active() { return active; }
	public static boolean publicMode() { return publicMode; }
	public static int port() { return port; }
	public static int slots() { return slots; }
	public static String upnpStatus() { return upnpStatus; }

	public static void setPublic(boolean p) { publicMode = p; }

	public static void setSlots(int s) {
		slots = Math.max(2, Math.min(15, s));
		IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
		if (active && server != null) {
			((PlayerListAccessor) server.getPlayerList()).jenoxx$setMaxPlayers(slots);
		}
	}

	/**
	 * Adresse fuer Freunde: offene Router-Freigabe (UPnP) -> oeffentliche IP; sonst JenoXx-Relay (relay:code);
	 * sonst oeffentliche bzw. LAN-IP.
	 */
	public static String address() {
		String relay = RelayTunnel.hostAddress();
		if (!upnpOpen && relay != null) {
			return relay;
		}
		return (externalIp != null ? externalIp : lanIp()) + ":" + port;
	}

	public static String lanAddress() {
		return lanIp() + ":" + port;
	}

	public static String externalIp() {
		return externalIp;
	}

	private static String lanIp() {
		return Upnp.localIp();
	}

	public static boolean start(GameType mode, boolean cheats, int wantedPort, int wantedSlots, boolean isPublic) {
		Minecraft mc = Minecraft.getInstance();
		IntegratedServer server = mc.getSingleplayerServer();
		if (server == null) {
			return false;
		}
		if (!server.isPublished() && !server.publishServer(mode, cheats, wantedPort)) {
			return false;
		}
		active = true;
		closed = false;
		port = server.getPort();
		publicMode = isPublic;
		setSlots(wantedSlots);
		externalIp = null;
		upnpStatus = "";
		Thread t = new Thread(() -> {
			if (Settings.HO_UPNP.bool()) {
				upnpStatus = "Opening the port on your router...";
				try {
					externalIp = Upnp.open(port);
					upnpOpen = true;
					upnpStatus = "Port opened automatically - friends anywhere can join.";
				} catch (Exception e) {
					upnpStatus = "Could not open the port automatically (" + e.getMessage()
							+ "). Others in your home network can join; for the internet open port " + port + " in your router.";
				}
			}
			if (externalIp == null) {
				externalIp = publicIpOnline();
			}
			if (!upnpOpen && Settings.HO_RELAY.bool()) {
				requestRelay();
				upnpStatus = "JenoXx friends join via the JenoXx relay (no open port needed)."
						+ " Others need port " + port + " forwarded in your router.";
			}
		}, "JenoXx-Host");
		t.setDaemon(true);
		t.start();
		return true;
	}

	private static String publicIpOnline() {
		try {
			var client = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(5)).build();
			var r = client.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://api.ipify.org")).build(),
					java.net.http.HttpResponse.BodyHandlers.ofString());
			String ip = r.body().trim();
			return ip.matches("[0-9a-fA-F:.]{3,45}") ? ip : null;
		} catch (Exception e) {
			return null;
		}
	}

	/** Relay-Code beim Freunde-Server anfordern (der Host muss dort angemeldet sein). */
	private static void requestRelay() {
		lastRelayRequest = System.currentTimeMillis();
		if (FriendClient.connected() && FriendClient.serverBase() != null) {
			FriendClient.requestRelay();
		}
	}

	/** Antwort des Freunde-Servers: Tunnel fuer diese Welt starten. */
	public static void onRelayCode(String code) {
		if (active && !upnpOpen && Settings.HO_RELAY.bool()) {
			RelayTunnel.startHost(code, port);
		}
	}

	public static void tick(Minecraft mc) {
		if (active && !upnpOpen && Settings.HO_RELAY.bool() && !RelayTunnel.hostActive() && externalIp != null
				&& System.currentTimeMillis() - lastRelayRequest > 15_000) {
			requestRelay(); // z. B. nach einem Neuverbinden zum Freunde-Server
		}
		if (active && mc.getSingleplayerServer() == null) {
			active = false;
			closed = false;
			INVITED.clear();
			RelayTunnel.stopHost();
			if (upnpOpen) {
				upnpOpen = false;
				int p = port;
				new Thread(() -> Upnp.close(p), "JenoXx-Host-Close").start();
			}
		}
	}

	/** Hosting beenden: Gaeste werden getrennt, niemand kann mehr beitreten, Router-Freigabe und Relay werden geschlossen. */
	public static void stop() {
		Minecraft mc = Minecraft.getInstance();
		IntegratedServer server = mc.getSingleplayerServer();
		active = false;
		closed = true;
		INVITED.clear();
		RelayTunnel.stopHost();
		upnpStatus = "";
		if (upnpOpen) {
			upnpOpen = false;
			int p = port;
			new Thread(() -> Upnp.close(p), "JenoXx-Host-Close").start();
		}
		if (server != null && mc.getUser() != null) {
			java.util.UUID me = mc.getUser().getProfileId();
			server.execute(() -> {
				for (var p : new java.util.ArrayList<>(server.getPlayerList().getPlayers())) {
					if (!p.getUUID().equals(me)) {
						p.connection.disconnect(Component.literal("The host stopped hosting this world."));
					}
				}
			});
		}
	}

	public static void invite(String name) {
		INVITED.add(name.toLowerCase(Locale.ROOT));
		FriendClient.inviteToWorld(name);
	}

	public static boolean invited(String name) {
		return INVITED.contains(name.toLowerCase(Locale.ROOT));
	}

	/** PlayerList.canPlayerLogin: nur Eingeladene bei "Invite only". null = erlaubt. */
	public static Component checkLogin(GameProfile profile, int playerCount) {
		if (!active) {
			return closed ? Component.literal("The host stopped hosting this world.") : null;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.getUser() != null && profile.getName().equalsIgnoreCase(mc.getUser().getName())) {
			return null;
		}
		if (!publicMode && !invited(profile.getName())) {
			return Component.literal("This world is invite only. Ask the host for an invite in the JenoXx friends menu.");
		}
		return null;
	}

	/** Welt eines Freundes betreten (verlaesst die aktuelle Welt). */
	public static void join(String rawAddress) {
		Minecraft mc = Minecraft.getInstance();
		if (RelayTunnel.isRelay(rawAddress)) {
			// Relay-Pruefung im Hintergrund (Netzwerk), damit das Spiel nicht kurz einfriert.
			Thread t = new Thread(() -> {
				try {
					connectTo(mc, RelayTunnel.joinLocal(rawAddress));
				} catch (Exception e) {
					mc.execute(() -> {
						if (mc.player != null) {
							mc.player.displayClientMessage(Component.literal("\u00a7cThis world is not reachable right now - "
									+ "your friend may have stopped hosting."), false);
						} else {
							FriendToasts.show("Not reachable", "Your friend may have stopped hosting.", "", Ui.RED);
						}
					});
				}
			}, "JenoXx-Join");
			t.setDaemon(true);
			t.start();
			return;
		}
		connectTo(mc, rawAddress);
	}

	/** Die jetzige Welt (wird gespeichert) oder den Server verlassen. */
	static void leave(Minecraft mc) {
		if (mc.level != null) {
			boolean local = mc.isLocalServer();
			mc.level.disconnect(net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE);
			if (local) {
				mc.disconnectWithSavingScreen();
			} else {
				mc.disconnectWithProgressScreen();
			}
		}
	}

	/** Auf den Server eines Freundes: steht er schon in der eigenen Liste, gelten deren Einstellungen (z. B. Ressourcenpaket). */
	static void joinServer(String address) {
		Minecraft mc = Minecraft.getInstance();
		net.minecraft.client.multiplayer.ServerList list = new net.minecraft.client.multiplayer.ServerList(mc);
		list.load();
		ServerData known = list.get(address);
		connectTo(mc, address, known != null ? known : new ServerData(address, address, ServerData.Type.OTHER));
	}

	private static void connectTo(Minecraft mc, String address) {
		connectTo(mc, address, new ServerData("Friend world", address, ServerData.Type.OTHER));
	}

	private static void connectTo(Minecraft mc, String address, ServerData data) {
		mc.execute(() -> {
			leave(mc);
			ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address), data, false, null);
		});
	}

	public static boolean handleCommand(String cmd) {
		if (cmd.startsWith("/jenoxx-join ")) {
			join(cmd.substring("/jenoxx-join ".length()).trim());
			return true;
		}
		return false;
	}
}
