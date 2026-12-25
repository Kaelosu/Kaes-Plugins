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
    /** "list", "near" or "names". */
    private String tab = "list";
    private String group = "", search = "";
    private RadarXml.Node chosen;
    private String opened = "", sure = "";
    private int scroll, navscroll, length, navlength;
    private List<RadarPlus.Near> near = new ArrayList<RadarPlus.Near>();
    private double acc = 1;
    private boolean closing;

    private RadarWindow(Widget parent, RadarPlus p) {
        super(Coord.z, new Coord(Math.max(620, Math.min(W, parent.sz.x - 20)), Math.max(380, Math.min(H, parent.sz.y - 40))), parent);
        plus = p;
        fonts();
        setcanfocus(true);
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
            open.go(open.plus.book.of(n));
    }

    private void go(RadarBook.Entry e) {
        if (e == null)
            return;
        finish(true);
        chosen = e.n;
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
        if (acc > 0.5 && (tab.equals("near") || chosen != null)) {
            acc = 0;
            near = plus.near();
        }
    }

    public void destroy() {
        finish(true);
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
        if (x2 <= x1 || y2 <= y1)
            return false;
        z.x = x1;
        z.y = y1;
        z.w = x2 - x1;
        z.h = y2 - y1;
        z.does = does;
        z.tip = tip;
        making.add(z);
        return menu == null && in(z, mouse);
    }

    private static boolean in(Zone z, Coord c) { return c.x >= z.x && c.y >= z.y && c.x < z.x + z.w && c.y < z.y + z.h; }

    private void called(String s) {
        if (!making.isEmpty())
            making.get(making.size() - 1).field = s;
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
            }
        });
        if (!making.isEmpty() && in(making.get(making.size() - 1), new Coord(org.x + x + 1, Math.max(from.y, org.y + y))))
            making.get(making.size() - 1).field = id;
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
            scroll = 0;
        }
    }

    public void lostfocus() {
        super.lostfocus();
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
                    scroll = 0;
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
        field(g, "search", NAV + PAD, HEAD + 4, sz.x - NAV - PAD * 2, search, tab.equals("near") ? "Search what is near you" : tab.equals("names") ? "Search everything there is: smelter, bear, chest\u2026" : "Search the whole list", null);
        int top = HEAD + 40;
        org = new Coord(NAV + 1, top);
        from = new Coord(NAV + 1, top);
        to = new Coord(sz.x - 1, sz.y - 1);
        GOut in = g.reclip(new Coord(NAV + 1, top), new Coord(sz.x - NAV - 2, sz.y - top - 1));
        int y0 = 2 - scroll;
        length = (tab.equals("list") ? list(in, y0) : tab.equals("near") ? near(in, y0) : names(in, y0)) + scroll;
        int view = sz.y - top - 1;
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
        final String id = "group" + n.hashCode();
        boolean s = sure.equals(id);
        String t = s ? "Yes, remove all " + r.entries.size() : "Remove";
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
        dot(g, e.shape(), show ? e.color() : FAINT, PAD, y + 10);
        int x = PAD + 30, w = say(g, name, fit(name, e.title(), 230), show ? TEXT : DIM, x, y + ROW / 2);
        String t = where ? e.g.name() : e.states.isEmpty() ? "" : looks(e);
        int tx = x + Math.max(w + 16, 170);
        /* the other looks, small */
        if (!where)
            for (RadarBook.State s : e.states)
                if (s.show() && tx < wide() - 200) {
                    dot(g, s.shape(), s.color(), tx, y + 10);
                    tx += 18;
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
            if (s.show())
                b.append(b.length() == 0 ? "" : ", ").append(RadarFacts.say(s.when(), e.match));
        return b.toString();
    }

    private int editor(GOut g, final RadarBook.Entry e, int y) {
        final RadarXml.Node n = e.n;
        final String id = "e" + n.hashCode();
        int h = 176 + e.states.size() * 32;
        box(g, 4, y, sz.x - NAV - 18, h, new Color(0x1e262e));
        int x = PAD + 6;
        y += 8;
        say(g, small, "Name", DIM, x, y + 13);
        field(g, id + "text", x + 52, y, 200, e.text() == null ? "" : e.text(), e.title(), new Put() {
            public void to(String s) {
                /* "Hut, claimed" goes with "Hut" */
                String was = e.title();
                for (RadarBook.State k : e.states)
                    if (!s.isEmpty() && k.n.get("text") != null && k.n.get("text").startsWith(was + ","))
                        plus.book.set(k.n, "text", s + k.n.get("text").substring(was.length()));
                put(n, "text", s);
            }
        });
        say(g, small, "Group", DIM, x + 270, y + 13);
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
        choice(g, e.g.name(), x + 316, y, wide() - 328, gs);
        y += 34;
        say(g, small, "Looks", DIM, x, y + 13);
        shapes(g, e.shape(), e.color(), x + 52, y, attr(n, "shape"));
        colour(g, e.color(), x + 228, y, "As the group", attr(n, "color"));
        field(g, id + "hex", x + 274, y, 76, RadarBook.hex(e.color()), "#", new Put() { public void to(String s) { if (RadarBook.color(s) != null) put(n, "color", RadarBook.hex(RadarBook.color(s))); } });
        say(g, small, "Game's picture", DIM, x + 366, y + 13);
        toggle(g, e.icon(), x + 460, y + 3, "Shows the game's own small picture instead, where there is one", new Runnable() {
            public void run() { put(n, "showicon", e.icon() == e.g.icon() ? e.g.icon() ? "false" : "true" : null); }
        });
        y += 40;
        say(g, small, e.states.isEmpty() ? "It looks the same whatever happens to it." : "It looks different when it is:", DIM, x, y + 8);
        y += 22;
        for (int i = 0; i < e.states.size(); i++) {
            state(g, e, e.states.get(i), id + "s" + i, x, y);
            y += 32;
        }
        List<Pick> l = whens(e, new Put() {
            public void to(String s) {
                plus.book.add(e, s, called(e, s), new Color(PALETTE[2 + e.states.size() % 7]));
                plus.changed(true);
            }
        }, false);
        choice(g, "Add another look", x, y + 4, 150, l);
        final boolean s = sure.equals(id);
        String t = s ? "Yes, take it off the list" : "Take it off the list";
        button(g, t, PAD + wide() - wide(small, t) - 30, y + 4, false, s ? RED : DIM, new Runnable() {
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

    private void state(GOut g, final RadarBook.Entry e, final RadarBook.State s, String id, int x, int y) {
        int w = wide() - 12;
        choice(g, RadarFacts.say(s.when(), e.match), x, y, 140, whens(e, attr(s.n, "when"), true));
        if (editing.equals(id + "when"))
            field(g, id + "when", x, y, 140, s.when(), "lit,!damaged", attr(s.n, "when"));
        field(g, id + "text", x + 146, y, w - 146 - 262, s.n.get("text") == null ? "" : s.n.get("text"), e.title(), attr(s.n, "text"));
        int r = x + w - 256;
        colour(g, s.color(), r, y, "As it is otherwise", attr(s.n, "color"));
        List<Pick> l = new ArrayList<Pick>();
        for (final String k : RadarBook.SHAPES)
            l.add(new Pick(k.equals("up") ? "Triangle" : k.equals("down") ? "Triangle, down" : Character.toUpperCase(k.charAt(0)) + k.substring(1), null, new Runnable() { public void run() { put(s.n, "shape", k); } }));
        l.add(new Pick("As it is otherwise", null, new Runnable() { public void run() { put(s.n, "shape", null); } }));
        String k = s.shape();
        choice(g, k.equals("up") || k.equals("down") ? "Triangle" : Character.toUpperCase(k.charAt(0)) + k.substring(1), r + 46, y, 100, l);
        toggle(g, s.show(), r + 164, y + 3, s.show() ? "Shown on the map when it is so" : "Not shown when it is so", new Runnable() {
            public void run() { put(s.n, "show", !s.show() == e.show() ? null : s.show() ? "false" : "true"); }
        });
        boolean over = zone(r + 214, y, 30, 26, "Take this look away", new Runnable() {
            public void run() {
                plus.book.remove(s.n);
                plus.changed(true);
            }
        });
        g.chcolor(over ? RED : FAINT);
        g.image(cross(), new Coord(r + 223, y + 7));
        g.chcolor();
    }

    /** "Kiln, lit"; but not "Player, player", nor "Player, NPC". */
    private static String called(RadarBook.Entry e, String when) {
        String s = RadarFacts.say(when, e.match), t = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        return e.fits("gfx/borka/body") || s.equalsIgnoreCase(e.title()) ? t : e.title() + ", " + s;
    }

    /** What it can be: what is usual for its kind, what some near you are, and one's own words. */
    private List<Pick> whens(final RadarBook.Entry e, final Put p, boolean own) {
        List<String> l = new ArrayList<String>();
        boolean person = e.fits("gfx/borka/body"), lean = e.match.contains("leanto"), beast = e.match.contains("kritter");
        String[] usual = person ? new String[] {"npc", "mannequin", "player", "stranger", "kin", "villager", "moving", "still"}
            : lean ? new String[] {"claimed", "unclaimed", "damaged"} : beast ? new String[] {"moving", "still", "damaged"}
            : RadarFacts.orchard(e.match) ? new String[] {"fruit", "!fruit", "blossom"}
            : new String[] {"lit", "unlit", "damaged", "extras", "bare"};
        for (String s : usual)
            l.add(s);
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

    private void addable(GOut g, final String res, final String text, int y, final RadarBook.Entry e) {
        int right = PAD + wide();
        if (e != null) {
            button(g, "Edit", right - wide(small, "Edit") - 24, y + 7, false, TEXT, new Runnable() {
                public void run() { go(e); }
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
            int w = say(g, small, "Alt+click in the world adds it too", TEXT, PAD, y + 15);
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
                                plus.book.add(f, s.getKey(), called(f, s.getKey()), new Color(PALETTE[2 + f.states.size() % 7]));
                                plus.changed(true);
                                chosen = plus.book.of(f.n) == null ? null : f.n;
                                group = f.g.name();
                                search = "";
                                tab = "list";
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

    private int names(GOut g, int y) {
        String q = search.trim().toLowerCase(Locale.ROOT);
        int n = 0;
        for (String s : known()) {
            if (!q.isEmpty() && !hit(q, s))
                continue;
            if (n++ >= 60)
                continue;
            RadarBook.Entry e = plus.book.own(s.replace("/.+", "/any"));
            if (e != null)
                dot(g, e.shape(), e.show() ? e.color() : FAINT, PAD, y + 10);
            int w = say(g, name, fit(name, e == null ? pretty(s) : e.title(), 220), e == null ? TEXT : DIM, PAD + 30, y + ROW / 2);
            say(g, small, fit(small, s, wide() - 340), FAINT, PAD + 30 + Math.max(w + 16, 190), y + ROW / 2);
            addable(g, s, pretty(s), y, e);
            y += ROW;
        }
        if (n > 60) {
            say(g, small, "And " + (n - 60) + " more. Type a word to find yours.", DIM, PAD, y + 16);
            y += 30;
        }
        final String own = search.trim();
        if (n == 0) {
            say(g, name, "Nothing by that name in the game's files.", TEXT, PAD, y + 16);
            y += 34;
            if (own.startsWith("gfx/")) {
                say(g, small, fit(small, own, 300), DIM, PAD, y + 20);
                addable(g, own, pretty(own), y, null);
                y += 40;
            } else {
                say(g, small, "Things from newer files show up under \u201cNear you\u201d. A full name (gfx/\u2026) can be added here too.", DIM, PAD, y + 8);
                y += 30;
            }
        }
        return y + 14;
    }

    /* ---- the mouse ---- */

    private Coord drag;

    public boolean mousedown(Coord c, int button) {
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

    public void mousemove(Coord c) {
        mouse = c;
        if (drag != null)
            this.c = this.c.add(c.sub(drag));
    }

    public boolean mouseup(Coord c, int button) {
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
            navscroll += n * 28;
        else
            scroll += n * 40;
        return true;
    }

    public Object tooltip(Coord c, Widget prev) {
        for (int i = zones.size() - 1; i >= 0; i--)
            if (in(zones.get(i), c))
                return zones.get(i).tip;
        return null;
    }
}
