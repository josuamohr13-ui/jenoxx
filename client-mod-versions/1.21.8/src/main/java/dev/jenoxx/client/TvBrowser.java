package dev.jenoxx.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Der Browser hinter "Watch Together": der auf dem PC schon vorhandene Browser (siehe {@link TvBrowsers}) laeuft unsichtbar mit einem
 * eigenen, leeren Profil. Bilder, Klicks und Tasten gehen ueber seine normale Entwickler-Schnittstelle auf diesem PC. Es wird nichts
 * heruntergeladen, Werbung und Sperren (auch der Jugendschutz von Windows) bleiben so, wie sie im Browser sind.
 */
final class TvBrowser implements WebSocket.Listener {
	interface Events {
		/** Fertiges JPEG (laeuft im Netzwerk-Faden). */
		void frame(byte[] jpeg);

		/** Anmelde-Fenster zu, abgestuerzt oder beendet. */
		void gone(String why);
	}

	private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-Tv");
		t.setDaemon(true);
		return t;
	});
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
	/** Alle Player der Seite merken (auch solche, die nicht im Dokument haengen); neue Fenster bleiben im selben Bild. Vollbild lehnt ein
	 *  unsichtbarer Browser ab ("not granted"): deshalb macht die Seite es hier selbst, innerhalb vom Bild. */
	private static final String HOOK = """
			(()=>{if(window.__jx)return;const m=window.__jx=new Set();const p=HTMLMediaElement.prototype.play;HTMLMediaElement.prototype.play=function(){m.add(this);return p.apply(this,arguments)};window.open=u=>{if(u)location.href=u;return null};document.addEventListener('click',e=>{const a=e.target&&e.target.closest&&e.target.closest('a[target]');if(a)a.removeAttribute('target')},true);
			let full=null;const E=Element.prototype,D=Document.prototype;const say=e=>{for(const n of['fullscreenchange','webkitfullscreenchange'])(e&&e.isConnected?e:document).dispatchEvent(new Event(n,{bubbles:true,composed:true}));window.dispatchEvent(new Event('resize'))};
			const css=()=>{if(!document.getElementById('jx-full')){const s=document.createElement('style');s.id='jx-full';s.textContent='[data-jx-full]{position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;margin:0!important;padding:0!important;border:0!important;transform:none!important;background:#000!important;z-index:2147483647!important;overflow:hidden!important}video[data-jx-full]{object-fit:contain!important}';document.documentElement.appendChild(s)}};
			const off=()=>{const e=full;if(!e)return Promise.resolve();full=null;window.__jxf=false;if(e.dataset&&'jxFull' in e.dataset){delete e.dataset.jxFull;if(e.__jxp){try{e.hidePopover()}catch(x){}e.removeAttribute('popover');e.__jxp=false}}say(e);return Promise.resolve()};
			const on=function(){if(full===this)return Promise.resolve();if(full)off();full=this;window.__jxf=true;if(this!==document.documentElement&&this!==document.body){css();this.dataset.jxFull='';if(!this.hasAttribute('popover')){try{this.setAttribute('popover','manual');this.showPopover();this.__jxp=true}catch(x){this.removeAttribute('popover')}}}say(this);return Promise.resolve()};
			for(const n of['requestFullscreen','webkitRequestFullscreen','webkitRequestFullScreen'])E[n]=on;HTMLVideoElement.prototype.webkitEnterFullscreen=HTMLVideoElement.prototype.webkitEnterFullScreen=on;for(const n of['exitFullscreen','webkitExitFullscreen','webkitCancelFullScreen'])D[n]=off;
			const get=(o,n,f)=>Object.defineProperty(o,n,{configurable:true,get:f});for(const n of['fullscreenElement','webkitFullscreenElement','webkitCurrentFullScreenElement'])get(D,n,()=>full&&full.isConnected?full:null);for(const n of['fullscreenEnabled','webkitFullscreenEnabled'])get(D,n,()=>true);for(const n of['fullscreen','webkitIsFullScreen'])get(D,n,()=>!!full);
			document.addEventListener('keydown',e=>{if(e.key==='Escape'&&full){e.preventDefault();e.stopImmediatePropagation();off()}},true)})()
			""";

	private final Events events;
	private final AtomicInteger ids = new AtomicInteger();
	private final Map<Integer, CompletableFuture<JsonObject>> waiting = new ConcurrentHashMap<>();
	private final StringBuilder part = new StringBuilder();
	private volatile Process process;
	private volatile WebSocket socket;
	private volatile boolean closed;
	private CompletableFuture<?> sending = CompletableFuture.completedFuture(null);
	private volatile int lastFrame;
	/** Bilder, die angekommen, aber noch nicht bestaetigt sind. */
	private final java.util.concurrent.atomic.AtomicInteger unseen = new java.util.concurrent.atomic.AtomicInteger();

	TvBrowser(Events events) {
		this.events = events;
	}

	private static Path home;
	/** Haelt den Ordner fest, solange das Spiel laeuft. */
	@SuppressWarnings("unused")
	private static java.nio.channels.FileLock hold;

	/** Ein Ordner fuer alle Profile und Minecraft-Versionen, damit man sich nur einmal anmelden muss. Er liegt beim Launcher und nicht in config/:
	 *  was dort liegt, wandert mit dem Cloud-Sync. Ein zweites Spiel zur selben Zeit bekommt einen eigenen. */
	private static synchronized Path dir() {
		if (home != null) {
			return home;
		}
		String test = System.getProperty("jenoxx.watch", ""), at = System.getProperty("jenoxx.home", "");
		Path base = !test.isEmpty() ? Path.of(test) : !at.isEmpty() ? Path.of(at, "watch") : FabricLoader.getInstance().getConfigDir().resolve("jenoxx-watch");
		for (int i = 1; i <= 4 && home == null; i++) {
			Path p = i == 1 ? base : base.resolveSibling(base.getFileName() + "-" + i);
			try {
				Files.createDirectories(p);
				var c = java.nio.channels.FileChannel.open(p.resolve("lock"), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE);
				hold = c.tryLock();
				if (hold != null) {
					home = p;
				} else {
					c.close();
				}
			} catch (IOException | java.nio.channels.OverlappingFileLockException e) {
				JenoXxClient.LOGGER.warn("Ordner fuer Watch Together: {}", e.toString());
			}
		}
		return home = home == null ? base : home;
	}

	/** Bis beta.124 lag unser Browser-Ordner in config/ und kam so in den Cloud-Sync: weg damit. Nur dieser eine Ordner von uns. */
	static void tidy() {
		Path old = FabricLoader.getInstance().getConfigDir().resolve("jenoxx-watch");
		if (!System.getProperty("jenoxx.home", "").isEmpty() && Files.isDirectory(old.resolve("profile"))) {
			WORK.execute(() -> {
				old(old);
				wipe(old);
			});
		}
	}

	/** Gibt es ueberhaupt einen Browser? */
	static Path find() {
		TvBrowsers.Browser b = TvBrowsers.chosen();
		return b == null ? null : b.exe();
	}

	private static Path profile(TvBrowsers.Browser b) {
		return dir().resolve(TvBrowsers.folder(b));
	}

	/** Startet unsichtbar; true, sobald Bilder kommen koennen. Klappt es nicht gleich, gibt es noch einen zweiten Versuch. */
	CompletableFuture<Boolean> start(String url, int sharp) {
		return CompletableFuture.supplyAsync(() -> {
			TvBrowsers.Browser want = TvBrowsers.chosen(), auto = TvBrowsers.automatic();
			boolean other = want != null && auto != null && !want.id().equals(auto.id());
			for (int i = 0; i < (other ? 3 : 2) && !closed; i++) {
				try {
					TvBrowsers.Browser b = i < 2 ? want : auto;
					launch(b, url, sharp);
					instead(b == want ? "" : want.name() + " cannot run in the background. Using " + auto.name() + ".");
					return true;
				} catch (Exception e) {
					JenoXxClient.LOGGER.warn("Browser fuer Watch Together startet nicht ({}): {}", i + 1, e.toString());
					Process p = process;
					if (p != null) {
						kill(p);
					}
					socket = null;
					fox = null;
				}
			}
			close();
			return false;
		}, WORK);
	}

	/** Ohne die Kompatibilitaets-Angabe, die Windows manchmal vom Launcher weitergibt: damit wuerde Edge sich selbst neu starten. */
	private static ProcessBuilder builder(List<String> cmd) {
		ProcessBuilder b = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
		b.environment().remove("__COMPAT_LAYER");
		return b;
	}

	/** Laeuft in unserem Ordner noch ein alter Browser (Spiel abgestuerzt)? Er blockiert jeden neuen. Ueber seine eigene Schnittstelle hoeflich beenden. */
	private static void quit(Path port) {
		try {
			List<String> l = Files.exists(port) ? Files.readAllLines(port) : List.of();
			if (l.size() < 2) {
				return;
			}
			URI at = URI.create("ws://127.0.0.1:" + Integer.parseInt(l.get(0).trim()) + l.get(1).trim());
			CompletableFuture<Void> gone = new CompletableFuture<>();
			WebSocket s = HTTP.newWebSocketBuilder().buildAsync(at, new WebSocket.Listener() {
				@Override
				public CompletionStage<?> onClose(WebSocket w, int code, String why) {
					gone.complete(null);
					return null;
				}

				@Override
				public void onError(WebSocket w, Throwable e) {
					gone.complete(null);
				}
			}).get(2, TimeUnit.SECONDS);
			s.sendText("{\"id\":1,\"method\":\"Browser.close\"}", true).get(2, TimeUnit.SECONDS);
			gone.get(5, TimeUnit.SECONDS);
			Thread.sleep(400); // der Ordner ist erst kurz danach wieder frei
		} catch (Exception e) {
			// es laeuft keiner mehr
		}
	}

	/** Meldung, wenn statt des gewaehlten Browsers ein anderer laeuft. */
	private static void instead(String why) {
		if (!why.isEmpty()) {
			net.minecraft.client.Minecraft.getInstance().execute(() -> FriendToasts.show("Watch Together", why, "", Ui.DIM));
		}
	}

	private volatile TvFox fox;

	private void launchFox(Path exe, Path dir, Path profile, String url, int sharp) throws Exception {
		old(dir);
		TvFox.prefs(profile);
		int port = TvFox.freePort();
		Process p = builder(TvFox.command(exe, profile, port)).start();
		process = p;
		Files.writeString(dir.resolve("running"), p.pid() + " " + p.info().startInstant().map(i -> i.toEpochMilli()).orElse(0L));
		TvFox f = new TvFox(Tv.PAGE_W, Tv.PAGE_H, events::frame, this::end);
		f.speed(Settings.TV_FPS.get() == 1 ? 60 : 30);
		f.connect(HTTP, p, port, HOOK, sharp, url);
		fox = f;
	}

	private void launch(TvBrowsers.Browser b, String url, int sharp) throws Exception {
		if (b == null) {
			throw new IOException("kein Browser");
		}
		Path exe = b.exe(), dir = dir(), profile = profile(b), port = profile.resolve("DevToolsActivePort");
		if (b.fox()) {
			launchFox(exe, dir, profile, url, sharp);
			return;
		}
		Files.createDirectories(profile);
		old(dir);
		quit(port);
		Files.deleteIfExists(port);
		List<String> cmd = args(exe, profile);
		if (exe.endsWith("msedge.exe")) {
			cmd.add("--edge-skip-compat-layer-relaunch"); // sonst startet er sich selbst neu, und wir kennen den echten Prozess nicht
		}
		cmd.addAll(List.of("--headless=new", "--remote-debugging-port=0", "--remote-debugging-address=127.0.0.1", "--autoplay-policy=no-user-gesture-required",
				"--hide-scrollbars", "--window-size=" + Tv.PAGE_W + "," + Tv.PAGE_H, "--force-device-scale-factor=2.5", "about:blank"));
		Process p = builder(cmd).start();
		process = p;
		Files.writeString(dir.resolve("running"), p.pid() + " " + p.info().startInstant().map(i -> i.toEpochMilli()).orElse(0L));
		String at = "";
		for (int i = 0; i < 200 && at.isEmpty(); i++) {
			if (closed || !p.isAlive() && i > 40) {
				throw new IOException("Browser wieder zu");
			}
			Thread.sleep(50);
			if (Files.exists(port)) {
				List<String> l = Files.readAllLines(port);
				at = l.size() > 1 ? l.get(0).trim() : "";
			}
		}
		if (!b.id().equals("edge") && !b.id().equals("chrome")) { // manche Browser kennen "unsichtbar" nicht und wuerden ein Fenster zeigen
			String v = HTTP.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + Integer.parseInt(at) + "/json/version")).timeout(Duration.ofSeconds(3)).build(), HttpResponse.BodyHandlers.ofString()).body();
			if (!v.contains("Headless")) {
				throw new IOException(b.name() + " laeuft nicht unsichtbar");
			}
		}
		String page = "";
		for (int i = 0; i < 40 && page.isEmpty(); i++) {
			var res = HTTP.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + Integer.parseInt(at) + "/json/list")).timeout(Duration.ofSeconds(3)).build(), HttpResponse.BodyHandlers.ofString());
			for (var e : JsonParser.parseString(res.body()).getAsJsonArray()) {
				JsonObject o = e.getAsJsonObject();
				if ("page".equals(text(o, "type")) && text(o, "url").startsWith("about:")) {
					page = text(o, "webSocketDebuggerUrl");
				}
			}
			if (page.isEmpty()) {
				Thread.sleep(50);
			}
		}
		if (page.isEmpty()) {
			throw new IOException("keine Seite");
		}
		socket = HTTP.newWebSocketBuilder().buildAsync(URI.create(page), this).get(5, TimeUnit.SECONDS);
		call("Page.enable");
		call("Runtime.enable");
		call("Browser.setDownloadBehavior", "behavior", "deny");
		call("Page.addScriptToEvaluateOnNewDocument", "source", HOOK);
		size(sharp);
		go(url);
	}

	private static List<String> args(Path exe, Path profile) {
		return new ArrayList<>(List.of(exe.toString(), "--user-data-dir=" + profile.toAbsolutePath(), "--no-first-run", "--no-default-browser-check", "--disable-sync",
				"--disable-extensions", "--disable-background-mode", "--disable-features=msEdgeSidebarV2,msHubApps"));
	}

	/** Ist das Spiel beim letzten Mal abgestuerzt, laeuft unser Browser vielleicht noch: genau diesen beenden, keinen anderen. */
	private static void old(Path dir) {
		try {
			Path f = dir.resolve("running");
			if (Files.exists(f)) {
				String[] s = Files.readString(f).trim().split(" ");
				long since = Long.parseLong(s[1]);
				ProcessHandle.of(Long.parseLong(s[0])).filter(h -> since > 0 && h.info().startInstant().map(i -> i.toEpochMilli() == since).orElse(false)).ifPresent(h -> {
					List<ProcessHandle> all = new ArrayList<>(h.descendants().toList());
					all.add(h);
					all.forEach(ProcessHandle::destroy);
					for (ProcessHandle x : all) { // erst wenn alle zu sind, ist der Ordner wieder frei
						try {
							x.onExit().get(3, TimeUnit.SECONDS);
						} catch (Exception e) {
							x.destroyForcibly();
						}
					}
				});
				Files.deleteIfExists(f);
			}
		} catch (Exception ignored) {
			// alte Datei kaputt
		}
	}

	/** Tests: hierhin geht die Adresse, statt ein Fenster zu oeffnen. */
	static java.util.function.Consumer<String> instead;

	/** Ein ganz normales Browser-Fenster mit demselben Profil, zum Anmelden: Passwoerter gehen so nie durch das Spiel. */
	static CompletableFuture<Boolean> signIn(String url) {
		return CompletableFuture.supplyAsync(() -> {
			long since = System.currentTimeMillis();
			try {
				TvBrowsers.Browser b = TvBrowsers.chosen();
				if (instead != null) {
					instead.accept(url);
				} else if (b != null) {
					Path exe = b.exe(), profile = profile(b);
					Files.createDirectories(profile);
					List<String> cmd;
					if (b.fox()) {
						old(dir());
						TvFox.prefs(profile);
						cmd = TvFox.command(exe, profile, 0);
						cmd.add(url);
					} else {
						cmd = args(exe, profile);
						cmd.addAll(List.of("--new-window", url));
						quit(profile.resolve("DevToolsActivePort")); // sonst landet das Fenster im unsichtbaren Browser
					}
					if (exe.endsWith("msedge.exe")) {
						cmd.add(1, "--edge-skip-compat-layer-relaunch");
					}
					Process p = builder(cmd).start();
					sign = p;
					for (int i = 0; i < 60 && p.isAlive() && windows(p, FRONT) == 0; i++) {
						Thread.sleep(200);
					}
					p.waitFor();
				}
			} catch (Exception e) {
				JenoXxClient.LOGGER.warn("Anmelde-Fenster: {}", e.toString());
			} finally {
				sign = null;
			}
			return instead != null || System.currentTimeMillis() - since > 2500;
		}, r -> {
			Thread t = new Thread(r, "JenoXx-Tv-SignIn");
			t.setDaemon(true);
			t.start();
		});
	}

	private static volatile Process sign;
	private static final int FRONT = 0, CLOSE = 1;

	/** Das Anmelde-Fenster ist vielleicht hinter dem Spiel: nach vorn holen. */
	static void signFront() {
		Process p = sign;
		if (p != null) {
			windows(p, FRONT);
		}
	}

	/** Anmelde-Fenster schliessen, so als haette man auf das X gedrueckt: dabei speichert der Browser die Anmeldung. */
	static void signDone() {
		Process p = sign;
		if (p == null) {
			return;
		}
		Thread t = new Thread(() -> {
			try {
				if (windows(p, CLOSE) == 0 || !p.waitFor(6, TimeUnit.SECONDS)) {
					p.destroy();
					if (!p.waitFor(4, TimeUnit.SECONDS)) {
						kill(p);
					}
				}
			} catch (Exception e) {
				kill(p);
			}
		}, "JenoXx-Tv-SignDone");
		t.setDaemon(true);
		t.start();
	}

	/** Alle sichtbaren Fenster dieses Browsers; Anzahl. Ausserhalb von Windows kuemmert sich das System selbst darum: 0. */
	private static int windows(Process p, int what) {
		if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
			return 0;
		}
		try {
			int n = Win.each(p.pid(), what);
			if (n == 0) { // Firefox: das Fenster gehoert einem Kind-Prozess
				for (ProcessHandle h : p.descendants().toList()) {
					n += Win.each(h.pid(), what);
				}
			}
			return n;
		} catch (Throwable e) { // ohne JNA: das Fenster geht trotzdem auf
			JenoXxClient.LOGGER.debug("Fenster", e);
			return 0;
		}
	}

	/** Eigene Klasse, damit sie nur auf Windows geladen wird. */
	private static final class Win {
		static int each(long pid, int what) {
			var u = com.sun.jna.platform.win32.User32.INSTANCE;
			int[] n = {0};
			u.EnumWindows((h, x) -> {
				var id = new com.sun.jna.ptr.IntByReference();
				u.GetWindowThreadProcessId(h, id);
				if (id.getValue() == (int) pid && u.IsWindowVisible(h) && u.GetWindowTextLength(h) > 0) {
					n[0]++;
					if (what == CLOSE) {
						u.PostMessage(h, 0x0010, new com.sun.jna.platform.win32.WinDef.WPARAM(0), new com.sun.jna.platform.win32.WinDef.LPARAM(0));
					} else {
						u.ShowWindow(h, 9);
						u.SetForegroundWindow(h);
					}
				}
				return true;
			}, null);
			return n[0];
		}
	}

	/** Cookies und Anmeldungen dieses Browsers loeschen (nur unser eigener Ordner). */
	static void forget() {
		WORK.execute(() -> {
			try (var s = Files.list(dir())) {
				s.filter(f -> f.getFileName().toString().matches("profile(-[a-z]+)?")).toList().forEach(TvBrowser::wipe);
			} catch (IOException ignored) {
				// gibt es nicht
			}
		});
	}

	private static void wipe(Path p) {
		try (var s = Files.walk(p)) {
			s.sorted(java.util.Comparator.reverseOrder()).forEach(f -> {
				try {
					Files.deleteIfExists(f);
				} catch (IOException ignored) {
					// noch benutzt
				}
			});
		} catch (IOException | java.io.UncheckedIOException ignored) {
			// gibt es nicht
		}
	}

	// ---------- Befehle ----------

	void go(String url) {
		if (fox != null) {
			fox.go(url);
			return;
		}
		call("Page.navigate", "url", url);
	}

	/** Eine Seite zurueck; ist es schon die erste, dann none (vorher kam hier eine leere Seite). */
	void back(Runnable none) {
		if (fox != null) {
			fox.back(none);
			return;
		}
		call("Page.getNavigationHistory").thenAccept(o -> {
			int i = o.has("currentIndex") ? o.get("currentIndex").getAsInt() : 0;
			JsonObject e = i > 0 ? o.getAsJsonArray("entries").get(i - 1).getAsJsonObject() : null;
			if (e == null || !text(e, "url").startsWith("http")) {
				none.run();
			} else {
				call("Page.navigateToHistoryEntry", "entryId", e.get("id").getAsInt());
			}
		});
	}

	void reload() {
		if (fox != null) {
			fox.reload();
			return;
		}
		call("Page.reload");
	}

	/** Die Seite bleibt gleich gross, das Bild davon wird sharp Bildpunkte breit. */
	void size(int sharp) {
		if (fox != null) {
			fox.size(sharp);
			return;
		}
		call("Page.stopScreencast");
		unseen.set(0);
		call("Emulation.setDeviceMetricsOverride", "width", Tv.PAGE_W, "height", Tv.PAGE_H, "deviceScaleFactor", sharp / (double) Tv.PAGE_W, "mobile", false, "screenWidth", Tv.PAGE_W, "screenHeight", Tv.PAGE_H);
		call("Page.startScreencast", "format", "jpeg", "quality", sharp < 1000 ? 88 : 93, "maxWidth", sharp, "maxHeight", sharp * 9 / 16, "everyNthFrame", 1); // jedes: sonst fehlt bei ruhigen Seiten das letzte Bild
	}

	/** Das naechste Bild schicken; ohne das wartet der Browser (spart Leistung, wenn niemand hinschaut). */
	void more() {
		if (fox != null) {
			fox.speed(Settings.TV_FPS.get() == 1 ? 60 : 30);
			fox.more();
			return;
		}
		for (int n = unseen.getAndSet(0); n > 0; n--) {
			call("Page.screencastFrameAck", "sessionId", lastFrame);
		}
	}

	CompletableFuture<String> eval(String js) {
		if (fox != null) {
			return fox.eval(js);
		}
		return call("Runtime.evaluate", "expression", js, "returnByValue", true, "userGesture", true).thenApply(o -> {
			var r = o.getAsJsonObject("result");
			return r != null && r.has("value") && r.get("value").isJsonPrimitive() ? r.get("value").getAsString() : "";
		});
	}

	void mouse(String type, double x, double y, int button, int clicks) {
		if (fox != null) {
			fox.mouse(type, x, y);
			return;
		}
		call("Input.dispatchMouseEvent", "type", type, "x", x, "y", y, "button", button == 0 ? "left" : "none", "buttons", type.equals("mousePressed") || type.equals("mouseMoved") && clicks > 0 ? 1 : 0, "clickCount", clicks);
	}

	void wheel(double x, double y, double dy) {
		if (fox != null) {
			fox.wheel(x, y, dy);
			return;
		}
		call("Input.dispatchMouseEvent", "type", "mouseWheel", "x", x, "y", y, "deltaX", 0, "deltaY", dy);
	}

	void type(String s) {
		if (fox != null) {
			fox.type(s);
			return;
		}
		call("Input.insertText", "text", s);
	}

	/** Sondertaste mit dem Namen des Browsers und dem Windows-Tastencode. */
	void key(String key, int code) {
		if (fox != null) {
			fox.key(key);
			return;
		}
		for (String t : new String[]{key.equals("Enter") ? "keyDown" : "rawKeyDown", "keyUp"}) {
			if (t.equals("keyDown")) {
				call("Input.dispatchKeyEvent", "type", t, "key", key, "code", key, "windowsVirtualKeyCode", code, "text", "\r");
			} else {
				call("Input.dispatchKeyEvent", "type", t, "key", key, "code", key, "windowsVirtualKeyCode", code);
			}
		}
	}

	private CompletableFuture<JsonObject> call(String method, Object... params) {
		CompletableFuture<JsonObject> f = new CompletableFuture<>();
		WebSocket s = socket;
		if (s == null || closed) {
			f.complete(new JsonObject());
			return f;
		}
		JsonObject p = new JsonObject();
		for (int i = 0; i + 1 < params.length; i += 2) {
			Object v = params[i + 1];
			String k = (String) params[i];
			if (v instanceof Number n) {
				p.addProperty(k, n);
			} else if (v instanceof Boolean b) {
				p.addProperty(k, b);
			} else {
				p.addProperty(k, String.valueOf(v));
			}
		}
		int id = ids.incrementAndGet();
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		o.addProperty("method", method);
		o.add("params", p);
		waiting.put(id, f);
		synchronized (this) { // eine Nachricht nach der anderen
			sending = sending.exceptionally(e -> null).thenCompose(x -> s.sendText(o.toString(), true));
		}
		return f;
	}

	private static String text(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	// ---------- Antworten ----------

	@Override
	public CompletionStage<?> onText(WebSocket s, CharSequence data, boolean last) {
		part.append(data);
		if (last) {
			String m = part.toString();
			part.setLength(0);
			if (part.capacity() > 4_000_000) {
				part.trimToSize();
			}
			try {
				message(m);
			} catch (RuntimeException e) {
				JenoXxClient.LOGGER.debug("Browser-Nachricht", e);
			}
		}
		s.request(1);
		return null;
	}

	private void message(String m) {
		JsonObject o = JsonParser.parseString(m).getAsJsonObject();
		if (o.has("id")) {
			var f = waiting.remove(o.get("id").getAsInt());
			if (f != null) {
				f.complete(o.has("result") ? o.getAsJsonObject("result") : new JsonObject());
			}
			return;
		}
		JsonObject p = o.has("params") ? o.getAsJsonObject("params") : new JsonObject();
		switch (text(o, "method")) {
			case "Page.screencastFrame" -> {
				lastFrame = p.get("sessionId").getAsInt();
				unseen.incrementAndGet();
				events.frame(java.util.Base64.getDecoder().decode(p.get("data").getAsString().getBytes(StandardCharsets.ISO_8859_1)));
			}
			case "Page.javascriptDialogOpening" -> call("Page.handleJavaScriptDialog", "accept", "beforeunload".equals(text(p, "type")));
			case "Inspector.targetCrashed" -> end("The page crashed");
			default -> {
				// nicht wichtig
			}
		}
	}

	@Override
	public CompletionStage<?> onClose(WebSocket s, int code, String why) {
		end("The browser was closed");
		return null;
	}

	@Override
	public void onError(WebSocket s, Throwable e) {
		end("The browser was closed");
	}

	private void end(String why) {
		if (!closed) {
			close();
			events.gone(why);
		}
	}

	boolean open() {
		return fox != null ? fox.open() && !closed : socket != null && !closed;
	}

	/** Beenden; wartet nicht. */
	void close() {
		if (closed) {
			return;
		}
		WebSocket s = socket;
		if (s != null) {
			call("Browser.close");
		}
		if (fox != null) {
			fox.close();
		}
		closed = true;
		waiting.values().forEach(f -> f.complete(new JsonObject()));
		waiting.clear();
		Process p = process;
		if (p != null) {
			Thread t = new Thread(() -> {
				try {
					if (!p.waitFor(1500, TimeUnit.MILLISECONDS)) {
						kill(p);
					}
					Files.deleteIfExists(dir().resolve("running"));
				} catch (Exception e) {
					kill(p);
				}
			}, "JenoXx-Tv-End");
			t.start(); // kein Daemon: das Spiel wartet beim Beenden kurz darauf
		}
	}

	private static void kill(Process p) {
		p.descendants().forEach(ProcessHandle::destroy);
		p.destroy();
	}
}
