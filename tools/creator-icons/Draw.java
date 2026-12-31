import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.function.Consumer;

/** Malt die 24 Creator-Symbole (weiss, eigene Formen) in ein Raster 8 x 3. Aufruf: java Draw.java ziel.png [vorschau.png] */
public class Draw {
	static final int C = 40;
	static Path2D poly(double... p) { Path2D q = new Path2D.Double(); q.moveTo(p[0], p[1]); for (int i = 2; i < p.length; i += 2) q.lineTo(p[i], p[i + 1]); q.closePath(); return q; }
	static Shape oval(double x, double y, double r) { return new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r); }
	static Shape oval(double x, double y, double rx, double ry) { return new Ellipse2D.Double(x - rx, y - ry, 2 * rx, 2 * ry); }
	static Shape box(double x, double y, double w, double h, double r) { return new RoundRectangle2D.Double(x, y, w, h, r, r); }
	static Area a(Shape... s) { Area r = new Area(); for (Shape x : s) r.add(new Area(x)); return r; }
	static Area minus(Shape b, Shape... s) { Area r = new Area(b); for (Shape x : s) r.subtract(new Area(x)); return r; }
	static Shape turn(Shape s, double deg, double x, double y) { return AffineTransform.getRotateInstance(Math.toRadians(deg), x, y).createTransformedShape(s); }
	static Shape line(double w, Shape s) { return new BasicStroke((float) w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(s); }
	static Shape seg(double w, double x0, double y0, double x1, double y1) { return line(w, new Line2D.Double(x0, y0, x1, y1)); }
	static Path2D path(Consumer<Path2D> c) { Path2D p = new Path2D.Double(); c.accept(p); return p; }
	static Area ring(int n, Shape s) { Area r = new Area(); for (int i = 0; i < n; i++) r.add(new Area(turn(s, i * 360.0 / n, 16, 16))); return r; }

	static Shape heart() { return path(p -> { p.moveTo(16, 28); p.curveTo(-2, 16, 3, 3, 10, 4); p.curveTo(13.5, 4, 15.4, 6.6, 16, 8.4); p.curveTo(16.6, 6.6, 18.5, 4, 22, 4); p.curveTo(29, 3, 34, 16, 16, 28); p.closePath(); }); }
	static Shape flame() { return minus(path(p -> { p.moveTo(17, 1); p.curveTo(18, 8, 27, 11, 27, 20); p.curveTo(27, 27, 22, 31, 16, 31); p.curveTo(10, 31, 5, 27, 5, 20); p.curveTo(5, 15, 8, 13, 9, 9); p.curveTo(11, 11, 12, 12, 12.6, 14); p.curveTo(15, 11, 16, 6, 17, 1); p.closePath(); }),
			path(p -> { p.moveTo(16.5, 17); p.curveTo(17, 20, 21, 21, 21, 25); p.curveTo(21, 28, 18.5, 29, 16, 29); p.curveTo(13.5, 29, 11, 28, 11, 25); p.curveTo(11, 21, 15.5, 21, 16.5, 17); p.closePath(); })); }

	static Shape icon(int i) {
		return switch (i) {
			case 0 -> a(poly(2, 9, 9.5, 15, 16, 4, 22.5, 15, 30, 9, 27, 24, 5, 24), box(5, 25.5, 22, 4, 3)); // Krone
			case 1 -> heart();
			case 2 -> poly(19, 1, 5, 18, 14, 18, 11.5, 31, 27, 12.5, 17.5, 12.5); // Blitz
			case 3 -> flame();
			case 4 -> minus(poly(9, 4, 23, 4, 31, 13, 16, 30, 1, 13), seg(1.8, 3, 13, 29, 13), seg(1.8, 11, 13, 16, 27), seg(1.8, 21, 13, 16, 27)); // Diamant
			case 5 -> minus(oval(15, 16, 14), oval(21.5, 11.5, 11.5)); // Mond
			case 6 -> a(oval(16, 16, 7), ring(8, seg(3.2, 16, 2.4, 16, 5.4))); // Sonne
			case 7 -> ring(6, a(seg(2.8, 16, 16, 16, 2.5), seg(2.4, 16, 8, 11.8, 4.6), seg(2.4, 16, 8, 20.2, 4.6))); // Schneeflocke
			case 8 -> a(oval(8.5, 25, 5.5, 4.6), oval(24, 22, 5.5, 4.6), box(11, 5, 3, 20, 0), box(26.5, 2.4, 3, 20, 0), poly(11, 5, 29.5, 2, 29.5, 8, 11, 11)); // Musik
			case 9 -> minus(a(box(3, 8, 26, 14, 13), oval(8, 20, 6.4), oval(24, 20, 6.4)), box(7, 13.4, 8, 2.6, 0), box(9.7, 10.7, 2.6, 8, 0), oval(21, 16.6, 1.8), oval(24.8, 12.8, 1.8)); // Controller
			case 10 -> turn(a(poly(13, 21, 13, 5, 16, 1, 19, 5, 19, 21), box(8.5, 21, 15, 3.4, 2), box(14.4, 24, 3.2, 5, 1), oval(16, 30, 2.4)), 45, 16, 16); // Schwert
			case 11 -> minus(path(p -> { p.moveTo(16, 1.5); p.lineTo(28, 6); p.curveTo(28, 18, 25, 26, 16, 31); p.curveTo(7, 26, 4, 18, 4, 6); p.closePath(); }), seg(2.6, 10.5, 16, 14.7, 20), seg(2.6, 14.7, 20, 22, 11)); // Schild
			case 12 -> turn(a(box(14.4, 6, 3.4, 25, 2), minus(oval(16, 16, 15), oval(16, 21.5, 16.6))), 45, 16, 16); // Spitzhacke
			case 13 -> a(oval(16, 22, 7.6, 6.4), oval(5.6, 14.6, 3.2, 4.2), oval(12, 7.6, 3.3, 4.6), oval(20, 7.6, 3.3, 4.6), oval(26.4, 14.6, 3.2, 4.2)); // Pfote
			case 14 -> minus(path(p -> { p.moveTo(29, 3); p.curveTo(31, 20, 23, 28, 13, 27); p.curveTo(5, 26, 3, 18, 8, 12); p.curveTo(12, 7, 21, 8, 29, 3); p.closePath(); }), seg(2.4, 2, 31, 21, 12.5)); // Blatt
			case 15 -> minus(a(ring(5, oval(16, 8.6, 5.6, 7)), oval(16, 16, 6)), oval(16, 16, 3.6)); // Blume
			case 16 -> a(oval(16, 16, 8.6), minus(new Area(turn(minus(oval(16, 16, 16, 5.2), oval(16, 16, 12.4, 2.8)), -24, 16, 16)), turn(minus(box(5, 6, 22, 9.4, 0)), -24, 16, 16))); // Planet
			case 17 -> turn(a(minus(path(p -> { p.moveTo(16, 0.5); p.curveTo(22, 5, 23, 13, 21, 22); p.lineTo(11, 22); p.curveTo(9, 13, 10, 5, 16, 0.5); p.closePath(); }), oval(16, 11, 2.8)), poly(9.4, 15, 4, 24, 10, 22.6), poly(22.6, 15, 28, 24, 22, 22.6), poly(12.6, 24, 19.4, 24, 16, 31.5)), 38, 16, 16); // Rakete
			case 18 -> minus(path(p -> { p.moveTo(5, 30); p.lineTo(5, 14); p.curveTo(5, -2, 27, -2, 27, 14); p.lineTo(27, 30); p.lineTo(23.4, 26); p.lineTo(19.6, 30); p.lineTo(16, 26); p.lineTo(12.4, 30); p.lineTo(8.6, 26); p.closePath(); }), oval(11.6, 13, 2.3, 3), oval(20.4, 13, 2.3, 3)); // Geist
			case 19 -> minus(a(oval(16, 13, 13, 11.8), box(9, 19, 14, 11, 4)), oval(10.6, 14.6, 3.4), oval(21.4, 14.6, 3.4), poly(16, 18, 13.8, 22, 18.2, 22), box(12.4, 25, 1.7, 5, 0), box(17.9, 25, 1.7, 5, 0)); // Schaedel
			case 20 -> minus(a(box(1.5, 8, 29, 20, 7), poly(9.5, 9, 12, 4, 20, 4, 22.5, 9)), minus(oval(16, 18, 7.2), oval(16, 18, 4.4)), oval(26, 12.6, 1.4)); // Kamera
			case 21 -> a(line(3.4, new Arc2D.Double(4.5, 4, 23, 24, 0, 180, Arc2D.OPEN)), box(2, 16, 8, 13, 6), box(22, 16, 8, 13, 6)); // Kopfhoerer
			case 22 -> a(ring(4, turn(AffineTransform.getTranslateInstance(9.4, 1.6).createTransformedShape(AffineTransform.getScaleInstance(0.41, 0.41).createTransformedShape(heart())), 0, 16, 16)), seg(2.6, 17, 17, 23, 30)); // Kleeblatt
			default -> minus(poly(16, 1, 20, 12, 31, 16, 20, 20, 16, 31, 12, 20, 1, 16, 12, 12), oval(16, 16, 2.2)); // Funkeln
		};
	}

	public static void main(String[] args) throws Exception {
		BufferedImage out = new BufferedImage(C * 8, C * 3, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.setColor(Color.WHITE);
		for (int i = 0; i < 24; i++) {
			AffineTransform t = AffineTransform.getTranslateInstance(i % 8 * C + 1.5, i / 8 * C + 1.5);
			t.scale((C - 3) / 32.0, (C - 3) / 32.0);
			g.fill(t.createTransformedShape(icon(i)));
		}
		javax.imageio.ImageIO.write(out, "png", new File(args[0]));
		if (args.length > 1) {
			BufferedImage p = new BufferedImage(C * 24, C * 9 + 40, BufferedImage.TYPE_INT_RGB);
			Graphics2D q = p.createGraphics();
			q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			q.drawImage(out, 0, 0, C * 24, C * 9, null);
			q.drawImage(out, 4, C * 9 + 4, 27 * 8, 27 * 3 / 3 * 1 * 3, null);
			javax.imageio.ImageIO.write(p, "png", new File(args[1]));
		}
	}
}
