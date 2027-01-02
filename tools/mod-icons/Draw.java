import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;

/** Malt neue Symbole fuer das Mod-Menue (128 x 128, weiss). Aufruf: java Draw.java <Ordner textures/gui/mods> */
public class Draw {
	static Graphics2D g;
	static void line(double w, Shape s) { g.setStroke(new BasicStroke((float) w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(s); }
	static Shape oval(double x, double y, double r) { return new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r); }
	static Shape box(double x, double y, double w, double h, double r) { return new RoundRectangle2D.Double(x, y, w, h, 2 * r, 2 * r); }
	static Path2D path(boolean close, double... p) { Path2D q = new Path2D.Double(); q.moveTo(p[0], p[1]); for (int i = 2; i < p.length; i += 2) q.lineTo(p[i], p[i + 1]); if (close) q.closePath(); return q; }

	static void icon(String n) {
		g.setPaint(new GradientPaint(0, 20, Color.WHITE, 0, 112, new Color(0xD8D8DC)));
		switch (n) {
			case "skill_trainer" -> { // Zielscheibe mit Pfeil
				line(9, new Arc2D.Double(16, 26, 86, 86, 62, 326 - 52, Arc2D.OPEN));
				line(9, new Arc2D.Double(37, 47, 44, 44, 70, 270, Arc2D.OPEN));
				line(9, new Line2D.Double(59, 69, 98, 30));
				g.fill(path(true, 90, 38, 90, 20, 104, 8, 106, 22, 120, 24, 108, 38));
			}
			case "connected_textures" -> { // vier Bloecke, innen ohne Linien
				line(9, box(16, 16, 96, 96, 14));
				g.setPaint(new Color(255, 255, 255, 110));
				for (int i = 0; i < 2; i++) { line(7, new Line2D.Double(64, 34 + i * 48, 64, 46 + i * 48)); line(7, new Line2D.Double(34 + i * 48, 64, 46 + i * 48, 64)); }
				g.setPaint(Color.WHITE);
				line(7, new Line2D.Double(36, 48, 48, 36)); line(7, new Line2D.Double(80, 92, 92, 80));
			}
			case "hotwire" -> { // Blitz im Ring
				line(9, new Arc2D.Double(14, 14, 100, 100, 62, 296, Arc2D.OPEN));
				g.fill(path(true, 74, 8, 36, 70, 60, 70, 52, 116, 94, 52, 68, 52));
			}
			case "mouse_tracker" -> { // Maus mit Spur
				line(9, box(46, 16, 56, 92, 28));
				line(8, new Line2D.Double(74, 32, 74, 50));
				line(8, new Line2D.Double(28, 34, 14, 34)); line(8, new Line2D.Double(28, 62, 8, 62)); line(8, new Line2D.Double(28, 90, 18, 90));
			}
			case "mini_games" -> { // Gamepad
				Area a = new Area(box(14, 36, 100, 52, 26));
				a.add(new Area(new Ellipse2D.Double(8, 50, 44, 58))); a.add(new Area(new Ellipse2D.Double(76, 50, 44, 58)));
				a.subtract(new Area(new Ellipse2D.Double(44, 88, 40, 30)));
				a.subtract(new Area(box(28, 57, 26, 8, 3))); a.subtract(new Area(box(37, 48, 8, 26, 3)));
				a.subtract(new Area(oval(82, 68, 5.5))); a.subtract(new Area(oval(95, 55, 5.5)));
				g.fill(a);
				line(8, new Line2D.Double(64, 34, 64, 22));
			}
		}
	}

	public static void main(String[] a) throws Exception {
		for (String n : new String[] {"skill_trainer", "connected_textures", "mini_games", "hotwire", "mouse_tracker"}) {
			BufferedImage big = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB), im = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
			g = big.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.scale(4, 4); icon(n); g.dispose();
			for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) { int s = 0, c = 0; for (int k = 0; k < 16; k++) { int p = big.getRGB(x * 4 + k % 4, y * 4 + k / 4); s += p >>> 24; c += (p & 255) * (p >>> 24); } im.setRGB(x, y, s == 0 ? 0xFFFFFF : s / 16 << 24 | c / s * 0x10101); }
			javax.imageio.ImageIO.write(im, "png", new File(a[0], n + ".png"));
			Files.writeString(new File(a[0], n + ".png.mcmeta").toPath(), "{\"texture\": {\"blur\": true}}");
		}
	}
}
