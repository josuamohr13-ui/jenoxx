package dev.jenoxx.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import dev.jenoxx.client.mixin.MinecraftAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler;
import com.mojang.authlib.yggdrasil.FriendsService;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Constructor;
import java.net.Proxy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Konto im Spiel wechseln. Die Konten liegen nur im JenoXx-Launcher: der Mod fragt ihn ueber eine Adresse auf
 * diesem PC (bridge.json im Launcher-Ordner, mit geheimem Schluessel) nach der Liste und nach der Anmeldung fuer das
 * gewaehlte Konto. Laeuft der Launcher nicht, wird er kurz ohne Fenster gestartet. Passwoerter sieht der Mod nie.
 */
public final class AccountSwitch {
	public record Account(String name, String uuid, boolean active) {}

	private static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(Duration.ofSeconds(2)).build();

	/** Server, auf den nach dem Wechsel wieder verbunden wird. */
	private static ServerData rejoin;
	private static boolean leaving;
	private static int wait;

	private AccountSwitch() {}

	/** Wurde das Spiel vom JenoXx-Launcher gestartet? Sonst gibt es keine Konten zum Wechseln. */
	public static boolean available() {
		return CloudSync.home() != null;
	}

	private static String base() {
		try {
			Path f = CloudSync.home().resolve("bridge.json");
			String url = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject().get("url").getAsString();
			return url.startsWith("http://127.0.0.1:") ? url : null; // nie an einen anderen Rechner
		} catch (Exception e) {
			return null;
		}
	}

	private static JsonObject ask(String base, String path, String body, int seconds) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(seconds));
		if (body != null) {
			b.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
		}
		HttpResponse<String> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
		JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
		if (r.statusCode() != 200) {
			throw new IllegalStateException(o.has("error") ? o.get("error").getAsString() : "HTTP " + r.statusCode());
		}
		return o;
	}

	/** Adresse des laufenden Launchers; startet ihn sonst ohne Fenster und wartet kurz. */
	private static String connect() throws Exception {
		String base = base();
		if (base != null) {
			try {
				ask(base, "accounts", null, 3);
				return base;
			} catch (java.io.IOException e) {
				// alte Datei, der Launcher ist zu
			}
		}
		Path exe = CloudSync.launcher();
		if (!Files.exists(exe)) {
			throw new IllegalStateException("Open the JenoXx Client launcher, then try again.");
		}
		new ProcessBuilder(exe.toString(), "-bridge").directory(CloudSync.home().toFile())
				.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
		for (int i = 0; i < 40; i++) {
			Thread.sleep(250);
			String now = base();
			if (now != null && !now.equals(base)) {
				ask(now, "accounts", null, 3);
				return now;
			}
		}
		throw new IllegalStateException("The JenoXx Client launcher did not answer. Open it, then try again.");
	}

	public static CompletableFuture<List<Account>> list() {
		return async(() -> {
			JsonObject o = ask(connect(), "accounts", null, 5);
			List<Account> out = new ArrayList<>();
			for (var e : o.getAsJsonArray("accounts")) {
				JsonObject a = e.getAsJsonObject();
				out.add(new Account(a.get("name").getAsString(), a.get("uuid").getAsString(),
						a.has("active") && a.get("active").getAsBoolean()));
			}
			return out;
		});
	}

	/** Launcher-Fenster oeffnen (z. B. um ein Konto hinzuzufuegen). */
	public static void openLauncher() {
		try {
			Path exe = CloudSync.launcher();
			new ProcessBuilder(exe.toString()).directory(CloudSync.home().toFile())
					.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
		} catch (Exception e) {
			JenoXxClient.LOGGER.warn("Launcher konnte nicht geoeffnet werden", e);
		}
	}

	public static CompletableFuture<Void> switchTo(Account a) {
		return async(() -> {
			JsonObject body = new JsonObject();
			body.addProperty("uuid", a.uuid());
			JsonObject s = ask(connect(), "session", body.toString(), 40);
			String name = s.get("name").getAsString(), token = s.get("token").getAsString();
			UUID id = uuid(s.get("uuid").getAsString());
			User user = user(name, id, token);
			UserApiService api;
			try {
				api = new YggdrasilAuthenticationService(Proxy.NO_PROXY).createUserApiService(token);
			} catch (Exception e) {
				api = UserApiService.OFFLINE;
			}
			UserApiService service = api;
			FriendsService friends = new YggdrasilAuthenticationService(Proxy.NO_PROXY).createFriendsService(token);
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> apply(mc, user, service, friends));
			return null;
		});
	}

	private static UUID uuid(String s) {
		return s.contains("-") ? UUID.fromString(s) : UUID.fromString(s.replaceFirst(
				"(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
	}

	/** Bis 1.21.8 gehoert noch die Konto-Art dazu (sechster Wert). */
	private static User user(String name, UUID id, String token) throws Exception {
		Constructor<?> c = User.class.getConstructors()[0];
		Object[] args = new Object[c.getParameterCount()];
		args[0] = name;
		args[1] = id;
		args[2] = token;
		args[3] = Optional.empty();
		args[4] = Optional.empty();
		if (args.length > 5) {
			Object[] types = c.getParameterTypes()[5].getEnumConstants();
			args[5] = types[types.length - 1]; // Microsoft steht zuletzt
		}
		return (User) c.newInstance(args);
	}

	private static void apply(Minecraft mc, User user, UserApiService api, FriendsService friends) {
		MinecraftAccessor m = (MinecraftAccessor) mc;
		m.jenoxx$user(user);
		m.jenoxx$userApiService(api);
		m.jenoxx$profileKeyPairManager(ProfileKeyPairManager.create(api, user, mc.gameDirectory.toPath()));
		RemoteFriendListUpdateHandler updates = new RemoteFriendListUpdateHandler(friends, mc);
		m.jenoxx$friendUpdates().close();
		m.jenoxx$friendUpdates(updates);
		m.jenoxx$playerSocialManager(new PlayerSocialManager(mc, api, friends, updates));
		var sessions = mc.services().sessionService();
		m.jenoxx$profileFuture(CompletableFuture.supplyAsync(() -> sessions.fetchProfile(user.getProfileId(), true)));
		FriendClient.relogin();
		if (mc.level != null && mc.getConnection() != null) {
			// die Welt kennt noch das alte Konto: verlassen und (auf Servern) gleich neu verbinden
			rejoin = mc.hasSingleplayerServer() ? null : mc.getCurrentServer();
			leaving = true;
			wait = 0;
			mc.getConnection().getConnection().disconnect(Component.literal("Switching to " + user.getName() + "..."));
		}
	}

	/** Dieselbe Welt oder denselben Server noch einmal betreten, zum Beispiel nach einer neuen Mod. */
	public static void rejoin(Minecraft mc) {
		if (mc.level == null || mc.getConnection() == null || leaving) {
			return;
		}
		var own = mc.getSingleplayerServer();
		world = own == null ? "" : own.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
		rejoin = own == null ? mc.getCurrentServer() : null;
		leaving = true;
		wait = 0;
		mc.getConnection().getConnection().disconnect(Component.literal("Rejoining..."));
	}

	/** Jeden Tick: nach dem Verlassen wieder verbinden bzw. ins Hauptmenue. */
	public static void tick(Minecraft mc) {
		if (!leaving || mc.level != null || ++wait < 10 || !world.isEmpty() && mc.getSingleplayerServer() != null) {
			return;
		}
		leaving = false;
		Hotwire.build(mc);
		Screen title = new TitleScreen();
		if (rejoin != null) {
			ConnectScreen.startConnecting(title, mc, ServerAddress.parseString(rejoin.ip), rejoin, false, null);
			rejoin = null;
		} else if (!world.isEmpty()) {
			String w = world;
			world = "";
			mc.gui.setScreen(title);
			mc.createWorldOpenFlows().openWorld(w, () -> mc.gui.setScreen(title));
		} else {
			mc.gui.setScreen(title);
		}
	}

	private static String world = ""; // eigene Welt, in die es zurueck geht

	private interface Job<T> {
		T run() throws Exception;
	}

	private static <T> CompletableFuture<T> async(Job<T> job) {
		CompletableFuture<T> f = new CompletableFuture<>();
		Thread t = new Thread(() -> {
			try {
				f.complete(job.run());
			} catch (Throwable e) {
				f.completeExceptionally(e);
			}
		}, "JenoXx-Accounts");
		t.setDaemon(true);
		t.start();
		return f;
	}
}
