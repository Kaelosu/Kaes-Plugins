package haven.plugins;

import haven.*;

import java.awt.Color;
import java.lang.reflect.Field;

/**
 * Lies on the world, under every window: Alt+click on a thing puts it on the radar, and so does any click after "Point at
 * something", with a cross for a cursor. All other clicks go through to the game.
 */
final class RadarPoint extends Widget {
    private final RadarPlus plus;
    private final MapView map;
    boolean picking;
    /** The window was open and comes back with what was found. */
    private boolean back;
    private boolean took, asked;
    private Coord mouse = Coord.z;
    private Coord looked;
    private double wait;
    private String under = "", more = "";

    private static final Field GOB = field(MapView.ClickInfo.class, "gob"), PLACING = field(MapView.class, "placing");

    private static Field field(Class<?> c, String n) {
        try {
            Field f = c.getDeclaredField(n);
            f.setAccessible(true);
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    RadarPoint(RadarPlus plus, Widget gui, MapView map) {
        super(map.c, map.sz, gui);
        this.plus = plus;
        this.map = map;
        settle();
    }

    boolean fits(Widget gui, MapView m) { return parent == gui && map == m; }

    /** Right over the world, below all else. */
    void settle() {
        c = map.c;
        sz = map.sz;
        if (map.next == this)
            return;
        synchronized (ui) {
            unlink();
            prev = map;
            next = map.next;
            if (map.next != null)
                map.next.prev = this;
            else
                parent.lchild = this;
            map.next = this;
        }
    }

    void pick(boolean back) {
        picking = !picking || back;
        this.back = back;
        under = more = "";
        looked = null;
        try {
            cursor = picking ? Resource.load("gfx/hud/curs/kreuz") : null;
        } catch (RuntimeException e) {
            cursor = null;
        }
    }

    private void stop() {
        picking = false;
        cursor = null;
        under = more = "";
        if (back)
            RadarWindow.show(ui, null);
        back = false;
    }

    private interface Found { void it(Gob g); }

    /** Asks the client what is drawn at a point; the answer comes while the next picture is drawn. */
    private final class Look extends MapView.Hittest {
        private final Found f;

        Look(Coord at, Found f) {
            map.super(at);
            this.f = f;
        }

        protected void hit(Coord pc, Coord mc, MapView.ClickInfo inf) {
            Gob g = null;
            try {
                g = inf == null || GOB == null ? null : (Gob) GOB.get(inf);
            } catch (IllegalAccessException e) {
            }
            tell(g);
        }

        protected void nohit(Coord pc) { tell(null); }

        private void tell(Gob g) {
            try {
                f.it(g);
            } catch (RuntimeException e) {
                plus.once("ERROR\tpointing: " + e);
            }
        }
    }

    private void take(Coord at) {
        final boolean on = ui.modshift;
        map.delay(new Look(at, new Found() { public void it(Gob g) { got(g, on); } }));
    }

    /** Something was clicked, in the world or on the little map; "on" if more is to come. */
    void got(Gob g, boolean on) {
        if (!picking) {
            RadarXml.Node n = RadarPlus.adds() ? plus.point(g) : plus.find(g);
            if (n != null && RadarPlus.opens())
                RadarWindow.show(ui, n);
            return;
        }
        RadarXml.Node n = plus.point(g);
        if (n != null && !on) {
            boolean b = back;
            back = false;
            stop();
            if (b)
                RadarWindow.show(ui, n);
        }
    }

    /** Whether Alt is held and that is for the radar. */
    static boolean alt(UI ui, int button) { return button == 1 && ui.modmeta && !ui.modctrl && !ui.modshift && (RadarPlus.adds() || RadarPlus.opens()); }

    private boolean placing() {
        try {
            return PLACING != null && PLACING.get(map) != null;
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    public boolean mousedown(Coord c, int button) {
        took = false;
        if (picking) {
            if (button == 1)
                take(c);
            else if (button == 3)
                stop();
            else
                return false;
            return took = true;
        }
        if (alt(ui, button) && !placing()) {
            take(c);
            return took = true;
        }
        return false;
    }

    public boolean mouseup(Coord c, int button) {
        boolean t = took && button != 2;
        if (t)
            took = false;
        return t;
    }

    public void mousemove(Coord c) {
        mouse = c;
        super.mousemove(c);
    }

    public boolean globtype(char key, java.awt.event.KeyEvent ev) {
        if (picking && key == 27) {
            stop();
            return true;
        }
        return false;
    }

    public void tick(double dt) {
        super.tick(dt);
        wait -= dt;
        if (!picking || asked || wait > 0 || mouse.equals(looked))
            return;
        wait = 0.12;
        asked = true;
        looked = mouse;
        map.delay(new Look(mouse, new Found() {
            public void it(Gob g) {
                asked = false;
                String res = g == null || g.id < 0 ? null : Seen.name(g);
                if (res == null) {
                    under = more = "";
                    return;
                }
                RadarBook.Entry e = plus.book.own(res);
                under = e == null ? RadarWindow.pretty(res) : e.title();
                more = e == null ? "not on the radar" : plus.shown(g) ? "on the radar, in " + e.g.name() : "in " + e.g.name() + ", not shown";
            }
        }));
    }

    public void draw(GOut g) {
        if (!picking)
            return;
        String s = "Click what you want on the radar. Shift+click for several, right-click to stop.";
        int w = RadarWindow.wide(s) + 28, x = (sz.x - w) / 2;
        RadarWindow.plate(g, x, 74, w, 30);
        RadarWindow.write(g, s, RadarWindow.TEXT, x + 14, 89);
        if (under.isEmpty())
            return;
        w = Math.max(RadarWindow.wide(under), RadarWindow.wide(more)) + 20;
        x = Math.min(mouse.x + 18, sz.x - w - 4);
        int y = Math.min(mouse.y + 18, sz.y - 50);
        RadarWindow.plate(g, x, y, w, 42);
        RadarWindow.write(g, under, RadarWindow.TEXT, x + 10, y + 13);
        RadarWindow.write(g, more, RadarWindow.DIM, x + 10, y + 29);
    }
}
