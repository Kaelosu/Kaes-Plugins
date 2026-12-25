package haven.plugins;

import haven.*;
import java.lang.reflect.*;
import java.util.*;

/** Pointing at things in a real scene: runs after SceneTest (of the client's repository) has built one. */
public class PointTry {
    static int bad;
    static void check(String n, boolean ok) { System.out.println((ok ? "ok   " : "FAIL ") + n); if (!ok) bad++; }
    static Object st(String n) throws Exception { Field f = Class.forName("haven.SceneTest").getDeclaredField(n); f.setAccessible(true); return f.get(null); }
    static Object get(Object o, String n) throws Exception { for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) try { Field f = c.getDeclaredField(n); f.setAccessible(true); return f.get(o); } catch (NoSuchFieldException e) { } throw new Exception(n); }
    static UI ui; static MapView mv; static Object shotm;
    static java.awt.image.BufferedImage shot(String f) throws Exception { Method m = Class.forName("haven.SceneTest").getDeclaredMethod("shot", String.class); m.setAccessible(true); return (java.awt.image.BufferedImage) m.invoke(null, f); }
    static void undelay() throws Exception {
        Method u = MapView.class.getDeclaredMethod("undelay", Collection.class, GOut.class); u.setAccessible(true);
        for (String n : new String[] {"delayed"}) u.invoke(mv, get(mv, n), st("g"));
    }
    static boolean click(RadarPoint p, int x, int y, int b) throws Exception { p.mousemove(new Coord(x, y)); boolean r = p.mousedown(new Coord(x, y), b); p.mouseup(new Coord(x, y), b); undelay(); return r; }
    static String note() throws Exception { for (Widget w = ui.root.lchild; w != null; w = w.prev) if (w instanceof RadarNote && !(Boolean) get(w, "gone")) return (String) get(w, "text"); return "-"; }
    static RadarNote notew() throws Exception { for (Widget w = ui.root.lchild; w != null; w = w.prev) if (w instanceof RadarNote && !(Boolean) get(w, "gone")) return (RadarNote) w; return null; }

    public static void run() throws Exception {
        ui = (UI) st("ui"); mv = (MapView) st("mv");
        new RadarPlugin().load(ui);
        RadarPlus plus = RadarPlus.of(ui); plus.tick(1);
        Widget above = new Widget(new Coord(0, 0), new Coord(50, 50), ui.root);
        RadarPoint p = new RadarPoint(plus, ui.root, mv);
        check("right over the world", mv.next == p && p.prev == mv && p.next != null); p.settle(); p.settle();
        int n = 0; Widget last = null; for (Widget w = ui.root.child; w != null; w = w.next) { n++; check("linked", w.prev == last); last = w; } check("in order, " + n, ui.root.lchild == last);
        /* where things are on the screen: the click test itself finds them */
        Map<String, Coord> where = new HashMap<String, Coord>(); final String[] got = {null};
        final Field gf = MapView.ClickInfo.class.getDeclaredField("gob"); gf.setAccessible(true);
        for (int y = 40; y < 600; y += 12) for (int x = 10; x < 960; x += 12) {
            final Coord c = new Coord(x, y); got[0] = null;
            mv.delay(new Probe(mv, c, got, gf)); undelay();
            if (got[0] != null && !where.containsKey(got[0])) where.put(got[0], c);
        }
        System.out.println("     found by clicking: " + where);
        Coord chest = where.get("gfx/terobjs/chest"), deer = where.get("gfx/kritter/deer/deer"), house = where.get("gfx/terobjs/farmhouse");
        check("the scene has things", chest != null && house != null);
        check("a plain click goes to the game", !click(p, chest.x, chest.y, 1) && !click(p, chest.x, chest.y, 3) && note().equals("-"));
        ui.modmeta = true; check("Alt+click", click(p, chest.x, chest.y, 1)); System.out.println("     " + note());
        check("it is added", note().equals("Chest is on the radar now, in My finds.") && plus.book.own("gfx/terobjs/chest") != null && plus.book.own("gfx/terobjs/chest").g.name().equals("My finds"));
        Thread.sleep(250); plus.glob().oc.radar.getMarkers();
        click(p, chest.x, chest.y, 1); check("again: " + note(), note().contains("already on the radar"));
        plus.book.show(plus.book.own("gfx/terobjs/chest"), false); Thread.sleep(250); plus.glob().oc.radar.getMarkers();
        click(p, chest.x, chest.y, 1); check("hidden: " + note(), note().contains("hidden") && plus.book.own("gfx/terobjs/chest").show());
        /* undo */
        RadarNote w = notew(); int back = (Integer) get(w, "back"); w.mousedown(new Coord(back + 5, 10), 1); check("undo", !plus.book.own("gfx/terobjs/chest").show());
        click(p, 600, 590, 1); System.out.println("     ground: " + note());
        RadarPlus.set("alt", "off"); check("Alt+click left to the client", !click(p, chest.x, chest.y, 1)); RadarPlus.set("alt", "on"); ui.modmeta = false;
        /* with the cursor */
        p.pick(false); check("a cross for a cursor", p.cursor != null && p.cursor.name.endsWith("kreuz"));
        p.mousemove(house); p.tick(1); undelay(); check("says what is under it: " + get(p, "under") + ", " + get(p, "more"), get(p, "under").equals("Farmhouse") && get(p, "more").equals("not on the radar"));
        shot(null); GOut g = (GOut) st("g"); p.draw(g); if (notew() != null) notew().draw(g.reclip(notew().c, notew().sz)); save(new java.io.File(System.getProperty("java.io.tmpdir"), "point.png").getPath());
        check("the camera still turns", !p.mousedown(house, 2));
        ui.modshift = true; click(p, house.x, house.y, 1); check("with Shift it goes on", p.picking && plus.book.own("gfx/terobjs/farmhouse") != null); ui.modshift = false;
        click(p, 600, 590, 1); check("the ground doesn't end it", p.picking);
        if (deer != null) { for (int i = 0; i < 81 && p.picking; i++) click(p, deer.x + i % 9 * 3 - 12, deer.y + i / 9 * 3 - 12, 1); System.out.println("     " + note()); check("a deer, all of it", plus.book.own("gfx/kritter/deer/walking") != null && plus.book.own("gfx/kritter/deer/deer").show()); check("done after one", !p.picking && p.cursor == null); }
        p.pick(false); click(p, 5, 5, 3); check("right-click stops", !p.picking);
        p.pick(false); check("Esc stops", p.globtype((char) 27, null) && !p.picking && !p.globtype((char) 27, null));
        System.out.println(bad == 0 ? "ALL GOOD" : bad + " FAILED");
    }
    static void save(String f) throws Exception {
        javax.media.opengl.GL2 gl = (javax.media.opengl.GL2) st("gl"); Coord sz = (Coord) st("sz"); java.nio.ByteBuffer b = java.nio.ByteBuffer.allocateDirect(sz.x * sz.y * 4); gl.glReadPixels(0, 0, sz.x, sz.y, 0x1908, 0x1401, b);
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(sz.x, sz.y, 1); for (int i = 0; i < sz.x * sz.y; i++) im.setRGB(i % sz.x, sz.y - 1 - i / sz.x, (b.get(i * 4) & 255) << 16 | (b.get(i * 4 + 1) & 255) << 8 | b.get(i * 4 + 2) & 255);
        javax.imageio.ImageIO.write(im, "png", new java.io.File(f));
    }
    static class Probe extends MapView.Hittest {
        final String[] got; final Field gf;
        Probe(MapView m, Coord c, String[] got, Field gf) { m.super(c); this.got = got; this.gf = gf; }
        protected void hit(Coord pc, Coord mc, MapView.ClickInfo inf) { try { Gob o = inf == null ? null : (Gob) gf.get(inf); got[0] = o == null ? null : Seen.name(o); } catch (Exception e) { } }
    }
}
