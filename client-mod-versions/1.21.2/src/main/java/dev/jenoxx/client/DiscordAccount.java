package dev.jenoxx.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Discord-Rolle fuer JenoXx+ ohne Verbinden: Die Discord-App auf dem PC sagt jedem Spiel, wer angemeldet ist (dieselbe
 * Schnittstelle wie "Spielt gerade ..."). Gefragt wird nur, wer JenoXx+ hat und noch nicht verbunden ist; an unseren Server
 * gehen nur die Discord-ID und der Name. Ein Zugang zum Discord-Konto entsteht dabei nicht.
 */
final class DiscordAccount {
	record User(String id, String name) {}

	/** Offene Leitung zur Discord-App und wer dort angemeldet ist. */
	record Line(Pipe pipe, User user) {}

	record Frame(int op, String text) {}

	/** Bei dieser Leitung mit dem Suchen anfangen (Tests nehmen eine eigene). */
	static int first;

	/** Discord laeuft, gehoert aber einem anderen Windows-Konto: dann laesst Windows das Spiel nicht daran. */
	static volatile boolean foreign;

	private static final AtomicBoolean BUSY = new AtomicBoolean();
	private static volatile long nextTry;
	private static volatile int tries;

	private DiscordAccount() {}

	/** Nach jeder Nachricht ueber JenoXx+ sofort neu versuchen (Kauf, Geschenk, Anmeldung). */
	static void reset() {
		nextTry = 0;
		tries = 0;
	}

	/** Jeden Tick: ist die Discord-App erst spaeter offen, klappt es eben dann. */
	static void tick() {
		if (!Settings.PLUS_DISCORD.bool() || !Plus.wantsDiscord() || !FriendClient.connected() || System.currentTimeMillis() < nextTry) {
			return;
		}
		nextTry = System.currentTimeMillis() + (tries++ < 5 ? 60_000L : 600_000L);
		find(false, null);
	}

	/** Knopf auf der JenoXx+ Seite: das Konto nehmen, das jetzt in Discord angemeldet ist. */
	static void choose(Runnable notFound) {
		find(true, notFound);
	}

	private static void find(boolean replace, Runnable notFound) {
		String app = Plus.discordApp();
		if (app.isEmpty() || !BUSY.compareAndSet(false, true)) {
			return;
		}
		Thread t = new Thread(() -> {
			try {
				User u = ask(app);
				if (u != null) {
					FriendClient.send("DISCORD", u.id(), FriendClient.b64(u.name()), replace ? "1" : "0");
				} else if (notFound != null) {
					notFound.run();
				}
			} catch (RuntimeException e) {
				JenoXxClient.LOGGER.debug("Discord", e);
			} finally {
				BUSY.set(false);
			}
		}, "JenoXx-Discord");
		t.setDaemon(true);
		t.start();
	}

	/** Fragt die Discord-App. null = nicht offen. */
	static User ask(String app) {
		Line l = connect(app);
		if (l == null) {
			return null;
		}
		try (Pipe p = l.pipe()) {
			return l.user();
		} catch (IOException e) {
			return l.user();
		}
	}

	/** Meldet sich bei der Discord-App an und laesst die Leitung offen. null = Discord ist nicht offen. */
	static Line connect(String app) {
		boolean windows = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
		for (int i = first; i < 10; i++) {
			Pipe p = null;
			try {
				p = windows ? new WindowsPipe(i) : UnixPipe.open(i);
				User u = p == null ? null : hello(p, app);
				if (u != null) {
					foreign = false;
					return new Line(p, u);
				}
			} catch (IOException | RuntimeException e) {
				// diese Leitung gibt es nicht: naechste
			}
			if (p != null) {
				try {
					p.close();
				} catch (IOException e) {
					// schon zu
				}
			}
		}
		foreign = windows && denied();
		return null;
	}

	private static boolean denied() {
		for (int i = first; i < 10; i++) {
			try (var c = Files.newByteChannel(Path.of("\\\\.\\pipe\\discord-ipc-" + i), java.nio.file.StandardOpenOption.READ, java.nio.file.StandardOpenOption.WRITE)) {
				return false;
			} catch (java.nio.file.AccessDeniedException e) {
				return true;
			} catch (IOException | RuntimeException e) {
				// diese Leitung gibt es nicht
			}
		}
		return false;
	}

	static void write(Pipe p, int op, String text) throws IOException {
		byte[] body = text.getBytes(StandardCharsets.UTF_8);
		p.write(ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN).putInt(op).putInt(body.length).put(body).array());
	}

	static Frame read(Pipe p) throws IOException {
		ByteBuffer head = ByteBuffer.wrap(p.read(8)).order(ByteOrder.LITTLE_ENDIAN);
		int op = head.getInt(), len = head.getInt();
		if (len < 0 || len > 65536) {
			throw new IOException("Discord");
		}
		return new Frame(op, new String(p.read(len), StandardCharsets.UTF_8));
	}

	private static User hello(Pipe p, String app) throws IOException {
		write(p, 0, "{\"v\":1,\"client_id\":\"" + app + "\"}");
		Frame f = read(p);
		if (f.op() != 1) {
			return null;
		}
		JsonObject o = JsonParser.parseString(f.text()).getAsJsonObject();
		if (!o.has("data") || !o.get("data").isJsonObject() || !o.getAsJsonObject("data").has("user")) {
			return null;
		}
		JsonObject u = o.getAsJsonObject("data").getAsJsonObject("user");
		String id = u.get("id").getAsString();
		String name = u.has("global_name") && !u.get("global_name").isJsonNull() ? u.get("global_name").getAsString()
				: u.has("username") ? u.get("username").getAsString() : "Discord";
		return id.matches("\\d{15,22}") ? new User(id, name) : null;
	}

	interface Pipe extends AutoCloseable {
		void write(byte[] b) throws IOException;

		byte[] read(int n) throws IOException;

		@Override
		void close() throws IOException;
	}

	private static final class WindowsPipe implements Pipe {
		private final RandomAccessFile f;

		WindowsPipe(int i) throws IOException {
			f = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
		}

		@Override
		public void write(byte[] b) throws IOException {
			f.write(b);
		}

		@Override
		public byte[] read(int n) throws IOException {
			byte[] b = new byte[n];
			f.readFully(b);
			return b;
		}

		@Override
		public void close() throws IOException {
			f.close();
		}
	}

	/** macOS und Linux (auch Flatpak und Snap). */
	private record UnixPipe(SocketChannel ch) implements Pipe {
		static Pipe open(int i) throws IOException {
			for (String env : new String[] {"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP", ""}) {
				String dir = env.isEmpty() ? "/tmp" : System.getenv(env);
				if (dir == null) {
					continue;
				}
				for (String sub : new String[] {"", "app/com.discordapp.Discord", "snap.discord"}) {
					Path s = Path.of(dir, sub, "discord-ipc-" + i);
					if (Files.exists(s)) {
						SocketChannel ch = SocketChannel.open(StandardProtocolFamily.UNIX);
						ch.connect(UnixDomainSocketAddress.of(s));
						return new UnixPipe(ch);
					}
				}
			}
			return null;
		}

		@Override
		public void write(byte[] b) throws IOException {
			ByteBuffer d = ByteBuffer.wrap(b);
			while (d.hasRemaining()) {
				ch.write(d);
			}
		}

		@Override
		public byte[] read(int n) throws IOException {
			ByteBuffer d = ByteBuffer.allocate(n);
			while (d.hasRemaining()) {
				if (ch.read(d) < 0) {
					throw new IOException("closed");
				}
			}
			return d.array();
		}

		@Override
		public void close() throws IOException {
			ch.close();
		}
	}
}
