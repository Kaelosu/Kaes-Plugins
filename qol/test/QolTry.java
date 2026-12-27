package haven;

import haven.plugins.*;
import java.lang.reflect.*;
import java.nio.ByteBuffer;
import java.util.*;
import javax.media.opengl.*;

/** The switches in the real client: animals, sounds, menus, and the window. Needs OpenGL and the game's files. */
public class QolTry {
    static Coord sz = new Coord(820, 580);
    static UI ui; static GOut g; static GL2 gl; static GLState.Applier st; static GLState.Buffer def; static Glob glob; static Map<Long, Gob> objs; static int bad;
    static void check(String n, boolean ok) { System.out.println((ok ? "ok   " : "FAIL ") + n); if (!ok) bad++; }
    static Field f(Class<?> c, String n) throws Exception { Field q = c.getDeclaredField(n); q.setAccessible(true); return q; }
    static Resource res(String n) { Resource r = Resource.load(n); r.loadwait(); return r; }
    static void shot(String f) throws Exception {
        for (int k = 0; k < 2; k++) {
            st.set(def); g.apply();
            gl.glClearColor(0.25f, 0.3f, 0.25f, 1); gl.glClear(GL.GL_COLOR_BUFFER_BIT);
            ui.root.draw(g);
        }
        ByteBuffer b = ByteBuffer.allocateDirect(sz.x * sz.y * 4);
        gl.glReadPixels(0, 0, sz.x, sz.y, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, b);
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(sz.x, sz.y, 1);
        for (int i = 0; i < sz.x * sz.y; i++) im.setRGB(i % sz.x, sz.y - 1 - i / sz.x, (b.get(i * 4) & 255) << 16 | (b.get(i * 4 + 1) & 255) << 8 | b.get(i * 4 + 2) & 255);
        if (f != null) javax.imageio.ImageIO.write(im, "png", new java.io.File(f));
    }


    static void step() { for (Widget w = ui.root.child, n; w != null; w = n) { n = w.next; w.tick(0.02); } }
    static Composite beast(long id, String kind, String pose) { Gob o = new Gob(glob, new Coord(50, 50), id, 0); objs.put(id, o); Composite c = new Composite(o, res("gfx/kritter/" + kind + "/" + kind).indir()); o.setattr(c); c.getpose(); pose(c, "gfx/kritter/" + kind + "/" + pose); return c; }
    static void pose(Composite c, String p) { c.chposes(new ArrayList<Indir<Resource>>(Arrays.asList(res(p).indir())), false); c.ctick(20); }
    /** Whether anything of it moves within some seconds, once the pose is on. */
    static boolean moves(Composite c) throws Exception {
        for (int i = 0; i < 20; i++) { step(); c.ctick(50); }
        String was = where(c); boolean m = false;
        for (int i = 0; i < 60; i++) { step(); c.ctick(50); m |= !where(c).equals(was); }
        return m;
    }
    static String where(Composite c) throws Exception { Object p = c.comp.pose; return Arrays.deepToString((float[][]) f(Skeleton.Pose.class, "gpos").get(p)) + Arrays.deepToString((float[][]) f(Skeleton.Pose.class, "grot").get(p)); }
    static long heard(String n) throws Exception { long most = 0; for (Resource.Audio a : res(n).layers(Resource.audio)) { java.io.InputStream in = a.pcmstream(); byte[] b = new byte[65536]; for (int k; (k = in.read(b)) > 0;) for (int i = 0; i + 1 < k; i += 2) most = Math.max(most, Math.abs((short) (b[i] & 255 | b[i + 1] << 8))); } return most; }
    static String menu(boolean shift, String... o) throws Exception { ui.modshift = shift; FlowerMenu m = new FlowerMenu(new Coord(300, 300), ui.root, o); step(); String s = ""; for (FlowerMenu.Petal p : (FlowerMenu.Petal[]) f(FlowerMenu.class, "opts").get(m)) s += p.name + p.num + " "; shot(null); ui.destroy(m); ui.grabmouse(null); ui.grabkeys(null); step(); ui.modshift = false; return s.trim(); }
    static void box(int n) { int k = 0; for (Widget w = win().child; w != null; w = w.next) if (w instanceof CheckBox && k++ == n) { ((CheckBox) w).mousedown(Coord.z, 1); return; } }
    static Widget win() { for (Widget q : new Widget[] {ui.root}) for (Widget w = q.child; w != null; w = w.next) if (w.getClass().getSimpleName().equals("QolWindow")) return w; return null; }

    @SuppressWarnings("unchecked")
    public static void main(String[] a) throws Exception {
        GLProfile prof = GLProfile.getDefault(); GLCapabilities caps = new GLCapabilities(prof); caps.setDoubleBuffered(false); caps.setOnscreen(false);
        GLAutoDrawable d = GLDrawableFactory.getFactory(prof).createOffscreenAutoDrawable(null, caps, null, sz.x, sz.y, null);
        d.display(); d.getContext().makeCurrent(); gl = d.getGL().getGL2();
        GLConfig cfg = GLConfig.fromgl(gl, d.getContext(), caps); cfg.pref = GLSettings.defconf(cfg); Config.glcfg = cfg.pref;
        st = new GLState.Applier(gl, cfg); def = new GLState.Buffer(cfg); HavenPanel.OrthoState.fixed(sz).prep(def);
        g = new GOut(gl, d.getContext(), cfg, st, def, sz);
        gl.glViewport(0, 0, sz.x, sz.y); gl.glEnable(GL.GL_BLEND); gl.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA);
        sun.misc.Unsafe U = (sun.misc.Unsafe) f(sun.misc.Unsafe.class, "theUnsafe").get(null);
        Session sess = (Session) U.allocateInstance(Session.class); glob = new Glob(sess);
        U.putObject(sess, U.objectFieldOffset(f(Session.class, "glob")), glob);
        ui = new UI(sz, sess); UI.instance = ui; Config.radar_icons = true;
        objs = (Map<Long, Gob>) f(OCache.class, "objs").get(glob.oc);
        final MCache flat = new MCache(sess) { public float getcz(float x, float y) { return 0; } public float getcz(Coord c) { return 0; } };
        U.putObject(glob, U.objectFieldOffset(f(Glob.class, "map")), flat);


        Resource.load("paginae/act/add").loadwait(); new QolPlugin().load(ui);
        int b = 0; for (Glob.Pagina q : glob.paginae) { Resource r = q.res(); r.loadwait(); if (r.name.equals("paginae/qol/window") && r.layer(Resource.action).parent == Resource.load("paginae/act/add")) b++; } check("the button", b == 1);
        /* everything off: nothing is changed */
        Composite cow = beast(1, "cow", "idle"), bull = beast(2, "bull", "horngouge"), deer = beast(3, "deer", "walking"), turkey = beast(4, "turkey", "idle"); String chirp = "sfx/kritter/cricket/chirp", gobble = "sfx/kritter/turkey/gobble", croak = "sfx/kritter/frog";
        check("off: animals move", moves(cow) && moves(bull) && moves(deer) && moves(turkey)); long c0 = heard(chirp), g0 = heard(gobble); step(); check("off: animals are heard, " + c0 + " " + g0, c0 > 1000 && g0 > 1000 && heard(chirp) == c0);
        String[] all = {"Extend North", "Extend West", "Repair", "Extend South", "Extend East", "Destroy"}; ui.gui = (GameUI) U.allocateInstance(GameUI.class); ui.gui.sz = sz; String full = menu(false, all); check("off: the menu is whole: " + full, full.split("Extend").length == 5);
        GameUI gu = ui.gui; ui.gui = null; new QolPlugin().execute(ui); check("the window", win() != null); step(); shot(a[0] + "-1.png");
        /* animals */
        box(0); step(); check("cow, bull and turkey stand still", !moves(cow) && !moves(bull) && !moves(turkey)); check("a deer moves", moves(deer));
        pose(cow, "gfx/kritter/cow/walking"); moves(cow); check("held when it walks", cow.comp.poses.stat);
        pose(cow, "gfx/kritter/cow/idle"); moves(cow); String up = where(cow); pose(cow, "gfx/kritter/cow/knock"); for (int i = 0; i < 80; i++) { step(); cow.ctick(50); } check("knocked out, it falls over", !where(cow).equals(up)); String down = where(cow); for (int i = 0; i < 40; i++) { step(); cow.ctick(50); } check("and stays down", where(cow).equals(down));
        box(0); step(); check("switched off, they move again", moves(bull) && moves(turkey));
        /* sounds */
        box(1); step(); check("crickets are quiet, turkeys aren't", heard(chirp) < 20 && heard(gobble) == g0); res(croak); box(2); box(3); step(); check("turkeys and frogs too", heard(gobble) < 20 && heard(croak) < 20);
        for (Widget w = ui.root.child; w != null; w = w.next) if (w.getClass().getSimpleName().equals("Qol")) { w.unlink(); break; }
        new QolPlugin().load(ui); step(); check("quiet after logging in again", heard(chirp) < 20); box(1); box(2); box(3); step(); check("and as they were when switched off", heard(chirp) == c0 && heard(gobble) == g0);
        Composite cow2 = beast(9, "cow", "idle"); check("nothing else is left on", moves(cow2));
        /* menus */
        box(5); ui.gui = gu; String some = menu(false, all); check("no Extend: " + some, some.equals("Repair2 Destroy5")); check("with Shift: all", menu(true, all).equals(full)); check("other menus", menu(false, "Chop", "Extended warranty").split(" ").length == 3); 
        FlowerMenu m = new FlowerMenu(new Coord(300, 300), ui.root, all); step(); shot(a[0] + "-2.png"); ui.destroy(m); ui.grabmouse(null); ui.grabkeys(null); step();
        final int[] sent = {0}; FlowerMenu e = new FlowerMenu(new Coord(300, 300), ui.root, "Extend North") { public void wdgmsg(String s, Object... x) { if (s.equals("cl") && x[0].equals(-1)) sent[0]++; } }; step(); step(); check("a menu of nothing else closes, once", sent[0] == 1); ui.destroy(e); ui.grabmouse(null); ui.grabkeys(null); ui.gui = null;
        check("settings are kept", new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(Config.userhome, "qol.properties"))).contains("extend=on"));
        shot(a[0] + "-3.png"); new QolPlugin().execute(ui); step(); check("the button closes it", win() == null); check("no trouble with OpenGL", gl.glGetError() == 0);
        String log = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(Config.userhome, "qol.log")), "UTF-8"); System.out.println(log); check("nothing went wrong", !log.contains("ERROR") && !log.contains("NOTE"));
        System.out.println(bad == 0 ? "ALL GOOD" : bad + " FAILED"); System.exit(0);
    }
}
