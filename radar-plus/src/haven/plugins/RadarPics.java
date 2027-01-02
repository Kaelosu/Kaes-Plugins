package haven.plugins;

import haven.*;
import haven.minimap.Marker;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What is drawn on the map: shapes and the game's pictures, in any size, with a border. */
final class RadarPics {
    private RadarPics() {
    }

    static final String[] SIZES = {"smallest", "small", "normal", "large", "largest"};
    private static final double[] TIMES = {0.6, 0.8, 1, 1.35, 1.8};
    /** What goes around a picture: its own outline, or a plate behind it. */
    static final String[] FRAMES = {"outline", "circle", "square", "diamond"};

    /** What is behind a picture that has a shape around it. */
    static final Color PLATE = new Color(0x1a2027);

    static double times(String size) {
        for (int i = 0; i < SIZES.length; i++)
            if (SIZES[i].equals(size))
                return TIMES[i];
        return 1;
    }

    private static final Map<String, Tex> made = new HashMap<String, Tex>();
    private static final Set<String> bad = new HashSet<String>();

    private static Tex keep(String k, BufferedImage b) {
        if (made.size() > 600) {
            for (Tex t : made.values())
                t.dispose();
            made.clear();
        }
        Tex t = new TexI(b);
        made.put(k, t);
        return t;
    }

    private static Graphics2D pen(BufferedImage b) {
        Graphics2D g = b.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return g;
    }

    /** In a square of one, around nothing. */
    private static Shape outline(String shape) {
        if (shape.equals("square"))
            return new Rectangle2D.Double(-0.5, -0.5, 1, 1);
        double[][] p = shape.equals("up") ? new double[][] {{0, -0.5}, {0.5, 0.5}, {-0.5, 0.5}} : shape.equals("down") ? new double[][] {{0, 0.5}, {0.5, -0.5}, {-0.5, -0.5}}
            : shape.equals("diamond") ? new double[][] {{0, -0.5}, {0.5, 0}, {0, 0.5}, {-0.5, 0}} : shape.equals("pentagon") ? new double[][] {{0, -0.5}, {0.5, 0}, {0.27, 0.5}, {-0.27, 0.5}, {-0.5, 0}} : null;
        if (p == null)
            return new Ellipse2D.Double(-0.5, -0.5, 1, 1);
        Path2D.Double r = new Path2D.Double();
        for (int i = 0; i < p.length; i++)
            if (i == 0)
                r.moveTo(p[i][0], p[i][1]);
            else
                r.lineTo(p[i][0], p[i][1]);
        r.closePath();
        return r;
    }

    private static Shape at(String shape, double x, double y, double size) {
        AffineTransform t = AffineTransform.getTranslateInstance(x, y);
        t.scale(size, size);
        return t.createTransformedShape(outline(shape));
    }

    /** Fill, border and a thin dark edge, the way the client's own shapes have one. */
    private static void shape(Graphics2D g, String shape, Color c, Color border, double x, double y, double size, double wide) {
        Shape s = at(shape, x, y, size);
        if (border != null) {
            g.setColor(Color.BLACK);
            g.setStroke(new BasicStroke((float) (wide * 2 + 2), BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER));
            g.draw(s);
            g.setColor(border);
            g.setStroke(new BasicStroke((float) (wide * 2), BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER));
            g.draw(s);
        } else {
            g.setColor(Color.BLACK);
            g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER));
            g.draw(s);
        }
        g.setColor(c);
        g.fill(s);
    }

    /** A shape; the client's own where nothing is asked of it (that one is white, and is coloured as it is drawn). */
    static Tex shape(String shape, Color c, Color border, double times) {
        String k = "s/" + shape + "/" + c.getRGB() + "/" + (border == null ? "" : border.getRGB()) + "/" + times;
        Tex t = made.get(k);
        if (t != null)
            return t;
        double size = (Marker.Shape.get(shape).sz - 2) * times, wide = 1.6 * Math.max(1, Math.sqrt(times));
        int n = (int) Math.ceil(size + 2 * (border == null ? 1 : wide * 1.6 + 1)) + 2 | 1;
        BufferedImage b = TexI.mkbuf(new Coord(n, n));
        Graphics2D g = pen(b);
        shape(g, shape, c, border, n / 2.0, n / 2.0, size, wide);
        g.dispose();
        return keep(k, b);
    }

    /** A picture of the game, or null if there is none by that name; what isn't here yet throws Loading. */
    private static BufferedImage image(String res) {
        if (bad.contains(res))
            return null;
        try {
            Resource.Image i = Resource.load(res).layer(Resource.imgc);
            if (i != null && i.img != null)
                return i.img;
        } catch (Loading l) {
            throw l;
        } catch (RuntimeException e) {
            /* not a name of the game's, or the server can't be reached */
        }
        bad.add(res);
        return null;
    }

    private static final int SIDE = 20;

    static Tex picture(String res, Color border, String frame, double times) {
        String k = "p/" + res + "/" + (border == null ? "" : border.getRGB()) + "/" + frame + "/" + times;
        Tex t = made.get(k);
        if (t != null)
            return t;
        BufferedImage in = image(res);
        if (in == null)
            return null;
        int side = (int) Math.round(SIDE * times);
        double f = (double) side / Math.max(in.getWidth(), in.getHeight());
        Coord sz = new Coord(Math.max(1, (int) Math.round(in.getWidth() * f)), Math.max(1, (int) Math.round(in.getHeight() * f)));
        boolean plate = !frame.equals("outline");
        BufferedImage pic;
        if (f < 1) {
            BufferedImage from = TexI.mkbuf(new Coord(in.getWidth(), in.getHeight()));
            Graphics2D g = from.createGraphics();
            g.drawImage(in, 0, 0, null);
            g.dispose();
            /* the dark edge the client gives its icons */
            if (!plate)
                from = PUtils.rasterimg(PUtils.blurmask2(from.getRaster(), 1, 1, Color.BLACK));
            pic = PUtils.convolvedown(from, sz, new PUtils.Hanning(1));
        } else {
            pic = TexI.mkbuf(sz);
            Graphics2D g = pen(pic);
            g.drawImage(in, 0, 0, sz.x, sz.y, null);
            g.dispose();
        }
        double wide = 1.6 * Math.max(1, Math.sqrt(times));
        int more = border == null && !plate ? 0 : plate ? (int) Math.ceil(side * (frame.equals("diamond") ? 0.42 : frame.equals("circle") ? 0.2 : 0.08) + wide * 1.5 + 2) : (int) Math.ceil(wide) + 1;
        BufferedImage b = TexI.mkbuf(new Coord(side + more * 2, side + more * 2));
        Graphics2D g = pen(b);
        int x = more + (side - sz.x) / 2, y = more + (side - sz.y) / 2;
        double mid = more + side / 2.0;
        if (plate)
            shape(g, frame, PLATE, RadarBook.or(border, Color.WHITE), mid, mid, side * (frame.equals("diamond") ? 1.7 : frame.equals("circle") ? 1.3 : 1.08), wide);
        else if (border != null) {
            halo(b, pic, x, y, wide + 0.8, Color.BLACK);
            halo(b, pic, x, y, wide, border);
        }
        g.drawImage(pic, x, y, null);
        g.dispose();
        return keep(k, b);
    }

    /** The picture's own outline, that much wider, in one colour. */
    private static void halo(BufferedImage to, BufferedImage pic, int px, int py, double wide, Color c) {
        int w = to.getWidth(), h = to.getHeight(), r = (int) Math.ceil(wide);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                double most = 0;
                for (int dy = -r; dy <= r; dy++)
                    for (int dx = -r; dx <= r; dx++) {
                        int sx = x + dx - px, sy = y + dy - py;
                        if (sx < 0 || sy < 0 || sx >= pic.getWidth() || sy >= pic.getHeight())
                            continue;
                        double a = Math.min(1, wide + 0.5 - Math.hypot(dx, dy));
                        if (a > 0)
                            most = Math.max(most, a * Math.min(1, (pic.getRGB(sx, sy) >>> 24) / 160.0));
                    }
                if (most <= 0)
                    continue;
                int old = to.getRGB(x, y);
                double oa = (old >>> 24) / 255.0, na = most + oa * (1 - most);
                int v = (int) Math.round(na * 255) << 24;
                for (int s = 0; s <= 16; s += 8)
                    v |= (int) Math.round(((c.getRGB() >> s & 255) * most + (old >> s & 255) * oa * (1 - most)) / na) << s;
                to.setRGB(x, y, v);
            }
    }

    /** The picture the game itself has for a thing. */
    static String of(Gob g) {
        GobIcon i = g.getattr(GobIcon.class);
        try {
            Resource r = i == null ? null : i.res.get();
            return r == null ? null : r.name;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /* ---- all there are ---- */

    /** What things around had, first; it is kept. */
    private static List<String> seen;

    static synchronized List<String> seen() {
        if (seen == null) {
            seen = new ArrayList<String>();
            for (String s : RadarPlus.setting("pictures", "").split(","))
                if (!s.isEmpty())
                    seen.add(s);
        }
        return seen;
    }

    static synchronized void saw(String res) {
        if (res == null || res.contains(",") || seen().contains(res) || seen().size() > 300)
            return;
        List<String> l = new ArrayList<String>(seen());
        l.add(res);
        seen = l;
        StringBuilder b = new StringBuilder();
        for (String s : l)
            b.append(b.length() == 0 ? "" : ",").append(s);
        RadarPlus.set("pictures", b.toString());
    }

    private static List<String> known;

    static List<String> all() {
        if (known == null) {
            known = new ArrayList<String>();
            try (InputStream in = RadarPics.class.getResourceAsStream("radarplus-pictures.txt"); BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
                for (String s; (s = r.readLine()) != null;)
                    if (!s.isEmpty())
                        known.add("gfx/" + s);
            } catch (Exception e) {
                RadarPlus.log0("NOTE\tno list of pictures: " + e);
            }
        }
        List<String> l = new ArrayList<String>(seen());
        for (String s : known)
            if (!l.contains(s))
                l.add(s);
        return l;
    }

    private static final Set<String> told = new HashSet<String>();

    /** For a picture that somebody chose; not for all that are leafed through. */
    static void missing(String res) {
        if (bad.contains(res) && told.add(res))
            RadarPlus.log0("NOTE\tthere is no picture " + res);
    }
}
