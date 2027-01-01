import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** Malt die Kacheln fuer "Watch Together" (128 x 128, je App eine). Aufruf: java Draw.java <Ordner textures/gui/ui> [vorschau.png] */
public class Draw {
	static Graphics2D g;

	static void back(Paint p) { g.setPaint(p); g.fill(new RoundRectangle2D.Double(4, 4, 120, 120, 54, 54)); }
	static Path2D poly(double... p) { Path2D q = new Path2D.Double(); q.moveTo(p[0], p[1]); for (int i = 2; i < p.length; i += 2) q.lineTo(p[i], p[i + 1]); q.closePath(); return q; }
	static void soft(Shape s, double r) { g.fill(s); g.setStroke(new BasicStroke((float) r, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(s); }
	static void line(double w, Shape s) { g.setStroke(new BasicStroke((float) w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(s); }
	static Shape oval(double x, double y, double r) { return new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r); }
	static Color c(int rgb) { return new Color(rgb); }

	static void icon(String n) {
		switch (n) {
			case "youtube" -> {
				back(Color.WHITE);
				g.setColor(c(0xFF0033)); g.fill(new RoundRectangle2D.Double(20, 33, 88, 62, 34, 34));
				g.setColor(Color.WHITE); soft(poly(55, 51, 55, 77, 78, 64), 4);
			}
			case "ytmusic" -> {
				back(Color.WHITE);
				g.setColor(c(0xFF0033)); g.fill(oval(64, 64, 43));
				g.setColor(Color.WHITE); line(4.5, oval(64, 64, 25)); soft(poly(57, 52, 57, 76, 77, 64), 3);
			}
			case "twitch" -> {
				back(c(0x9146FF));
				g.setColor(Color.WHITE); g.fill(poly(42, 24, 102, 24, 102, 70, 82, 90, 67, 90, 52, 105, 52, 90, 32, 90, 32, 34));
				g.setColor(c(0x9146FF)); g.fill(poly(43, 34, 92, 34, 92, 66, 81, 77, 64, 77, 52, 89, 52, 77, 43, 77));
				g.setColor(Color.WHITE); g.fill(new Rectangle2D.Double(61, 44, 8, 22)); g.fill(new Rectangle2D.Double(78, 44, 8, 22));
			}
			case "spotify" -> {
				back(c(0x121212));
				g.setColor(c(0x1ED760)); g.fill(oval(64, 64, 44));
				g.setColor(c(0x121212));
				line(9, new QuadCurve2D.Double(37, 50, 66, 40, 93, 56));
				line(7.5, new QuadCurve2D.Double(40, 66, 65, 58, 88, 71));
				line(6, new QuadCurve2D.Double(43, 81, 64, 75, 83, 85));
			}
			case "soundcloud" -> {
				back(new GradientPaint(0, 4, c(0xFF8A1F), 0, 124, c(0xFF4400)));
				g.setColor(Color.WHITE);
				double[][] bars = {{20, 70, 82}, {28, 62, 86}, {36, 64, 87}, {44, 52, 87}, {52, 46, 87}};
				for (double[] b : bars) line(4.5, new Line2D.Double(b[0], b[1], b[0], b[2]));
				Area a = new Area(new RoundRectangle2D.Double(58, 62, 52, 27, 27, 27));
				a.add(new Area(oval(75, 60, 20))); a.add(new Area(new Rectangle2D.Double(58, 50, 16, 39)));
				a.intersect(new Area(new Rectangle2D.Double(58, 30, 60, 59.2)));
				g.fill(a);
			}
			case "kick" -> {
				back(c(0x0B0E0F));
				g.setColor(c(0x53FC18));
				Area a = new Area(new Rectangle2D.Double(32, 28, 24, 72));
				int[][] r = {{56, 46, 12, 36}, {62, 38, 14, 20}, {62, 70, 14, 20}, {72, 28, 24, 24}, {72, 76, 24, 24}};
				for (int[] b : r) a.add(new Area(new Rectangle2D.Double(b[0], b[1], b[2], b[3])));
				g.fill(a);
			}
			case "tiktok" -> {
				back(c(0x0B0B0F));
				int[] col = {0x25F4EE, 0xFE2C55, 0xFFFFFF}; double[] dx = {-4, 4, 0}, dy = {-3, 3, 0};
				for (int i = 0; i < 3; i++) {
					AffineTransform t = g.getTransform(); g.translate(dx[i], dy[i]); g.setColor(c(col[i]));
					g.setStroke(new BasicStroke(13, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
					g.draw(new Arc2D.Double(35.5, 62.5, 33, 33, 80, 280, Arc2D.OPEN)); // Bauch der Note
					g.fill(new Rectangle2D.Double(62, 26, 13, 53));
					g.draw(new Arc2D.Double(68.5, 2, 48, 48, 185, 85, Arc2D.OPEN)); // Fahne
					g.setTransform(t);
				}
			}
			default -> { // vimeo
				back(new GradientPaint(0, 4, c(0x2CC5F6), 0, 124, c(0x129CCF)));
				g.setColor(Color.WHITE);
				Path2D p = new Path2D.Double();
				p.moveTo(26, 50); p.curveTo(36, 41, 45, 32, 52, 32); p.curveTo(62, 32, 64, 46, 67, 62); p.curveTo(69, 72, 71, 79, 74, 79);
				p.curveTo(78, 79, 87, 64, 86, 57); p.curveTo(85, 51, 80, 51, 75, 53); p.curveTo(79, 39, 88, 31, 98, 32); p.curveTo(108, 33, 107, 45, 104, 54);
				p.curveTo(99, 70, 79, 98, 66, 99); p.curveTo(54, 99, 52, 80, 47, 62); p.curveTo(44, 51, 42, 48, 38, 50); p.curveTo(35, 51, 32, 55, 30, 56); p.closePath();
				g.fill(p);
			}
		}
	}

	public static void main(String[] a) throws Exception {
		String[] all = {"youtube", "ytmusic", "twitch", "spotify", "soundcloud", "kick", "tiktok", "vimeo"};
		BufferedImage sheet = new BufferedImage(8 * 140, 140, BufferedImage.TYPE_INT_RGB);
		for (int i = 0; i < all.length; i++) {
			BufferedImage big = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
			g = big.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			g.scale(4, 4); icon(all[i]); g.dispose();
			BufferedImage m = big;
			for (int s = 256; s >= 128; s /= 2) { BufferedImage n = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB); Graphics2D h = n.createGraphics(); h.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); h.drawImage(m, 0, 0, s, s, null); h.dispose(); m = n; }
			javax.imageio.ImageIO.write(m, "png", new File(a[0], "app_" + all[i] + ".png"));
			sheet.createGraphics().drawImage(m, i * 140 + 6, 6, null);
		}
		if (a.length > 1) javax.imageio.ImageIO.write(sheet, "png", new File(a[1]));
	}
}
