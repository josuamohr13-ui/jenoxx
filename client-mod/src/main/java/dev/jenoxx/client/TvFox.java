package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Firefox fuer Watch Together. Er spricht nicht die Schnittstelle von Chrome, sondern "WebDriver BiDi": Bilder gibt es dort nur auf Nachfrage,
 * deshalb fragt diese Klasse eins nach dem anderen ab - aber erst, wenn das vorige gezeigt wurde.
 */
final class TvFox implements WebSocket.Listener {
	private static final ScheduledExecutorService LATER = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-Tv-Fox");
		t.setDaemon(true);
		return t;
	});

	private final int width, height;
	private final Consumer<byte[]> frame;
	private final Consumer<String> gone;
	private final AtomicInteger ids = new AtomicInteger(), moves = new AtomicInteger();
	private final Map<Integer, CompletableFuture<JsonObject>> waiting = new ConcurrentHashMap<>();
	private final StringBuilder part = new StringBuilder();
	private CompletableFuture<?> sending = CompletableFuture.completedFuture(null);
	private volatile WebSocket socket;
	private volatile String tab = "";
	private volatile boolean closed, busy, paused = true;
	private volatile int gap = 33;
	private volatile double quality = 0.9;
	private String before = "";
	private int same;

	TvFox(int width, int height, Consumer<byte[]> frame, Consumer<String> gone) {
		this.width = width;
		this.height = height;
		this.frame = frame;
		this.gone = gone;
	}

	/** Einstellungen fuer unseren eigenen Firefox-Ordner: Ton ohne Klick, keine Willkommens-Seiten. */
	static void prefs(Path profile) throws java.io.IOException {
		Files.createDirectories(profile);
		Files.writeString(profile.resolve("user.js"), """
				user_pref("media.autoplay.default", 0);
				user_pref("media.autoplay.blocking_policy", 0);
				user_pref("browser.shell.checkDefaultBrowser", false);
				user_pref("browser.aboutwelcome.enabled", false);
				user_pref("browser.startup.homepage_override.mstone", "ignore");
				user_pref("browser.sessionstore.resume_from_crash", false);
				user_pref("browser.tabs.warnOnClose", false);
				user_pref("browser.warnOnQuit", false);
				user_pref("datareporting.policy.dataSubmissionEnabled", false);
				user_pref("toolkit.telemetry.reportingpolicy.firstRun", false);
				""");
	}

	static List<String> command(Path exe, Path profile, int port) {
		List<String> l = new ArrayList<>(List.of(exe.toString(), "--no-remote", "--profile", profile.toAbsolutePath().toString()));
		if (System.getProperty("os.name", "").startsWith("Windows")) {
			l.add("--wait-for-browser"); // sonst ist der Prozess, den wir kennen, gleich wieder weg
		}
		if (port > 0) {
			l.addAll(List.of("--headless", "--remote-debugging-port", String.valueOf(port), "about:blank"));
		}
		return l;
	}

	static int freePort() throws java.io.IOException {
		try (var s = new java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
			return s.getLocalPort();
		}
	}

	/** Verbinden, sobald Firefox antwortet; danach ist eine Seite offen. */
	void connect(HttpClient http, Process p, int port, String hook, int sharp, String url) throws Exception {
		Exception last = null;
		for (int i = 0; i < 120 && socket == null; i++) {
			if (!p.isAlive() && i > 40) {
				throw new java.io.IOException("Firefox wieder zu");
			}
			try {
				socket = http.newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:" + port + "/session"), this).get(3, TimeUnit.SECONDS);
			} catch (Exception e) {
				last = e;
				Thread.sleep(150);
			}
		}
		if (socket == null) {
			throw new java.io.IOException("Firefox antwortet nicht", last);
		}
		JsonObject ok = must("session.new", "{\"capabilities\":{\"alwaysMatch\":{\"acceptInsecureCerts\":false,\"unhandledPromptBehavior\":{\"default\":\"dismiss\",\"beforeUnload\":\"accept\"}}}}");
		if (!ok.has("sessionId")) {
			throw new java.io.IOException("Firefox: keine Sitzung");
		}
		JsonArray tabs = must("browsingContext.getTree", "{\"maxDepth\":0}").getAsJsonArray("contexts");
		tab = tabs.get(0).getAsJsonObject().get("context").getAsString();
		send("browser.setDownloadBehavior", "{\"downloadBehavior\":{\"type\":\"denied\"}}");
		JsonObject h = new JsonObject();
		h.addProperty("functionDeclaration", "()=>{" + hook + "}");
		send("script.addPreloadScript", h);
		size(sharp);
		go(url);
		paused = false;
		shoot(0);
	}

	private JsonObject must(String method, String params) throws Exception {
		return send(method, params).get(10, TimeUnit.SECONDS);
	}

	// ---------- Befehle ----------

	void go(String url) {
		JsonObject o = here();
		o.addProperty("url", url);
		o.addProperty("wait", "none");
		send("browsingContext.navigate", o);
	}

	/** Eine Seite zurueck; kommt dabei keine richtige Seite mehr, dann none. */
	void back(Runnable none) {
		JsonObject o = here();
		o.addProperty("delta", -1);
		send("browsingContext.traverseHistory", o).thenAccept(r -> {
			if (r.has("jx-error")) {
				none.run();
			} else {
				LATER.schedule(() -> eval("location.href").thenAccept(at -> {
					if (at.startsWith("about:")) {
						none.run();
					}
				}), 350, TimeUnit.MILLISECONDS);
			}
		});
	}

	void reload() {
		JsonObject o = here();
		o.addProperty("wait", "none");
		send("browsingContext.reload", o);
	}

	void size(int sharp) {
		quality = sharp < 1000 ? 0.86 : 0.9;
		JsonObject o = here(), v = new JsonObject();
		v.addProperty("width", width);
		v.addProperty("height", height);
		o.add("viewport", v);
		o.addProperty("devicePixelRatio", sharp / (double) width);
		send("browsingContext.setViewport", o);
	}

	/** So viele Bilder je Sekunde hoechstens. */
	void speed(int fps) {
		gap = Math.max(10, 1000 / fps);
	}

	/** Das vorige Bild ist gezeigt: weiter. */
	void more() {
		if (paused) {
			paused = false;
			shoot(0);
		}
	}

	private void shoot(long wait) {
		if (closed || busy) {
			return;
		}
		busy = true;
		LATER.schedule(() -> {
			long began = System.nanoTime();
			JsonObject o = here(), f = new JsonObject();
			f.addProperty("type", "image/jpeg");
			f.addProperty("quality", quality);
			o.add("format", f);
			o.addProperty("origin", "viewport");
			send("browsingContext.captureScreenshot", o).thenAccept(r -> {
				busy = false;
				long took = (System.nanoTime() - began) / 1_000_000;
				String d = r.has("data") ? r.get("data").getAsString() : "";
				if (d.isEmpty() || d.equals(before)) { // steht still: seltener fragen
					same = Math.min(8, same + 1);
					shoot(d.isEmpty() ? 250 : gap * (long) same);
					return;
				}
				before = d;
				same = 0;
				paused = true;
				next = System.currentTimeMillis() + Math.max(0, gap - took - 8); // Windows wartet immer etwas laenger als verlangt
				frame.accept(Base64.getDecoder().decode(d.getBytes(StandardCharsets.ISO_8859_1)));
			});
		}, Math.max(wait, next - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
	}

	private volatile long next;

	CompletableFuture<String> eval(String js) {
		JsonObject o = new JsonObject();
		o.addProperty("expression", js);
		o.add("target", here());
		o.addProperty("awaitPromise", false);
		o.addProperty("userActivation", true);
		return send("script.evaluate", o).thenApply(r -> {
			JsonElement v = r.has("result") && r.get("result").isJsonObject() ? r.getAsJsonObject("result").get("value") : null;
			return v != null && v.isJsonPrimitive() ? v.getAsString() : "";
		});
	}

	/** type wie bei Chrome: mousePressed, mouseReleased, mouseMoved. */
	void mouse(String type, double x, double y) {
		boolean move = type.equals("mouseMoved");
		if (move && moves.get() > 1) {
			return; // Firefox ist noch mit den letzten beschaeftigt
		}
		String act = "{\"type\":\"pointerMove\",\"x\":" + Math.round(x) + ",\"y\":" + Math.round(y) + "}";
		if (!move) {
			act += ",{\"type\":\"" + (type.equals("mousePressed") ? "pointerDown" : "pointerUp") + "\",\"button\":0}";
		}
		moves.incrementAndGet();
		act("{\"type\":\"pointer\",\"id\":\"maus\",\"parameters\":{\"pointerType\":\"mouse\"},\"actions\":[" + act + "]}").thenAccept(r -> moves.decrementAndGet());
	}

	void wheel(double x, double y, double dy) {
		act("{\"type\":\"wheel\",\"id\":\"rad\",\"actions\":[{\"type\":\"scroll\",\"x\":" + Math.round(x) + ",\"y\":" + Math.round(y) + ",\"deltaX\":0,\"deltaY\":" + Math.round(dy) + "}]}");
	}

	void type(String s) {
		StringBuilder b = new StringBuilder();
		s.codePoints().limit(2000).forEach(c -> press(b, Character.toString(c)));
		if (b.length() > 0) {
			act("{\"type\":\"key\",\"id\":\"tasten\",\"actions\":[" + b + "]}");
		}
	}

	private static void press(StringBuilder b, String key) {
		String k = new com.google.gson.JsonPrimitive(key).toString();
		b.append(b.length() > 0 ? "," : "").append("{\"type\":\"keyDown\",\"value\":").append(k).append("},{\"type\":\"keyUp\",\"value\":").append(k).append('}');
	}

	/** Sondertasten haben im WebDriver-Standard eigene Zeichen. */
	static String special(String key) {
		int c = switch (key) {
			case "Backspace" -> 0xE003;
			case "Tab" -> 0xE004;
			case "Enter" -> 0xE007;
			case "Escape" -> 0xE00C;
			case "PageUp" -> 0xE00E;
			case "PageDown" -> 0xE00F;
			case "End" -> 0xE010;
			case "Home" -> 0xE011;
			case "ArrowLeft" -> 0xE012;
			case "ArrowUp" -> 0xE013;
			case "ArrowRight" -> 0xE014;
			case "ArrowDown" -> 0xE015;
			case "Delete" -> 0xE017;
			default -> 0;
		};
		return c == 0 ? "" : String.valueOf((char) c);
	}

	void key(String key) {
		String k = special(key);
		if (!k.isEmpty()) {
			StringBuilder b = new StringBuilder();
			press(b, k);
			act("{\"type\":\"key\",\"id\":\"tasten\",\"actions\":[" + b + "]}");
		}
	}

	private CompletableFuture<JsonObject> act(String source) {
		JsonObject o = here();
		JsonArray a = new JsonArray();
		a.add(JsonParser.parseString(source));
		o.add("actions", a);
		return send("input.performActions", o);
	}

	private JsonObject here() {
		JsonObject o = new JsonObject();
		o.addProperty("context", tab);
		return o;
	}

	private CompletableFuture<JsonObject> send(String method, String params) {
		return send(method, JsonParser.parseString(params).getAsJsonObject());
	}

	private CompletableFuture<JsonObject> send(String method, JsonObject params) {
		CompletableFuture<JsonObject> f = new CompletableFuture<>();
		WebSocket s = socket;
		if (s == null || closed) {
			f.complete(new JsonObject());
			return f;
		}
		int id = ids.incrementAndGet();
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		o.addProperty("method", method);
		o.add("params", params);
		waiting.put(id, f);
		synchronized (this) { // eine Nachricht nach der anderen
			sending = sending.exceptionally(e -> null).thenCompose(x -> s.sendText(o.toString(), true));
		}
		return f;
	}

	// ---------- Antworten ----------

	@Override
	public CompletionStage<?> onText(WebSocket s, CharSequence data, boolean last) {
		part.append(data);
		if (last) {
			String m = part.toString();
			part.setLength(0);
			try {
				JsonObject o = JsonParser.parseString(m).getAsJsonObject();
				if (o.has("id") && o.get("id").isJsonPrimitive()) {
					var f = waiting.remove(o.get("id").getAsInt());
					if (f != null) {
						JsonObject r = o.has("result") && o.get("result").isJsonObject() ? o.getAsJsonObject("result") : new JsonObject();
						if (o.has("error")) {
							r.addProperty("jx-error", o.get("error").getAsString() + ": " + (o.has("message") ? o.get("message").getAsString() : ""));
							fault = r.get("jx-error").getAsString();
						}
						f.complete(r);
					}
				}
			} catch (RuntimeException e) {
				fault = e.toString();
			}
		}
		s.request(1);
		return null;
	}

	/** Letzter Fehler, fuer Tests. */
	volatile String fault = "";

	@Override
	public CompletionStage<?> onClose(WebSocket s, int code, String why) {
		end();
		return null;
	}

	@Override
	public void onError(WebSocket s, Throwable e) {
		end();
	}

	private void end() {
		if (!closed) {
			closed = true;
			gone.accept("The browser was closed");
		}
	}

	boolean open() {
		return socket != null && !closed;
	}

	void close() {
		if (!closed) {
			send("browser.close", new JsonObject());
			closed = true;
			waiting.values().forEach(f -> f.complete(new JsonObject()));
			waiting.clear();
		}
	}
}
