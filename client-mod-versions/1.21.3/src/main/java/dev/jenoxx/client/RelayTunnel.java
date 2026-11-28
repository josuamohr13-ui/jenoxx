package dev.jenoxx.client;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

/**
 * Welt-Hosting ohne Port-Freigabe: die Minecraft-Verbindung laeuft als WebSocket ueber den JenoXx Friend Server.
 * <ul>
 * <li>Host: haelt eine Steuer-Verbindung; fuer jeden Spieler kommt "OPEN id", dann wird der lokale Welt-Port
 *     mit einer Daten-Verbindung verbunden.</li>
 * <li>Spieler: oeffnet einen lokalen Port (127.0.0.1) und Minecraft verbindet sich dorthin; alles wird zum Host getunnelt.</li>
 * </ul>
 * Funktioniert nur zwischen JenoXx-Spielern. Adressen haben die Form "relay:&lt;code&gt;".
 */
public final class RelayTunnel {
	public static final String PREFIX = "relay:";
	private static final int CHUNK = 32 * 1024;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

	private static volatile WebSocket hostCtrl;
	private static volatile String hostCode;
	private static volatile int hostPort;
	private static volatile String hostState = "";

	private RelayTunnel() {}

	public static boolean isRelay(String address) {
		return address != null && address.startsWith(PREFIX);
	}

	/** Basis-URL fuer Relay-Verbindungen (ws/wss, ohne Pfad). */
	private static String base() {
		return FriendClient.serverBase();
	}

	// ------------------------------------------------------------------ Host

	public static String hostState() {
		return hostState;
	}

	public static boolean hostActive() {
		return hostCtrl != null && hostCode != null;
	}

	public static String hostAddress() {
		return hostActive() ? PREFIX + hostCode : null;
	}

	/** Vom FriendClient, sobald der Server einen Relay-Code geschickt hat. */
	public static void startHost(String code, int port) {
		stopHost();
		String base = base();
		if (base == null) {
			hostState = "No friend server - relay not available.";
			return;
		}
		hostCode = code;
		hostPort = port;
		hostState = "Connecting to the JenoXx relay...";
		HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(8))
				.buildAsync(URI.create(base + "/relay/host?code=" + code), new WebSocket.Listener() {
					private final StringBuilder buf = new StringBuilder();

					@Override
					public void onOpen(WebSocket ws) {
						hostCtrl = ws;
						hostState = "ok";
						ws.request(1);
					}

					@Override
					public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
						buf.append(data);
						if (last) {
							String msg = buf.toString();
							buf.setLength(0);
							if (msg.startsWith("OPEN\t")) {
								String id = msg.substring(5).trim();
								Thread t = new Thread(() -> openHostStream(code, id), "JenoXx-Relay-Host-" + id);
								t.setDaemon(true);
								t.start();
							}
						}
						ws.request(1);
						return null;
					}

					@Override
					public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
						if (hostCtrl == ws) {
							hostCtrl = null;
							hostState = "Relay disconnected.";
						}
						return null;
					}

					@Override
					public void onError(WebSocket ws, Throwable error) {
						if (hostCtrl == ws || hostCtrl == null) {
							hostCtrl = null;
							hostState = "Relay not reachable.";
						}
					}
				}).exceptionally(e -> {
					hostState = "Relay not reachable.";
					return null;
				});
	}

	public static void stopHost() {
		WebSocket ws = hostCtrl;
		hostCtrl = null;
		hostCode = null;
		hostState = "";
		if (ws != null) {
			try {
				ws.sendClose(WebSocket.NORMAL_CLOSURE, "stop");
			} catch (Exception ignored) {
				// egal
			}
		}
	}

	/** Haelt die Steuer-Verbindung wach (vom FriendClient-Tick). */
	public static void ping() {
		WebSocket ws = hostCtrl;
		if (ws != null) {
			ws.sendText("PING", true);
		}
	}

	private static void openHostStream(String code, String id) {
		Socket local = null;
		try {
			local = new Socket(InetAddress.getLoopbackAddress(), hostPort);
			local.setTcpNoDelay(true);
			pipe(local, URI.create(base() + "/relay/data?code=" + code + "&id=" + id));
		} catch (Exception e) {
			close(local);
		}
	}

	// ------------------------------------------------------------------ Spieler

	/**
	 * Oeffnet einen lokalen Port, der zur Welt hinter dem Relay-Code fuehrt.
	 *
	 * @return "127.0.0.1:port" fuer Minecraft
	 */
	/** Fragt den Friend Server, ob der Host gerade erreichbar ist (vor dem Verlassen der eigenen Welt). */
	public static boolean hostOnline(String code) {
		try {
			String http = base().replaceFirst("^ws", "http");
			java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder(URI.create(http + "/relay/status?code=" + code))
					.timeout(Duration.ofSeconds(8)).GET().build();
			int status = HTTP.send(req, java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode();
			// 404 = Host nicht verbunden; alte Server ohne /relay/status nicht blockieren
			return status != 404;
		} catch (Exception e) {
			return true;
		}
	}

	public static String joinLocal(String relayAddress) throws Exception {
		String code = relayAddress.substring(PREFIX.length()).trim();
		if (!code.matches("[a-f0-9]{24}")) {
			throw new IllegalArgumentException("invalid relay code");
		}
		if (base() == null) {
			throw new IllegalStateException("no friend server");
		}
		if (!hostOnline(code)) {
			throw new IllegalStateException("host offline");
		}
		ServerSocket server = new ServerSocket(0, 4, InetAddress.getLoopbackAddress());
		server.setSoTimeout((int) TimeUnit.MINUTES.toMillis(2));
		Thread t = new Thread(() -> {
			// Minecraft verbindet sich hierher; jede Verbindung bekommt einen eigenen Tunnel.
			try (server) {
				while (true) {
					Socket s = server.accept();
					s.setTcpNoDelay(true);
					Thread p = new Thread(() -> {
						try {
							pipe(s, URI.create(base() + "/relay/join?code=" + code));
						} catch (Exception e) {
							close(s);
						}
					}, "JenoXx-Relay-Join");
					p.setDaemon(true);
					p.start();
				}
			} catch (Exception ignored) {
				// Zeit abgelaufen oder geschlossen
			}
		}, "JenoXx-Relay-Listen");
		t.setDaemon(true);
		t.start();
		return "127.0.0.1:" + server.getLocalPort();
	}

	// ------------------------------------------------------------------ gemeinsam

	/** Verbindet einen TCP-Socket in beide Richtungen mit einer WebSocket-Verbindung (blockiert bis zum Ende). */
	private static void pipe(Socket socket, URI uri) throws Exception {
		OutputStream toSocket = socket.getOutputStream();
		CompletableFuture<Void> done = new CompletableFuture<>();
		WebSocket ws = HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10)).buildAsync(uri, new WebSocket.Listener() {
			@Override
			public void onOpen(WebSocket w) {
				w.request(1);
			}

			@Override
			public CompletionStage<?> onBinary(WebSocket w, ByteBuffer data, boolean last) {
				try {
					byte[] b = new byte[data.remaining()];
					data.get(b);
					toSocket.write(b);
					toSocket.flush();
				} catch (Exception e) {
					done.complete(null);
				}
				w.request(1);
				return null;
			}

			@Override
			public CompletionStage<?> onClose(WebSocket w, int status, String reason) {
				done.complete(null);
				return null;
			}

			@Override
			public void onError(WebSocket w, Throwable error) {
				done.complete(null);
			}
		}).get(15, TimeUnit.SECONDS);

		Thread up = new Thread(() -> {
			byte[] buf = new byte[CHUNK];
			try {
				InputStream in = socket.getInputStream();
				int n;
				while (!done.isDone() && (n = in.read(buf)) >= 0) {
					if (n > 0) {
						ws.sendBinary(ByteBuffer.wrap(buf, 0, n).asReadOnlyBuffer(), true).get(30, TimeUnit.SECONDS);
					}
				}
			} catch (Exception ignored) {
				// Ende
			}
			done.complete(null);
		}, "JenoXx-Relay-Up");
		up.setDaemon(true);
		up.start();
		try {
			done.get();
		} finally {
			close(socket);
			try {
				ws.sendClose(WebSocket.NORMAL_CLOSURE, "done");
			} catch (Exception ignored) {
				// egal
			}
			ws.abort();
		}
	}

	private static void close(Socket s) {
		if (s != null) {
			try {
				s.close();
			} catch (Exception ignored) {
				// egal
			}
		}
	}
}
