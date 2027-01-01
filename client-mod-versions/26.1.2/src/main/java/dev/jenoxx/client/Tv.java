package dev.jenoxx.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Watch Together: YouTube, Twitch, Spotify und andere Seiten als HUD oder als Bildschirm an einer festen Stelle in der Welt. */
public final class Tv {
	/** Was gerade laeuft (von der Seite gelesen). */
	record Now(String url, String title, boolean media, double pos, double dur, boolean on, boolean password) {}

	private static final ExecutorService DECODE = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-Tv-Picture");
		t.setDaemon(true);
		t.setPriority(Thread.NORM_PRIORITY - 1);
		return t;
	});

	private static TvBrowser browser;
	private static volatile Now now = new Now("", "", false, 0, 0, false, false);
	private static volatile long nowAt;
	/** Wo auf der Seite das Video ist (0..1): links, oben, breit, hoch; null = kein Video zu sehen. */
	private static volatile float[] part;
	static String status = "";
	static boolean starting, signingIn;
	private static String signUrl = "";
	/** Zwei Bilder im Wechsel: in das eine wird nebenbei gemalt, das andere ist zu sehen. */
	private static final DynamicTexture[] TEX = new DynamicTexture[2];
	private static final Identifier[] ID = {Identifier.fromNamespaceAndPath("jenoxxclient", "dynamic/tv_0"), Identifier.fromNamespaceAndPath("jenoxxclient", "dynamic/tv_1")};
	private static int front;
	private static volatile byte[] newest;
	private static long taken;
	private static CompletableFuture<Boolean> job;
	private static boolean has;
	private static int ticks, size = -1;
	private static float volume = -1;
	/** Vom Gastgeber gewuenschte Stelle. */
	private static Now want;
	private static long wantAt, seekAt;
	/** Player laedt gerade; und wann er zuletzt fertig war. */
	private static boolean loading;
	/** So viel weiter vorn anfangen, weil das Laden dauert (lernt aus dem letzten Sprung). */
	private static double lead = 0.25;

	private Tv() {}

	static boolean running() {
		return browser != null;
	}

	static Now now() {
		return now;
	}

	/** Stelle im Lied oder Video jetzt, in Sekunden. */
	static double position() {
		Now n = now;
		return n.on ? n.pos + (System.currentTimeMillis() - nowAt) / 1000.0 : n.pos;
	}

	/** So gross ist die Seite fuer den Browser: immer gleich, damit sich nichts verschiebt. Wie scharf das Bild davon ist, sagt {@link #wide}. */
	static final int PAGE_W = 1024, PAGE_H = 576;
	private static final int[] WIDTHS = {640, 1280, 1920, 2560};
	/** So viele Bildpunkte ist das Bild gerade breit zu sehen (groesster Wert seit dem letzten Nachsehen). */
	private static double seen;
	private static int wide = 1280, otherFor;

	/** Breite des Bildes: fest eingestellt oder passend zu dem, was man sieht. Seiten mit Text doppelt so fein (wird beim Verkleinern gestochen scharf), Videos sparsamer. */
	private static int wide() {
		int q = Settings.TV_QUALITY.get();
		if (q > 0) {
			return wide = WIDTHS[q - 1];
		}
		if (ticks % 5 != 0 || seen <= 0 || TvWindow.dragging()) {
			return wide;
		}
		boolean video = now.on && part != null;
		int to = Math.max(512, Math.min(video ? 1920 : 2560, (int) Math.ceil(seen * (video ? 1.15 : 2) / 128) * 128));
		seen = 0;
		otherFor = to <= wide * 1.1 && to > wide * 0.75 ? 0 : otherFor + 1;
		if (otherFor > (to > wide || to < wide / 2 ? 2 : 6)) { // viel zu gross waere aus der Ferne zerhackt
			otherFor = 0;
			wide = to;
		}
		return wide;
	}

	/** Fuer Tests: Breite des Bildes, das gerade zu sehen ist. */
	static int sharp() {
		var i = TEX[front] == null ? null : TEX[front].getPixels();
		return i == null ? 0 : i.getWidth();
	}

	private static int fps() {
		return Settings.TV_FPS.get() == 0 ? 30 : 60;
	}

	/** Statuszeile in den Einstellungen. */
	public static String moduleStatus() {
		return !status.isEmpty() ? status : !running() ? "Nothing is playing" : TvRoom.open() && !TvRoom.mine() ? "Watching with " + TvRoom.host() : title();
	}

	static String title() {
		String t = now.title.replaceAll("^\\(\\d+\\) ", "").replaceAll(" - (YouTube|Twitch)$", "");
		return t.isEmpty() ? site(now.url) : t;
	}

	static String site(String url) {
		try {
			String h = java.net.URI.create(url).getHost();
			return h == null ? "" : h.replaceFirst("^(www|m|open)\\.", "");
		} catch (RuntimeException e) {
			return "";
		}
	}

	// ---------- an und aus ----------

	static void open(String url) {
		if (!url.startsWith("https://")) {
			return;
		}
		if (signingIn) { // zurueck im Spiel und eine Seite gewaehlt: das Anmelden ist fertig
			signUrl = url;
			TvBrowser.signDone();
			return;
		}
		status = "";
		blank = 0;
		first = url;
		if (browser != null) {
			browser.go(url);
			return;
		}
		if (TvBrowser.find() == null) {
			status = "No browser found. Install Edge, Chrome, Firefox or Brave.";
			return;
		}
		starting = true;
		has = false;
		size = wide();
		volume = -1;
		TvBrowser b = new TvBrowser(new TvBrowser.Events() {
			@Override
			public void frame(byte[] jpeg) {
				newest = jpeg;
			}

			@Override
			public void gone(String why) {
				Minecraft.getInstance().execute(() -> {
					status = why;
					forget();
				});
			}
		});
		browser = b;
		b.start(url, wide).thenAccept(ok -> Minecraft.getInstance().execute(() -> {
			starting = false;
			if (!ok && browser == b) {
				status = "The browser did not start. Close open sign-in windows, then pick a site again.";
				forget();
			}
		}));
	}

	private static void forget() {
		browser = null;
		starting = false;
		has = false;
		newest = null;
		part = null;
		full = false;
		now = new Now("", "", false, 0, 0, false, false);
	}

	/** Alles aus. */
	static void close() {
		if (browser != null) {
			browser.close();
		}
		forget();
		want = null;
		TvWindow.drop();
		TvWindow.place = null;
		TvWindow.cursor(Minecraft.getInstance(), 0);
		TvRoom.leave();
	}

	/** Letzte Seite, die keine Anmeldung war: dahin geht es danach zurueck. */
	private static volatile String last = "";
	private static int asked, blank;
	/** Zuletzt gewuenschte Seite: bleibt das Bild leer, wird sie noch einmal geoeffnet. */
	private static String first = "";
	private static final String YOUTUBE_LOGIN = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3D%252F";

	private static boolean login(Now n) {
		String s = site(n.url);
		return n.password || s.equals("accounts.google.com") || s.equals("accounts.spotify.com") || s.endsWith("twitch.tv") && n.url.contains("/login");
	}

	/** Google und andere erlauben die Anmeldung nur in einem richtigen Browser: ist man auf so einer Seite, geht er von selbst auf. */
	private static void watchLogin() {
		if (!login(now)) {
			asked = 0;
			if (now.url.startsWith("https://")) {
				last = now.url;
			}
		} else if (++asked >= 3) { // kurz warten: manche Seiten leiten nur durch
			asked = 0;
			Minecraft.getInstance().execute(() -> {
				if (browser != null && !signingIn) {
					signIn();
				}
			});
		}
	}

	/** Normales Browser-Fenster zum Anmelden; wenn es zu ist, geht es im Spiel weiter. */
	static void signIn() {
		if (signingIn) {
			TvBrowser.signFront();
			return;
		}
		status = "";
		String here = now.url.startsWith("https://") ? now.url : "https://www.youtube.com/", back = login(now) ? last.isEmpty() ? "https://www.youtube.com/" : last : here;
		String url = !site(back).endsWith("youtube.com") ? site(here).equals("accounts.google.com") ? back : here : YOUTUBE_LOGIN;
		if (browser != null) {
			browser.close();
		}
		forget();
		signingIn = true;
		signUrl = back;
		CompletableFuture.runAsync(() -> { }, CompletableFuture.delayedExecutor(1800, java.util.concurrent.TimeUnit.MILLISECONDS))
				.thenCompose(x -> TvBrowser.signIn(url)).thenAccept(ok -> Minecraft.getInstance().execute(() -> {
					signingIn = false;
					signed = ok;
					if (Settings.TV.enabled) {
						open(signUrl);
					}
					if (!ok) {
						status = "The sign-in window closed right away. Is another one still open?";
					}
				}));
	}

	static TvBrowser browser() {
		return browser;
	}

	static void pause() {
		if (browser != null) {
			browser.eval("(()=>{const v=" + PICK + ";if(v){v.paused?v.play():v.pause()}})()");
		}
	}

	static void skip(double seconds) {
		seek(position() + seconds, null);
	}

	/** Wunsch eines Gasts, dem ich das Mitsteuern erlaubt habe. */
	static void remote(Now n) {
		if (signingIn) {
			return;
		}
		if (!n.url.isEmpty() && !same(n.url, now.url)) {
			open(n.url);
		} else {
			seek(Math.abs(n.pos - position()) > 1.3 ? n.pos : Double.NaN, n.on);
		}
	}

	private static void seek(double to, Boolean play) {
		if (browser != null) {
			browser.eval("(()=>{const v=" + PICK + ";if(v){" + (Double.isNaN(to) ? "" : "v.currentTime=" + String.format(Locale.ROOT, "%.2f", Math.max(0, to)) + ";")
					+ (play == null ? "" : play ? "v.play()" : "v.pause();" + (Double.isNaN(to) ? "" : "v.addEventListener('seeked',()=>setTimeout(()=>v.pause(),60),{once:true});setTimeout(()=>v.pause(),350)")) + "}})()"); // YouTube spielt nach dem Spulen sonst weiter
		}
	}

	/** Der Player, um den es geht: laeuft gerade, sonst der groesste. */
	private static final String PICK = "[...new Set([...(window.__jx||[]),...document.querySelectorAll('video,audio')])].filter(x=>x.readyState>0)"
			+ ".sort((a,b)=>(a.paused-b.paused)||((b.videoWidth||0)-(a.videoWidth||0)))[0]";

	/** Ist auf der Seite gerade Vollbild an? */
	private static volatile boolean full;

	static boolean full() {
		return full && browser != null;
	}

	/** Vollbild an oder aus: mit dem Knopf der Seite, sonst gleich das groesste Video. */
	static void full(boolean on) {
		TvBrowser b = browser;
		if (b != null) {
			full = on;
			b.eval(on ? "(()=>{if(window.__jxf)return;const k=document.querySelector('.ytp-fullscreen-button,[data-a-target=\"player-fullscreen-button\"]');if(k)k.click();"
					+ "setTimeout(()=>{if(window.__jxf)return;const v=[...document.querySelectorAll('video')].sort((a,b)=>b.clientWidth*b.clientHeight-a.clientWidth*a.clientHeight)[0];if(v)v.requestFullscreen()},120)})()"
					: "document.exitFullscreen()");
			asking = System.currentTimeMillis() + 1500;
		}
	}

	/** Bis dahin gilt, was gerade gedrueckt wurde, nicht der alte Stand der Seite. */
	private static volatile long asking;

	private static final String RECT = "(()=>{if(!v||!v.videoWidth||!v.isConnected)return null;const r=v.getBoundingClientRect(),W=innerWidth,H=innerHeight;const k=Math.min(r.width/v.videoWidth,r.height/v.videoHeight),w=v.videoWidth*k,h=v.videoHeight*k;"
			+ "const x=Math.max(0,r.left+(r.width-w)/2),y=Math.max(0,r.top+(r.height-h)/2),X=Math.min(W,r.left+(r.width+w)/2),Y=Math.min(H,r.top+(r.height+h)/2);return X-x<120||Y-y<h*.6?null:[x/W,y/H,(X-x)/W,(Y-y)/H]})()";

	private static String ask(float vol) {
		return "(()=>{const s=new Set([...(window.__jx||[]),...document.querySelectorAll('video,audio')]);s.forEach(x=>{if(Math.abs(x.volume-" + String.format(Locale.ROOT, "%.3f", vol)
				+ ")>.004)x.volume=" + String.format(Locale.ROOT, "%.3f", vol) + "});const v=" + PICK + ";const a=document.activeElement;"
				+ "const w=document.querySelector('[data-testid=\"now-playing-widget\"] a[href*=\"/track/\"],[data-testid=\"now-playing-widget\"] a[href*=\"/episode/\"]');"
				+ "return JSON.stringify({u:w?w.href:location.href,t:document.title,m:!!v,p:v?v.currentTime:0,d:v&&isFinite(v.duration)?v.duration:0,o:v?!v.paused:false,w:!!a&&a.type==='password',b:v?v.readyState<3:!!document.querySelector('video,audio'),e:!v&&!!document.querySelector('.ytp-error'),q:/^consent\\./.test(location.hostname)||[...document.querySelectorAll('ytd-consent-bump-v2-lightbox tp-yt-paper-dialog,#onetrust-banner-sdk,[data-a-target=\"consent-banner-accept\"]')].some(x=>x.getBoundingClientRect().height>20),f:!!window.__jxf,r:" + RECT + "})})()";
	}

	// ---------- jeden Tick ----------

	private static int away;

	/** Anderer Browser gewaehlt: mit ihm auf derselben Seite weiter. */
	static void switched() {
		if (browser == null || signingIn) {
			return;
		}
		String url = now.url.startsWith("https://") ? now.url : first;
		browser.close();
		forget();
		CompletableFuture.delayedExecutor(1800, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> Minecraft.getInstance().execute(() -> {
			if (browser == null && Settings.TV.enabled) {
				open(url);
			}
		}));
	}

	/** Video zu und alle Anmeldungen in unserem eigenen Browser-Ordner weg. */
	static void signOut() {
		close();
		TvBrowser.forget();
	}

	public static void tick(Minecraft mc) {
		ticks++;
		if (signingIn && ticks % 30 == 0 && mc.level != null) {
			mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.literal("Use the browser window to sign in. Then pick a site here again."), false);
		}
		if (ticks == 40) {
			TvBrowser.tidy();
		}
		TvRoom.tick(mc);
		if (ticks % 30 == 0 && question() && TvRoom.open() && mc.level != null && !(mc.screen instanceof TvScreen)) {
			mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.literal("Watch Together: the page asks about cookies. Open Watch Together and answer, then it goes on."), false);
		}
		if (!Settings.TV.enabled) {
			if (browser != null) {
				close();
			}
			return;
		}
		TvBrowser b = browser;
		if (b == null || !b.open()) {
			return;
		}
		// Welt verlassen: kurz weiterlaufen (Serverwechsel), dann zu
		away = mc.level == null ? away + 1 : 0;
		if (away > 60 * 20) {
			away = 0;
			close();
			return;
		}
		int q = wide();
		if (q != size) {
			size = q;
			b.size(wide);
		}
		if (ticks % 8 == 0) {
			b.eval(ask(loud(mc))).thenAccept(Tv::read);
		}
		follow();
	}

	private static void read(String s) {
		if (s.isEmpty()) {
			return;
		}
		try {
			JsonObject o = JsonParser.parseString(s).getAsJsonObject();
			now = new Now(o.get("u").getAsString(), o.get("t").getAsString(), o.get("m").getAsBoolean(), o.get("p").getAsDouble(), o.get("d").getAsDouble(), o.get("o").getAsBoolean(), o.get("w").getAsBoolean());
			nowAt = System.currentTimeMillis();
			blank = now.url.startsWith("about:") ? blank + 1 : 0;
			if (blank == 6 && !first.isEmpty() && browser != null) { // leere Seite statt der gewuenschten
				browser.go(first);
			}
			watchLogin();
			if (System.currentTimeMillis() > asking) {
				full = o.has("f") && o.get("f").getAsBoolean();
			}
			loading = o.has("b") && o.get("b").getAsBoolean();
			question = o.has("q") && o.get("q").getAsBoolean();
			boolean stopped = o.has("e") && o.get("e").getAsBoolean();
			if (stopped) {
				status = signed ? "YouTube stopped this video. Pick another one or try again later." : STOPPED;
			} else if (status.startsWith("YouTube stopped")) {
				status = "";
			}
			if (o.has("r") && o.get("r").isJsonArray()) {
				var a = o.getAsJsonArray("r");
				part = new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat()};
			} else {
				part = null;
			}
		} catch (RuntimeException ignored) {
			// Seite laedt gerade
		}
	}

	/** Lautstaerke 0..1: Regler, und am Bildschirm in der Welt leiser mit der Entfernung. */
	private static float loud(Minecraft mc) {
		float v = Settings.TV_VOLUME.get() / 100f;
		v *= v; // wie ein normaler Lautstaerke-Regler
		TvWindow.Place place = TvWindow.place;
		if (Settings.TV_WHERE.get() == 1 && place != null && Settings.TV_DISTANCE.bool()) {
			if (mc.player == null || mc.level != place.level()) {
				return 0;
			}
			double d = Math.sqrt(mc.player.distanceToSqr(place.x(), place.y(), place.z())), full = 5 + TvWindow.size();
			v *= (float) Math.max(0, Math.min(1, 1 - (d - full) / 28));
		}
		return v;
	}

	// ---------- gleichzeitig schauen ----------

	/** Stand des Gastgebers uebernehmen. */
	static void want(Now n) {
		want = n;
		wantAt = System.currentTimeMillis();
		if (signingIn) { // in Ruhe anmelden lassen, danach geht es dort weiter
			signUrl = n.url.isEmpty() ? signUrl : at(n);
		} else if (!n.url.isEmpty() && browser != null && !same(n.url, now.url)) {
			browser.go(at(n));
		} else if (browser == null && !n.url.isEmpty()) {
			open(at(n));
		}
	}

	private static long jumpAt, lostAt;
	/** Die Seite des Gastgebers, auf der ich schon war; und das Lied, das ich schon gestartet habe. */
	private static String met = "", pressed = "";
	/** Die Seite fragt gerade nach Cookies: das beantwortet jeder selbst, vorher spielt sie nichts ab. */
	private static volatile boolean question;

	/** Ohne Anmeldung spielt YouTube nur die ersten Sekunden. */
	static final String STOPPED = "YouTube only plays on when you are signed in";
	private static boolean signed;

	static boolean question() {
		return question && browser != null;
	}

	/** Adresse gleich mit der richtigen Stelle: spart das Spulen nach dem Laden. */
	private static String at(Now n) {
		return n.dur > 0 && n.pos > 5 && n.url.startsWith("https://www.youtube.com/watch?") ? n.url + "&t=" + (int) (n.pos + (n.on ? 3 : 0)) + "s" : n.url;
	}

	/** Dieselbe Seite? (Zusaetze wie Playlist oder Zeit sind egal) */
	static boolean same(String a, String b) {
		return TvRoom.clean(a).equals(TvRoom.clean(b));
	}

	private static void follow() {
		Now w = want;
		long t = System.currentTimeMillis();
		if (w == null || !TvRoom.open() || TvRoom.mine() || question) { // erst die Frage der Seite, dann geht es weiter
			lostAt = 0;
			return;
		}
		if (!same(w.url, now.url)) {
			if (!met.equals(w.url) || login(now) || !now.url.startsWith("https://")) {
				lostAt = 0;
			} else if (lostAt == 0) {
				lostAt = t;
			} else if (t - lostAt > 8000 && browser != null) { // verklickt: zurueck zu dem, was alle sehen
				lostAt = 0;
				browser.go(at(w));
			}
			return;
		}
		met = w.url;
		lostAt = 0;
		if (w.on && !now.on && browser != null && !pressed.equals(w.url) && site(w.url).equals("spotify.com")) { // Spotify faengt auf der Seite eines Lieds nicht von selbst an
			pressed = w.url;
			CompletableFuture.delayedExecutor(2500, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
				TvBrowser b = browser;
				if (b != null && !now.on) {
					b.eval("document.querySelector('[data-testid=\"action-bar-row\"] [data-testid=\"play-button\"]')?.click()");
				}
			});
		}
		double target = w.on ? w.pos + (t - wantAt) / 1000.0 : w.pos;
		if (loading || t - jumpAt < 7000 && !(t - jumpAt > 2500 && now.media && Math.abs(target - position()) < 15)) { // nicht mitten im Laden weiterspulen
			return;
		}
		if (!now.media || t - seekAt < 1800) {
			return;
		}
		boolean far = w.dur > 0 && now.dur > 0 && Math.abs(w.dur - now.dur) < 2 && Math.abs(target - position()) > 1.3 && target < now.dur - 1; // waehrend einer Werbung passt die Laenge nicht: in Ruhe lassen
		if (far || now.on != w.on && (w.dur == 0 || Math.abs(w.dur - now.dur) < 2)) {
			Now there = new Now(w.url, w.title, true, target, w.dur, w.on, false);
			if (far && Math.abs(target - position()) > 40 && browser != null && !at(there).equals(w.url)) {
				jumpAt = t; // weiter Sprung: dort neu oeffnen geht schneller als spulen
				browser.go(at(there));
				return;
			}
			lead = far && w.on && t - seekAt < 12000 ? Math.max(0.25, Math.min(4, lead + target - position())) : 0.25;
			seekAt = t;
			seek(far ? target + (w.on ? lead : 0) : Double.NaN, w.on);
		}
	}

	// ---------- Bild ----------

	/** Einmal je gezeichnetem Bild: fertiges Bild zeigen, naechstes nebenbei auspacken. */
	private static void picture(Minecraft mc) {
		if (job != null && job.isDone()) {
			boolean ok = !job.isCompletedExceptionally() && job.join();
			job = null;
			if (ok) {
				front ^= 1;
				TEX[front].upload();
				has = true;
			}
		}
		byte[] j = newest;
		long now = System.nanoTime();
		if (job != null || j == null || browser == null || now - taken < 900_000_000L / fps()) {
			return;
		}
		taken = now;
		newest = null;
		browser.more();
		int[] d = measure(j);
		if (d == null) {
			return;
		}
		int back = front ^ 1, w = d[0], h = d[1];
		NativeImage img = TEX[back] == null ? null : TEX[back].getPixels();
		if (img == null || img.getWidth() != w || img.getHeight() != h) { // Schaerfe geaendert: das alte Bild bleibt zu sehen, bis das neue fertig ist
			TEX[back] = Gfx.picture(w, h);
			mc.getTextureManager().register(ID[back], TEX[back]);
			img = TEX[back].getPixels();
		}
		NativeImage to = img;
		if (img != null) {
			job = CompletableFuture.supplyAsync(() -> unpack(j, to, w, h), DECODE);
		}
	}

	/** Breite und Hoehe aus dem Kopf des JPEG. */
	private static int[] measure(byte[] b) {
		for (int i = 2; i + 9 < b.length; ) {
			int m = b[i + 1] & 0xFF;
			if (m >= 0xC0 && m <= 0xC2) {
				int h = (b[i + 5] & 0xFF) << 8 | b[i + 6] & 0xFF, w = (b[i + 7] & 0xFF) << 8 | b[i + 8] & 0xFF;
				return w < 16 || h < 16 || w > 4096 || h > 4096 ? null : new int[]{w, h};
			}
			i += 2 + ((b[i + 2] & 0xFF) << 8 | b[i + 3] & 0xFF);
		}
		return null;
	}

	private static boolean unpack(byte[] jpeg, NativeImage img, int w, int h) {
		ByteBuffer buf = MemoryUtil.memAlloc(jpeg.length);
		try (MemoryStack st = MemoryStack.stackPush()) {
			buf.put(jpeg).flip();
			IntBuffer iw = st.mallocInt(1), ih = st.mallocInt(1), c = st.mallocInt(1);
			ByteBuffer px = STBImage.stbi_load_from_memory(buf, iw, ih, c, 4);
			if (px == null) {
				return false;
			}
			try {
				if (iw.get(0) != w || ih.get(0) != h) {
					return false; // Groesse gerade geaendert
				}
				IntBuffer in = px.order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer();
				for (int y = 0, i = 0; y < h; y++) {
					for (int x = 0; x < w; x++) {
						int v = in.get(i++); // ABGR
						Gfx.pixel(img, x, y, 0xFF000000 | (v & 0xFF) << 16 | v & 0xFF00 | v >> 16 & 0xFF);
					}
				}
				return true;
			} finally {
				STBImage.stbi_image_free(px);
			}
		} finally {
			MemoryUtil.memFree(buf);
		}
	}

	/** Aktuelles Bild in dieser Flaeche; false = noch keins. */
	static boolean draw(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		picture(Minecraft.getInstance());
		if (!has) {
			return false;
		}
		seen = Math.max(seen, w * Minecraft.getInstance().getWindow().getGuiScale());
		Gfx.blit(g, ID[front], x, y, w, h);
		return true;
	}

	/** Der Browser laeuft schon, die Seite ist aber noch leer (beim ersten Mal ein paar Sekunden). */
	static boolean loading() {
		return running() && now.url.isEmpty() && status.isEmpty();
	}

	private static final float[] ALL = {0, 0, 1, 1};

	/** Der Teil der Seite, der ausserhalb vom Menue zu sehen ist: nur das Video. */
	private static float[] shown() {
		float[] p = part;
		return p == null || steering() || !Settings.TV_ONLY.bool() ? ALL : p;
	}

	/** Nur das Video (ohne die Seite drumherum), mittig in dieser Flaeche. */
	private static boolean drawPart(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		float[] p = shown();
		if (p == ALL) {
			return draw(g, x, y, w, h);
		}
		picture(Minecraft.getInstance());
		if (!has) {
			return false;
		}
		float pw = p[2] * PAGE_W, ph = p[3] * PAGE_H, k = Math.min(w / pw, h / ph);
		int dw = Math.max(1, Math.round(pw * k)), dh = Math.max(1, Math.round(ph * k)), fw = Math.round(PAGE_W * k), fh = Math.round(PAGE_H * k);
		seen = Math.max(seen, fw * Minecraft.getInstance().getWindow().getGuiScale() * Settings.TV_HUD.scale.get() / 100.0);
		Gfx.blitPart(g, ID[front], x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, p[0] * fw, p[1] * fh, fw, fh);
		return true;
	}

	/** Kleines Bild auf dem Bildschirm. */
	public static void hud(GuiGraphicsExtractor g, Minecraft mc) {
		boolean edit = HudEditorScreen.active;
		if (Settings.TV_WHERE.get() != 0 || mc.screen instanceof TvScreen || !edit && !running() && !signingIn && !(TvRoom.open() && !status.isEmpty())) {
			return;
		}
		HudSettings h = Settings.TV_HUD;
		int w = Settings.TV_WIDTH.get(), hh = Math.round(w * 9 / 16f), bar = Settings.TV_TITLE.bool() ? 14 : 0;
		HudRenderer.begin(g, h, w, hh + bar);
		Draw.roundedFill(g, 0, 0, w, hh + bar, 6, 0xE0101013);
		if (!(running() && !loading() && drawPart(g, 2, 2, w - 4, hh - (bar > 0 ? 2 : 4)))) {
			var f = mc.font;
			String s = !status.isEmpty() ? status : starting || loading() ? "Loading ..." : signingIn ? "Use the browser window to sign in" : "YouTube, Twitch, Spotify ...";
			Ui.icon(g, "play", w / 2 - 8, hh / 2 - 14, 16, 0xFFFFFFFF);
			Ui.textScaled(g, f, Ui.fit(f, s, w - 12), Ui.REG, (w - Ui.width(f, Ui.fit(f, s, w - 12)) * 0.85f) / 2, hh / 2f + 7, 0xB0FFFFFF, 0.85f);
		}
		if (bar > 0) {
			title(g, mc, 6, hh + 3, w - 12);
		}
		HudRenderer.end(g);
	}

	private static void title(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w) {
		var f = mc.font;
		int n = TvRoom.open() ? TvRoom.who().size() : 0;
		String who = n > 1 ? String.valueOf(n) : "";
		int r = who.isEmpty() ? 0 : Math.round(Ui.width(f, who) * 0.85f) + 12;
		Ui.textScaled(g, f, Ui.fit(f, running() ? title() : "Watch Together", (int) ((w - r) / 0.85f)), Ui.REG, x, y, 0xFFFFFFFF, 0.85f);
		if (r > 0) {
			Ui.icon(g, "users", x + w - r, y, 8, 0xC0FFFFFF);
			Ui.textScaled(g, f, who, Ui.REG, x + w - r + 11, y, 0xC0FFFFFF, 0.85f);
		}
		if (now.dur > 0) {
			Ui.fill(g, x, y + 9, w, 1, 0, 0x40FFFFFF);
			Ui.fill(g, x, y + 9, Math.max(1, (int) (w * Math.min(1, position() / now.dur))), 1, 0, 0xFFFFFFFF);
		}
	}

	// ---------- in der Welt ----------

	/** Bildschirm dort aufstellen, wo ich hinschaue: an die Wand, sonst frei vor mich. */
	static void put(Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			return;
		}
		double h = TvWindow.high();
		HitResult hit = mc.player.pick(12, 1, false);
		float yaw = Math.round(mc.player.getYRot() / 15f) * 15f + 180;
		if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
			Vec3 p = b.getLocation();
			Direction d = b.getDirection();
			if (d.getAxis().isHorizontal()) {
				TvWindow.place = new TvWindow.Place(p.x + d.getStepX() * 0.09, p.y - h / 2, p.z + d.getStepZ() * 0.09, d.toYRot(), mc.level);
			} else {
				TvWindow.place = new TvWindow.Place(p.x, d == Direction.UP ? p.y + 0.15 : p.y - h - 0.15, p.z, yaw, mc.level);
			}
		} else {
			Vec3 l = mc.player.getViewVector(1f), e = mc.player.getEyePosition();
			double far = 2 + TvWindow.size() * 0.8;
			TvWindow.place = new TvWindow.Place(e.x + l.x * far, e.y + l.y * far - h / 2, e.z + l.z * far, yaw, mc.level);
		}
	}

	static boolean placed(Minecraft mc) {
		return TvWindow.place != null && TvWindow.place.level() == mc.level;
	}

	/** Aus PetWorld.render: Kamera steht bei cam, pose ist an der Kamera. */
	static void world(PoseStack pose, MultiBufferSource src, Vec3 cam) {
		Minecraft mc = Minecraft.getInstance();
		if (pose == null || src == null || !TvWindow.here(mc)) {
			return;
		}
		TvWindow.frame(mc, cam);
		TvWindow.Place p = TvWindow.place;
		double d2 = (p.x() - cam.x) * (p.x() - cam.x) + (p.y() - cam.y) * (p.y() - cam.y) + (p.z() - cam.z) * (p.z() - cam.z);
		if (d2 > 96 * 96) {
			return;
		}
		if (!(mc.screen instanceof TvScreen) || steering()) {
			picture(mc);
		}
		float w = TvWindow.size() / 2f, h = TvWindow.high(), e = TvWindow.edge();
		seen = Math.max(seen, 2 * w / shown()[2] * WorldLabels.perBlock(mc, TvWindow.distance(cam)));
		pose.pushPose();
		pose.translate(p.x() - cam.x, p.y() - cam.y, p.z() - cam.z);
		pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-p.yaw()));
		int light = Gfx.lightAt(mc.level, BlockPos.containing(p.x(), p.y() + h / 2, p.z()));
		Emit out = new Emit(src.getBuffer(Gfx.meshType()), pose.last());
		box(out, -w - e, -e, -0.06f, w + e, h + e, 0.02f, 0xFF16161A, Math.max(light, 0x600060));
		TvWindow.draw(pose.last(), src.getBuffer(Gfx.meshType()));
		if (has) {
			VertexConsumer v = src.getBuffer(Gfx.pictureType(ID[front]));
			PoseStack.Pose at = pose.last();
			float[] c = shown();
			float r = c[2] / c[3], x = r >= 1 ? w : w * r, y = r >= 1 ? h * (1 - 1 / r) / 2 : 0; // andere Form: Rand bleibt schwarz
			corner(v, at, -x, h - y, c[0], c[1]);
			corner(v, at, -x, y, c[0], c[1] + c[3]);
			corner(v, at, x, y, c[0] + c[2], c[1] + c[3]);
			corner(v, at, x, h - y, c[0] + c[2], c[1]);
		}
		pose.popPose();
		if (src instanceof MultiBufferSource.BufferSource b) {
			b.endBatch(Gfx.meshType());
			if (has) {
				b.endBatch(Gfx.pictureType(ID[front]));
			}
		}
	}

	// ---------- mit dem Fadenkreuz bedienen ----------

	private static boolean aimed;
	private static long aimedAt;
	private static int zone;

	static boolean aimed() {
		return aimed;
	}

	/** Gerade mit der Maus auf dem Bildschirm in der Welt (dann ist die ganze Seite zu sehen). */
	private static boolean steering() {
		return Minecraft.getInstance().screen instanceof TvScreen s && s.inWorld;
	}

	/** Welche Stelle der Seite (0..1) liegt unter diesem Bildpunkt? null = daneben. */
	static double[] at(Minecraft mc, double sx, double sy, int w, int h) {
		double[] l = has ? TvWindow.local(mc, sx / w, sy / h) : null;
		if (l == null) {
			return null;
		}
		double hw = TvWindow.size() / 2, hh = TvWindow.high();
		float[] c = shown();
		double r = c[2] / c[3], x = r >= 1 ? hw : hw * r, y = r >= 1 ? hh * (1 - 1 / r) / 2 : 0;
		double u = (l[0] + x) / (2 * x), v = (hh - y - l[1]) / (hh - 2 * y);
		if (u < 0 || u > 1 || v < 0 || v > 1) {
			return null;
		}
		return new double[]{c[0] + u * c[2], c[1] + v * c[3], l[2]};
	}

	/** Vor jedem Tick: zeigt das Fadenkreuz auf den Bildschirm? Dann wird aus einem Klick die Maus statt Abbauen oder Benutzen. */
	static void aim(Minecraft mc) {
		boolean on = TvWindow.dragging() && mc.screen == null;
		int z = 0;
		if (!on && mc.screen == null && !mc.options.hideGui && TvWindow.here(mc)) {
			double[] p = TvWindow.local(mc, 0.5, 0.5);
			z = TvWindow.zone(p);
			if (z != TvWindow.NONE) {
				HitResult b = mc.player.pick(p[2], 1f, false);
				on = b.getType() == HitResult.Type.MISS || b.getLocation().distanceTo(mc.player.getEyePosition(1f)) > p[2] - 0.2;
			}
		}
		if (on && (!aimed || z != zone && !TvWindow.dragging())) {
			aimedAt = System.currentTimeMillis();
		}
		zone = TvWindow.dragging() ? zone : z;
		aimed = on;
		if (!on) {
			return;
		}
		net.minecraft.client.KeyMapping click = null;
		for (net.minecraft.client.KeyMapping k : new net.minecraft.client.KeyMapping[]{mc.options.keyAttack, mc.options.keyUse}) {
			while (k.consumeClick()) {
				click = k;
			}
			k.setDown(false);
		}
		if (click == null || TvWindow.dragging() || TvWindow.grab(mc, 0.5, 0.5, click, false)) {
			return;
		}
		mc.setScreen(new TvScreen(null, true));
	}

	private static final String[] ARROW = {"#", "##", "#o#", "#oo#", "#ooo#", "#oooo#", "#ooooo#", "#oooooo#", "#ooooooo#", "#ooooo####", "#oo#oo#", "#o# #oo#", "##  #oo#", "     ##"};

	static boolean pointing() {
		return aimed || steering();
	}

	/** Statt des Fadenkreuzes: Mauszeiger, dazu kurz der Hinweis. true = gezeichnet. */
	static boolean pointer(GuiGraphicsExtractor g, int cx, int cy) {
		if (steering()) {
			return true; // der echte Mauszeiger ist da
		}
		if (!aimed) {
			return false;
		}
		Gfx.push(g);
		Gfx.translate(g, cx, cy);
		Gfx.scale(g, 0.75f);
		boolean arrows = TvWindow.arrows(g);
		for (int y = 0; !arrows && y < ARROW.length; y++) {
			String s = ARROW[y];
			for (int x = 0, e; x < s.length(); x = e) {
				for (e = x + 1; e < s.length() && s.charAt(e) == s.charAt(x); e++) {
				}
				if (s.charAt(x) != ' ') {
					g.fill(x, y, e, y + 1, s.charAt(x) == '#' ? 0xFF101013 : 0xFFFFFFFF);
				}
			}
		}
		Gfx.pop(g);
		boolean guest = zone == TvWindow.PAGE && !TvRoom.steer();
		if (!TvWindow.dragging() && System.currentTimeMillis() - aimedAt < 2500) {
			hint(g, guest ? TvRoom.host() + " controls the video" : TvWindow.hint(), cx, cy + 18);
		}
		return true;
	}

	static void hint(GuiGraphicsExtractor g, String s, int cx, int y) {
		var f = Minecraft.getInstance().font;
		int w = Ui.width(f, s) + 18;
		Ui.fill(g, cx - w / 2, y, w, 18, 9, 0xC0101013);
		Ui.center(g, f, s, cx, y + 5, 0xFFFFFFFF);
	}

	private static void corner(VertexConsumer v, PoseStack.Pose at, float x, float y, float u, float t) {
		v.addVertex(at, x, y, 0.03f).setColor(0xFFFFFFFF).setUv(u, t).setLight(0xF000F0);
	}

	static void box(Emit o, float x0, float y0, float z0, float x1, float y1, float z1, int c, int light) {
		float[][] f = {
				{x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1}, {x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, -1},
				{x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0}, {x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0},
				{x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0}, {x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0}};
		for (float[] q : f) {
			for (int i = 0; i < 4; i++) {
				o.put(q[i * 3], q[i * 3 + 1], q[i * 3 + 2], c, 0.5f, 0.5f, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, light, q[12], q[13], q[14]);
			}
		}
	}

}
