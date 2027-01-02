package haven.plugins;

import haven.*;
import haven.minimap.Marker;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The list in the game: what is on the map and how it looks, what is near, and everything that can be added by name.
 * Drawn anew for each picture; whatever can be clicked says so while it is drawn.
 */
final class RadarWindow extends Widget {
    static final Color BACK = new Color(0x1a2027), SIDE = new Color(0x141920), LIFT = new Color(0x232c35), EDGE = new Color(0x33404c), BOX = new Color(0x10151a),
        TEXT = new Color(0xe4ebf1), DIM = new Color(0x97a6b3), FAINT = new Color(0x647481), TEAL = new Color(0x2dd4bf), DEEP = new Color(0x134e4a), RED = new Color(0xff7b72);
    /** Behind pictures, as many are dark. */
    private static final Color MAP = new Color(0x596673);
    private static final int W = 780, H = 540, NAV = 196, HEAD = 52, PAD = 16, ROW = 40;
    private static final int[] PALETTE = {0xffffff, 0xff5a52, 0xff8a1e, 0xffd23f, 0x7bd84f, 0x2dd4bf, 0x4aa8ff, 0x9d7bff, 0xff6fcf, 0xb98a5e, 0x8b98a5, 0x20262c};

    private static Font title, name, small;
    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);

    private static RadarWindow open;

    static void toggle(UI ui) {
        if (open != null && open.ui == ui && open.parent != null) {
            open.shut();
            return;
        }
        RadarPlus p = RadarPlus.of(ui);
        if (p == null || p.book == null)
            return;
        open = new RadarWindow(ui.gui != null ? ui.gui : ui.root, p);
    }

    private final RadarPlus plus;
    /** "list", "near", "names", "settings" or, for a while, "pictures" or "sounds". */
    private String tab = "list";
    private String group = "", search = "";
    private RadarXml.Node chosen;
    private String opened = "", sure = "";
    private int scroll, navscroll, length, navlength, view;
    /** The strip with buttons above a long list; it doesn't scroll. */
    private static final int BAR = 38;
    private List<RadarPlus.Near> near = new ArrayList<RadarPlus.Near>();
    private double acc = 1;
    private boolean closing;

    private RadarWindow(Widget parent, RadarPlus p) {
        super(Coord.z, new Coord(Math.max(620, Math.min(W, parent.sz.x - 20)), Math.max(380, Math.min(H, parent.sz.y - 40))), parent);
        plus = p;
        fonts();
        setcanfocus(true);
        keys = new Keys(this);
        Coord at = place(parent.sz.sub(sz).div(2));
        c = new Coord(Math.max(60 - sz.x, Math.min(at.x, parent.sz.x - 60)), Math.max(0, Math.min(at.y, parent.sz.y - 40)));
        group = RadarPlus.setting("group", "");
        if (plus.book.group(group) == null)
            group = plus.book.groups.isEmpty() ? "" : plus.book.groups.get(0).name();
    }

    private static Coord place(Coord or) {
        try {
            String[] s = RadarPlus.setting("place", "").split(",");
            return new Coord(Integer.parseInt(s[0]), Integer.parseInt(s[1]));
        } catch (RuntimeException e) {
            return or;
        }
    }

    private static void fonts() {
        if (title != null)
            return;
        name = font(Font.PLAIN, 14.5f);
        small = font(Font.PLAIN, 12.5f);
        title = font(Font.BOLD, 19);
    }

    /** Opens the window, with a thing's own lines if one is given. */
    static void show(UI ui, RadarXml.Node n) {
        if (open == null || open.ui != ui || open.parent == null)
            toggle(ui);
        if (open == null)
            return;
        open.show();
        open.raise();
        if (n != null)
            open.go(open.plus.book.of(n), n);
    }

    private void go(RadarBook.Entry e, RadarXml.Node look) {
        if (e == null)
            return;
        finish(true);
        chosen = e.n;
        part(e.n, look == null || look == e.n ? "" : id(look));
        group = e.g.name();
        search = "";
        tab = "list";
        acc = 1;
        scroll = 0;
        for (RadarBook.Entry o : e.g.entries) {
            if (o == e)
                break;
            scroll += ROW;
        }
    }

    /* for what is drawn outside of the window */

    private static final Map<String, Words> loose = new HashMap<String, Words>();

    static void plate(GOut g, int x, int y, int w, int h) { frame(g, x, y, w, h, SIDE, TEAL); }

    static int wide(String s) {
        fonts();
        return wide(small, s);
    }

    static void write(GOut g, String s, Color c, int x, int y) {
        fonts();
        String k = c.getRGB() + s;
        Words w = loose.get(k);
        if (w == null) {
            if (loose.size() > 200) {
                for (Words o : loose.values())
                    o.tex.dispose();
                loose.clear();
            }
            loose.put(k, w = new Words(small, s, c));
        }
        g.image(w.tex, new Coord(x, y - w.sz.y / 2));
    }

    private void shut() { closing = true; }

    public void tick(double dt) {
        super.tick(dt);
        if (closing) {
            ui.destroy(this);
            return;
        }
        acc += dt;
        if (acc > 0.5 && (tab.equals("near") || tab.equals("list") && chosen != null)) {
            acc = 0;
            near = plus.near();
        }
    }

    public void destroy() {
        finish(true);
        if (keys.hasfocus)
            parent.setfocus(this);
        if (open == this)
            open = null;
        for (Words w : words.values())
            w.tex.dispose();
        words.clear();
        super.destroy();
    }

    /* ---- letters ---- */

    private static Font font(int style, float size) {
        Font f = new Font("Segoe UI", style, 12);
        return (f.getFamily().equals("Segoe UI") ? f : new Font("SansSerif", style, 12)).deriveFont(size);
    }

    private static final class Words {
        final Tex tex;
        final Coord sz;

        Words(Font f, String s, Color c) {
            java.awt.font.LineMetrics m = f.getLineMetrics("Ag", FRC);
            int up = (int) Math.ceil(m.getAscent());
            sz = new Coord(Math.max(1, wide(f, s)), up + (int) Math.ceil(m.getDescent()));
            BufferedImage b = TexI.mkbuf(sz.add(4, 0));
            Graphics2D g = b.createGraphics();
            smooth(g);
            g.setFont(f);
            g.setColor(c);
            g.drawString(s, 0, up);
            g.dispose();
            tex = new TexI(b);
        }
    }

    private static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private static int wide(Font f, String s) { return (int) Math.ceil(f.getStringBounds(s, FRC).getWidth()); }

    private final Map<String, Words> words = new HashMap<String, Words>();

    private Words text(Font f, String s, Color c) {
        String k = f.getSize2D() + "/" + f.getStyle() + "/" + c.getRGB() + "/" + s;
        Words w = words.get(k);
        if (w == null) {
            if (words.size() > 1200) {
                for (Words o : words.values())
                    o.tex.dispose();
                words.clear();
            }
            words.put(k, w = new Words(f, s, c));
        }
        return w;
    }

    private static String fit(Font f, String s, int w) {
        if (wide(f, s) <= w)
            return s;
        int n = s.length();
        while (n > 1 && wide(f, s.substring(0, n) + "\u2026") > w)
            n--;
        return s.substring(0, n) + "\u2026";
    }

    /** Written so that its middle is at y; gives how wide it was. */
    private int say(GOut g, Font f, String s, Color c, int x, int y) {
        Words w = text(f, s, c);
        g.image(w.tex, new Coord(x, y - w.sz.y / 2));
        return w.sz.x;
    }

    private static void box(GOut g, int x, int y, int w, int h, Color c) {
        g.chcolor(c);
        g.frect(new Coord(x, y), new Coord(w, h));
        g.chcolor();
    }

    private static void frame(GOut g, int x, int y, int w, int h, Color in, Color edge) {
        box(g, x, y, w, h, edge);
        box(g, x + 1, y + 1, w - 2, h - 2, in);
    }

    /* ---- what can be clicked ---- */

    private static final class Zone {
        int x, y, w, h;
        Runnable does;
        /** What it is called: the field that is typed in there, or what is written on it. */
        String tip, field;
    }

    private List<Zone> zones = new ArrayList<Zone>(), making = new ArrayList<Zone>();
    /** Where what is being drawn starts, and the part of it that shows. */
    private Coord org = Coord.z, from = Coord.z, to = Coord.z;
    private Coord mouse = new Coord(-1, -1);

    /** True if the mouse is there. */
    private boolean zone(int x, int y, int w, int h, String tip, Runnable does) {
        Zone z = new Zone();
        int x1 = Math.max(from.x, org.x + x), y1 = Math.max(from.y, org.y + y), x2 = Math.min(to.x, org.x + x + w), y2 = Math.min(to.y, org.y + y + h);
        made = null;
        if (x2 <= x1 || y2 <= y1)
            return false;
        z.x = x1;
        z.y = y1;
        z.w = x2 - x1;
        z.h = y2 - y1;
        z.does = does;
        z.tip = tip;
        making.add(made = z);
        return menu == null && in(z, mouse);
    }

    private static boolean in(Zone z, Coord c) { return c.x >= z.x && c.y >= z.y && c.x < z.x + z.w && c.y < z.y + z.h; }

    /** The last one, if it is in sight at all. */
    private Zone made;

    private void called(String s) {
        if (made != null)
            made.field = s;
    }

    private boolean button(GOut g, String s, int x, int y, boolean strong, Color c, Runnable does) {
        int w = wide(small, s) + 24;
        boolean over = zone(x, y, w, 26, null, does);
        called(s);
        frame(g, x, y, w, 26, strong ? over ? TEAL : DEEP : over ? LIFT : BACK, strong ? TEAL : EDGE);
        say(g, small, s, strong && over ? BOX : c, x + 12, y + 13);
        return over;
    }

    private void toggle(GOut g, boolean on, int x, int y, String tip, Runnable does) {
        boolean over = zone(x - 6, y - 4, 48, 28, tip, does);
        g.chcolor(on ? TEAL : over ? DIM : FAINT);
        g.image(pill(), new Coord(x, y));
        g.chcolor(on ? BOX : BACK);
        g.image(knob(), new Coord(on ? x + 18 : x + 2, y + 2));
        g.chcolor();
    }

    private interface Pen { void draw(Graphics2D g); }

    private static Tex pill, knob, eye, cross, down, tri;

    private static Tex picture(int w, int h, Pen p) {
        BufferedImage b = TexI.mkbuf(new Coord(w, h));
        Graphics2D g = b.createGraphics();
        smooth(g);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        p.draw(g);
        g.dispose();
        return new TexI(b);
    }

    private static Tex pill() {
        return pill != null ? pill : (pill = picture(36, 20, new Pen() { public void draw(Graphics2D g) { g.fillRoundRect(0, 0, 36, 20, 20, 20); } }));
    }

    private static Tex knob() { return knob != null ? knob : (knob = picture(16, 16, new Pen() { public void draw(Graphics2D g) { g.fillOval(0, 0, 16, 16); } })); }

    private static Tex cross() {
        return cross != null ? cross : (cross = picture(12, 12, new Pen() { public void draw(Graphics2D g) { g.drawLine(2, 2, 10, 10); g.drawLine(10, 2, 2, 10); } }));
    }

    private static Tex down() {
        return down != null ? down : (down = picture(10, 7, new Pen() { public void draw(Graphics2D g) { g.drawLine(1, 1, 5, 5); g.drawLine(5, 5, 9, 1); } }));
    }

    private static Tex eye() {
        return eye != null ? eye : (eye = picture(18, 12, new Pen() {
            public void draw(Graphics2D g) {
                g.draw(new java.awt.geom.QuadCurve2D.Double(1, 6, 9, -3, 17, 6));
                g.draw(new java.awt.geom.QuadCurve2D.Double(1, 6, 9, 15, 17, 6));
                g.fillOval(6, 3, 6, 6);
            }
        }));
    }

    /** A dot as it is on the map, in the middle of a square of 20. */
    private void dot(GOut g, String shape, Color c, int x, int y) {
        Marker.Shape s = Marker.Shape.get(shape);
        if (s.tex == null)
            s.tex = haven.minimap.Utils.generateMarkerTex(s);
        g.chcolor(c);
        g.image(s.tex, new Coord(x + 10 - s.sz / 2, y + 10 - s.sz / 2));
        g.chcolor();
    }

    /* ---- something to type in ---- */

    /**
     * Has the keyboard while something is typed. Hotkeys of clients (Arcana's M and space) and of other plugins keep still only while a text
     * box of the client's own kind has it; what is typed is drawn by the window itself.
     */
    private static final class Keys extends TextEntry {
        private final RadarWindow of;

        Keys(RadarWindow w) {
            super(Coord.z, 1, w, "");
            of = w;
            sz = Coord.z;
        }

        public void draw(GOut g) {}
        public boolean mousedown(Coord c, int button) { return false; }
        public boolean type(char key, KeyEvent ev) { return of.type(key, ev); }
        public boolean keydown(KeyEvent ev) { return of.keydown(ev); }

        public void lostfocus() {
            super.lostfocus();
            if (!of.handing)
                of.finish(true);
        }
    }

    private final Keys keys;
    /** The keyboard goes from the window to its box or back. */
    private boolean handing;

    private void hand(Widget to) {
        handing = true;
        try {
            parent.setfocus(to);
        } finally {
            handing = false;
        }
    }

    private interface Put { void to(String s); }

    private String editing = "";
    private LineEdit edit;
    private Put put;

    private void field(GOut g, final String id, int x, int y, int w, final String now, String hint, final Put p) {
        final boolean on = editing.equals(id);
        boolean over = zone(x, y, w, 26, null, new Runnable() {
            public void run() {
                if (editing.equals(id))
                    return;
                finish(true);
                editing = id;
                put = p;
                edit = new LineEdit(now);
                edit.point = now.length();
                hand(keys);
            }
        });
        called(id);
        frame(g, x, y, w, 26, BOX, on ? TEAL : over ? DIM : EDGE);
        String s = on ? edit.line : now;
        GOut in = g.reclip(new Coord(x + 8, y + 1), new Coord(w - 14, 24));
        int at = on ? wide(small, s.substring(0, Math.min(edit.point, s.length()))) : 0, off = Math.max(0, at - (w - 20));
        if (s.isEmpty() && !on)
            say(in, small, hint, FAINT, 0, 12);
        else if (!s.isEmpty())
            say(in, small, on ? s : fit(small, s, w - 16), TEXT, -off, 12);
        if (on && System.currentTimeMillis() % 1000 > 400)
            box(in, at - off, 4, 1, 16, TEAL);
    }

    private void finish(boolean keep) {
        if (editing.isEmpty())
            return;
        Put p = put;
        String s = edit.line.trim();
        boolean live = editing.equals("search");
        editing = "";
        edit = null;
        put = null;
        if (keys.hasfocus)
            hand(this);
        if (keep && !live && p != null)
            p.to(s);
    }

    public boolean type(char key, KeyEvent ev) {
        if (key == 27) {
            if (menu != null)
                menu = null;
            else if (!editing.isEmpty())
                finish(false);
            else
                shut();
            return true;
        }
        if (editing.isEmpty())
            return false;
        if (key == 10) {
            finish(true);
            return true;
        }
        edit.key(ev);
        typed();
        return true;
    }

    public boolean keydown(KeyEvent ev) {
        if (editing.isEmpty())
            return false;
        int k = ev.getKeyCode();
        if (k == KeyEvent.VK_LEFT || k == KeyEvent.VK_RIGHT || k == KeyEvent.VK_HOME || k == KeyEvent.VK_END)
            edit.key(ev);
        return true;
    }

    public boolean globtype(char key, KeyEvent ev) { return false; }

    private void typed() {
        if (editing.equals("search")) {
            search = edit.line;
            scroll = page = 0;
        }
    }

    public void lostfocus() {
        super.lostfocus();
        if (!handing)
            finish(true);
    }

    /* ---- a menu over everything ---- */

    private static final class Pick {
        final String s;
        final Color dot;
        final Runnable does;

        Pick(String s, Color dot, Runnable does) { this.s = s; this.dot = dot; this.does = does; }
    }

    private List<Pick> menu;
    private Coord menuat = Coord.z;
    private int menuw, menuscroll;

    /** With colours, a square of them; else a list. */
    private void menu(int x, int y, int w, List<Pick> l) {
        finish(true);
        menu = l;
        menuat = new Coord(x, y);
        menuw = w;
        menuscroll = 0;
    }

    private void choice(GOut g, String now, final int x, final int y, final int w, final List<Pick> l) {
        final Coord o = org;
        boolean over = zone(x, y, w, 26, null, new Runnable() { public void run() { menu(o.x + x, o.y + y + 28, w, l); } });
        called(now);
        frame(g, x, y, w, 26, over ? LIFT : BACK, over ? DIM : EDGE);
        say(g, small, fit(small, now, w - 34), TEXT, x + 10, y + 13);
        g.chcolor(DIM);
        g.image(down(), new Coord(x + w - 18, y + 10));
        g.chcolor();
    }

    private void drawmenu(GOut g) {
        final int most = 14, rows = Math.min(most, menu.size());
        int h = rows * 24 + 8, x = Math.min(menuat.x, sz.x - menuw - 6), y = menuat.y + h > sz.y - 6 ? Math.max(6, sz.y - 6 - h) : menuat.y;
        making.clear();
        org = Coord.z;
        from = Coord.z;
        to = sz;
        final List<Pick> l = menu;
        zone(0, 0, sz.x, sz.y, null, new Runnable() { public void run() { menu = null; } });
        frame(g, x, y, menuw, h, SIDE, TEAL);
        menuscroll = Math.max(0, Math.min(menuscroll, l.size() - rows));
        for (int i = 0; i < rows; i++) {
            final Pick p = l.get(i + menuscroll);
            int ry = y + 4 + i * 24;
            zone(x, ry, menuw, 24, null, new Runnable() {
                public void run() {
                    menu = null;
                    p.does.run();
                }
            });
            if (mouse.x >= x && mouse.x < x + menuw && mouse.y >= ry && mouse.y < ry + 24)
                box(g, x + 1, ry, menuw - 2, 24, LIFT);
            int tx = x + 12;
            if (p.dot != null) {
                dot(g, "square", p.dot, x + 6, ry + 2);
                tx = x + 32;
            }
            say(g, small, fit(small, p.s, x + menuw - tx - 6), TEXT, tx, ry + 12);
        }
        if (l.size() > rows)
            box(g, x + menuw - 5, y + 4 + (h - 8) * menuscroll / l.size(), 3, (h - 8) * rows / l.size(), DIM);
    }

    private void colours(final int x, final int y, final Put p, final String inherit) {
        List<Pick> l = new ArrayList<Pick>();
        String[] names = {"White", "Red", "Orange", "Yellow", "Green", "Teal", "Blue", "Violet", "Pink", "Brown", "Grey", "Black"};
        for (int i = 0; i < PALETTE.length; i++) {
            final Color c = new Color(PALETTE[i]);
            l.add(new Pick(names[i], c, new Runnable() { public void run() { p.to(RadarBook.hex(c)); } }));
        }
        l.add(new Pick(inherit, null, new Runnable() { public void run() { p.to(null); } }));
        menu(x, y, 170, l);
    }

    private void colour(GOut g, final Color now, final int x, final int y, final String inherit, final Put p) {
        final Coord o = org;
        boolean over = zone(x, y, 40, 26, "Colour " + RadarBook.hex(now), new Runnable() { public void run() { colours(o.x + x, o.y + y + 28, p, inherit); } });
        frame(g, x, y, 40, 26, BOX, over ? DIM : EDGE);
        box(g, x + 5, y + 5, 30, 16, now);
    }

    private void shapes(GOut g, String now, Color c, int x, int y, final Put p) {
        for (int i = 0; i < RadarBook.SHAPES.length; i++) {
            final String s = RadarBook.SHAPES[i];
            boolean over = zone(x + i * 28, y, 27, 26, null, new Runnable() { public void run() { p.to(s); } });
            boolean on = s.equals(now);
            frame(g, x + i * 28, y, 27, 26, on ? DEEP : over ? LIFT : BACK, on ? TEAL : EDGE);
            dot(g, s, on ? c : DIM, x + i * 28 + 3, y + 3);
        }
    }

    /* ---- the window ---- */

    public void draw(GOut g) {
        making = new ArrayList<Zone>();
        org = Coord.z;
        from = Coord.z;
        to = sz;
        frame(g, 0, 0, sz.x, sz.y, BACK, EDGE);
        box(g, 1, 1, NAV - 1, sz.y - 2, SIDE);
        box(g, NAV, 1, 1, sz.y - 2, EDGE);
        say(g, title, "Radar", TEXT, PAD, 26);
        nav(g);
        /* tabs, and the cross */
        int x = NAV + PAD;
        String[][] tabs = {{"list", "On the radar"}, {"near", "Near you"}, {"names", "Add by name"}};
        for (final String[] t : tabs) {
            int w = wide(name, t[1]);
            boolean on = tab.equals(t[0]), over = zone(x - 8, 8, w + 16, 36, null, new Runnable() {
                public void run() {
                    finish(true);
                    tab = t[0];
                    scroll = page = 0;
                    added = null;
                    acc = 1;
                }
            });
            say(g, name, t[1], on ? TEXT : over ? TEXT : DIM, x, 25);
            if (on)
                box(g, x, 41, w, 2, TEAL);
            x += w + 26;
        }
        boolean over = zone(sz.x - 42, 8, 34, 34, "Close", new Runnable() { public void run() { shut(); } });
        g.chcolor(over ? TEXT : DIM);
        g.image(cross(), new Coord(sz.x - 31, 19));
        g.chcolor();
        String s = "Point at something";
        int bx = sz.x - 52 - wide(small, s) - 24;
        if (bx > x)
            button(g, s, bx, 12, true, TEAL, new Runnable() {
                public void run() {
                    finish(true);
                    if (plus.pick(true))
                        hide();
                }
            });
        if (!tab.equals("settings"))
            field(g, "search", NAV + PAD, HEAD + 4, sz.x - NAV - PAD * 2, search, tab.equals("pictures") ? "Search pictures: crow, feather, mushroom\u2026" : tab.equals("sounds") ? "Search sounds: bear, bell, laugh\u2026" : tab.equals("near") ? "Search what is near you" : tab.equals("names") ? "Search everything there is: smelter, bear, chest\u2026" : "Search the whole list", null);
        int top = HEAD + (tab.equals("settings") ? 8 : 40);
        if (tab.equals("sounds") || tab.equals("pictures") || tab.equals("names")) {
            org = new Coord(NAV + 1, top);
            from = org;
            to = new Coord(sz.x - 1, top + BAR);
            GOut up = g.reclip(org, new Coord(sz.x - NAV - 2, BAR));
            if (tab.equals("sounds"))
                soundbar(up);
            else if (tab.equals("pictures"))
                picturebar(up);
            else
                namebar(up);
            top += BAR;
        }
        org = new Coord(NAV + 1, top);
        from = new Coord(NAV + 1, top);
        to = new Coord(sz.x - 1, sz.y - 1);
        GOut in = g.reclip(new Coord(NAV + 1, top), new Coord(sz.x - NAV - 2, sz.y - top - 1));
        int y0 = 2 - scroll;
        length = (tab.equals("list") ? list(in, y0) : tab.equals("near") ? near(in, y0) : tab.equals("pictures") ? pictures(in, y0) : tab.equals("sounds") ? sounds(in, y0) : tab.equals("settings") ? settings(in, y0) : names(in, y0)) + scroll;
        view = sz.y - top - 1;
        scroll = Math.max(0, Math.min(scroll, length - view));
        if (length > view)
            box(in, sz.x - NAV - 8, 2 + (view - 4) * scroll / length, 4, Math.max(20, (view - 4) * view / length), EDGE);
        if (menu != null)
            drawmenu(g);
        zones = making;
    }

    private void nav(GOut g) {
        List<RadarBook.Group> gs = plus.book.groups;
        int top = HEAD, bottom = sz.y - 48;
        org = new Coord(1, top);
        from = new Coord(1, top);
        to = new Coord(NAV, bottom);
        GOut in = g.reclip(new Coord(1, top), new Coord(NAV - 1, bottom - top));
        for (int i = 0; i < gs.size(); i++) {
            final RadarBook.Group r = gs.get(i);
            int y = i * 28 - navscroll;
            boolean on = tab.equals("list") && search.isEmpty() && r.name().equals(group);
            boolean over = zone(0, y, NAV - 38, 28, null, new Runnable() {
                public void run() {
                    finish(true);
                    group = r.name();
                    RadarPlus.set("group", group);
                    tab = "list";
                    search = "";
                    scroll = 0;
                    chosen = null;
                }
            });
            if (on || over)
                box(in, 0, y, NAV - 1, 28, on ? LIFT : new Color(0x1b222a));
            if (on)
                box(in, 0, y, 3, 28, TEAL);
            boolean some = r.show();
            for (RadarBook.Entry e : r.entries)
                some |= e.show();
            say(in, small, fit(small, r.name(), NAV - 62), on ? TEXT : some ? DIM : FAINT, PAD - 1, y + 14);
            boolean e = zone(NAV - 38, y, 37, 28, r.show() ? "Hide this group" : "Show this group", new Runnable() {
                public void run() {
                    plus.book.show(r, !r.show());
                    plus.changed(true);
                }
            });
            in.chcolor(r.show() ? TEAL : e ? DIM : EDGE);
            in.image(eye(), new Coord(NAV - 34, y + 8));
            in.chcolor();
        }
        navlength = gs.size() * 28;
        navscroll = Math.max(0, Math.min(navscroll, navlength - (bottom - top)));
        org = Coord.z;
        from = Coord.z;
        to = sz;
        box(g, 1, bottom, NAV - 1, 1, EDGE);
        button(g, "Settings", PAD + wide(small, "New group") + 30, bottom + 11, tab.equals("settings"), tab.equals("settings") ? TEAL : TEXT, new Runnable() {
            public void run() {
                finish(true);
                tab = tab.equals("settings") ? "list" : "settings";
                scroll = 0;
            }
        });
        button(g, "New group", PAD - 1, bottom + 11, false, TEXT, new Runnable() {
            public void run() {
                String n = "New group";
                for (int i = 2; plus.book.group(n) != null; i++)
                    n = "New group " + i;
                plus.book.addgroup(n);
                plus.changed(true);
                group = n;
                tab = "list";
                search = "";
                navscroll = 1 << 20;
            }
        });
    }

    private void put(RadarXml.Node n, String k, String v) {
        plus.book.set(n, k, v == null || v.isEmpty() ? null : v);
        plus.changed(true);
    }

    private Put attr(final RadarXml.Node n, final String k) { return new Put() { public void to(String s) { put(n, k, s); } }; }

    private int wide() { return sz.x - NAV - 2 - PAD * 2; }

    private int list(GOut g, int y) {
        String q = search.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            RadarBook.Group r = plus.book.group(group);
            if (r == null) {
                say(g, name, "Choose a group on the left.", DIM, PAD, y + 16);
                return y + 60;
            }
            y = head(g, r, y);
            for (RadarBook.Entry e : r.entries)
                y = entry(g, e, y, false);
            if (r.entries.isEmpty()) {
                say(g, small, "Nothing in this group yet. Add things from \u201cNear you\u201d or \u201cAdd by name\u201d.", DIM, PAD, y + 18);
                y += 40;
            }
            return y + 14;
        }
        int n = 0;
        for (RadarBook.Group r : plus.book.groups)
            for (RadarBook.Entry e : r.entries)
                if (hit(q, e.title() + " " + e.match + " " + r.name()) && n++ < 60)
                    y = entry(g, e, y, true);
        if (n == 0) {
            say(g, name, "Not on your list.", TEXT, PAD, y + 16);
            button(g, "Look for it by name", PAD, y + 38, true, TEAL, new Runnable() { public void run() { tab = "names"; scroll = 0; } });
            return y + 80;
        }
        return y + 14;
    }

    private static boolean hit(String q, String in) {
        in = in.toLowerCase(Locale.ROOT);
        for (String w : q.split("[ \\-]+"))
            if (!in.contains(w))
                return false;
        return true;
    }

    /** The group that shows all there is to set for it. */
    private RadarXml.Node wider;

    /** Three dots: more to set, or less. */
    private void dots(GOut g, String of, boolean on, int x, int y, Runnable does) {
        boolean over = zone(x, y, 36, 26, on ? "Show less" : "Show more", does);
        called(of + (on ? "Show less" : "Show more"));
        frame(g, x, y, 36, 26, on ? DEEP : over ? LIFT : BACK, on ? TEAL : over ? DIM : EDGE);
        for (int i = -1; i <= 1; i++)
            box(g, x + 17 + i * 7, y + 12, 3, 3, on || over ? TEXT : DIM);
    }

    private int head(GOut g, final RadarBook.Group r, int y) {
        final RadarXml.Node n = r.n;
        field(g, "group" + n.hashCode(), PAD, y, 200, r.name(), "Name of the group", new Put() {
            public void to(String s) {
                if (s.isEmpty() || plus.book.group(s) != null)
                    return;
                put(n, "name", s);
                group = s;
            }
        });
        colour(g, r.color(), PAD + 208, y, "White", attr(n, "color"));
        shapes(g, r.shape(), r.color(), PAD + 256, y, attr(n, "shape"));
        dots(g, "Group: ", wider == n, PAD + wide() - 36, y, new Runnable() {
            public void run() {
                wider = wider == n ? null : n;
                sure = "";
            }
        });
        if (wider == n) {
            y = body(g, r, null, null, n, PAD, y + 34) - 4;
            final String id = "group" + n.hashCode();
            boolean s = sure.equals(id);
            String t = s ? "Yes, remove all " + r.entries.size() : "Remove this group";
            button(g, t, PAD + wide() - wide(small, t) - 24, y, false, s ? RED : DIM, new Runnable() {
                public void run() {
                    if (!sure.equals(id) && !r.entries.isEmpty()) {
                        sure = id;
                        return;
                    }
                    plus.book.remove(n);
                    plus.changed(true);
                    group = plus.book.groups.isEmpty() ? "" : plus.book.groups.get(0).name();
                    sure = "";
                }
            });
        }
        if (!RadarBook.orchard(r).isEmpty()) {
            y += 34;
            final boolean ripe = RadarBook.ripe(r);
            int w = say(g, small, "Show trees only when they have fruit", TEXT, PAD, y + 13);
            toggle(g, ripe, PAD + w + 12, y + 3, ripe ? "Trees without fruit are left out" : "All fruit trees are shown", new Runnable() {
                public void run() {
                    plus.book.ripe(r, !ripe);
                    plus.changed(true);
                }
            });
        }
        box(g, PAD, y + 38, wide(), 1, EDGE);
        return y + 44;
    }

    private int entry(GOut g, final RadarBook.Entry e, int y, boolean where) {
        final RadarXml.Node n = e.n;
        boolean open = chosen == n;
        if (!open && (y + ROW < 0 || y > sz.y))
            return y + ROW;
        boolean over = zone(4, y, wide() - 34, ROW, null, new Runnable() {
            public void run() {
                finish(true);
                chosen = chosen == n ? null : n;
                acc = 1;
                sure = "";
            }
        });
        if (open)
            box(g, 4, y, sz.x - NAV - 18, ROW, LIFT);
        else if (over)
            box(g, 4, y, sz.x - NAV - 18, ROW, new Color(0x1f272f));
        boolean show = e.show();
        sample(g, null, e, show, PAD, y + 10);
        int x = PAD + 30, w = say(g, name, fit(name, e.title(), 230), show ? TEXT : DIM, x, y + ROW / 2);
        String t = where ? e.g.name() : e.states.isEmpty() ? "" : looks(e);
        int tx = x + Math.max(w + 16, 170);
        /* the other looks, small */
        if (!where)
            for (RadarBook.State s : e.states)
                if (s.show() && !s.mute() && tx < wide() - 200) {
                    sample(g, s, e, true, tx, y + 10);
                    tx += s.icon() && RadarBook.of(s, e, "icon") != null ? 26 : 18;
                }
        say(g, small, fit(small, t, wide() - tx - 40), FAINT, tx + 6, y + ROW / 2);
        toggle(g, show, PAD + wide() - 36, y + 10, show ? "Shown on the map" : "Not shown", new Runnable() {
            public void run() {
                plus.book.show(e, !e.show());
                plus.changed(true);
            }
        });
        y += ROW;
        return open ? editor(g, e, y) : y;
    }

    private static String looks(RadarBook.Entry e) {
        StringBuilder b = new StringBuilder();
        for (RadarBook.State s : e.states)
            if (s.show() && !s.mute())
                b.append(b.length() == 0 ? "" : ", ").append(RadarFacts.say(s.when(), e.match));
        return b.toString();
    }

    /* ---- a thing, and its looks ---- */

    /** Which part is open: "" for the thing itself, else one of its looks; only one is, unless all are shown. */
    private String part = "";
    private boolean full;
    private RadarXml.Node partof;

    private static String id(RadarXml.Node n) { return "s" + System.identityHashCode(n); }

    private void part(RadarXml.Node of, String p) {
        if (partof != of)
            full = false;
        partof = of;
        part = p;
    }

    /** What only says how somebody on the kin list sounds has its place in the row of colours. */
    private static boolean aside(RadarBook.State s) { return s.mute() && s.when().startsWith("kingroup:"); }

    /** A new look starts as the thing is; it is opened, and the rest closed. */
    private void look(RadarBook.Entry e, String when) {
        RadarXml.Node n = plus.book.add(e, when, null, null);
        plus.changed(true);
        part(e.n, id(n));
    }

    private int editor(GOut g, final RadarBook.Entry e, int y) {
        final RadarXml.Node n = e.n;
        if (partof != n)
            part(n, "");
        final boolean people = e.fits("gfx/borka/body"), mine = full || part.isEmpty();
        int body = 4 * 34 + 4, h = 8 + 34 + (mine ? body + (people ? 34 : 0) : 26) + 24 + 40 + 30, shown = 0;
        for (RadarBook.State k : e.states)
            if (!aside(k)) {
                h += full || part.equals(id(k.n)) ? 34 + body + 12 : 32;
                shown++;
            }
        box(g, 4, y, sz.x - NAV - 18, h, new Color(0x1e262e));
        int x = PAD + 6, right = x + wide() - 12;
        y += 8;
        named(g, n, e, null, x, y);
        say(g, small, "Group", DIM, x + 236, y + 13);
        List<Pick> gs = new ArrayList<Pick>();
        for (final RadarBook.Group r : plus.book.groups)
            gs.add(new Pick(r.name(), null, new Runnable() {
                public void run() {
                    if (r != e.g) {
                        chosen = plus.book.move(e, r);
                        plus.changed(true);
                        if (search.isEmpty())
                            group = r.name();
                    }
                }
            }));
        choice(g, e.g.name(), x + 280, y, 156, gs);
        dots(g, "", full, right - 36, y, new Runnable() {
            public void run() {
                full = !full;
                part = "";
            }
        });
        y += 34;
        if (mine) {
            y = body(g, e.g, null, e, n, x, y);
            if (people) {
                kinsounds(g, e, x, y - 4);
                y += 34;
            }
        } else {
            boolean over = zone(x - 6, y - 3, right - x + 6, 26, null, new Runnable() { public void run() { finish(true); part = ""; } });
            called("its own settings");
            arrow(g, x, y + 7, over);
            say(g, small, "How it looks otherwise", over ? TEXT : DIM, x + 18, y + 10);
            y += 26;
        }
        say(g, small, shown == 0 ? "It looks the same whatever happens to it." : "It looks different when it is:", DIM, x, y + 8);
        y += 24;
        for (RadarBook.State k : e.states)
            if (!aside(k))
                y = full || part.equals(id(k.n)) ? state(g, e, k, x, y, body) : closed(g, e, k, x, y);
        choice(g, "Add another look", x, y + 4, 150, whens(e, new Put() { public void to(String s) { look(e, s); } }, false));
        final String id = "e" + n.hashCode();
        final boolean s = sure.equals(id);
        String t = s ? "Yes, take it off the list" : "Take it off the list";
        button(g, t, right - wide(small, t) - 24, y + 4, false, s ? RED : DIM, new Runnable() {
            public void run() {
                if (!s) {
                    sure = id;
                    return;
                }
                plus.book.remove(n);
                plus.changed(true);
                chosen = null;
                sure = "";
            }
        });
        y += 40;
        say(g, small, fit(small, (e.pattern ? "Everything like " : "") + e.match, wide() - 12), FAINT, x, y + 10);
        return y + 30;
    }

    private static Tex right;

    private void arrow(GOut g, int x, int y, boolean over) {
        if (right == null)
            right = picture(7, 10, new Pen() { public void draw(Graphics2D g) { g.drawLine(1, 1, 5, 5); g.drawLine(5, 5, 1, 9); } });
        g.chcolor(over ? TEXT : DIM);
        g.image(right, new Coord(x + 2, y - 2));
        g.chcolor();
    }

    private void named(GOut g, final RadarXml.Node n, final RadarBook.Entry e, final RadarBook.State s, int x, int y) {
        say(g, small, "Name", DIM, x, y + 13);
        String own = n.get("text");
        field(g, (s == null ? "e" : "s") + n.hashCode() + "text", x + 44, y, 180, own == null ? "" : own, e.title(), new Put() {
            public void to(String t) {
                /* "Hut, claimed" goes with "Hut" */
                String was = e.title();
                if (s == null)
                    for (RadarBook.State k : e.states)
                        if (!t.isEmpty() && k.n.get("text") != null && k.n.get("text").startsWith(was + ","))
                            plus.book.set(k.n, "text", t + k.n.get("text").substring(was.length()));
                put(n, "text", t);
            }
        });
    }

    /** One of its looks in a line; a click opens it, and closes what else is open. */
    private int closed(GOut g, final RadarBook.Entry e, final RadarBook.State s, int x, int y) {
        int right = x + wide() - 12;
        final String id = id(s.n);
        boolean over = zone(x - 6, y, right - x - 72, 30, null, new Runnable() { public void run() { finish(true); part = id; } });
        called("look " + s.when());
        if (over)
            box(g, x - 6, y, right - x + 6, 30, LIFT);
        arrow(g, x, y + 12, over);
        sample(g, s, e, s.show(), x + 18, y + 5);
        String t = cap(RadarFacts.say(s.when(), e.match)), own = s.n.get("text");
        int w = say(g, small, fit(small, t, 230), s.show() ? TEXT : DIM, x + 48, y + 15);
        if (own != null && !own.equals(e.title()))
            say(g, small, fit(small, own, right - 90 - (x + 64 + w)), FAINT, x + 64 + w, y + 15);
        ends(g, e, s, right, y + 2);
        return y + 32;
    }

    /** Shown or not, and the cross. */
    private void ends(GOut g, final RadarBook.Entry e, final RadarBook.State s, int right, int y) {
        toggle(g, s.show(), right - 72, y + 3, s.show() ? "Shown on the map when it is so" : "Not shown when it is so", new Runnable() {
            public void run() { put(s.n, "show", !s.show() == e.show() ? null : s.show() ? "false" : "true"); }
        });
        boolean over = zone(right - 26, y, 26, 26, "Take this look away", new Runnable() {
            public void run() {
                if (part.equals(id(s.n)))
                    part = "";
                plus.book.remove(s.n);
                plus.changed(true);
            }
        });
        g.chcolor(over ? RED : FAINT);
        g.image(cross(), new Coord(right - 19, y + 7));
        g.chcolor();
    }

    /** One of its looks with all there is to set: the same as for the thing, but for when it is so in place of the group. */
    private int state(GOut g, final RadarBook.Entry e, final RadarBook.State s, int x, int y, int body) {
        int right = x + wide() - 12;
        box(g, 4, y - 2, sz.x - NAV - 18, 34 + body + 8, new Color(0x232d36));
        box(g, 4, y - 2, 3, 34 + body + 8, TEAL);
        y += 2;
        named(g, s.n, e, s, x, y);
        say(g, small, "When", DIM, x + 236, y + 13);
        choice(g, cap(RadarFacts.say(s.when(), e.match)), x + 280, y, 156, whens(e, attr(s.n, "when"), true));
        ends(g, e, s, right, y);
        return body(g, e.g, s, e, s.n, x, y + 34) + 10;
    }

    private static String of(RadarBook.Group r, RadarBook.State s, RadarBook.Entry e, String k) { return e == null ? r.n.get(k) : RadarBook.of(s, e, k); }

    /** Four rows: for a group, a thing of it, or one of its looks. The shapes of a group are in the line above them. */
    private int body(GOut g, final RadarBook.Group r, final RadarBook.State s, final RadarBook.Entry e, final RadarXml.Node n, int x, int y) {
        String as = e == null ? "None" : s == null ? "As the group" : "As it is otherwise";
        Color c = e == null ? r.color() : s == null ? e.color() : s.color();
        if (e == null)
            say(g, small, "Color code", DIM, x, y + 13);
        else {
            say(g, small, "Looks", DIM, x, y + 13);
            shapes(g, s == null ? e.shape() : s.shape(), c, x + 44, y, new Put() { public void to(String v) { put(n, "shape", s != null && v.equals(e.shape()) ? null : v); } });
            colour(g, c, x + 220, y, as, attr(n, "color"));
        }
        field(g, (e == null ? "g" : s == null ? "e" : "s") + n.hashCode() + "hex", x + 266, y, 76, RadarBook.hex(c), "#", new Put() { public void to(String v) { if (RadarBook.color(v) != null) put(n, "color", RadarBook.hex(RadarBook.color(v))); } });
        say(g, small, "Layer", DIM, x + 360, y + 13);
        String order = of(r, s, e, "order");
        field(g, "order" + n.hashCode(), x + 398, y, 50, order == null ? "" : order, "0", new Put() {
            public void to(String v) {
                if (v.isEmpty() || v.matches("-?\\d{1,4}"))
                    put(n, "order", v);
            }
        });
        if (made != null)
            made.tip = "Where icons are in the same place, the higher number is on top";
        y += 34;
        say(g, small, "Border", DIM, x, y + 13);
        String fr = RadarBook.or(of(r, s, e, "frame"), "outline");
        List<Pick> l = new ArrayList<Pick>();
        for (final String f : RadarPics.FRAMES)
            l.add(new Pick(f.equals("outline") ? "Border follows it" : "In a " + f, null, new Runnable() { public void run() { put(n, "frame", f.equals("outline") && (e == null || s == null && r.n.get("frame") == null) ? null : f); } }));
        choice(g, fr.equals("outline") ? "Border follows it" : "In a " + fr, x + 46, y, 150, l);
        border(g, n, of(r, s, e, "border"), as, x + 204, y);
        size(g, n, of(r, s, e, "size"), e == null ? "As in the settings" : as, x + 258, y);
        flip(g, "Blink border", "Its border blinks while you are within " + RadarPlus.reach() + " tiles of it; without a border, all of it does", "true".equals(of(r, s, e, "blinkborder")), x + 402, y, yes(r, s, e, n, "blinkborder"));
        y += 34;
        final String icon = of(r, s, e, "icon");
        say(g, small, "Picture", DIM, x, y + 13);
        boolean over = zone(x + 48, y, 34, 26, "Choose a picture of the game", new Runnable() {
            public void run() {
                finish(true);
                pictures = n;
                picturesof = e == null ? r.name() : s == null ? e.title() : RadarBook.or(s.n.get("text"), e.title());
                back = scroll;
                tab = "pictures";
                search = "";
                scroll = 0;
            }
        });
        called("picture" + n.hashCode());
        frame(g, x + 48, y, 34, 26, icon != null ? MAP : over ? LIFT : BOX, over ? DIM : EDGE);
        if (icon == null || !thumb(g, icon, x + 55, y + 3, 20))
            say(g, small, "\u2026", DIM, x + 60, y + 11);
        flip(g, "Game's picture", "The game's own small picture or the one you chose, where there is one", e == null ? r.icon() : s == null ? e.icon() : s.icon(), x + 100, y, new Put() {
            public void to(String v) { put(n, "showicon", (v != null) == (e == null || (s == null ? r.icon() : e.icon())) ? null : v != null ? "true" : "false"); }
        });
        flip(g, "Small dot on the picture", "Its shape and colour, small, in the corner of the picture", "true".equals(of(r, s, e, "dot")), x + 270, y, yes(r, s, e, n, "dot"));
        y += 34;
        final String now = of(r, s, e, "sound"), v = of(r, s, e, "volume");
        sound(g, n, now, as, x, y, 140);
        final String above = e == null ? null : s == null ? r.n.get("volume") : RadarBook.of(null, e, "volume");
        slider(g, "volume" + n.hashCode(), x + 204, y, 100, RadarBook.number(v, 100), 0, 200, 5, "How loud this one is", new Put() {
            public void to(String t) {
                put(n, "volume", t.equals(RadarBook.or(above, "100")) ? null : t);
                if (now != null && !now.equals("none"))
                    RadarSound.play(now, RadarBook.number(t, 100));
            }
        }, "%");
        flip(g, "Blink when near", "Blinks on the map while you are within " + RadarPlus.reach() + " tiles of it", "true".equals(of(r, s, e, "blink")), x + 368, y, yes(r, s, e, n, "blink"));
        return y + 38;
    }

    /** On or off; what has it from above says "false" of its own. */
    private Put yes(final RadarBook.Group r, final RadarBook.State s, final RadarBook.Entry e, final RadarXml.Node n, final String k) {
        return new Put() {
            public void to(String v) {
                boolean above = e != null && "true".equals(s == null ? r.n.get(k) : RadarBook.of(null, e, k));
                put(n, k, (v != null) == above ? null : v != null ? "true" : "false");
            }
        };
    }

    private void flip(GOut g, String s, String tip, final boolean on, int x, int y, final Put p) {
        int w = say(g, small, s, DIM, x, y + 13);
        toggle(g, on, x + w + 10, y + 3, tip, new Runnable() { public void run() { p.to(on ? null : "true"); } });
        called(s);
    }

    /* ---- size, border, sound ---- */

    private static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    private void size(GOut g, final RadarXml.Node n, String now, String inherit, int x, int y) {
        List<Pick> l = new ArrayList<Pick>();
        l.add(new Pick(inherit, null, new Runnable() { public void run() { put(n, "size", null); } }));
        for (final String s : RadarPics.SIZES)
            l.add(new Pick(cap(s), null, new Runnable() { public void run() { put(n, "size", s); } }));
        say(g, small, "Size", DIM, x, y + 13);
        choice(g, now == null ? "Default" : cap(now), x + 30, y, 100, l);
    }

    private void border(GOut g, final RadarXml.Node n, String is, String inherit, final int x, final int y) {
        final Color now = RadarBook.color(is);
        final Coord o = org;
        final Put p = attr(n, "border");
        final String none = inherit;
        boolean over = zone(x, y, 40, 26, now == null ? "Border colour" : "Border colour " + RadarBook.hex(now), new Runnable() { public void run() { colours(o.x + x, o.y + y + 28, p, none); } });
        frame(g, x, y, 40, 26, BOX, over ? DIM : EDGE);
        if (now == null)
            box(g, x + 12, y + 12, 16, 2, FAINT);
        else
            box(g, x + 5, y + 5, 30, 16, now);
    }

    private void sound(GOut g, final RadarXml.Node n, String now, String inherit, int x, int y, int w) {
        say(g, small, "Sound", DIM, x, y + 13);
        List<Pick> l = new ArrayList<Pick>();
        l.add(new Pick(inherit, null, new Runnable() { public void run() { put(n, "sound", null); } }));
        if (!inherit.equals("None"))
            l.add(new Pick("None", null, new Runnable() { public void run() { put(n, "sound", "none"); } }));
        Put p = attr(n, "sound");
        rings(l, p, now);
        choice(g, now == null ? "None" : cap(RadarSound.called(now)), x + 44, y, w, l);
        called("sound" + n.hashCode());
    }

    private void rings(List<Pick> l, final Put p, final String now) {
        l.add(new Pick("A sound of the game\u2026", null, new Runnable() {
            public void run() {
                finish(true);
                heard = p;
                hearing = before = now;
                back = scroll;
                tab = "sounds";
                search = "";
                scroll = 0;
            }
        }));
        for (final String s : RadarSound.NAMES)
            l.add(new Pick(s, null, new Runnable() {
                public void run() {
                    p.to(s);
                    RadarSound.play(s);
                }
            }));
    }

    /* ---- the game's sounds ---- */

    private Put heard;
    private String hearing, before;

    private void back() {
        finish(true);
        tab = "list";
        search = "";
        scroll = back;
    }

    private void soundbar(GOut g) {
        say(g, name, hearing == null || hearing.equals("none") ? "Click a sound to hear it" : fit(name, RadarSound.called(hearing), wide() - 160), TEXT, PAD, 17);
        int w = wide(small, "Done") + 24;
        button(g, "Done", PAD + wide() - w, 4, true, TEAL, new Runnable() {
            public void run() {
                if (hearing != null && !hearing.equals(before))
                    heard.to(hearing);
                back();
            }
        });
        button(g, "Back", PAD + wide() - w - 8 - wide(small, "Back") - 24, 4, false, TEXT, new Runnable() { public void run() { back(); } });
        if (made != null)
            made.tip = "Leaves the sound as it was";
        box(g, PAD, BAR - 1, wide(), 1, EDGE);
    }

    private int sounds(GOut g, int y) {
        String q = search.trim().toLowerCase(Locale.ROOT);
        int n = 0;
        for (final String[] s : RadarSound.all()) {
            if (!q.isEmpty() && !hit(q, s[0] + " " + s[1]))
                continue;
            n++;
            if (y > -30 && y < sz.y) {
                boolean on = s[0].equals(hearing), over = zone(4, y, sz.x - NAV - 18, 30, null, new Runnable() {
                    public void run() {
                        hearing = s[0];
                        RadarSound.play(s[0]);
                    }
                });
                called(s[0]);
                if (on || over)
                    box(g, 4, y, sz.x - NAV - 18, 30, on ? LIFT : new Color(0x1f272f));
                if (on)
                    box(g, 4, y, 3, 30, TEAL);
                say(g, small, RadarSound.called(s[0]), on ? TEAL : TEXT, PAD, y + 15);
                say(g, small, s[0], FAINT, PAD + 230, y + 15);
            }
            y += 30;
        }
        if (n == 0) {
            say(g, name, "No sound by that name.", TEXT, PAD, y + 16);
            final String own = search.trim();
            if (own.startsWith("sfx/"))
                button(g, "Use " + fit(small, own, 300), PAD, y + 38, true, TEAL, new Runnable() {
                    public void run() {
                        hearing = own;
                        RadarSound.play(own);
                    }
                });
            return y + 80;
        }
        return y + 14;
    }

    /** For players: a square in each colour of the kin list, with the sound for those in it. */
    private void kinsounds(GOut g, final RadarBook.Entry e, int x, int y) {
        int w = say(g, small, "Sound by kin colour", DIM, x, y + 13);
        x += w + 14;
        for (int i = 0; i < RadarFacts.KIN.length && i < BuddyWnd.gc.length; i++) {
            final int k = i, px = x + i * 34;
            RadarBook.State s = RadarBook.kin(e, k);
            final String own = s == null ? null : s.n.get("sound");
            final Coord o = org;
            final int fy = y;
            boolean over = zone(px, y, 28, 26, cap(RadarFacts.KIN[k]) + ": " + (own == null ? "as for other players" : own.equals("none") ? "no sound" : cap(RadarSound.called(own))), new Runnable() {
                public void run() {
                    Put p = new Put() {
                        public void to(String v) {
                            plus.book.kinsound(e, k, v);
                            plus.changed(true);
                        }
                    };
                    List<Pick> l = new ArrayList<Pick>();
                    l.add(new Pick("As for other players", null, new Runnable() { public void run() { plus.book.kinsound(e, k, null); plus.changed(true); } }));
                    l.add(new Pick("No sound", null, new Runnable() { public void run() { plus.book.kinsound(e, k, "none"); plus.changed(true); } }));
                    rings(l, p, own);
                    menu(o.x + px, o.y + fy + 28, 180, l);
                }
            });
            called("kin" + k);
            frame(g, px, y, 28, 26, BOX, own != null ? TEAL : over ? DIM : EDGE);
            box(g, px + 5, y + 5, 18, 16, BuddyWnd.gc[k]);
            /* a bar through it: quiet */
            if (own != null && own.equals("none"))
                box(g, px + 5, y + 11, 18, 4, BOX);
            else if (own != null)
                box(g, px + 10, y + 9, 8, 8, BOX);
        }
    }

    /** How it is on the map, in the middle of a square of 20: the picture if one was chosen, else the shape. */
    private void sample(GOut g, RadarBook.State s, RadarBook.Entry e, boolean show, int x, int y) {
        Color c = s == null ? e.color() : s.color(), b = RadarBook.color(RadarBook.of(s, e, "border"));
        String icon = (s == null ? e.icon() : s.icon()) ? RadarBook.of(s, e, "icon") : null, shape = s == null ? e.shape() : s.shape();
        if (icon != null && show)
            try {
                Tex t = RadarPics.picture(icon, b, RadarBook.or(RadarBook.of(s, e, "frame"), "outline"), 0.9);
                if (t != null) {
                    box(g, x - 2, y - 2, 24, 24, MAP);
                    g.image(t, new Coord(x + 10, y + 10).sub(t.sz().div(2)));
                    return;
                }
            } catch (Loading l) {
            }
        if (b == null || !show) {
            dot(g, shape, show ? c : FAINT, x, y);
            return;
        }
        Tex t = RadarPics.shape(shape, c, b, 1);
        g.image(t, new Coord(x + 10, y + 10).sub(t.sz().div(2)));
    }

    private boolean thumb(GOut g, String res, int x, int y, int size) {
        try {
            Tex t = RadarPics.picture(res, null, "outline", size / 20.0);
            if (t == null)
                return false;
            g.image(t, new Coord(x + size / 2, y + size / 2).sub(t.sz().div(2)));
            return true;
        } catch (Loading l) {
            return true;
        }
    }

    /** Whose picture is being chosen, and where the list was. */
    private RadarXml.Node pictures;
    private String picturesof = "";
    private int back;

    private void picked(String res) {
        if (pictures != null) {
            put(pictures, "icon", res);
            /* one that isn't shown is of no use */
            RadarBook.Entry e = null;
            for (RadarBook.Group r : plus.book.groups)
                for (RadarBook.Entry k : r.entries)
                    if (k.n == pictures || k.n.kids.contains(pictures))
                        e = k;
            if (res != null && e != null) {
                boolean on = e.icon();
                for (RadarBook.State k : e.states)
                    if (k.n == pictures)
                        on = k.icon();
                if (!on)
                    put(pictures, "showicon", "true");
            }
        }
        pictures = null;
        tab = "list";
        search = "";
        scroll = back;
    }

    private void picturebar(GOut g) {
        say(g, name, "Picture for " + fit(name, picturesof, 220), TEXT, PAD, 17);
        int w = wide(small, "None") + 24;
        button(g, "None", PAD + wide() - w, 4, false, TEXT, new Runnable() { public void run() { finish(true); picked(null); } });
        button(g, "Back", PAD + wide() - w - 8 - wide(small, "Back") - 24, 4, false, TEXT, new Runnable() { public void run() { back(); } });
        box(g, PAD, BAR - 1, wide(), 1, EDGE);
    }

    private int pictures(GOut g, int y) {
        String q = search.trim().toLowerCase(Locale.ROOT);
        String now = pictures == null ? null : pictures.get("icon");
        int cell = 46, across = Math.max(1, wide() / cell), n = 0;
        for (final String s : RadarPics.all()) {
            if (!q.isEmpty() && !hit(q, s))
                continue;
            int px = PAD + n % across * cell, py = y + n / across * cell;
            n++;
            if (py < -cell || py > sz.y)
                continue;
            boolean over = zone(px, py, cell - 4, cell - 4, picname(s), new Runnable() { public void run() { finish(true); picked(s); } });
            frame(g, px, py, cell - 4, cell - 4, over ? DIM : MAP, s.equals(now) || over ? TEAL : EDGE);
            thumb(g, s, px + 5, py + 5, 32);
        }
        if (n == 0) {
            say(g, name, "No picture by that name.", TEXT, PAD, y + 16);
            final String own = search.trim();
            if (own.startsWith("gfx/"))
                button(g, "Use " + fit(small, own, 300), PAD, y + 38, true, TEAL, new Runnable() { public void run() { finish(true); picked(own); } });
            return y + 80;
        }
        return y + (n + across - 1) / across * cell + 14;
    }

    private static String picname(String pic) {
        String s = pretty(pic);
        return s.startsWith("Minimap") && s.length() > 7 ? Character.toUpperCase(s.charAt(7)) + s.substring(8) + ", as on the map" : s;
    }

    private int settings(GOut g, int y) {
        say(g, name, "Size of everything on the map", TEXT, PAD, y + 13);
        List<Pick> l = new ArrayList<Pick>();
        for (final String s : RadarPics.SIZES)
            l.add(new Pick(cap(s), null, new Runnable() {
                public void run() {
                    RadarPlus.set("size", s);
                    plus.book.turn++;
                }
            }));
        choice(g, cap(RadarPlus.setting("size", "normal")), PAD + wide() - 140, y, 140, l);
        say(g, small, "Groups and things can have a size of their own.", DIM, PAD, y + 36);
        y += 66;
        say(g, name, "Sounds", TEXT, PAD, y + 13);
        slider(g, "volume", PAD + wide() - 220, y, 160, RadarSound.volume(), 0, 200, 5, "How loud the sounds are", new Put() {
            public void to(String s) {
                RadarPlus.set("volume", s);
                RadarSound.play("Chime");
            }
        }, "%");
        say(g, small, "Give a thing a sound where you change its looks. It rings when one comes into view.", DIM, PAD, y + 36);
        y += 66;
        say(g, name, "Ring for what is already there when you log in", TEXT, PAD, y + 13);
        final boolean login = RadarPlus.setting("atlogin", "off").equals("on");
        toggle(g, login, PAD + wide() - 36, y + 3, login ? "On: also for players who are there when you log in" : "Off: quiet until you have been in the world for a few seconds", new Runnable() { public void run() { RadarPlus.set("atlogin", login ? "off" : "on"); } });
        y += 44;
        say(g, name, "How near is near, for what blinks then", TEXT, PAD, y + 13);
        slider(g, "reach", PAD + wide() - 220, y, 160, RadarPlus.reach(), 3, 60, 1, "In tiles", new Put() { public void to(String s) { RadarPlus.set("reach", s); } }, " tiles");
        y += 44;
        y = option(g, y, "alt", true, "Alt+click adds to the radar", "In the world and on the little map. With both off, Alt+click is the client's own again.");
        y = option(g, y, "altopen", false, "Alt+click opens the settings of what you click", "For what is on your list; what isn't is added first, if that is on.");
        y = option(g, y, "addlook", false, "Pointing at something adds a look for its state", "If it is on your list already and has no look for that yet: a lit kiln, an empty drying frame\u2026");
        return y;
    }

    private int option(GOut g, int y, final String key, boolean or, String s, String more) {
        final boolean on = RadarPlus.setting(key, or ? "on" : "off").equals("on");
        say(g, name, s, TEXT, PAD, y + 13);
        toggle(g, on, PAD + wide() - 36, y + 3, on ? "On" : "Off", new Runnable() { public void run() { RadarPlus.set(key, on ? "off" : "on"); } });
        called("option " + key);
        say(g, small, more, DIM, PAD, y + 35);
        return y + 58;
    }

    /** Which slider is held, and where it is. */
    private String slid = "";
    private int slidat;
    private Put sliddone;

    private void slider(GOut g, final String id, int x, int y, final int w, int now, final int least, final int most, final int step, String tip, final Put done, String unit) {
        final int left = org.x + x;
        boolean held = slid.equals(id), over = zone(x - 8, y, w + 16, 26, tip, new Runnable() {
            public void run() {
                slid = id;
                sliddone = done;
                sliding = new Runnable() { public void run() { slidat = Math.max(least, Math.min(most, least + Math.round((mouse.x - left) * (float) (most - least) / w / step) * step)); } };
                sliding.run();
                ui.grabmouse(RadarWindow.this);
            }
        });
        called(id);
        if (held)
            now = slidat;
        int at = (Math.max(least, Math.min(most, now)) - least) * w / (most - least);
        box(g, x, y + 11, w, 4, EDGE);
        box(g, x, y + 11, at, 4, TEAL);
        /* as loud as usual */
        if (unit.equals("%"))
            box(g, x + w / 2, y + 8, 1, 10, FAINT);
        g.chcolor(over || held ? TEXT : DIM);
        g.image(knob(), new Coord(x + at - 8, y + 5));
        g.chcolor();
        say(g, small, now == 0 ? "Off" : now + unit, TEXT, x + w + 14, y + 13);
    }

    /** What it can be: what is usual for its kind, what some near you are, and one's own words. */
    private List<Pick> whens(final RadarBook.Entry e, final Put p, boolean own) {
        List<String> l = new ArrayList<String>();
        boolean person = e.fits("gfx/borka/body"), lean = e.match.contains("leanto");
        RadarFacts.Kind kind = RadarFacts.kind(e.match);
        String[] usual = person ? new String[] {"player", "stranger", "kin", "villager", "npc", "dead", "moving", "still"}
            : lean ? new String[] {"claimed", "unclaimed", "damaged"} : RadarFacts.orchard(e.match) ? new String[] {"fruit", "!fruit", "blossom"} : RadarFacts.searchable(e.match) ? new String[] {"searched", "!searched"} : usual(kind);
        if (usual == null)
            usual = new String[] {"lit", "unlit", "damaged", "extras", "bare"};
        for (String s : usual)
            l.add(s);
        if (person)
            for (int i = 0; i < RadarFacts.KIN.length; i++)
                l.add("kingroup:" + i);
        for (RadarPlus.Near x : near)
            if (!lean && !person && e.fits(x.res))
                for (String s : x.states.keySet())
                    if (!l.contains(s) && l.size() < 24)
                        l.add(s);
        List<Pick> r = new ArrayList<Pick>();
        for (final String s : l) {
            String t = RadarFacts.say(s, e.match);
            r.add(new Pick(Character.toUpperCase(t.charAt(0)) + t.substring(1), null, new Runnable() { public void run() { p.to(s); } }));
        }
        return r;
    }

    /** What a kind of thing can be, or null. */
    private static String[] usual(RadarFacts.Kind k) {
        switch (k) {
        case BEAST: return new String[] {"dead", "skinned", "moving", "still", "damaged"};
        case FRAME: return new String[] {"dry", "drying", "empty", "room", "dry,room", "damaged"};
        case HAY: case BOARDS: return new String[] {"dry", "drying", "empty", "damaged"};
        case BUSH: return new String[] {"berries", "!berries", "damaged"};
        case TORCH: return new String[] {"empty", "filled", "lit", "damaged"};
        case BRAZIER: return new String[] {"empty", "filled", "lit", "damaged"};
        case BIN: return new String[] {"empty", "filled", "full", "damaged"};
        case GATE: case DOOR: return new String[] {"open", "closed", "damaged"};
        case POT: return new String[] {"planted", "planted,!water", "soil,!planted", "!soil", "water", "!water", "damaged"};
        case FIELD: return new String[] {"ripe", "planted", "empty"};
        default: return null;
        }
    }

    private void addable(GOut g, final String res, final String text, int y, final RadarBook.Entry e) {
        int right = PAD + wide();
        if (e != null) {
            button(g, "Edit", right - wide(small, "Edit") - 24, y + 7, false, TEXT, new Runnable() {
                public void run() { go(e, null); }
            });
            return;
        }
        List<Pick> gs = new ArrayList<Pick>();
        for (final RadarBook.Group r : plus.book.groups)
            gs.add(new Pick(r.name(), null, new Runnable() {
                public void run() {
                    RadarXml.Node n = plus.book.add(r, res, text);
                    if (!r.show())
                        plus.book.set(n, "show", "true");
                    plus.changed(true);
                    opened = "";
                    added = n;
                }
            }));
        final int w = wide(small, "Add to\u2026") + 24;
        final Coord o = org;
        final int fy = y;
        final List<Pick> fg = gs;
        button(g, "Add to\u2026", right - w, y + 7, true, TEAL, new Runnable() { public void run() { menu(o.x + PAD + wide() - 220, o.y + fy + 35, 220, fg); } });
    }

    static String pretty(String res) {
        String s = RadarFacts.last(res);
        if (res.equals("gfx/borka/body"))
            return "Person";
        if (res.startsWith("gfx/kritter/")) {
            String[] p = res.split("/");
            s = p.length > 2 ? p[2] : s;
        }
        return s.isEmpty() ? res : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** An animal is several files; the map wants all of them. */
    static String whole(String res) {
        String[] p = res.split("/");
        return res.startsWith("gfx/kritter/") && p.length > 3 ? "gfx/kritter/" + p[2] + "/.+" : res;
    }

    private int near(GOut g, int y) {
        String q = search.trim().toLowerCase(Locale.ROOT);
        int n = 0;
        if (q.isEmpty()) {
            final boolean alt = !RadarPlus.setting("alt", "on").equals("off");
            int w = say(g, small, "Alt+click adds it too", TEXT, PAD, y + 15);
            toggle(g, alt, PAD + w + 12, y + 5, "Off: Alt+click points things out in the chat again, as the client does", new Runnable() { public void run() { RadarPlus.set("alt", alt ? "off" : "on"); } });
            List<Pick> gs = new ArrayList<Pick>();
            if (plus.book.group(RadarPlus.FINDS) == null)
                gs.add(new Pick(RadarPlus.FINDS, null, new Runnable() { public void run() { RadarPlus.set("into", RadarPlus.FINDS); } }));
            for (final RadarBook.Group r : plus.book.groups)
                gs.add(new Pick(r.name(), null, new Runnable() { public void run() { RadarPlus.set("into", r.name()); } }));
            choice(g, plus.into(), PAD + wide() - 160, y + 2, 160, gs);
            say(g, small, "Goes to", DIM, PAD + wide() - 210, y + 15);
            box(g, PAD, y + 38, wide(), 1, EDGE);
            y += 44;
        }
        for (final RadarPlus.Near x : near) {
            RadarBook.Entry e = plus.book.own(x.res);
            String t = e == null ? pretty(x.res) : e.title();
            if (!q.isEmpty() && !hit(q, t + " " + x.res) || n >= 80)
                continue;
            n++;
            boolean open = opened.equals(x.res), over = zone(4, y, wide() - 90, ROW, null, new Runnable() { public void run() { opened = opened.equals(x.res) ? "" : x.res; } });
            if (open || over)
                box(g, 4, y, sz.x - NAV - 18, ROW, open ? LIFT : new Color(0x1f272f));
            if (e != null)
                dot(g, e.shape(), e.show() ? e.color() : FAINT, PAD, y + 10);
            say(g, name, fit(name, t, 200), e != null && e.show() ? TEXT : DIM, PAD + 30, y + ROW / 2);
            say(g, small, (x.n > 1 ? x.n + (x.far > 1e8 ? "" : ", nearest ") : "") + (x.far > 1e8 ? "" : Math.round(x.far) + " tiles away"), FAINT, PAD + 244, y + ROW / 2);
            addable(g, whole(x.res), t, y, e);
            y += ROW;
            if (open) {
                box(g, 4, y, sz.x - NAV - 18, x.states.size() * 26 + 34, new Color(0x1e262e));
                say(g, small, fit(small, x.res, wide() - 12), FAINT, PAD + 6, y + 14);
                y += 26;
                for (final Map.Entry<String, Integer> s : x.states.entrySet()) {
                    String now = s.getValue() + (s.getValue() == 1 ? " is " : " are ") + RadarFacts.say(s.getKey(), x.res);
                    say(g, small, fit(small, now, wide() - 170), TEXT, PAD + 6, y + 13);
                    if (e != null) {
                        final RadarBook.Entry f = e;
                        String b = "Give it its own look";
                        int bw = wide(small, b) + 16;
                        boolean o = zone(PAD + wide() - bw, y, bw, 26, null, new Runnable() {
                            public void run() {
                                RadarXml.Node had = null;
                                for (RadarBook.State k : f.states)
                                    if (k.when().equals(s.getKey()))
                                        had = k.n;
                                if (had == null)
                                    look(f, s.getKey());
                                String at = had == null ? part : id(had);
                                go(plus.book.of(f.n), null);
                                part = at;
                            }
                        });
                        say(g, small, b, o ? TEXT : TEAL, PAD + wide() - bw + 8, y + 13);
                    }
                    y += 26;
                }
                y += 8;
            }
        }
        if (n == 0)
            say(g, name, near.isEmpty() ? "Looking around\u2026" : "Nothing like that near you.", DIM, PAD, y + 16);
        return y + 40;
    }

    /** Everything in the game's own files that can stand in the world. */
    private static List<String> known;

    private static List<String> known() {
        if (known != null)
            return known;
        List<String> l = new ArrayList<String>();
        try (InputStream in = RadarWindow.class.getResourceAsStream("radarplus-names.txt"); BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            for (String s; (s = r.readLine()) != null;)
                if (!s.isEmpty())
                    l.add("gfx/" + s);
        } catch (Exception e) {
            RadarPlus.log0("NOTE\tno list of names: " + e);
        }
        return known = l;
    }

    private static final int PAGE = 50;
    private int page;
    /** What isn't on the list yet and fits the search; worked out when either changes. */
    private List<String> open1 = new ArrayList<String>();
    private int had, foundturn = -1;
    private String foundfor;

    private void find(String q) {
        if (q.equals(foundfor) && foundturn == plus.book.turn)
            return;
        foundfor = q;
        foundturn = plus.book.turn;
        open1 = new ArrayList<String>();
        had = 0;
        for (String s : known())
            if (q.isEmpty() || hit(q, s))
                if (plus.book.own(s.replace("/.+", "/any")) == null)
                    open1.add(s);
                else
                    had++;
    }

    private void namebar(GOut g) {
        find(search.trim().toLowerCase(Locale.ROOT));
        int n = open1.size(), pages = Math.max(1, (n + PAGE - 1) / PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        int x = PAD + say(g, small, n == 0 ? "Nothing to add" : (page * PAGE + 1) + " to " + Math.min(n, (page + 1) * PAGE) + " of " + n, TEXT, PAD, 17) + 14;
        if (had > 0) {
            String t = had + " on your list already";
            boolean over = !search.trim().isEmpty() && zone(x - 4, 4, wide(small, t) + 8, 26, "Show them", new Runnable() { public void run() { finish(true); tab = "list"; scroll = 0; } });
            say(g, small, t, over ? TEXT : FAINT, x, 17);
        }
        int w = wide(small, "Next") + 24;
        final int last = pages - 1;
        button(g, "Next", PAD + wide() - w, 4, false, page < last ? TEXT : FAINT, new Runnable() { public void run() { if (page < last) { page++; scroll = 0; } } });
        button(g, "Previous", PAD + wide() - w - 8 - wide(small, "Previous") - 24, 4, false, page > 0 ? TEXT : FAINT, new Runnable() { public void run() { if (page > 0) { page--; scroll = 0; } } });
        box(g, PAD, BAR - 1, wide(), 1, EDGE);
    }

    private int names(GOut g, int y) {
        final RadarBook.Entry a = added == null ? null : plus.book.of(added);
        if (a != null) {
            box(g, 4, y, sz.x - NAV - 18, 36, new Color(0x1e262e));
            say(g, small, fit(small, a.title() + " is in " + a.g.name() + " now.", wide() - 100), TEAL, PAD, y + 18);
            button(g, "Edit", PAD + wide() - wide(small, "Edit") - 24, y + 5, false, TEXT, new Runnable() { public void run() { go(a, null); } });
            y += 42;
        }
        int n = open1.size();
        for (int i = page * PAGE; i < Math.min(n, (page + 1) * PAGE); i++) {
            String s = open1.get(i);
            if (y > -ROW && y < sz.y) {
                int w = say(g, name, fit(name, pretty(s), 220), TEXT, PAD + 14, y + ROW / 2);
                say(g, small, fit(small, s, wide() - 320), FAINT, PAD + 14 + Math.max(w + 16, 190), y + ROW / 2);
                addable(g, s, pretty(s), y, null);
            }
            y += ROW;
        }
        final String own = search.trim();
        if (n == 0) {
            if (had > 0) {
                say(g, name, own.isEmpty() ? "Everything there is is on your list." : "All of these are on your list already.", TEXT, PAD, y + 16);
                y += 34;
            } else {
                say(g, name, "Nothing by that name in the game's files.", TEXT, PAD, y + 16);
                y += 34;
                if (own.startsWith("gfx/") && plus.book.own(own) == null) {
                    say(g, small, fit(small, own, 300), DIM, PAD, y + 20);
                    addable(g, own, pretty(own), y, null);
                    y += 40;
                } else {
                    say(g, small, "Things from newer files show up under \u201cNear you\u201d. A full name (gfx/\u2026) can be added here too.", DIM, PAD, y + 8);
                    y += 30;
                }
            }
        }
        return y + 14;
    }

    /** The last one that was put on the list from there. */
    private RadarXml.Node added;

    /* ---- the mouse ---- */

    private Coord drag;

    public boolean mousedown(Coord c, int button) {
        if (editing.isEmpty())
            parent.setfocus(this);
        raise();
        mouse = c;
        if (button != 1) {
            if (menu != null)
                menu = null;
            return true;
        }
        for (int i = zones.size() - 1; i >= 0; i--) {
            Zone z = zones.get(i);
            if (in(z, c)) {
                String s = sure;
                /* a click beside what is being typed in ends that */
                if (!editing.isEmpty() && !editing.equals(z.field))
                    finish(true);
                z.does.run();
                if (sure.equals(s))
                    sure = "";
                return true;
            }
        }
        finish(true);
        sure = "";
        if (c.y < HEAD) {
            drag = c;
            ui.grabmouse(this);
        }
        return true;
    }

    /** What follows the mouse while the button is down. */
    private Runnable sliding;

    public void mousemove(Coord c) {
        mouse = c;
        if (sliding != null)
            sliding.run();
        if (drag != null)
            this.c = this.c.add(c.sub(drag));
    }

    public boolean mouseup(Coord c, int button) {
        if (sliding != null && button == 1) {
            sliding = null;
            ui.grabmouse(null);
            slid = "";
            sliddone.to("" + slidat);
        }
        if (drag != null && button == 1) {
            drag = null;
            ui.grabmouse(null);
            RadarPlus.set("place", this.c.x + "," + this.c.y);
        }
        return true;
    }

    public boolean mousewheel(Coord c, int n) {
        if (menu != null)
            menuscroll += n;
        else if (c.x < NAV)
            navscroll = Math.max(0, Math.min(navscroll + n * 28, navlength - (sz.y - 48 - HEAD)));
        else
            /* it stops dead at the ends */
            scroll = Math.max(0, Math.min(scroll + n * 40, length - view));
        return true;
    }

    public Object tooltip(Coord c, Widget prev) {
        for (int i = zones.size() - 1; i >= 0; i--)
            if (in(zones.get(i), c))
                return zones.get(i).tip;
        return null;
    }
}
