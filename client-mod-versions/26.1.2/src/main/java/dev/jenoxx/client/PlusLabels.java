package dev.jenoxx.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** JXC+: zweite Zeile unter dem Namen und "Spielt gerade" ueber dem Kopf (wird aufs HUD projiziert). */
public final class PlusLabels {
	private PlusLabels() {}

	public static void render(GuiGraphicsExtractor g, Minecraft mc, Camera cam, float partialTick) {
		if (mc.level == null || mc.player == null || Plus.extras().isEmpty() && !Plus.active()) {
			return;
		}
		for (Player p : mc.level.players()) {
			boolean me = p == mc.player;
			if (me && mc.options.getCameraType().isFirstPerson()) {
				continue;
			}
			if (p.isInvisible() || p.isSpectator()) {
				continue;
			}
			String name = p.getName().getString();
			Plus.Style st = Plus.styleOf(name);
			Plus.Extra ex = me ? null : Plus.extra(name);
			String music = "";
			if (me) {
				if (Plus.active() && Settings.PLUS_MUSIC.bool()) {
					MediaBridge.Info i = MediaBridge.latest();
					if (i != null && i.playing() && i.title() != null && !i.title().isBlank()) {
						music = i.title() + (i.artist() == null || i.artist().isBlank() ? "" : " - " + i.artist());
					}
				}
			} else if (ex != null && ex.plus() && !ex.musicTitle().isEmpty()) {
				music = ex.musicTitle() + (ex.musicArtist().isEmpty() ? "" : " - " + ex.musicArtist());
			}
			if (st.line2().isEmpty() && music.isEmpty()) {
				continue;
			}
			Vec3 pos = p.getPosition(partialTick);
			double tagY = pos.y + p.getBbHeight() + 0.5;
			float[] at = WorldLabels.project(mc, cam, pos.x, tagY, pos.z, g.guiWidth(), g.guiHeight());
			if (at == null || at[2] > 48) {
				continue;
			}
			// gleiche Groesse wie das Namensschild: 0,025 Bloecke pro Text-Pixel, perspektivisch verkleinert
			double fov = Math.toRadians(Features.currentFov(mc));
			float k = (float) ((g.guiHeight() / 2.0) / Math.tan(fov / 2.0) * 0.025 / Math.max(0.5, at[2]));
			if (Settings.NAMETAGS.enabled) {
				k *= Settings.NAME_SIZE.get() / 100f;
			}
			k = Math.min(k, 2.5f);
			var pose = g.pose();
			if (!st.line2().isEmpty()) {
				pose.pushMatrix();
				pose.translate(at[0], at[1] + 10 * k);
				pose.scale(k * 0.8f, k * 0.8f);
				int w = mc.font.width(st.line2());
				g.fill(-w / 2 - 2, -1, w / 2 + 2, 9, 0x55000000);
				Txt.drawString(g, mc.font, st.line2(), -w / 2, 0, 0xFFFFFFFF, false);
				pose.popMatrix();
			}
			if (!music.isEmpty()) {
				pose.pushMatrix();
				pose.translate(at[0], at[1] - 4 * k - 24 * k * 0.7f);
				pose.scale(k * 0.7f, k * 0.7f);
				String head = "\u266A PLAYING";
				String text = music.length() > 40 ? music.substring(0, 39) + "\u2026" : music;
				int w = Math.max(mc.font.width(text), mc.font.width(head)) + 10;
				Ui.box(g, -w / 2, -2, w, 22, 5, 0xD0101418, 0x30FFFFFF);
				Txt.drawString(g, mc.font, head, -w / 2 + 5, 1, 0xFF3DDC84, false);
				Txt.drawString(g, mc.font, text, -w / 2 + 5, 11, 0xFFFFFFFF, false);
				pose.popMatrix();
			}
		}
	}
}
