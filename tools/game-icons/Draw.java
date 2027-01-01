import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;

/** Malt Kreuz, Kreis und die Schachfiguren fuer die Mini Games (128 x 128). Aufruf: java Draw.java <Ordner textures/gui/ui> */
public class Draw {
	static void add(Area a, Shape s) { a.add(new Area(s)); }
	static Shape oval(double x, double y, double rx, double ry) { return new Ellipse2D.Double(x - rx, y - ry, 2 * rx, 2 * ry); }
	static Shape box(double x0, double y0, double x1, double y1, double r) { return new RoundRectangle2D.Double(x0, y0, x1 - x0, y1 - y0, 2 * r, 2 * r); }
	static Path2D poly(double... p) { Path2D q = new Path2D.Double(); q.moveTo(p[0], p[1]); for (int i = 2; i < p.length; i += 2) q.lineTo(p[i], p[i + 1]); q.closePath(); return q; }
	/** Geschwungener Koerper von oben (Breite a bei y0) nach unten (Breite b bei y1). */
	static Path2D body(double y0, double a, double y1, double b) { Path2D q = new Path2D.Double(); q.moveTo(64 - a, y0); q.curveTo(64 - a, (y0 + y1) / 2 + 6, 64 - b, y1 - 14, 64 - b, y1); q.lineTo(64 + b, y1); q.curveTo(64 + b, y1 - 14, 64 + a, (y0 + y1) / 2 + 6, 64 + a, y0); q.closePath(); return q; }

	static Area piece(char p) {
		Area a = new Area(box(30, 98, 98, 112, 6));
		add(a, box(37, 88, 91, 99, 5));
		switch (p) {
			case 'p' -> { add(a, body(56, 9, 92, 22)); add(a, box(45, 52, 83, 60, 4)); add(a, oval(64, 38, 17, 17)); }
			case 'r' -> { add(a, body(48, 19, 92, 24)); add(a, box(37, 38, 91, 52, 4)); for (int i = 0; i < 3; i++) add(a, box(37 + i * 20.5, 22, 50 + i * 20.5, 46, 2.5)); }
			case 'b' -> { add(a, body(60, 9, 92, 23)); add(a, box(45, 58, 83, 66, 4)); Path2D m = new Path2D.Double(); m.moveTo(64, 18); m.curveTo(90, 38, 84, 60, 64, 60); m.curveTo(44, 60, 38, 38, 64, 18); add(a, m); add(a, oval(64, 17, 6, 6)); a.subtract(new Area(new BasicStroke(5, BasicStroke.CAP_ROUND, 1).createStrokedShape(new Line2D.Double(67, 44, 78, 31)))); }
			case 'n' -> { Path2D h = new Path2D.Double(); h.moveTo(41, 92); h.curveTo(42, 74, 60, 68, 58, 56); h.curveTo(50, 62, 40, 64, 35, 70); h.curveTo(28, 72, 23, 64, 27, 57); h.curveTo(34, 46, 38, 34, 50, 28); h.lineTo(52, 14); h.lineTo(63, 25); h.curveTo(90, 30, 96, 62, 88, 92); h.closePath(); add(a, h); a.subtract(new Area(oval(51, 41, 3.6, 3.6))); }
			case 'q' -> { add(a, body(62, 17, 92, 24)); add(a, poly(28, 32, 45, 48, 48, 22, 59, 46, 64, 17, 69, 46, 80, 22, 83, 48, 100, 32, 87, 68, 41, 68)); for (double[] o : new double[][] {{28, 31}, {48, 21}, {64, 15}, {80, 21}, {100, 31}}) add(a, oval(o[0], o[1], 5.5, 5.5)); }
			default -> { add(a, body(64, 16, 92, 24)); Path2D m = new Path2D.Double(); m.moveTo(64, 44); m.curveTo(76, 30, 102, 36, 96, 54); m.curveTo(93, 62, 86, 68, 84, 72); m.lineTo(44, 72); m.curveTo(42, 68, 35, 62, 32, 54); m.curveTo(26, 36, 52, 30, 64, 44); add(a, m); add(a, box(59.5, 12, 68.5, 46, 2)); add(a, box(51, 19, 77, 28, 2)); }
		}
		return a;
	}

	static void save(File dir, String n, java.util.function.Consumer<Graphics2D> draw) throws Exception {
		BufferedImage big = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB_PRE), im = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = big.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.scale(4, 4); draw.accept(g); g.dispose();
		g = im.createGraphics(); g.drawImage(big.getScaledInstance(128, 128, Image.SCALE_AREA_AVERAGING), 0, 0, null); g.dispose();
		javax.imageio.ImageIO.write(im, "png", new File(dir, n + ".png"));
		Files.writeString(new File(dir, n + ".png.mcmeta").toPath(), "{\"texture\": {\"blur\": true}}");
	}

	public static void main(String[] a) throws Exception {
		File dir = new File(a[0]);
		Stroke s = new BasicStroke(19, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
		save(dir, "game_cross", g -> { g.setColor(Color.WHITE); g.setStroke(s); g.draw(new Line2D.Double(26, 26, 102, 102)); g.draw(new Line2D.Double(102, 26, 26, 102)); });
		save(dir, "game_ring", g -> { g.setColor(Color.WHITE); g.setStroke(s); g.draw(oval(64, 64, 41, 41)); });
		for (char p : "prnbqk".toCharArray()) for (boolean w : new boolean[] {true, false}) save(dir, "chess_" + (w ? "w" : "b") + p, g -> {
			Area b = piece(p);
			g.setStroke(new BasicStroke(w ? 7 : 6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(w ? new Color(0x2A2F3C) : new Color(0xB9C2D6)); g.draw(b);
			g.setPaint(w ? new GradientPaint(0, 15, Color.WHITE, 0, 112, new Color(0xD5DBE8)) : new GradientPaint(0, 15, new Color(0x4A5266), 0, 112, new Color(0x1B1F29))); g.fill(b);
		});
	}
}
