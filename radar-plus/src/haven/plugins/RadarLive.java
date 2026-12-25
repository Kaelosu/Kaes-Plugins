package haven.plugins;

import haven.*;
import haven.minimap.ConfigGroup;
import haven.minimap.Marker;
import haven.minimap.MarkerFactory;
import haven.minimap.MarkerTemplate;
import haven.minimap.Radar;
import haven.minimap.RadarConfig;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Takes the place of the client's radar. That one decides once, when a thing comes into view, how it looks on the map, and
 * goes by its name alone; this one looks at everything a few times a second.
 */
final class RadarLive extends Radar {
    static final long EVERY = 200;

    /** A thing on the map, as it is now. */
    static final class Mark extends Marker {
        final String label, looks;
        /** A state that has a colour of its own shows it on the game's picture too. */
        final Color badge;

        Mark(String res, Gob g, MarkerTemplate t, String label, Color badge, String looks) {
            super(res, g, t);
            this.label = label;
            this.badge = badge;
            this.looks = looks;
        }

        public String getTooltip() { return label; }

        /** The client's own calls, for people it finds on the kin list; that is looked at here. */
        public void override(String name, Color c) {}

        public void draw(GOut g, Coord c, double scale) {
            Coord3f p = gob.getc();
            if (p == null)
                return;
            Coord at = new Coord((int) p.x, (int) p.y).div(MCache.tilesz).add(c);
            if (template.showicon && Config.radar_icons) {
                try {
                    GobIcon icon = gob.getattr(GobIcon.class);
                    Tex tex = icon == null ? null : icon.tex();
                    if (tex != null) {
                        g.image(tex, at.sub(tex.sz().div(2)));
                        if (badge != null) {
                            Tex b = dot();
                            g.chcolor(badge);
                            g.image(b, at.add(tex.sz().x / 2 - 7, tex.sz().y / 2 - 7));
                            g.chcolor();
                        }
                        return;
                    }
                } catch (Loading l) {
                }
            }
            g.chcolor(template.color);
            Tex tex = template.shape.tex;
            g.image(tex, at.sub(tex.sz().div(2)));
            g.chcolor();
        }
    }

    private static Tex dot;

    static Tex dot() {
        if (dot == null) {
            BufferedImage b = TexI.mkbuf(new Coord(9, 9));
            Graphics2D g = b.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(Color.BLACK);
            g.fill(new Ellipse2D.Double(0, 0, 9, 9));
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(1.4, 1.4, 6.2, 6.2));
            g.dispose();
            dot = new TexI(b);
        }
        return dot;
    }

    /** The check boxes of the client's own options work on this list then, and are kept. */
    private static final class Boxes extends MarkerFactory {
        private RadarLive of;

        Boxes(RadarConfig c) { super(c); }

        public void setConfig(RadarConfig c) {
            if (of != null)
                of.boxes(c);
        }
    }

    final RadarPlus plus;
    private final Glob glob;
    private final Boxes boxes;
    private boolean telling;
    private Map<Long, Mark> marks = new HashMap<Long, Mark>();
    private Marker[] now = new Marker[0];
    private final Set<Long> gone = new HashSet<Long>();
    private final Map<String, Object> found = new HashMap<String, Object>();
    private int turn = -1;
    private long last;
    /** For the log. */
    double cost;

    RadarLive(RadarPlus plus, Glob glob) {
        this.plus = plus;
        this.glob = glob;
        boxes = new Boxes(new RadarConfig());
        boxes.of = this;
        tell();
    }

    /** The client's options get the list as it is now. */
    void tell() {
        telling = true;
        try {
            OptWnd2.setRadarInfo(new RadarConfig(), boxes);
        } catch (RuntimeException e) {
            plus.log("NOTE\tthe options weren't told: " + e);
        } finally {
            telling = false;
        }
    }

    private void boxes(RadarConfig c) {
        if (telling || plus.book == null)
            return;
        for (ConfigGroup g : c.getGroups()) {
            RadarBook.Group m = plus.book.group(g.name);
            if (m != null && m.show() != g.show)
                plus.book.show(m, g.show);
        }
        plus.changed(false);
    }

    /* ---- what the client asks for ---- */

    public void add(Gob g, Indir<Resource> res) {}
    public void update() {}

    public void remove(Long id) {
        synchronized (gone) {
            gone.add(id);
        }
    }

    public void reload() { plus.reread(); }
    public void refresh(RadarConfig c) { plus.reread(); }

    public Marker getMarker(Long id) {
        synchronized (this) {
            return marks.get(id);
        }
    }

    public Marker get(Gob g) { return getMarker(g.id); }

    public synchronized Marker[] getMarkers() {
        long t = System.currentTimeMillis();
        if (t - last >= EVERY || t < last || turn != plus.book.turn) {
            last = t;
            long n = System.nanoTime();
            try {
                look();
            } catch (RuntimeException e) {
                plus.once("ERROR\tlooking around: " + e + " " + Arrays.toString(Arrays.copyOf(e.getStackTrace(), Math.min(4, e.getStackTrace().length))));
            }
            cost = cost * 0.98 + (System.nanoTime() - n) / 1e6 * 0.02;
        } else {
            synchronized (gone) {
                if (!gone.isEmpty()) {
                    List<Marker> l = new ArrayList<Marker>();
                    for (Marker m : now)
                        if (!gone.contains(m.gob.id))
                            l.add(m);
                    now = l.toArray(new Marker[0]);
                    marks.keySet().removeAll(gone);
                    gone.clear();
                }
            }
        }
        return now;
    }

    private static final Object NONE = new Object();

    private void look() {
        RadarBook book = plus.book;
        if (turn != book.turn) {
            turn = book.turn;
            found.clear();
        }
        List<Gob> all = new ArrayList<Gob>();
        synchronized (glob.oc) {
            all.addAll(glob.oc.getGobs());
        }
        synchronized (gone) {
            gone.clear();
        }
        Map<Long, Mark> next = new HashMap<Long, Mark>();
        List<Marker> show = new ArrayList<Marker>();
        long me = plus.me();
        for (Gob g : all) {
            String res = Seen.name(g);
            if (res == null)
                continue;
            Object f = found.get(res);
            if (f == null)
                found.put(res, f = RadarBook.or((Object) book.find(res), NONE));
            RadarBook.Entry e = f == NONE ? null : (RadarBook.Entry) f;
            boolean person = res.startsWith("gfx/borka/");
            Mark was = marks.get(g.id), m;
            if (e == null) {
                /* what the game itself has a picture for is shown, as before */
                if (!Config.radar_icons || g.getattr(GobIcon.class) == null)
                    continue;
                m = mark(was, res, g, true, Color.WHITE, "circle", 0, true, RadarFacts.last(res), null);
            } else {
                RadarFacts x = e.states.isEmpty() && !person ? null : Seen.look(g, res, me);
                RadarBook.State s = null;
                if (x != null)
                    for (RadarBook.State k : e.states)
                        if (x.in(k.when())) {
                            s = k;
                            break;
                        }
                Color c = s == null ? e.color() : s.color();
                String t = s == null ? RadarBook.or(e.text(), res) : s.text().isEmpty() ? res : s.text();
                Color badge = s != null && !s.color().equals(e.color()) ? s.color() : null;
                KinInfo k = g.getattr(KinInfo.class);
                if (k != null && k.name != null && !k.name.isEmpty()) {
                    /* a look for all players leaves those on the kin list their name and colour */
                    boolean any = s == null || s.when().equals("player");
                    t = any ? k.name : k.name + " (" + t + ")";
                    if (any)
                        badge = null;
                    if (any || s.n.get("color") == null)
                        c = k.group >= 0 && k.group < BuddyWnd.gc.length ? BuddyWnd.gc[k.group] : c;
                }
                m = mark(was, res, g, s == null ? e.show() : s.show(), c, s == null ? e.shape() : s.shape(), g.id == me ? -100 : e.order(), e.icon(), t, badge);
            }
            next.put(g.id, m);
            if (m.template.visible)
                show.add(m);
            if (m != was && blink())
                g.setattr(new GobBlink(g, m));
        }
        Marker[] a = show.toArray(new Marker[0]);
        Arrays.sort(a);
        marks = next;
        now = a;
    }

    private static boolean blink() { return Config.blink; }

    private static Mark mark(Mark was, String res, Gob g, boolean show, Color c, String shape, int order, boolean icon, String text, Color badge) {
        String looks = show + "/" + c.getRGB() + "/" + shape + "/" + order + "/" + icon + "/" + text + "/" + (badge == null ? 0 : badge.getRGB());
        if (was != null && was.gob == g && was.looks.equals(looks))
            return was;
        return new Mark(res, g, new MarkerTemplate(c, show, text, true, Marker.Shape.get(shape), order, icon), text, badge, looks);
    }
}
