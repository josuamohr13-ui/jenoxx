import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.function.Consumer;

/**
 * Malt die Creator-Symbole (eigene Formen) in zwei Raster, 8 nebeneinander: creators.png wird im Spiel in der Farbe des Creators eingefaerbt
 * (Koerper mit Verlauf und dunkler Kontur), creators_top.png kommt unveraendert darueber (Augen, Steine, Flammenkern, Glanz).
 * Aufruf: java Draw.java <Ordner> [vorschau.png]
 *
 * Neues Symbol fuer einen Creator: 1. unten in icon(..) zeichnen (0 bis 39 sind Vorlagen), 2. die Nummer hinten an SHIP anhaengen,
 * 3. mit dem Ordner assets/jenoxxclient/textures/font aufrufen; die zwei Eintraege fuer font/icons.json werden ausgegeben,
 * 4. Creators.TOTAL = Anzahl in SHIP, 5. in friend-server/src/creators.js bei MADE: name: [Platz in SHIP ab 0, Farbe].
 */
public class Draw {
	/** Kein eigener Koerper: liegt auf dem normalen Stern, der seine Rollenfarbe behaelt (eigenes Bild, Zeichen ab U+E070, siehe Creators.STAR). */
	static final int STAR = -1;
	/** Diese Symbole sind im Spiel. Nie umsortieren, nur anhaengen. */
	static final int[] SHIP = {STAR};
	static final int C = 36, COLS = 8, ROWS = 5;
	static Graphics2D a, b;
	static int cell;

	// ---------- Formen (32 x 32) ----------
	static Path2D poly(double... p) { Path2D q = new Path2D.Double(); q.moveTo(p[0], p[1]); for (int i = 2; i < p.length; i += 2) q.lineTo(p[i], p[i + 1]); q.closePath(); return q; }
	static Shape oval(double x, double y, double r) { return oval(x, y, r, r); }
	static Shape oval(double x, double y, double rx, double ry) { return new Ellipse2D.Double(x - rx, y - ry, 2 * rx, 2 * ry); }
	static Shape box(double x, double y, double w, double h, double r) { return new RoundRectangle2D.Double(x, y, w, h, r, r); }
	static Area sum(Shape... s) { Area r = new Area(); for (Shape x : s) r.add(new Area(x)); return r; }
	static Area minus(Shape b, Shape... s) { Area r = new Area(b); for (Shape x : s) r.subtract(new Area(x)); return r; }
	static Area both(Shape p, Shape q) { Area r = new Area(p); r.intersect(new Area(q)); return r; }
	static Shape turn(Shape s, double deg, double x, double y) { return AffineTransform.getRotateInstance(Math.toRadians(deg), x, y).createTransformedShape(s); }
	static Shape turn(Shape s, double deg) { return turn(s, deg, 16, 16); }
	static Shape line(double w, Shape s) { return new BasicStroke((float) w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(s); }
	static Shape seg(double w, double x0, double y0, double x1, double y1) { return line(w, new Line2D.Double(x0, y0, x1, y1)); }
	static Shape arc(double w, double x, double y, double r, double from, double len) { return line(w, new Arc2D.Double(x - r, y - r, 2 * r, 2 * r, from, len, Arc2D.OPEN)); }
	static Path2D path(Consumer<Path2D> c) { Path2D p = new Path2D.Double(); c.accept(p); return p; }
	static Area ring(int n, Shape s) { Area r = new Area(); for (int i = 0; i < n; i++) r.add(new Area(turn(s, i * 360.0 / n))); return r; }
	static Shape star(double x, double y, double r, double in, int n) { Path2D q = new Path2D.Double(); for (int i = 0; i < n * 2; i++) { double w = -Math.PI / 2 + i * Math.PI / n, d = i % 2 == 0 ? r : in; if (i == 0) q.moveTo(x + d * Math.cos(w), y + d * Math.sin(w)); else q.lineTo(x + d * Math.cos(w), y + d * Math.sin(w)); } q.closePath(); return q; }
	static Shape at(Shape s, double x, double y, double k) { AffineTransform t = AffineTransform.getTranslateInstance(x, y); t.scale(k, k); return t.createTransformedShape(s); }

	// ---------- Farbe ----------
	/** Koerper: dunkle Kontur, Verlauf von hell nach dunkel, helle Kante oben. */
	static void body(Shape s) {
		fill(a, line(3.4, s), new Color(38, 38, 46));
		a.setPaint(new GradientPaint(0, 3, Color.WHITE, 0, 30, new Color(158, 158, 172)));
		a.fill(s);
		Shape clip = a.getClip();
		a.clip(s);
		a.setColor(new Color(255, 255, 255, 150));
		a.fill(minus(s, AffineTransform.getTranslateInstance(0, 1.5).createTransformedShape(s)));
		a.setColor(new Color(40, 40, 60, 60));
		a.fill(minus(s, AffineTransform.getTranslateInstance(0, -1.8).createTransformedShape(s)));
		a.setClip(clip);
	}
	/** dunklere / hellere Stelle in der Creator-Farbe */
	static void shade(Shape s, int grey) { fill(a, s, new Color(grey, grey, Math.min(255, grey + 8))); }
	static void top(Shape s, int rgb) { fill(b, s, new Color(rgb)); }
	static void top(Shape s, int rgb, int alpha) { fill(b, s, new Color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, alpha)); }
	static void fade(Shape s, int c0, int c1, double y0, double y1) { b.setPaint(new GradientPaint(0, (float) y0, new Color(c0), 0, (float) y1, new Color(c1))); b.fill(s); }
	/** Teil mit eigener Farbe und Kontur (liegt ueber dem Koerper) */
	static void part(Shape s, int c0, int c1) { top(line(2.2, s), INK); Rectangle2D r = s.getBounds2D(); fade(s, c0, c1, r.getMinY(), r.getMaxY()); }
	static void fill(Graphics2D g, Shape s, Color c) { g.setColor(c); g.fill(s); }
	static final int INK = 0x1B1A22, WHITE = 0xFFFFFF, GOLD = 0xFFD54A, AMBER = 0xF29B1D, RED = 0xFF4B55, BLUE = 0x4AB8FF;
	static void gloss(double x, double y, double rx, double ry, double deg) { top(turn(oval(x, y, rx, ry), deg, x, y), WHITE, 190); }
	static void eyes(double x, double y, double d, double r) { for (int s = -1; s <= 1; s += 2) { top(oval(x + s * d, y, r, r * 1.2), INK); top(oval(x + s * d - r * 0.3, y - r * 0.45, r * 0.38), WHITE); } }
	static void smile(double x, double y, double r) { top(arc(1.5, x, y, r, 200, 140), INK); }

	static Shape heart() { return path(p -> { p.moveTo(16, 28); p.curveTo(-2, 16, 3, 3, 10, 4); p.curveTo(13.5, 4, 15.4, 6.6, 16, 8.4); p.curveTo(16.6, 6.6, 18.5, 4, 22, 4); p.curveTo(29, 3, 34, 16, 16, 28); p.closePath(); }); }
	static Shape flame() { return path(p -> { p.moveTo(17, 2); p.curveTo(18, 8, 27, 11, 27, 20); p.curveTo(27, 27, 22, 30, 16, 30); p.curveTo(10, 30, 5, 27, 5, 20); p.curveTo(5, 15, 8, 13, 9, 9); p.curveTo(11, 11, 12, 12, 12.6, 14); p.curveTo(15, 11, 16, 6, 17, 2); p.closePath(); }); }
	static Shape skull() { return sum(oval(16, 13.5, 12.5, 11), box(9, 19, 14, 10.5, 4)); }
	static Shape head() { return box(4, 7, 24, 22, 13); }

	static void icon(int i) {
		switch (i) {
			case 0 -> { body(sum(poly(3, 9, 10, 15, 16, 4, 22, 15, 29, 9, 27, 23, 5, 23), box(4.6, 23, 22.8, 5.4, 3))); shade(new Rectangle2D.Double(5, 22.4, 22, 1.3), 90);
				for (int k = 0; k < 3; k++) { double x = 9 + 7 * k; part(k == 1 ? oval(16, 18, 2.4, 3) : oval(x, 19, 1.7, 2.1), k == 1 ? 0xFF7A8A : 0x9CE4FF, k == 1 ? 0xD9203C : 0x2A8FE0); } top(oval(3.4, 8.6, 2), WHITE); top(oval(16, 4, 2.2), WHITE); top(oval(28.6, 8.6, 2), WHITE); } // Krone
			case 1 -> { body(heart()); gloss(9.4, 10, 3.4, 2.2, -40); top(oval(13.8, 7.6, 1.1), WHITE, 190); } // Herz
			case 2 -> { body(poly(19, 2, 5, 18, 14, 18, 11.5, 30, 27, 12.5, 17.5, 12.5)); top(poly(17.4, 5.6, 9, 15.6, 11.4, 15.6), WHITE, 210); top(poly(16.4, 14.4, 22.8, 14.4, 14.6, 24), WHITE, 90); } // Blitz
			case 3 -> { body(flame()); fade(path(p -> { p.moveTo(16.6, 13); p.curveTo(17, 18, 22, 19, 22, 24); p.curveTo(22, 28, 19, 29.4, 16, 29.4); p.curveTo(13, 29.4, 10, 28, 10, 24); p.curveTo(10, 20, 15, 18, 16.6, 13); p.closePath(); }), 0xFFE36A, 0xFFA21F, 13, 29); fade(path(p -> { p.moveTo(16.2, 20); p.curveTo(16.6, 23, 19, 23.4, 19, 26); p.curveTo(19, 28.4, 17.6, 29, 16, 29); p.curveTo(14.4, 29, 13, 28.2, 13, 26); p.curveTo(13, 23.6, 15.6, 23, 16.2, 20); p.closePath(); }), 0xFFFFFF, 0xFFF2A8, 20, 29); } // Flamme
			case 4 -> { body(poly(9, 4, 23, 4, 30, 13, 16, 29, 2, 13)); shade(poly(2, 13, 11, 13, 16, 29), 205); shade(poly(21, 13, 30, 13, 16, 29), 130); shade(poly(9, 4, 11, 13, 2, 13), 235); shade(poly(23, 4, 21, 13, 30, 13), 170); top(poly(9.6, 5, 15.4, 5, 11.6, 12, 11, 12), WHITE, 200); top(poly(11.6, 14, 14, 14, 15.4, 24), WHITE, 120); top(star(25.5, 6, 4.4, 1.1, 4), WHITE); } // Diamant
			case 5 -> { body(minus(oval(14.5, 16.5, 13), oval(21.5, 12, 11))); shade(oval(6.4, 19, 1.8), 150); shade(oval(11, 25, 1.4), 140); top(star(23, 9, 5, 2.2, 5), GOLD); top(star(27, 21, 3.2, 1.4, 5), GOLD); } // Mond mit Sternen
			case 6 -> { body(sum(ring(8, poly(12.6, 8, 16, 0.8, 19.4, 8)), oval(16, 16, 9))); shade(arc(1, 16, 16, 9.4, 0, 360), 150); part(sum(box(8, 12.6, 7, 5.4, 3), box(17, 12.6, 7, 5.4, 3), box(13, 13, 6, 1.6, 0)), 0x3A3A46, 0x14141A); top(poly(9.6, 13.6, 11.6, 13.6, 10, 16.4), WHITE, 200); top(poly(18.6, 13.6, 20.6, 13.6, 19, 16.4), WHITE, 200); smile(16, 18.6, 3.6); } // Sonne mit Brille
			case 7 -> { body(ring(6, sum(seg(2.2, 16, 16, 16, 3), seg(2, 16, 8.4, 12.2, 5), seg(2, 16, 8.4, 19.8, 5)))); top(ring(6, seg(0.9, 16, 13, 16, 3.6)), WHITE, 170); top(star(16, 16, 4.4, 2.6, 6), WHITE); } // Schneeflocke
			case 8 -> { body(sum(oval(8.5, 24.6, 5.2, 4.2), oval(23.4, 21.6, 5.2, 4.2), box(10.6, 6, 3, 19, 0), box(25.6, 3.6, 3, 18, 0), poly(10.6, 5.6, 28.6, 2.6, 28.6, 9, 10.6, 12))); gloss(7, 23, 2, 1.2, -30); gloss(22, 20, 2, 1.2, -30); top(poly(12, 7, 27, 4.4, 27, 5.8, 12, 8.4), WHITE, 150); } // Musik
			case 9 -> { body(sum(box(3, 8, 26, 14, 13), oval(7.6, 20, 5.6), oval(24.4, 20, 5.6))); top(sum(box(6, 13, 7.4, 2.6, 0.6), box(8.4, 10.6, 2.6, 7.4, 0.6)), INK); top(oval(22.4, 10.8, 1.5), GOLD); top(oval(25.4, 13.8, 1.5), RED); top(oval(22.4, 16.8, 1.5), 0x5BE07A); top(oval(19.4, 13.8, 1.5), BLUE); top(sum(box(14.2, 11, 3.4, 1.6, 1)), WHITE); } // Controller
			case 10 -> { body(turn(poly(12.6, 21, 12.6, 5.4, 16, 1, 19.4, 5.4, 19.4, 21), 45)); shade(turn(poly(16, 1.4, 19.4, 5.4, 19.4, 21, 16, 21), 45), 150); top(turn(seg(1, 14.4, 7, 14.4, 19), 45), WHITE, 210); part(turn(box(14.4, 23.4, 3.2, 5.6, 1), 45), 0x8A5A33, 0x5C391D); part(turn(box(8.6, 20.6, 14.8, 3.2, 2), 45), 0xFFE27A, 0xE39A1E); part(turn(oval(16, 30, 2.2), 45), 0xFFE27A, 0xE39A1E); } // Schwert
			case 11 -> { Shape s = path(p -> { p.moveTo(16, 2.4); p.lineTo(27.4, 6.4); p.curveTo(27.4, 18, 24.4, 25.6, 16, 30); p.curveTo(7.6, 25.6, 4.6, 18, 4.6, 6.4); p.closePath(); }); body(s); shade(both(at(s, 2.6, 2.7, 0.84), new Rectangle2D.Double(16, 0, 16, 32)), 120); shade(both(at(s, 2.6, 2.7, 0.84), new Rectangle2D.Double(0, 0, 16, 32)), 170); part(star(16, 15, 7, 3.1, 5), 0xFFF0A0, 0xF5B02B); } // Schild
			case 12 -> { part(turn(box(14.2, 7, 3.6, 24, 1.6), 45), 0xA06C3E, 0x65401F); body(turn(minus(oval(16, 16, 14.4), oval(16, 22, 16)), 45)); top(turn(arc(1.1, 16, 16.4, 12.6, 62, 56), 45), WHITE, 200); } // Spitzhacke
			case 13 -> { body(sum(oval(16, 22, 7.4, 6), oval(5.8, 14.6, 3, 3.9), oval(12, 7.8, 3.1, 4.3), oval(20, 7.8, 3.1, 4.3), oval(26.2, 14.6, 3, 3.9))); top(oval(16, 23, 4.6, 3.4), 0xFF9DB5); top(oval(5.8, 15.2, 1.5, 2.1), 0xFF9DB5); top(oval(12, 8.4, 1.6, 2.4), 0xFF9DB5); top(oval(20, 8.4, 1.6, 2.4), 0xFF9DB5); top(oval(26.2, 15.2, 1.5, 2.1), 0xFF9DB5); } // Pfote
			case 14 -> { body(path(p -> { p.moveTo(28.4, 3.6); p.curveTo(30.4, 20, 23, 28, 13, 27); p.curveTo(5, 26, 3, 18, 8, 12); p.curveTo(12, 7, 21, 8, 28.4, 3.6); p.closePath(); })); shade(sum(seg(1.6, 3.4, 29.4, 23, 10), seg(1.1, 12, 21, 12, 14), seg(1.1, 16.4, 16.8, 16.6, 11), seg(1.1, 12, 21, 19.6, 21.6), seg(1.1, 16.4, 16.8, 23, 17)), 95); gloss(23.4, 8.6, 2.6, 1.1, -40); } // Blatt
			case 15 -> { body(ring(5, oval(16, 8.8, 5, 6.2))); shade(ring(5, oval(16, 11, 1.3, 3.2)), 150); part(oval(16, 16, 4.8), 0xFFEB8A, 0xF0A021); top(oval(14.6, 14.6, 1.2), WHITE, 200); } // Blume
			case 16 -> { body(oval(16, 16, 9)); shade(both(oval(16, 16, 9), turn(sum(box(4, 11.6, 24, 2.2, 0), box(4, 18.6, 24, 1.6, 0)), -20)), 145); shade(oval(13, 21.6, 1.8), 130); Area r = minus(turn(minus(oval(16, 16, 15.4, 5), oval(16, 16, 11.4, 2.5)), -20), both(oval(16, 16, 9.6), turn(new Rectangle2D.Double(0, 5, 32, 11), -20))); top(line(1.8, r), INK); fade(r, 0xFFF1B8, 0xF0A840, 8, 24); gloss(11.6, 10.6, 2.4, 1.3, -40); } // Planet
			case 17 -> { part(turn(poly(12.4, 23, 19.6, 23, 16, 31.6), 38), 0xFFE36A, 0xFF6A1F); body(turn(sum(path(p -> { p.moveTo(16, 1.4); p.curveTo(21.4, 5, 22.6, 13, 20.8, 22); p.lineTo(11.2, 22); p.curveTo(9.4, 13, 10.6, 5, 16, 1.4); p.closePath(); }), poly(9.8, 14.6, 5, 23.6, 11, 22), poly(22.2, 14.6, 27, 23.6, 21, 22)), 38)); shade(turn(poly(9.8, 14.6, 5, 23.6, 11, 22), 38), 110); shade(turn(poly(22.2, 14.6, 27, 23.6, 21, 22), 38), 90); part(turn(oval(16, 11.4, 2.7), 38), 0xBFEFFF, 0x3C9BE8); } // Rakete
			case 18 -> { body(path(p -> { p.moveTo(5.4, 29); p.lineTo(5.4, 14); p.curveTo(5.4, -1, 26.6, -1, 26.6, 14); p.lineTo(26.6, 29); p.lineTo(23, 25.4); p.lineTo(19.5, 29); p.lineTo(16, 25.4); p.lineTo(12.5, 29); p.lineTo(9, 25.4); p.closePath(); })); eyes(16, 12.6, 4.4, 2.2); top(oval(16, 18, 1.9, 2.3), INK); top(oval(8.8, 16.8, 1.7, 1.1), 0xFF8FA6); top(oval(23.2, 16.8, 1.7, 1.1), 0xFF8FA6); } // Geist
			case 19 -> { body(skull()); top(oval(10.8, 14.6, 3.5, 3.8), INK); top(oval(21.2, 14.6, 3.5, 3.8), INK); top(oval(11.4, 15, 1.3), RED); top(oval(20.6, 15, 1.3), RED); top(poly(16, 17.6, 14, 21, 18, 21), INK); shade(sum(box(12.2, 24, 1.4, 5.5, 0), box(15.3, 24, 1.4, 5.5, 0), box(18.4, 24, 1.4, 5.5, 0)), 70); } // Schaedel
			case 20 -> { body(sum(box(2.4, 8, 27.2, 19, 6), poly(10, 8.6, 12.2, 4.4, 19.8, 4.4, 22, 8.6))); shade(box(2.4, 12.4, 27.2, 2, 0), 110); part(oval(16, 18, 7), 0x4A4A58, 0x22222A); fade(oval(16, 18, 4.8), 0x8FE3FF, 0x2B62D9, 13, 23); top(oval(14.2, 16, 1.6), WHITE, 230); top(oval(26, 11, 1.3), RED); } // Kamera
			case 21 -> { body(line(3.2, new Arc2D.Double(5, 5, 22, 23, 0, 180, Arc2D.OPEN))); part(box(2.6, 15.6, 8, 12.4, 5), 0x3C3C4A, 0x1E1E26); part(box(21.4, 15.6, 8, 12.4, 5), 0x3C3C4A, 0x1E1E26); body(box(3, 17.6, 3.4, 8.4, 2)); body(box(25.6, 17.6, 3.4, 8.4, 2)); top(sum(box(13, 19, 1.7, 5, 1), box(15.6, 16.6, 1.7, 9.6, 1), box(18.2, 19, 1.7, 5, 1)), WHITE); } // Kopfhoerer
			case 22 -> { body(sum(seg(2.2, 17, 17, 22, 29), ring(4, at(heart(), 9.6, 2, 0.4)))); shade(ring(4, seg(0.9, 16, 14, 16, 8)), 110); gloss(12.4, 6, 1.5, 0.9, -40); } // Kleeblatt
			case 23 -> { body(poly(16, 1.6, 19.8, 12.2, 30.4, 16, 19.8, 19.8, 16, 30.4, 12.2, 19.8, 1.6, 16, 12.2, 12.2)); top(star(16, 16, 8, 2, 4), WHITE, 200); top(star(26.4, 6, 4, 1, 4), WHITE); top(star(6, 26, 3.2, 0.8, 4), WHITE); } // Funkeln
			case 24 -> { body(sum(oval(16, 18.6, 12.4, 10), poly(4.6, 16, 5, 3.4, 14, 9.6), poly(27.4, 16, 27, 3.4, 18, 9.6))); top(poly(6.8, 11, 7, 6.8, 11, 9.6), 0xFF9DB5); top(poly(25.2, 11, 25, 6.8, 21, 9.6), 0xFF9DB5); eyes(16, 17.4, 5.2, 2.2); top(poly(14.6, 20.6, 17.4, 20.6, 16, 22.2), 0xFF7F9C); top(sum(arc(1.1, 14.4, 22.2, 1.6, 200, 160), arc(1.1, 17.6, 22.2, 1.6, 180, 160)), INK); top(sum(seg(0.9, 3, 19.4, 7.4, 20.2), seg(0.9, 3, 23.4, 7.4, 22.6), seg(0.9, 29, 19.4, 24.6, 20.2), seg(0.9, 29, 23.4, 24.6, 22.6)), WHITE); } // Katze
			case 25 -> { part(poly(9.6, 9, 5.6, 1.4, 14, 6.4), 0xFFF3CF, 0xD8AE62); part(poly(22.4, 9, 26.4, 1.4, 18, 6.4), 0xFFF3CF, 0xD8AE62); body(path(p -> { p.moveTo(16, 5); p.curveTo(24, 5, 28, 10, 26.6, 16); p.curveTo(26, 19, 23, 20, 22.6, 24); p.curveTo(22, 29, 19, 30, 16, 30); p.curveTo(13, 30, 10, 29, 9.4, 24); p.curveTo(9, 20, 6, 19, 5.4, 16); p.curveTo(4, 10, 8, 5, 16, 5); p.closePath(); })); shade(poly(16, 6, 18, 12, 16, 17, 14, 12), 110); for (int s = -1; s <= 1; s += 2) { top(poly(16 + s * 3.4, 16.6, 16 + s * 10, 12.4, 16 + s * 9, 17.4), GOLD); top(oval(16 + s * 7.2, 15.4, 0.9, 1.7), INK); top(oval(16 + s * 2.6, 25, 1, 0.8), INK); } } // Drache
			case 26 -> { body(path(p -> { p.moveTo(3.4, 3.6); p.lineTo(12, 8.4); p.quadTo(16, 7.4, 20, 8.4); p.lineTo(28.6, 3.6); p.curveTo(29.4, 14, 28, 19, 16, 29.4); p.curveTo(4, 19, 2.6, 14, 3.4, 3.6); p.closePath(); })); top(path(p -> { p.moveTo(4.4, 15.4); p.quadTo(11, 16, 16, 24); p.quadTo(21, 16, 27.6, 15.4); p.quadTo(25.6, 21, 16, 28.8); p.quadTo(6.4, 21, 4.4, 15.4); p.closePath(); }), WHITE); top(poly(5.6, 6.6, 9.6, 9.2, 6.4, 11.4), INK); top(poly(26.4, 6.6, 22.4, 9.2, 25.6, 11.4), INK); eyes(16, 15, 5, 1.7); top(oval(16, 27, 2.1, 1.7), INK); } // Fuchs
			case 27 -> { body(box(4, 4.6, 24, 24, 5)); shade(box(8, 8.6, 16, 16, 3), 140); eyes(16, 14.4, 4.8, 2.4); smile(16, 17, 3.6); gloss(8.6, 8, 2.2, 1.2, -40); } // Schleim
			case 28 -> { body(sum(oval(16, 19.4, 13, 9.4), oval(8.6, 9.6, 5), oval(23.4, 9.6, 5))); for (int s = -1; s <= 1; s += 2) { top(oval(16 + s * 7.4, 9.4, 3.4), WHITE); top(oval(16 + s * 7, 9.8, 1.8), INK); top(oval(16 + s * 9.4, 20, 1.8, 1.2), 0xFF9DB5); } top(arc(1.6, 16, 15.6, 7.4, 205, 130), INK); } // Frosch
			case 29 -> { part(oval(6.6, 8, 4.4), 0x34343F, 0x1E1E26); part(oval(25.4, 8, 4.4), 0x34343F, 0x1E1E26); body(oval(16, 17.4, 12.6, 11.4)); top(turn(oval(10.6, 16.6, 3.4, 4.3), 25, 10.6, 16.6), 0x24242D); top(turn(oval(21.4, 16.6, 3.4, 4.3), -25, 21.4, 16.6), 0x24242D); top(oval(11, 16.4, 1.4), WHITE); top(oval(21, 16.4, 1.4), WHITE); top(oval(16, 21, 2, 1.4), INK); smile(16, 22, 2.8); } // Panda
			case 30 -> { body(sum(box(14.9, 3, 2.2, 6, 0), box(4.6, 8.6, 22.8, 18.8, 6), box(2, 14, 4, 7.6, 2), box(26, 14, 4, 7.6, 2))); part(oval(16, 3.6, 1.8), 0xFF8A8A, 0xE02A3C); part(box(7.8, 12, 16.4, 7.4, 4), 0x2A2A36, 0x15151C); top(oval(12, 15.7, 2), 0x6BF0FF); top(oval(20, 15.7, 2), 0x6BF0FF); shade(box(10.4, 21.8, 11.2, 3, 1), 80); top(sum(box(12.6, 21.8, 1, 3, 0), box(15.5, 21.8, 1, 3, 0), box(18.4, 21.8, 1, 3, 0)), WHITE); } // Roboter
			case 31 -> { body(path(p -> { p.moveTo(16, 2.6); p.curveTo(25, 2.6, 29, 9, 27.6, 15); p.curveTo(26, 22, 20, 29.6, 16, 29.6); p.curveTo(12, 29.6, 6, 22, 4.4, 15); p.curveTo(3, 9, 7, 2.6, 16, 2.6); p.closePath(); })); for (int s = -1; s <= 1; s += 2) { double x = 16 + s * 5.6; top(turn(oval(x, 16, 3, 4.7), s * 28, x, 16), INK); top(oval(x - 0.6, 13.8, 1.1), WHITE); } top(seg(1.1, 14.4, 25, 17.6, 25), INK); gloss(11, 6.8, 2.6, 1.3, -25); } // Alien
			case 32 -> { part(path(p -> { p.moveTo(7, 12); p.curveTo(2, 9, 2.6, 4, 4, 2); p.curveTo(5, 6, 9, 6.6, 12, 8); p.closePath(); }), 0xFFF3CF, 0xD8AE62); part(path(p -> { p.moveTo(25, 12); p.curveTo(30, 9, 29.4, 4, 28, 2); p.curveTo(27, 6, 23, 6.6, 20, 8); p.closePath(); }), 0xFFF3CF, 0xD8AE62); body(oval(16, 18, 12, 11.4)); for (int s = -1; s <= 1; s += 2) { top(poly(16 + s * 2.6, 17.4, 16 + s * 9, 13, 16 + s * 8, 18.6), INK); top(oval(16 + s * 6, 16.6, 1), GOLD); } top(both(oval(16, 20, 6.4, 5.4), new Rectangle2D.Double(0, 21, 32, 12)), INK); top(poly(11, 21, 14, 21, 12.5, 23.8), WHITE); top(poly(18, 21, 21, 21, 19.5, 23.8), WHITE); } // Teufel
			case 33 -> { Shape w = path(p -> { p.moveTo(15, 14); p.curveTo(10, 5, 4, 6, 1.6, 9); p.curveTo(2, 13, 3.4, 14.4, 4.6, 15); p.curveTo(4.4, 18, 6, 19.4, 7.4, 19.8); p.curveTo(8, 23, 11, 25, 15, 25.6); p.closePath(); }); AffineTransform f = new AffineTransform(-1, 0, 0, 1, 32, 0); body(sum(w, f.createTransformedShape(w), oval(16, 20, 4, 5.6))); shade(sum(seg(1, 5.6, 14.6, 12.4, 15.6), seg(1, 8, 19.4, 12.6, 19.8), f.createTransformedShape(seg(1, 5.6, 14.6, 12.4, 15.6)), f.createTransformedShape(seg(1, 8, 19.4, 12.6, 19.8))), 120); Shape h = minus(oval(16, 6, 6.6, 3), oval(16, 6, 4.4, 1.5)); top(line(1.6, h), INK); fade(h, 0xFFF2A8, 0xF5B02B, 3, 9); } // Engel
			case 34 -> { Shape s = sum(box(12.4, 5, 7.2, 9, 1), oval(16, 20.4, 9.8, 9)); fill(a, line(3.4, s), new Color(38, 38, 46)); shade(s, 235); shade(both(oval(16, 20.4, 8, 7.4), new Rectangle2D.Double(0, 18.4, 32, 14)), 170); part(box(11.4, 2.4, 9.2, 4, 2), 0xC98F55, 0x855528); top(new Rectangle2D.Double(8.2, 18, 15.6, 1.2), WHITE, 200); top(oval(13, 23, 1.5), WHITE, 220); top(oval(18.6, 21.6, 1), WHITE, 220); top(oval(17.4, 25.4, 1.2), WHITE, 220); gloss(10.2, 16.4, 1.7, 0.9, -50); } // Trank
			case 35 -> { part(minus(oval(16, 16.6, 13), oval(16, 16.6, 4)), 0xF0C28A, 0xB97A3E); body(minus(sum(oval(16, 15.4, 11.6, 11), ring(7, oval(16, 5.6, 3.4, 2.4))), oval(16, 16, 4.8))); int[] cs = {GOLD, BLUE, WHITE, RED, 0x5BE07A, WHITE, GOLD, BLUE}; for (int k = 0; k < 8; k++) top(turn(turn(box(14.6, 7.4, 2.8, 1.3, 1.3), k * 50, 16, 8), k * 45), cs[k]); } // Donut
			case 36 -> { body(sum(path(p -> { p.moveTo(8, 3.6); p.lineTo(24, 3.6); p.curveTo(24, 14, 21, 19, 16, 19.6); p.curveTo(11, 19, 8, 14, 8, 3.6); p.closePath(); }), minus(oval(7, 8.6, 5), oval(7, 8.6, 2.6)), minus(oval(25, 8.6, 5), oval(25, 8.6, 2.6)), box(14.4, 18, 3.2, 6, 0))); part(box(9.4, 23.4, 13.2, 5.6, 2), 0x55505F, 0x2B2833); top(star(16, 10, 4.6, 2, 5), WHITE); top(box(9.8, 5.4, 1.5, 7, 1.4), WHITE, 170); } // Pokal
			case 37 -> { top(line(3.2, new Arc2D.Double(18, 3, 9, 9, 60, 120, Arc2D.OPEN)), INK); top(line(1.6, new Arc2D.Double(18, 3, 9, 9, 60, 120, Arc2D.OPEN)), 0xD9B27C); body(sum(oval(14.4, 19, 11), turn(box(17, 5.6, 7, 5, 1), 40, 20, 8))); gloss(9.6, 13.4, 2.8, 1.7, -40); top(star(26.6, 5, 5.2, 2.2, 7), 0xFF7A1F); top(star(26.6, 5, 3, 1.3, 7), 0xFFF0A0); } // Bombe
			case 38 -> { Shape s = path(p -> { p.moveTo(2, 16); p.quadTo(16, 0, 30, 16); p.quadTo(16, 32, 2, 16); p.closePath(); }); fill(a, line(3.4, s), new Color(38, 38, 46)); top(s, WHITE); Shape clip = a.getClip(); body(oval(16, 16, 7)); b.setComposite(AlphaComposite.Clear); b.fill(oval(16, 16, 8)); b.setComposite(AlphaComposite.SrcOver); shade(ring(10, seg(0.8, 16, 12, 16, 9.8)), 120); top(oval(16, 16, 3.1), INK); top(oval(13.8, 13.4, 1.7), WHITE); } // Auge
			default -> { part(seg(1.4, 16, 18, 17, 30), 0x5BD07A, 0x2C8A47); part(path(p -> { p.moveTo(17, 26); p.quadTo(20, 19, 27, 20); p.quadTo(25, 27, 17, 26); p.closePath(); }), 0x74E08F, 0x2C8A47); body(sum(oval(16, 11.4, 9, 8.6), oval(9.4, 9.4, 4.6), oval(22.6, 9.4, 4.6))); shade(sum(arc(1.3, 16, 10.4, 3, 20, 250), arc(1.3, 15.6, 11, 5.8, 150, 200), arc(1.3, 16.6, 10.6, 6.6, -60, 130)), 100); gloss(10, 7, 1.8, 1, -40); } // Rose
		}
	}

	static Graphics2D[] open(BufferedImage... imgs) {
		Graphics2D[] g = new Graphics2D[imgs.length];
		for (int i = 0; i < g.length; i++) {
			g[i] = imgs[i].createGraphics();
			g[i].setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g[i].setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		}
		return g;
	}

	/** Platz 0 in SHIP: schiefe Sonnenbrille, genau auf den Stern (font/logo.png, 144 x 144) gezeichnet. */
	static void shades(File dir) throws Exception {
		BufferedImage m = new BufferedImage(576, 576, BufferedImage.TYPE_INT_ARGB), out = new BufferedImage(144, 144, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = open(m)[0];
		g.scale(4, 4);
		g.rotate(Math.toRadians(-11), 72, 66);
		Shape l = path(p -> { p.moveTo(22, 50); p.lineTo(68, 50); p.curveTo(70, 70, 62, 86, 46, 86); p.curveTo(30, 86, 22, 74, 22, 50); p.closePath(); });
		Shape r = AffineTransform.getTranslateInstance(54, 0).createTransformedShape(l);
		Area frame = sum(l, r, box(18, 47, 108, 10, 5), box(64, 50, 16, 12, 4));
		g.setColor(new Color(255, 255, 255, 235));
		g.fill(line(5, frame));
		g.setColor(new Color(0x0B0B10));
		g.fill(frame);
		for (Shape s : new Shape[]{l, r}) {
			double x = s.getBounds2D().getX();
			g.setPaint(new GradientPaint(0, 54, new Color(0x3A3A4C), 0, 84, new Color(0x08080C)));
			g.fill(both(s, new Rectangle2D.Double(x + 4, 56, 38, 27)));
			g.setColor(new Color(255, 255, 255, 215));
			g.fill(both(s, poly(x + 12, 58, x + 22, 58, x + 13, 76, x + 7, 70)));
		}
		g.dispose();
		for (int y = 0; y < 144; y++) for (int x = 0; x < 144; x++) {
			int a = 0, cr = 0, cg = 0, cb = 0;
			for (int k = 0; k < 16; k++) { int q = m.getRGB(x * 4 + k % 4, y * 4 + k / 4), al = q >>> 24; a += al; cr += (q >> 16 & 255) * al; cg += (q >> 8 & 255) * al; cb += (q & 255) * al; }
			if (a > 0) out.setRGB(x, y, a / 16 << 24 | cr / a << 16 | cg / a << 8 | cb / a);
		}
		if (out.getRGB(136, 74) >>> 24 == 0) out.setRGB(136, 74, 0x01FFFFFF); // so breit wie der Stern
		javax.imageio.ImageIO.write(out, "png", new File(dir, "star_shades.png"));
		System.out.println("{\"type\": \"bitmap\", \"file\": \"jenoxxclient:font/star_shades.png\", \"ascent\": 8, \"height\": 9, \"chars\": [\"\\" + "ue070\"]},");
	}

	/** Nur die Symbole aus SHIP, dazu die Eintraege fuer die Schrift. */
	static void ship(File dir, BufferedImage low, BufferedImage top) throws Exception {
		shades(dir);
		BufferedImage plus = new BufferedImage(40, 72, BufferedImage.TYPE_INT_ARGB); // so hoch wie der Stern, oben drin ein kleines Plus: hat eine Rolle oder JenoXx+
		Graphics2D g = open(plus)[0];
		g.scale(40 / 48.0, 40 / 48.0);
		Shape s = sum(box(18, 6, 12, 36, 5), box(6, 18, 36, 12, 5));
		fill(g, line(8, s), new Color(0x14141A));
		fill(g, s, Color.WHITE);
		javax.imageio.ImageIO.write(plus, "png", new File(dir, "role_plus.png"));
		if (java.util.Arrays.stream(SHIP).allMatch(i -> i == STAR)) {
			return; // noch kein Symbol mit eigenem Koerper
		}
		int rows = (SHIP.length + COLS - 1) / COLS;
		BufferedImage[] from = {low, top};
		String[] name = {"creators", "creators_top"};
		for (int k = 0; k < 2; k++) {
			BufferedImage out = new BufferedImage(C * COLS, C * rows, BufferedImage.TYPE_INT_ARGB);
			StringBuilder chars = new StringBuilder();
			for (int i = 0; i < rows * COLS; i++) {
				if (i < SHIP.length && SHIP[i] >= 0) out.setRGB(i % COLS * C, i / COLS * C, C, C, from[k].getRGB(SHIP[i] % COLS * C, SHIP[i] / COLS * C, C, C, null, 0, C), 0, C);
				chars.append(i % COLS == 0 ? (i == 0 ? "\"" : "\", \"") : "").append(String.format("\\%c%04x", 'u', i < SHIP.length && SHIP[i] >= 0 ? (k == 0 ? 0xE010 : 0xE040) + i : 0));
			}
			javax.imageio.ImageIO.write(out, "png", new File(dir, name[k] + ".png"));
			System.out.println("{\"type\": \"bitmap\", \"file\": \"jenoxxclient:font/" + name[k] + ".png\", \"ascent\": 8, \"height\": 9, \"chars\": [" + chars + "\"]},");
		}
	}

	public static void main(String[] args) throws Exception {
		BufferedImage low = new BufferedImage(C * COLS, C * ROWS, BufferedImage.TYPE_INT_ARGB), top = new BufferedImage(C * COLS, C * ROWS, BufferedImage.TYPE_INT_ARGB);
		for (int i = 0; i < COLS * ROWS; i++) {
			BufferedImage x = new BufferedImage(C, C, BufferedImage.TYPE_INT_ARGB), y = new BufferedImage(C, C, BufferedImage.TYPE_INT_ARGB);
			Graphics2D[] g = open(x, y);
			a = g[0];
			b = g[1];
			for (Graphics2D q : g) {
				q.translate(1.2, 1.2);
				q.scale((C - 2.4) / 32, (C - 2.4) / 32);
			}
			icon(i);
			for (BufferedImage q : new BufferedImage[]{x, y}) { // beide gleich breit: sonst laegen die Zeichen nicht uebereinander
				if (q.getRGB(C - 1, C - 1) >>> 24 == 0) q.setRGB(C - 1, C - 1, 0x01FFFFFF);
			}
			low.getRaster().setRect(i % COLS * C, i / COLS * C, x.getRaster());
			top.getRaster().setRect(i % COLS * C, i / COLS * C, y.getRaster());
		}
		ship(new File(args[0]), low, top);
		if (args.length > 1) {
			int[] cs = {0xFFD23D, 0xFF4D6A, 0x3DD8FF, 0xFF8A3D, 0x7CE4FF, 0xC9B8FF, 0xFFC93D, 0x8FD8FF, 0xC45CFF, 0x7B5CFF, 0xB9D4E8, 0x5C9DFF, 0x3DD8FF, 0xE0A06A, 0x7CFF6B, 0xFF7CC8, 0xFF8A5C, 0xFFFFFF, 0xDDE6FF, 0xF2F2F2, 0x5C9DFF, 0xFF4D6A, 0x2BD96A, 0xFFD23D, 0xFFB060, 0x2BD9A0, 0xFF8A3D, 0x7CFF6B, 0x7CE06B, 0xFFFFFF, 0x9FB4C8, 0x9CFF6B, 0xFF4D4D, 0xFFFFFF, 0xFF5CC8, 0xFF8AC0, 0xFFD23D, 0x6A6A80, 0x2BD9A0, 0xFF3D5A};
			int k = 3, w = C * COLS * k;
			BufferedImage p = new BufferedImage(w + 8 * 26, C * ROWS * k, BufferedImage.TYPE_INT_RGB);
			Graphics2D q = p.createGraphics();
			q.setColor(new Color(0x26303A));
			q.fillRect(0, 0, p.getWidth(), p.getHeight());
			q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			for (int i = 0; i < 40; i++) {
				BufferedImage m = new BufferedImage(C, C, BufferedImage.TYPE_INT_ARGB);
				int c = cs[i];
				for (int v = 0; v < C; v++) for (int u = 0; u < C; u++) {
					int s = low.getRGB(i % COLS * C + u, i / COLS * C + v);
					m.setRGB(u, v, s & 0xFF000000 | (s >> 16 & 255) * (c >> 16 & 255) / 255 << 16 | (s >> 8 & 255) * (c >> 8 & 255) / 255 << 8 | (s & 255) * (c & 255) / 255);
				}
				m.createGraphics().drawImage(top.getSubimage(i % COLS * C, i / COLS * C, C, C), 0, 0, null);
				q.drawImage(m, i % COLS * C * k, i / COLS * C * k, C * k, C * k, null);
				q.drawImage(m, w + i % COLS * 26 + 3, i / COLS * 60 + 10, 18, 18, null);
			}
			javax.imageio.ImageIO.write(p, "png", new File(args[1]));
		}
	}
}
