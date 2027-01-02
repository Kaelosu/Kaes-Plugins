package haven.plugins;

import haven.*;
import haven.minimap.ConfigGroup;
import haven.minimap.Marker;
import haven.minimap.MarkerFactory;
import haven.minimap.MarkerTemplate;
import haven.minimap.Radar;
import haven.minimap.RadarConfig;

import java.awt.Color;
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
        final String label;
        /** What it was made from. */
        private boolean show, icon;
        private int order;
        private Color color;
        private String shape;
        /** A state that has a colour of its own shows it on the game's picture too. */
        final Color badge;
        final Style style;
        /** You are close to it, and it is one that blinks then: all of it, or what is around it. */
        boolean close, whole, edge;

        Mark(String res, Gob g, MarkerTemplate t, String label, Color badge, Style style) {
            super(res, g, t);
            this.label = label;
            this.badge = badge;
            this.style = style;
        }

        public String getTooltip() { return label; }

        /** All of it comes and goes: also when only its border should, but it has none. */
        private boolean blinks() {
            boolean pic = template.showicon && (style.icon != null || Config.radar_icons && gob.getattr(GobIcon.class) != null);
            return whole || edge && style.border == null && !(pic && !style.frame.equals("outline"));
        }

        /** The client's own calls, for people it finds on the kin list; that is looked at here. */
        public void override(String name, Color c) {}

        public void draw(GOut g, Coord c, double scale) {
            boolean dark = close && System.currentTimeMillis() % 600 < 300;
            if (dark && blinks())
                return;
            Coord3f p = gob.getc();
            if (p == null)
                return;
            Coord at = new Coord((int) p.x, (int) p.y).div(MCache.tilesz).add(c);
            Style s = style;
            Color border = dark ? RadarPics.PLATE : s.border;
            /* larger while it is there, or it goes unseen among the others */
            double times = close && blinks() ? s.times * 1.3 : s.times;
            boolean plain = s.plain() && times == 1;
            /* a picture that was chosen is there whatever the client's own option for icons says */
            if (template.showicon && (Config.radar_icons || s.icon != null))
                try {
                    Tex tex = null;
                    if (s.icon != null)
                        tex = RadarPics.picture(s.icon, dark && s.frame.equals("outline") ? null : border, s.frame, times);
                    if (tex == null && s.icon != null)
                        RadarPics.missing(s.icon);
                    if (tex == null && Config.radar_icons) {
                        GobIcon icon = gob.getattr(GobIcon.class);
                        String own = icon == null || plain ? null : RadarPics.of(gob);
                        tex = icon == null ? null : own == null ? icon.tex() : RadarPics.picture(own, dark && s.frame.equals("outline") ? null : border, s.frame, times);
                    }
                    if (tex != null) {
                        g.image(tex, at.sub(tex.sz().div(2)));
                        if (badge != null) {
                            Tex b = RadarPics.shape(s.shape, badge, null, 0.75 * Math.max(0.8, s.times));
                            int off = (int) Math.round(8 * s.times);
                            g.image(b, at.add(off, off).sub(b.sz().div(2)));
                        }
                        return;
                    }
                } catch (Loading l) {
                }
            if (!plain) {
                Tex tex = RadarPics.shape(s.shape, template.color, dark ? null : s.border, times);
                g.image(tex, at.sub(tex.sz().div(2)));
                return;
            }
            g.chcolor(template.color);
            Tex tex = template.shape.tex;
            g.image(tex, at.sub(tex.sz().div(2)));
            g.chcolor();
        }
    }

    /** What is this plugin's own of a look. */
    static final class Style {
        final double times;
        final Color border;
        final String frame, icon, shape;

        Style(String size, Color border, String frame, String icon, String shape) {
            times = RadarPics.times(size == null ? RadarPlus.setting("size", "normal") : size);
            this.border = border;
            this.frame = frame == null ? "outline" : frame;
            this.icon = icon;
            this.shape = shape;
        }

        static Style of(RadarBook.State s, RadarBook.Entry e, String shape) {
            return new Style(RadarBook.of(s, e, "size"), RadarBook.color(RadarBook.of(s, e, "border")), RadarBook.of(s, e, "frame"), RadarBook.of(s, e, "icon"), shape);
        }

        /** As the client draws it. */
        boolean plain() { return times == 1 && border == null && frame.equals("outline"); }

        boolean like(Style s) {
            return s == this || s != null && s.times == times && RadarBook.same(border, s.border) && frame.equals(s.frame) && RadarBook.same(icon, s.icon) && RadarBook.same(shape, s.shape);
        }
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
    /** Never changed, only replaced: the client asks for one of them from the thread that reads what the server sends. */
    private volatile Map<Long, Mark> marks = new HashMap<Long, Mark>();
    private Marker[] now = new Marker[0];
    private final Set<Long> gone = new HashSet<Long>();
    private final Map<String, Object> found = new HashMap<String, Object>();
    private final Map<Object, Style> styles = new HashMap<Object, Style>();
    private static final Object OTHER = new Object();
    private volatile int turn = -1;
    private volatile long last;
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
        return marks.get(id);
    }

    public Marker get(Gob g) { return getMarker(g.id); }

    /**
     * The list of objects is asked for before this one's own lock is taken, never while it is held: the thread that reads what the server sends
     * holds the objects' lock and wants to know of a marker, and the two waited for each other for good.
     */
    public Marker[] getMarkers() {
        List<Gob> all = null;
        if (due())
            synchronized (glob.oc) {
                all = new ArrayList<Gob>(glob.oc.getGobs());
            }
        return markers(all);
    }

    private boolean due() {
        long t = System.currentTimeMillis();
        return t - last >= EVERY || t < last || turn != plus.book.turn;
    }

    private synchronized Marker[] markers(List<Gob> all) {
        if (all != null && due()) {
            last = System.currentTimeMillis();
            long n = System.nanoTime();
            try {
                look(all);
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
                    Map<Long, Mark> m = new HashMap<Long, Mark>(marks);
                    m.keySet().removeAll(gone);
                    marks = m;
                    gone.clear();
                }
            }
        }
        return now;
    }

    private Style style(RadarBook.State s, RadarBook.Entry e, String shape) {
        Object k = s != null ? s : e != null ? e : OTHER;
        Style r = styles.get(k);
        if (r == null)
            styles.put(k, r = e == null ? new Style(null, null, null, null, shape) : Style.of(s, e, shape));
        return r;
    }

    private static final Object NONE = new Object();

    private void look(List<Gob> all) {
        RadarBook book = plus.book;
        if (turn != book.turn) {
            turn = book.turn;
            found.clear();
            styles.clear();
        }
        synchronized (gone) {
            gone.clear();
        }
        Map<Long, Mark> next = new HashMap<Long, Mark>();
        List<Marker> show = new ArrayList<Marker>();
        long me = plus.me(), n = System.currentTimeMillis();
        /* the game is still putting the world there: what comes in now was there before */
        if (here == 0 && me >= 0)
            for (Gob g : all)
                if (g.id == me)
                    here = n;
        boolean was0 = quiet;
        quiet = here == 0 || n - here < SETTLE;
        if (was0 && !quiet && RadarPlus.setting("atlogin", "off").equals("on"))
            heard.clear();
        Gob self = null;
        for (Gob g : all)
            if (g.id == me && me >= 0)
                self = g;
        double reach = 11.0 * RadarPlus.reach();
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
                m = mark(was, res, g, true, Color.WHITE, "circle", 0, true, RadarFacts.last(res), null, style(null, null, "circle"));
            } else {
                RadarFacts x = e.states.isEmpty() && !person ? null : Seen.look(g, res, me);
                /* the one that says the most; what is only for the ear has no say in the looks */
                RadarBook.State s = null, ear = null;
                int sw = 0, ew = 0;
                String so = "|";
                if (x != null)
                    for (RadarBook.State k : e.states) {
                        int w = k.weight;
                        if (!x.in(k.when()))
                            continue;
                        so += k.when() + "|";
                        if (w > sw && !k.mute()) {
                            s = k;
                            sw = w;
                        }
                        if (w > ew && k.n.get("sound") != null) {
                            ear = k;
                            ew = w;
                        }
                    }
                Color c = s == null ? e.color() : s.color();
                String t = s == null ? RadarBook.or(e.text(), res) : s.text().isEmpty() ? res : s.text();
                KinInfo k = g.getattr(KinInfo.class);
                if (k != null && k.name != null && !k.name.isEmpty()) {
                    /* a look for all players leaves those on the kin list their name and colour */
                    boolean any = s == null || s.when().equals("player") || s.n.get("text") == null;
                    t = any ? k.name : k.name + " (" + t + ")";
                    if (s == null || s.when().equals("player") || s.n.get("color") == null)
                        c = k.group >= 0 && k.group < BuddyWnd.gc.length ? BuddyWnd.gc[k.group] : c;
                }
                Color badge = "true".equals(RadarBook.of(s, e, "dot")) ? c : null;
                String shape = s == null ? e.shape() : s.shape();
                m = mark(was, res, g, s == null ? e.show() : s.show(), c, shape, g.id == me ? -100 : RadarBook.number(RadarBook.of(s, e, "order"), 0), s == null ? e.icon() : s.icon(), t, badge, style(s, e, shape));
                boolean whole = "true".equals(RadarBook.of(s, e, "blink")), edge = "true".equals(RadarBook.of(s, e, "blinkborder"));
                boolean close = self != null && g.id != me && m.template.visible && (whole || edge) && Math.hypot(g.rc.x - self.rc.x, g.rc.y - self.rc.y) <= reach;
                /* the thing itself flashes once, too */
                if (close && (was == null || !was.close))
                    g.setattr(new GobHighlight(g));
                m.close = close;
                m.whole = whole;
                m.edge = edge;
                if (g.id != me)
                    hear(g.id, m, ear, so, e, n, person);
            }
            next.put(g.id, m);
            if (m.template.visible)
                show.add(m);
            if (m != was && blink())
                g.setattr(new GobBlink(g, m));
        }
        Marker[] a = show.toArray(new Marker[0]);
        Arrays.sort(a);
        /* what blinks is on top, or the others hide that it does */
        int k0 = 0;
        List<Marker> top = new ArrayList<Marker>();
        for (Marker m : a)
            if (((Mark) m).close)
                top.add(m);
            else
                a[k0++] = m;
        for (Marker m : top)
            a[k0++] = m;
        marks = next;
        now = a;
        if (heard.size() > 5000)
            for (java.util.Iterator<Heard> i = heard.values().iterator(); i.hasNext();)
                if (n - i.next().last > AWAY)
                    i.remove();
    }

    /* ---- sounds ---- */

    /** Something that was out of sight for this long is new again. */
    private static final long AWAY = 120000;

    private static final class Heard {
        long last, due;
        /** All that was so when it was last looked at. */
        String state;
    }

    /** When you yourself came into the world, and how long after it nothing rings: you are a player who comes into view, too. */
    private long here;
    private static final long SETTLE = 4000;
    private boolean quiet = true;
    /** Whether somebody is on the kin list comes a moment after them. */
    private static final long KNOW = 350;

    private final Map<Long, Heard> heard = new HashMap<Long, Heard>();
    /** A field of daisies rings once. */
    private final Map<String, Long> rang = new HashMap<String, Long>();
    int rings;

    /** When it comes on the map, and when it turns into something that has a sound of its own. */
    private void hear(long id, Mark m, RadarBook.State s, String so, RadarBook.Entry e, long n, boolean person) {
        Heard h = heard.get(id);
        if (!m.template.visible) {
            if (h != null)
                h.last = 0;
            return;
        }
        String snd = RadarBook.of(s, e, "sound");
        boolean fresh = h == null || n - h.last > AWAY, turned = !fresh && s != null && !h.state.contains("|" + s.when() + "|");
        if (h == null)
            heard.put(id, h = new Heard());
        h.last = n;
        h.state = so;
        if (quiet) {
            h.due = 0;
            return;
        }
        if (fresh || turned)
            h.due = person ? n + KNOW : n;
        if (h.due == 0 || n < h.due)
            return;
        h.due = 0;
        if (snd == null || snd.equals("none"))
            return;
        String k = e.match + "/" + (s == null ? "" : s.when());
        Long t = rang.get(k);
        if (t != null && n - t < 4000)
            return;
        rang.put(k, n);
        rings++;
        RadarSound.play(snd, RadarBook.number(RadarBook.of(s, e, "volume"), 100));
        plus.log("RING\t" + m.name + "\t" + snd);
    }

    private static boolean blink() { return Config.blink; }

    /** The same one again, unless something about it is different now. This is asked for everything around, five times a second. */
    private static Mark mark(Mark was, String res, Gob g, boolean show, Color c, String shape, int order, boolean icon, String text, Color badge, Style style) {
        if (was != null && was.gob == g && was.show == show && was.icon == icon && was.order == order && was.color.equals(c) && was.shape.equals(shape) && RadarBook.same(was.label, text) && RadarBook.same(was.badge, badge) && was.style.like(style))
            return was;
        Mark m = new Mark(res, g, new MarkerTemplate(c, show, text, true, Marker.Shape.get(shape), order, icon), text, badge, style);
        m.show = show;
        m.icon = icon;
        m.order = order;
        m.color = c;
        m.shape = shape;
        return m;
    }
}
