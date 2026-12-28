package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Bild des Servers, auf dem man gerade spielt: aus der Server-Liste, sonst einmal beim Server erfragt. */
final class ServerIcon {
	private static final ResourceLocation UNKNOWN = ResourceLocation.withDefaultNamespace("textures/misc/unknown_server.png");
	private static String of = "";
	private static ResourceLocation icon;
	private static volatile byte[] asked;
	private static int counter;

	private ServerIcon() {}

	static ResourceLocation get(Minecraft mc) {
		ServerData s = mc.getCurrentServer();
		if (s == null) {
			return UNKNOWN;
		}
		if (!s.ip.equals(of)) {
			of = s.ip;
			asked = null;
			set(mc, s.getIconBytes());
			if (icon == null) {
				String address = s.ip;
				Thread t = new Thread(() -> {
					byte[] b = ServerPreview.iconOf(address);
					if (address.equals(of)) {
						asked = b;
					}
				}, "JenoXx-ServerIcon");
				t.setDaemon(true);
				t.start();
			}
		}
		byte[] b = asked;
		if (b != null) {
			asked = null;
			set(mc, b);
		}
		return icon != null ? icon : UNKNOWN;
	}

	private static void set(Minecraft mc, byte[] png) {
		if (icon != null) {
			mc.getTextureManager().release(icon);
			icon = null;
		}
		if (png == null) {
			return;
		}
		try {
			NativeImage img = MusicHud.decode(png);
			if (img != null) {
				icon = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "server_hud_" + counter++);
				mc.getTextureManager().register(icon, new DynamicTexture(() -> "JenoXx server", img));
			}
		} catch (Exception e) {
			icon = null; // kaputtes Bild: das Standard-Bild bleibt
		}
	}
}
