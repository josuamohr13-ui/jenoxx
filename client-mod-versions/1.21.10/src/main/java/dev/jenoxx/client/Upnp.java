package dev.jenoxx.client;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Minimales UPnP (IGD): Port am Router oeffnen/schliessen und die oeffentliche IP abfragen. Nur Java-Bordmittel. */
public final class Upnp {
	private static String controlUrl;
	private static String serviceType;
	private static String localIp;

	private Upnp() {}

	/** Sucht den Router und oeffnet den TCP-Port. Gibt die oeffentliche IP zurueck. */
	public static String open(int port) throws Exception {
		discover();
		soap("AddPortMapping", "<NewRemoteHost></NewRemoteHost><NewExternalPort>" + port + "</NewExternalPort>"
				+ "<NewProtocol>TCP</NewProtocol><NewInternalPort>" + port + "</NewInternalPort>"
				+ "<NewInternalClient>" + localIp + "</NewInternalClient><NewEnabled>1</NewEnabled>"
				+ "<NewPortMappingDescription>JenoXx Client</NewPortMappingDescription><NewLeaseDuration>0</NewLeaseDuration>");
		String r = soap("GetExternalIPAddress", "");
		Matcher m = Pattern.compile("<NewExternalIPAddress>([^<]+)</NewExternalIPAddress>").matcher(r);
		return m.find() ? m.group(1).trim() : null;
	}

	public static void close(int port) {
		try {
			if (controlUrl != null) {
				soap("DeletePortMapping", "<NewRemoteHost></NewRemoteHost><NewExternalPort>" + port
						+ "</NewExternalPort><NewProtocol>TCP</NewProtocol>");
			}
		} catch (Exception ignored) {
			// Router weg: egal
		}
	}

	public static String localIp() {
		if (localIp != null) {
			return localIp;
		}
		try (DatagramSocket s = new DatagramSocket()) {
			s.connect(InetAddress.getByName("8.8.8.8"), 53); // sendet nichts, ermittelt nur die eigene LAN-Adresse
			return s.getLocalAddress().getHostAddress();
		} catch (Exception e) {
			return "127.0.0.1";
		}
	}

	private static void discover() throws Exception {
		if (controlUrl != null) {
			return;
		}
		String location = null;
		try (DatagramSocket s = new DatagramSocket()) {
			s.setSoTimeout(3000);
			String req = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nST: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n"
					+ "MAN: \"ssdp:discover\"\r\nMX: 2\r\n\r\n";
			byte[] data = req.getBytes(StandardCharsets.US_ASCII);
			s.send(new DatagramPacket(data, data.length, new InetSocketAddress("239.255.255.250", 1900)));
			byte[] buf = new byte[2048];
			long until = System.currentTimeMillis() + 3000;
			while (location == null && System.currentTimeMillis() < until) {
				DatagramPacket p = new DatagramPacket(buf, buf.length);
				try {
					s.receive(p);
				} catch (SocketTimeoutException e) {
					break;
				}
				String resp = new String(p.getData(), 0, p.getLength(), StandardCharsets.US_ASCII);
				Matcher m = Pattern.compile("(?im)^location:\\s*(\\S+)").matcher(resp);
				if (m.find()) {
					location = m.group(1);
				}
			}
		}
		if (location == null) {
			throw new IllegalStateException("No UPnP router found");
		}
		String xml = get(location);
		Matcher svc = Pattern.compile("<service>(.*?)</service>", Pattern.DOTALL).matcher(xml);
		while (svc.find()) {
			String block = svc.group(1);
			Matcher type = Pattern.compile("<serviceType>([^<]+)</serviceType>").matcher(block);
			Matcher ctrl = Pattern.compile("<controlURL>([^<]+)</controlURL>").matcher(block);
			if (type.find() && ctrl.find()) {
				String t = type.group(1).trim();
				if (t.contains("WANIPConnection") || t.contains("WANPPPConnection")) {
					serviceType = t;
					controlUrl = URI.create(location).resolve(ctrl.group(1).trim()).toString();
					break;
				}
			}
		}
		if (controlUrl == null) {
			throw new IllegalStateException("Router does not support port opening");
		}
		URL u = URI.create(location).toURL();
		try (DatagramSocket s = new DatagramSocket()) {
			s.connect(InetAddress.getByName(u.getHost()), 1900);
			localIp = s.getLocalAddress().getHostAddress();
		}
	}

	private static String get(String url) throws Exception {
		HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
		c.setConnectTimeout(4000);
		c.setReadTimeout(4000);
		try (InputStream in = c.getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static String soap(String action, String args) throws Exception {
		String body = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" "
				+ "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:" + action + " xmlns:u=\""
				+ serviceType + "\">" + args + "</u:" + action + "></s:Body></s:Envelope>";
		HttpURLConnection c = (HttpURLConnection) URI.create(controlUrl).toURL().openConnection();
		c.setConnectTimeout(4000);
		c.setReadTimeout(6000);
		c.setDoOutput(true);
		c.setRequestMethod("POST");
		c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"");
		c.setRequestProperty("SOAPAction", "\"" + serviceType + "#" + action + "\"");
		try (OutputStream o = c.getOutputStream()) {
			o.write(body.getBytes(StandardCharsets.UTF_8));
		}
		int code = c.getResponseCode();
		InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
		ByteArrayOutputStream bo = new ByteArrayOutputStream();
		if (in != null) {
			in.transferTo(bo);
		}
		String resp = bo.toString(StandardCharsets.UTF_8);
		if (code >= 400) {
			throw new IllegalStateException("Router refused (" + code + ")");
		}
		return resp;
	}
}
