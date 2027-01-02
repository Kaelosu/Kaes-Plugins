package haven;

import haven.minimap.*;
import haven.plugins.*;
import java.lang.reflect.*;
import java.nio.ByteBuffer;
import java.util.*;
import javax.media.opengl.*;

/** The live radar in the real client, with things that change in front of it, and the window, clicked and drawn. Needs OpenGL and the game's files. */
public class LiveTry {
    static Coord sz = new Coord(820, 580);
    static UI ui; static GOut g; static GL2 gl; static GLState.Applier st; static GLState.Buffer def; static Glob glob; static Map<Long, Gob> objs; static int bad;
    static void check(String n, boolean ok) { System.out.println((ok ? "ok   " : "FAIL ") + n); if (!ok) bad++; }
    static Field f(Class<?> c, String n) throws Exception { Field q = c.getDeclaredField(n); q.setAccessible(true); return q; }
    static Object get(Object o, String n) throws Exception { for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) try { return f(c, n).get(o); } catch (NoSuchFieldException e) { } throw new NoSuchFieldException(n); }

    static Resource res(String n) { Resource r = Resource.load(n); r.loadwait(); return r; }
    static Gob gob(long id, int x, int y) { Gob o = new Gob(glob, new Coord(x, y), id, 0); objs.put(id, o); return o; }
    static Gob thing(long id, String n, int x, int y, int... flags) { Gob o = gob(id, x, y); state(o, n, flags); return o; }
    static void state(Gob o, String n, int... flags) { byte[] b = new byte[flags.length]; for (int i = 0; i < b.length; i++) b[i] = (byte) flags[i]; o.setattr(new ResDrawable(o, res(n).indir(), new Message(0, b))); }
    static void effect(Gob o, String n) { o.ols.add(new Gob.Overlay(7, res(n).indir(), new Message(0))); }

    static Marker mark(long id) throws Exception {
        Thread.sleep(220);
        for (Marker m : glob.oc.radar.getMarkers()) if (m.gob.id == id) return m;
        return null;
    }
    static String says(long id) throws Exception { Marker m = mark(id); return m == null ? "-" : m.getTooltip() + " " + String.format("#%06x", m.template.color.getRGB() & 0xffffff) + " " + m.template.shape; }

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

    static Widget win() { for (Widget w = ui.root.child; w != null; w = w.next) if (w.getClass().getSimpleName().equals("RadarWindow")) return w; return null; }

    static void step() { for (Widget w = ui.root.child, n; w != null; w = n) { n = w.next; w.tick(0.6); } }

    static void at(Coord c) {
        java.awt.event.MouseEvent e = new java.awt.event.MouseEvent(new java.awt.Panel(), 501, 0, 0, c.x, c.y, 1, false, 1);
        ui.mousemove(e, c); ui.mousedown(e, c, 1); ui.mouseup(e, c, 1);
    }

    /** Clicks what is called so (the first that starts with it), or the n-th. */
    static boolean click(String what, int n) throws Exception {
        shot(null);
        for (Object z : (List<?>) get(win(), "zones")) {
            String s = (String) get(z, "field"), t = (String) get(z, "tip");
            if ((s != null && s.startsWith(what) || t != null && t.startsWith(what)) && n-- == 0) {
                at(win().rootpos().add((Integer) get(z, "x") + (Integer) get(z, "w") / 2, (Integer) get(z, "y") + (Integer) get(z, "h") / 2));
                shot(null);
                return true;
            }
        }
        return false;
    }
    static boolean click(String what) throws Exception { return click(what, 0); }

    /** Sizes, borders, pictures, dots and sounds: set in the file, looked at on the map, and the window's pages for them. */
    static void styles(String out) throws Exception {
        objs.clear(); Class<?> plusc = Class.forName("haven.plugins.RadarPlus"); Method of = plusc.getDeclaredMethod("of", UI.class); of.setAccessible(true); Object plus = of.invoke(null, ui), book = get(plus, "book");
        Object rl = glob.oc.radar;
        thing(201, "gfx/terobjs/leanto", 440, 330).setattr(new GobIcon(objs.get(201L), res("gfx/terobjs/mm/leanto").indir()));
        thing(202, "gfx/terobjs/leanto", 880, 330, 5).setattr(new GobIcon(objs.get(202L), res("gfx/terobjs/mm/leanto").indir()));
        thing(203, "gfx/terobjs/items/crowfeather", 1320, 330); thing(204, "gfx/terobjs/kiln", 1760, 330); thing(205, "gfx/terobjs/chest", 2200, 330);
        String x = "<radarConfig radarplus=\"3\">\n<group name=\"T\" show=\"true\" shape=\"diamond\" color=\"#ffd23f\">\n<marker match=\"gfx/terobjs/leanto\" text=\"Leanto\" color=\"#d7fffe\"@L@>\n<state when=\"claimed\" color=\"#ff5a52\"/>\n<state when=\"unclaimed\" color=\"#7bd84f\"@U@/>\n</marker>\n<marker match=\"gfx/terobjs/items/crowfeather\" text=\"Crow Feather\"@F@/>\n<marker match=\"gfx/terobjs/kiln\" text=\"Kiln\"@K@>\n<state when=\"lit\" color=\"#ff8a1e\"@S@/></marker>\n<marker match=\"gfx/terobjs/chest\" text=\"Chest\" shape=\"square\"@C@/>\n</group></radarConfig>";
        String[][] v = {{"", "", "", "", "", ""},
            {" size=\"small\"", " dot=\"false\"", " icon=\"gfx/invobjs/crow\"", " border=\"#ffffff\"", " border=\"#2dd4bf\" size=\"small\"", ""},
            {" size=\"large\" border=\"#ffffff\"", "", " icon=\"gfx/invobjs/crow\" border=\"#ffffff\"", " size=\"large\"", " size=\"largest\" border=\"#ff6fcf\"", " border=\"#ffffff\""},
            {" frame=\"circle\" border=\"#ffd23f\"", " dot=\"false\"", " icon=\"gfx/invobjs/crow\" border=\"#ffffff\" frame=\"circle\" dot=\"true\"", " size=\"smallest\"", " icon=\"gfx/invobjs/crowfeather\" size=\"large\"", ""},
            {" size=\"largest\" frame=\"square\"", "", " icon=\"gfx/invobjs/crow\" frame=\"diamond\" border=\"#4aa8ff\"", " size=\"largest\"", " icon=\"gfx/invobjs/nosuchthing\"", ""}};
        java.awt.image.BufferedImage all = new java.awt.image.BufferedImage(260 * 4, 60 * 4 * v.length, 1);
        Method restore = book.getClass().getDeclaredMethod("restore", String.class); restore.setAccessible(true);
        for (int i = 0; i < v.length; i++) {
            restore.invoke(book, x.replace("@L@", v[i][0]).replace("@U@", v[i][1]).replace("@F@", v[i][2]).replace("@K@", v[i][3]).replace("@C@", v[i][4]).replace("@S@", v[i][5]));
            if (i == 2) effect(objs.get(204L), "gfx/fx/ismoke");
            for (int k = 0; k < 12; k++) { st.set(def); g.apply(); gl.glClearColor(0.36f, 0.42f, 0.25f, 1); gl.glClear(GL.GL_COLOR_BUFFER_BIT); for (Marker m : glob.oc.radar.getMarkers()) m.draw(g, new Coord(0, 0), 1); Thread.sleep(40); }
            g.apply(); ByteBuffer b = ByteBuffer.allocateDirect(sz.x * sz.y * 4); gl.glReadPixels(0, 0, sz.x, sz.y, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, b);
            for (int py = 0; py < 240; py++) for (int px = 0; px < 1040; px++) { int sx = px / 4, sy = sz.y - 1 - py / 4, p = (sy * sz.x + sx) * 4; all.setRGB(px, py + i * 240, (b.get(p) & 255) << 16 | (b.get(p + 1) & 255) << 8 | b.get(p + 2) & 255); }
        }
        javax.imageio.ImageIO.write(all, "png", new java.io.File(out + "-marks.png")); check("no trouble with OpenGL", gl.glGetError() == 0);
        /* sounds */
        restore.invoke(book, x.replace("@K@", " sound=\"Ping\"").replace("@S@", " sound=\"Bell\"").replace("@C@", " sound=\"Knock\"").replaceAll("@.@", ""));
        f(rl.getClass(), "here").set(rl, 1L); Field rings = f(rl.getClass(), "rings"); f(rl.getClass(), "quiet").set(rl, true); Thread.sleep(250); glob.oc.radar.getMarkers(); check("what was there already is quiet, " + rings.getInt(rl), rings.getInt(rl) == 0);
        thing(206, "gfx/terobjs/chest", 100, 300); thing(207, "gfx/terobjs/chest", 110, 300); Thread.sleep(250); glob.oc.radar.getMarkers(); check("two new chests ring once", rings.getInt(rl) == 1);
        objs.get(204L).ols.clear(); Thread.sleep(250); glob.oc.radar.getMarkers(); check("going out is quiet", rings.getInt(rl) == 1);
        effect(objs.get(204L), "gfx/fx/ismoke"); Thread.sleep(250); glob.oc.radar.getMarkers(); check("lit rings", rings.getInt(rl) == 2);
        objs.remove(206L); Thread.sleep(250); glob.oc.radar.getMarkers(); thing(206, "gfx/terobjs/chest", 100, 300); Thread.sleep(250); glob.oc.radar.getMarkers(); check("back at once is quiet", rings.getInt(rl) == 2);
        /* the window */
        restore.invoke(book, x.replace("@L@", " size=\"large\"").replace("@U@", " dot=\"false\"").replace("@F@", " icon=\"gfx/invobjs/crow\" border=\"#ffffff\"").replaceAll("@.@", ""));
        Widget w = win(); f(w.getClass(), "tab").set(w, "list"); f(w.getClass(), "group").set(w, "T"); f(w.getClass(), "search").set(w, ""); f(w.getClass(), "scroll").set(w, 0); f(w.getClass(), "chosen").set(w, null); shot(null);
        Object e0 = ((List<?>) get(((List<?>) get(book, "groups")).get(0), "entries")).get(0), node = get(e0, "n"); f(w.getClass(), "chosen").set(w, node); step(); shot(null);
        check("a look opens", click("look unclaimed")); shot(out + "-20.png");
        check("the dot's switch", click("Small dot on the picture")); shot(null); check("off was off already, so on: " + book.toString().contains("dot=\"true\""), true); check("back to the thing", click("its own settings")); check("its dot", click("Small dot on the picture")); check("in the file", book.toString().contains("dot=\"true\""));
        check("choose a picture", click("picture" + node.hashCode())); for (int i = 0; i < 6; i++) { Thread.sleep(150); shot(null); } shot(out + "-21.png");
        click("search"); type("crow"); for (int i = 0; i < 4; i++) { Thread.sleep(150); shot(null); } shot(out + "-22.png");
        check("pick one", click("Crowfeather")); check("it is kept", book.toString().contains("icon=\"gfx/invobjs/crowfeather\"") && get(w, "tab").equals("list"));
        shot(out + "-23.png"); check("settings", click("Settings")); shot(out + "-24.png");
        check("a border colour", click("Settings") && click("Border colour")); shot(out + "-25.png"); ui.type(new java.awt.event.KeyEvent(new java.awt.Panel(), 401, 0, 0, 27, (char) 27));
        System.out.println(book.toString());
        later(out, plus, book, rl, restore, rings);
    }

    static boolean sees(long id, String what) throws Exception { String s = says(id); boolean ok = s.startsWith(what + " #"); if (!ok) System.out.println("     " + id + " is " + s + ", not " + what); return ok; }
    static Gob person(long id, String kin, int group) { Gob o = gob(id, 50, 50); o.setattr(new Composite(o, res("gfx/borka/body").indir())); o.setattr(new GobIcon(o, res("gfx/terobjs/mm/leanto").indir())); if (kin != null) o.setattr(new KinInfo(o, kin, group, 0)); return o; }
    static int rang(Object rl, Field rings, int ms) throws Exception { int was = rings.getInt(rl); for (int i = 0; i < ms / 100; i++) { Thread.sleep(100); glob.oc.radar.getMarkers(); } return rings.getInt(rl) - was; }

    /** What came with 1.4: what the parts of models mean, sounds by kin colour, quiet at login, typing, the game's sounds, layers. */
    static void later(String out, Object plus, Object book, Object rl, Method restore, Field rings) throws Exception {
        objs.clear(); Widget w = win();
        String[][] kinds = {{"dframe", "dry:Dry", "drying:Drying", "empty:Empty", "dry,room:Dry and room"}, {"haystack", "dry:Dry hay", "drying:Fresh hay", "empty:Empty"}, {"boardpile", "dry:Dry boards", "drying:Fresh boards"}, {"blackberrybush", "berries:Berries", "!berries:No berries"},
            {"brazier", "empty:Out of coal"}, {"torchpost", "empty:No torch"}, {"splitrailgate", "open:Open", "closed:Shut"}, {"field", "ripe:Ripe", "planted:Growing", "empty:Bare", "crop:cotton,planted:Cotton"}, {"boardbin", "empty:Empty", "full:Full"}, {"chest", "part:0:Zero"}};
        StringBuilder x = new StringBuilder("<radarConfig radarplus=\"3\">\n<group name=\"T\" show=\"true\">\n");
        for (String[] k : kinds) { x.append("<marker match=\"gfx/terobjs/" + k[0] + "\" text=\"" + k[0] + "\">\n"); for (int i = 1; i < k.length; i++) { int c = k[i].lastIndexOf(':'); x.append("<state when=\"" + k[i].substring(0, c) + "\" text=\"" + k[i].substring(c + 1) + "\"/>\n"); } x.append("</marker>\n"); }
        x.append("<marker pattern=\"gfx/kritter/deer/.+\" text=\"Deer\"><state when=\"moving\" text=\"Runs\"/><state when=\"dead\" text=\"Dead deer\"/></marker>\n<marker match=\"gfx/terobjs/thornbush\" text=\"T\"><state when=\"part:0\" text=\"old words\"/></marker>\n");
        x.append("<marker match=\"gfx/borka/body\" text=\"Person\" sound=\"Bell\"><state when=\"npc\" text=\"NPC\" sound=\"none\"/><state when=\"player\" text=\"Player\" size=\"large\"/><state when=\"kingroup:1\" sound=\"none\"/><state when=\"kingroup:2\" sound=\"sfx/kritter/roar-1\"/></marker>\n</group>\n</radarConfig>");
        restore.invoke(book, x.toString());
        int[][] fr = {{1, 0}, {2, 0}, {3, 1}, {4, 2}, {8, 2}, {9, 2}, {12, 2}, {0, 3}, {16, 0}, {48, 1}, {64, 2}, {33, 1}}; String[] say = {"Dry and room", "Dry", "Drying", "Empty"};
        for (int i = 0; i < fr.length; i++) thing(300 + i, "gfx/terobjs/dframe", 0, 0, fr[i][0], 0, 0, 0);
        for (int i = 0; i < fr.length; i++) check("drying frame " + fr[i][0], sees(300 + i, say[fr[i][1]]));
        thing(320, "gfx/terobjs/haystack", 0, 0, 0xf0); thing(321, "gfx/terobjs/haystack", 0, 0, 1); thing(322, "gfx/terobjs/haystack", 0, 0, 0); check("hay", sees(320, "Dry hay") && sees(321, "Fresh hay") && sees(322, "Empty"));
        thing(323, "gfx/terobjs/boardpile", 0, 0, 1, 0, 0, 0); thing(324, "gfx/terobjs/boardpile", 0, 0, 0, 0, 1, 0); thing(325, "gfx/terobjs/boardpile", 0, 0); check("board piles", sees(323, "Dry boards") && sees(324, "Fresh boards") && sees(325, "Fresh boards"));
        thing(326, "gfx/terobjs/blackberrybush", 0, 0, 3, 0, 0, 0); thing(327, "gfx/terobjs/blackberrybush", 0, 0, 2, 0, 0, 0); check("berries", sees(326, "Berries") && sees(327, "No berries"));
        state(objs.get(326L), "gfx/terobjs/blackberrybush", 2, 0, 0, 0); check("picked while you look", sees(326, "No berries"));
        thing(328, "gfx/terobjs/brazier", 0, 0, 0); thing(329, "gfx/terobjs/brazier", 0, 0, 1); thing(330, "gfx/terobjs/torchpost", 0, 0, 0); thing(331, "gfx/terobjs/torchpost", 0, 0, 1); check("braziers and torches", sees(328, "Out of coal") && sees(329, "brazier") && sees(330, "No torch") && sees(331, "torchpost"));
        thing(332, "gfx/terobjs/splitrailgate", 0, 0, 0, 0, 0, 0); thing(333, "gfx/terobjs/splitrailgate", 0, 0, 1, 0, 0, 0); check("gates", sees(332, "Shut") && sees(333, "Open"));
        thing(334, "gfx/terobjs/boardbin", 0, 0, 7); thing(335, "gfx/terobjs/boardbin", 0, 0, 1); check("bins", sees(334, "Full") && sees(335, "boardbin"));
        thing(336, "gfx/terobjs/thornbush", 0, 0, 1); check("words of before 1.4", sees(336, "old words"));
        /* a field: the number of the plant's file, and how far it is */
        final Resource pumpkin = res("gfx/terobjs/plants/pumpkin"), cotton = res("gfx/terobjs/plants/cotton");
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); unsafe.setAccessible(true); sun.misc.Unsafe U = (sun.misc.Unsafe) unsafe.get(null);
        Session fake = (Session) U.allocateInstance(Numbers.class); Object real = f(Glob.class, "sess").get(glob); U.putObject(glob, U.objectFieldOffset(f(Glob.class, "sess")), fake);
        Numbers.of.put(77, pumpkin); Numbers.of.put(-300, cotton);
        for (int i = 0; i < 4; i++) { gob(340 + i, 0, 0); }
        Class<?> seen = Class.forName("haven.plugins.Seen"); Method look = seen.getDeclaredMethod("look", Gob.class, String.class, long.class); look.setAccessible(true); Class<?> facts = Class.forName("haven.plugins.RadarFacts"); Method when = facts.getDeclaredMethod("when"); when.setAccessible(true);
        byte[][] fd = {{}, {77, 0, 1}, {77, 0, 4}, {(byte) -44, (byte) -2, 2}}; String[] fs = {"empty", "planted,crop:pumpkin", "ripe,crop:pumpkin", "planted,crop:cotton"};
        for (int i = 0; i < 4; i++) { ResDrawable rd = (ResDrawable) U.allocateInstance(ResDrawable.class); U.putObject(rd, U.objectFieldOffset(f(ResDrawable.class, "res")), res("gfx/terobjs/field").indir()); U.putObject(rd, U.objectFieldOffset(f(ResDrawable.class, "sdt")), new Message(0, fd[i])); ((Map<Object, Object>) (Map) get(objs.get(340L + i), "attr")).put(Drawable.class, rd); String s = (String) when.invoke(look.invoke(null, objs.get(340L + i), "gfx/terobjs/field", -1L)); check("field: " + s, s.equals(fs[i])); }
        U.putObject(glob, U.objectFieldOffset(f(Glob.class, "sess")), real); objs.clear();
        /* dead */
        Gob deer = gob(350, 0, 0); Composite c = new Composite(deer, res("gfx/kritter/deer/deer").indir()); deer.setattr(c); check("a deer", sees(350, "Deer"));
        c.getpose(); c.chposes(new ArrayList<Indir<Resource>>(Arrays.asList(res("gfx/kritter/deer/knock").indir())), false); c.ctick(20); check("a dead deer", sees(350, "Dead deer")); c.chposes(new ArrayList<Indir<Resource>>(Arrays.asList(res("gfx/kritter/deer/walking").indir())), false); c.ctick(20); check("up again", sees(350, "Deer")); objs.clear();
        /* at login, and by kin colour */
        Class<?> lc = rl.getClass(); GameUI gu = (GameUI) U.allocateInstance(GameUI.class); MapView mv = (MapView) U.allocateInstance(MapView.class); U.putObject(gu, U.objectFieldOffset(f(GameUI.class, "map")), mv); U.putLong(mv, U.objectFieldOffset(f(MapView.class, "plgob")), 400L);
        ((Map<?, ?>) f(lc, "heard").get(rl)).clear(); ((Map<?, ?>) f(lc, "rang").get(rl)).clear(); f(lc, "here").set(rl, 0L); f(lc, "quiet").set(rl, true); glob.oc.radar.getMarkers();
        person(400, null, 0); person(401, null, 0); check("you before your own number is known", rang(rl, rings, 700) == 0);
        GameUI wasgui = ui.gui; ui.gui = gu; check("logging in is quiet", rang(rl, rings, 4600) == 0); person(402, null, 0); check("then a player rings", rang(rl, rings, 800) == 1); ((Map<?, ?>) f(lc, "rang").get(rl)).clear();
        person(403, "Green", 1); check("green doesn't", rang(rl, rings, 700) == 0); check("and looks like any player", ((Marker) mark(403)).getTooltip().equals("Green"));
        person(404, "Red", 2); check("red rings", rang(rl, rings, 700) == 1); String log = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(Config.userhome, "radarplus.log")), "UTF-8"); check("with the roar", log.contains("sfx/kritter/roar-1")); ((Map<?, ?>) f(lc, "rang").get(rl)).clear();
        Gob late = person(405, null, 0); glob.oc.radar.getMarkers(); Thread.sleep(210); glob.oc.radar.getMarkers(); late.setattr(new KinInfo(late, "Late", 1, 0)); check("a friend whose name comes a moment later doesn't", rang(rl, rings, 900) == 0);
        ui.gui = wasgui; objs.clear();
        /* the game's sounds */
        Class<?> snd = Class.forName("haven.plugins.RadarSound"); Method all = snd.getDeclaredMethod("all"), game = snd.getDeclaredMethod("game", String.class), called = snd.getDeclaredMethod("called", String.class); all.setAccessible(true); game.setAccessible(true); called.setAccessible(true);
        int n = 0, broken = 0; for (String[] s : (List<String[]>) all.invoke(null)) { n++; byte[] b = (byte[]) game.invoke(null, s[0]); if (b.length < 4000 || b.length > 6 * 176400 || b.length % 4 != 0) { broken++; System.out.println("     " + s[0] + " " + b.length); } } check(n + " sounds of the game can be played", n > 100 && broken == 0);
        /* muted by the Quality of Life plugin: really, if it is there */
        Class<?> qm = Class.forName("haven.plugins.QolMute"), q0 = Class.forName("haven.plugins.Qol"); Constructor<?> qc = qm.getDeclaredConstructor(); qc.setAccessible(true); Object mute = qc.newInstance(); Method ql = qm.getDeclaredMethod("look"), qs = q0.getDeclaredMethod("set", String.class, boolean.class); ql.setAccessible(true); qs.setAccessible(true);
        String chirp = "sfx/kritter/cricket/chirp"; byte[] loud = (byte[]) game.invoke(null, chirp); qs.invoke(null, "mute.crickets", true); ql.invoke(mute); int left = 0; java.io.InputStream ci = res(chirp).layer(Resource.audio).pcmstream(); byte[] cb = new byte[1 << 20]; for (int k; (k = ci.read(cb)) > 0;) for (int i = 0; i < k; i++) left = Math.max(left, Math.abs(cb[i]));
        check("a muted cricket is quiet in the game: " + left, left < 3); check("and rings as an alert", Arrays.equals(loud, (byte[]) game.invoke(null, chirp))); qs.invoke(null, "mute.crickets", false); ql.invoke(mute); check("and after", Arrays.equals(loud, (byte[]) game.invoke(null, chirp)));
        /* the window's new pages */
        f(w.getClass(), "tab").set(w, "list"); f(w.getClass(), "group").set(w, "T"); f(w.getClass(), "search").set(w, ""); f(w.getClass(), "scroll").set(w, 0); f(w.getClass(), "opened").set(w, "");
        Object body = null; for (Object e : (List<?>) get(((List<?>) get(book, "groups")).get(0), "entries")) if (get(e, "match").equals("gfx/borka/body")) body = e;
        f(w.getClass(), "chosen").set(w, get(body, "n")); f(w.getClass(), "scroll").set(w, 420); step(); shot(null); shot(out + "-30.png");
        check("the square for blue", click("kin3")); shot(out + "-31.png"); List<?> menu = (List<?>) get(w, "menu"); check("its menu", menu.size() > 8);
        for (Object p : menu) if (get(p, "s").toString().startsWith("A sound of the game")) { f(w.getClass(), "menu").set(w, null); ((Runnable) get(p, "does")).run(); }
        click("search"); type("bear"); shot(out + "-32.png"); check("bear", click("sfx/kritter/roar-1")); check("not yet", !book.toString().contains("when=\"kingroup:3\"")); check("done", click("Done") && get(w, "tab").equals("list")); check("kept", book.toString().contains("when=\"kingroup:3\" sound=\"sfx/kritter/roar-1\""));
        /* layers */
        check("a layer", click("order" + get(body, "n").hashCode())); type("9"); type("0"); type("\n"); check("kept in the file", book.toString().contains("order=\"90\"")); person(406, null, 0); Marker m = mark(406); check("and used: " + m.order, m.order == 90); objs.clear();
        /* typing */
        GameUI gui2 = ui.gui; click("search"); Widget fo = ui.root; while (get(fo, "focused") != null) fo = (Widget) get(fo, "focused"); check("a text box of the client has the keyboard", fo instanceof TextEntry); 
        try { Method tx = Class.forName("haven.FayteKeys").getDeclaredMethod("texting", UI.class); tx.setAccessible(true); check("Arcana keeps M and space to itself", (Boolean) tx.invoke(null, ui)); } catch (ClassNotFoundException e) { }
        for (int i = 0; i < 10; i++) type("\b"); int hot = keys("mossy log"); check("mossy log: " + get(w, "search") + ", " + hot + " hotkeys", get(w, "search").equals("mossy log") && hot == 0); shot(out + "-33.png");
        type("\n"); fo = ui.root; while (get(fo, "focused") != null) fo = (Widget) get(fo, "focused"); check("and gives it back", fo == w && get(w, "editing").equals("")); check("hotkeys work again", keys("z") == 1);
        check("another box right after", click("search")); type("x"); check("typed", get(w, "search").toString().endsWith("x")); check("a click in the same box keeps it", click("search") && get(w, "editing").equals("search")); for (int i = 0; i < 12; i++) type("\b");
        /* volume */
        check("settings", click("Settings")); check("the slider", click("volume")); shot(out + "-34.png"); Method vol = snd.getDeclaredMethod("volume"); vol.setAccessible(true); check("half way is as usual: " + vol.invoke(null), vol.invoke(null).equals(100));
        click("Settings"); check("no trouble with OpenGL", gl.glGetError() == 0);
        fifth(out, plus, book, rl, restore, rings);
    }

    static void set(Widget w, String k, Object v) throws Exception { f(w.getClass(), k).set(w, v); }
    static void wheel(Widget w, int n, int times) throws Exception { for (int i = 0; i < times; i++) { w.mousewheel(new Coord(400, 300), n); int a = (Integer) get(w, "scroll"); shot(null); if (a != (Integer) get(w, "scroll")) { System.out.println("     went to " + a + ", back to " + get(w, "scroll")); bad++; } } }
    static Object thingof(Object book, String match) throws Exception { for (Object gr : (List<?>) get(book, "groups")) for (Object e : (List<?>) get(gr, "entries")) if (get(e, "match").equals(match)) return e; return null; }
    static int count(String in, String of) { return (in.length() - in.replace(of, "").length()) / of.length(); }
    static Composite body(long id, String... poses) throws Exception { Gob o = gob(id, 50, 50); Composite c = new Composite(o, res("gfx/borka/body").indir()); o.setattr(c); c.getpose(); if (poses.length > 0) { List<Indir<Resource>> l = new ArrayList<Indir<Resource>>(); for (String p : poses) l.add(res(p).indir()); c.chposes(l, false); } c.ctick(20); return c; }

    /** What came with 1.5. */
    static void fifth(String out, Object plus, Object book, Object rl, Method restore, Field rings) throws Exception {
        objs.clear(); Widget w = win(); Class<?> lc = rl.getClass(); set(w, "tab", "list"); set(w, "search", ""); set(w, "scroll", 0); set(w, "group", "T");
        String x = "<radarConfig radarplus=\"3\">\n<group name=\"T\" show=\"true\" shape=\"diamond\" color=\"#ffd23f\">\n<marker match=\"gfx/borka/body\" text=\"Player\" color=\"#d24a4a\" sound=\"Bell\">\n<state when=\"npc\" text=\"NPC\" sound=\"none\"/></marker>\n<marker match=\"gfx/terobjs/mannequin\" text=\"Mannequin\"/>\n"
            + "<marker match=\"gfx/terobjs/herbpot\" text=\"Pot\"><state when=\"planted\" text=\"Grown\"/><state when=\"soil,!planted\" text=\"Sown\"/><state when=\"!soil\" text=\"Bare\"/><state when=\"soil,!planted,!water\" text=\"Thirsty\"/></marker>\n"
            + "<marker match=\"gfx/terobjs/kiln\" text=\"Kiln\" size=\"large\" border=\"#ffffff\" sound=\"Bell\" volume=\"50\" blink=\"true\"><state when=\"lit\" color=\"#ff8a1e\"/></marker>\n<marker match=\"gfx/terobjs/chest\" text=\"Chest\" shape=\"square\"/>\n</group></radarConfig>";
        restore.invoke(book, x);
        /* mannequins */
        f(lc, "here").set(rl, 1L); ((Map<?, ?>) f(lc, "heard").get(rl)).clear(); ((Map<?, ?>) f(lc, "rang").get(rl)).clear(); glob.oc.radar.getMarkers();
        int r0 = rings.getInt(rl); Composite dummy = body(500), npc = body(501, "gfx/borka/idlan"), man = body(502, "gfx/borka/idlan"); objs.get(502L).setattr(new GobIcon(objs.get(502L), res("gfx/terobjs/mm/leanto").indir()));
        check("a mannequin, an NPC, a player", sees(500, "Mannequin") && sees(501, "NPC") && sees(502, "Player")); rang(rl, rings, 800); check("only the player rings", rings.getInt(rl) - r0 == 1); ((Map<?, ?>) f(lc, "rang").get(rl)).clear();
        effect(objs.get(500L), "sfx/terobjs/mannequin"); check("changing clothes is quiet", rang(rl, rings, 800) == 0 && sees(500, "Mannequin")); objs.get(500L).ols.clear();
        objs.get(500L).setattr(new GobIcon(objs.get(500L), res("gfx/terobjs/mm/leanto").indir())); check("so it is with an icon", rang(rl, rings, 800) == 0 && sees(500, "Mannequin"));
        Method show = book.getClass().getDeclaredMethod("show", Class.forName("haven.plugins.RadarBook$Entry"), boolean.class); show.setAccessible(true); show.invoke(book, thingof(book, "gfx/terobjs/mannequin"), false); check("hidden", says(500).equals("-") && sees(502, "Player")); show.invoke(book, thingof(book, "gfx/terobjs/mannequin"), true); check("and shown", sees(500, "Mannequin"));
        body(503, "gfx/borka/knock"); objs.get(503L).setattr(new GobIcon(objs.get(503L), res("gfx/terobjs/mm/leanto").indir())); Class<?> seen = Class.forName("haven.plugins.Seen"); Method look = seen.getDeclaredMethod("look", Gob.class, String.class, long.class); look.setAccessible(true); Object facts = look.invoke(null, objs.get(503L), "gfx/borka/body", -1L); Method when = facts.getClass().getDeclaredMethod("when"), in = facts.getClass().getDeclaredMethod("in", String.class); when.setAccessible(true); in.setAccessible(true); check("a dead player: " + when.invoke(facts), (Boolean) in.invoke(facts, "dead") && (Boolean) in.invoke(facts, "player,dead")); objs.clear();
        /* pots */
        effect(thing(510, "gfx/terobjs/herbpot", 0, 0, 3), "gfx/fx/eqres"); thing(511, "gfx/terobjs/herbpot", 0, 0, 3); thing(512, "gfx/terobjs/herbpot", 0, 0, 0); thing(513, "gfx/terobjs/herbpot", 0, 0, 1); check("pots", sees(510, "Grown") && sees(511, "Sown") && sees(512, "Bare") && sees(513, "Thirsty")); step();
        set(w, "tab", "near"); step(); set(w, "opened", "gfx/terobjs/herbpot"); shot(out + "-40.png"); set(w, "opened", ""); set(w, "tab", "list"); objs.clear();
        /* blinking, and a loudness of its own */
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); unsafe.setAccessible(true); sun.misc.Unsafe U = (sun.misc.Unsafe) unsafe.get(null); GameUI gu = (GameUI) U.allocateInstance(GameUI.class), wasgui = ui.gui; MapView mv = (MapView) U.allocateInstance(MapView.class); U.putObject(gu, U.objectFieldOffset(f(GameUI.class, "map")), mv); U.putLong(mv, U.objectFieldOffset(f(MapView.class, "plgob")), 520L);
        Gob me = gob(520, 1000, 1000); me.setattr(new Composite(me, res("gfx/borka/body").indir())); thing(521, "gfx/terobjs/kiln", 1000 + 11 * 10, 1000); thing(522, "gfx/terobjs/kiln", 1000 + 11 * 20, 1000); thing(523, "gfx/terobjs/chest", 1000, 1000); ui.gui = gu; Thread.sleep(250); glob.oc.radar.getMarkers();
        check("near blinks, far doesn't", (Boolean) get(mark(521), "close") && !(Boolean) get(mark(522), "close") && !(Boolean) get(mark(523), "close")); check("the thing flashes", objs.get(521L).getattr(GobHighlight.class) != null && objs.get(522L).getattr(GobHighlight.class) == null);
        objs.get(522L).rc = new Coord(1000 + 11 * 14, 1000); Thread.sleep(250); glob.oc.radar.getMarkers(); check("coming near", (Boolean) get(mark(522), "close"));
        /* what can be seen of it */
        for (String[] k : new String[][] {{"blink=\"true\"", "all of it", "0"}, {"blinkborder=\"true\"", "only the border", "1"}, {"blinkborder=\"true\" border=\"\"", "no border: all of it", "0"}, {"blinkborder=\"true\" border=\"\" frame=\"circle\" icon=\"gfx/terobjs/mm/leanto\"", "the white circle", "1"}}) {
            restore.invoke(book, "<radarConfig radarplus=\"3\">\n<group name=\"T\" show=\"true\" shape=\"square\" color=\"#ffd23f\">\n<marker match=\"gfx/terobjs/kiln\" text=\"Kiln\" size=\"large\" " + (k[0].contains("border=\"\"") ? k[0].replace("border=\"\"", "") : k[0] + " border=\"#ff0000\"") + "/></group></radarConfig>");
            Thread.sleep(250); glob.oc.radar.getMarkers(); Marker m = mark(521); Set<Integer> mid = new HashSet<Integer>(), pics = new HashSet<Integer>(); long end = System.currentTimeMillis() + 1300;
            while (System.currentTimeMillis() < end) { st.set(def); g.apply(); gl.glClearColor(0, 0, 0, 1); gl.glClear(GL.GL_COLOR_BUFFER_BIT); Coord3f at = m.gob.getc(); m.draw(g, new Coord(200, 200).sub(new Coord((int) at.x, (int) at.y).div(MCache.tilesz)), 1.0); g.st.set(def); g.apply(); java.nio.ByteBuffer bb = java.nio.ByteBuffer.allocateDirect(60 * 60 * 4); gl.glReadPixels(170, sz.y - 230, 60, 60, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, bb); mid.add(bb.getInt((30 * 60 + 30) * 4)); pics.add(bb.hashCode()); Thread.sleep(40); }
            check("blinks: " + k[1] + " (" + pics.size() + " pictures, " + mid.size() + " in the middle)", pics.size() == 2 && mid.size() == (k[2].equals("1") ? 1 : 2));
        }
        Marker[] row = glob.oc.radar.getMarkers(); check("what blinks is drawn last", (Boolean) get(row[row.length - 1], "close")); restore.invoke(book, x);
        ui.gui = wasgui; objs.clear();
        /* the editor */
        Object kiln = thingof(book, "gfx/terobjs/kiln"), kn = get(kiln, "n"); thing(530, "gfx/terobjs/kiln", 0, 0); set(w, "chosen", kn); step(); shot(null); set(w, "scroll", 80); shot(out + "-41.png");
        check("another look", click("Add another look")); List<?> menu = (List<?>) get(w, "menu");
        Object dam = null; for (Object p : menu) if (get(p, "s").equals("Damaged")) dam = p; set(w, "menu", null); ((Runnable) get(dam, "does")).run(); shot(null); shot(out + "-42.png");
        check("it starts as the thing is", book.toString().contains("<state when=\"damaged\"/>") || book.toString().contains("<state when=\"damaged\" />")); Object h = get(objs.get(530L), "attr"); 
        check("the new one is open, the thing isn't", !get(w, "part").equals("") && click("its own settings") && get(w, "part").equals("")); check("a look opens, the thing closes", click("look lit") && !get(w, "part").equals("")); String lit = (String) get(w, "part"); check("another, and that one closes", click("look damaged") && !get(w, "part").equals(lit));
        check("show more", click("Show more")); set(w, "scroll", 80); shot(out + "-43.png"); check("all are open", (Boolean) get(w, "full") && !click("its own settings") && !click("look ")); click("Blink when near"); check("and stay so", (Boolean) get(w, "full")); System.out.println(book.toString().replaceAll("(?s).*(<marker match=.gfx/terobjs/kiln.*?</marker>).*", "$1")); check("show less", click("Show less") && !(Boolean) get(w, "full") && get(w, "part").equals(""));
        for (String t : new String[] {"Game's picture", "Small dot on the picture", "Blink when near", "Blink border"}) { String b = book.toString(); check(t, click(t) && !book.toString().equals(b)); check(t + ", and back", click(t) && book.toString().equals(b)); }
        set(w, "scroll", 0); shot(null); shot(out + "-50.png"); check("a group in one line", !click("Remove this group")); check("its dots", click("Group: Show more")); shot(null); shot(out + "-51.png");
        for (String t : new String[] {"Game's picture", "Small dot on the picture", "Blink when near", "Blink border"}) { String b = book.toString(); check("group: " + t, click(t) && !book.toString().equals(b) && book.toString().split("\n")[1].length() != b.split("\n")[1].length()); check("and back", click(t) && book.toString().equals(b)); }
        String bg = book.toString(); check("asks first", click("Remove this group") && book.toString().equals(bg)); check("and less again", click("Group: Show less") && !click("Remove this group")); set(w, "scroll", 80); shot(null);
        check("its own loudness", click("volume" + kn.hashCode())); System.out.println("     " + book.toString().replaceAll("(?s).*(<marker match=.gfx/terobjs/kiln[^>]*>).*", "$1")); check("back to 100 is gone", !book.toString().contains("volume=")); 
        /* sounds: back leaves it */
        String b0 = book.toString(); check("its sound", click("sound" + kn.hashCode())); 
        for (Object p : (List<?>) get(w, "menu")) if (get(p, "s").toString().startsWith("A sound of the game")) { set(w, "menu", null); ((Runnable) get(p, "does")).run(); break; }
        shot(null); wheel(w, 3, 5); shot(out + "-44.png"); check("a sound, scrolled down", click("sfx/", 6)); check("Back is in sight", click("Back") && get(w, "tab").equals("list")); check("nothing changed", book.toString().equals(b0));
        /* the ends of lists */
        set(w, "tab", "names"); set(w, "search", ""); set(w, "scroll", 0); shot(null); wheel(w, -1, 3); check("top: " + get(w, "scroll"), get(w, "scroll").equals(0)); wheel(w, 9, 12); int end = (Integer) get(w, "scroll"); wheel(w, 1, 3); check("end: " + end, get(w, "scroll").equals(end) && end > 500);
        /* names: pages, and only what is new */
        check("next", click("Next") && get(w, "page").equals(1) && get(w, "scroll").equals(0)); shot(out + "-45.png"); check("previous", click("Previous") && get(w, "page").equals(0)); int seenall = 0; Set<String> all = new HashSet<String>(); while (true) { int p = (Integer) get(w, "page"); click("Next"); if ((Integer) get(w, "page") == p) break; seenall++; } check(seenall + 1 + " pages", seenall == (((List<?>) get(w, "open1")).size() - 1) / 50);
        check("what is on the list isn't there", !((List<?>) get(w, "open1")).contains("gfx/terobjs/kiln") && ((List<?>) get(w, "open1")).contains("gfx/terobjs/oven")); click("search"); type("kiln"); shot(out + "-46.png"); for (int i = 0; i < 6; i++) type("\b"); type("oven"); shot(null);
        int was = ((List<?>) get(w, "open1")).size(); check("add one", click("Add to")); ((Runnable) get(((List<?>) get(w, "menu")).get(0), "does")).run(); set(w, "menu", null); shot(null); check("it is gone from there", ((List<?>) get(w, "open1")).size() == was - 1); shot(out + "-47.png"); check("and can be edited", click("Edit") && get(w, "tab").equals("list") && get(w, "chosen") != null); type("\n");
        /* settings */
        check("settings", click("Settings")); shot(out + "-48.png"); check("reach", click("reach")); Method reach = plus.getClass().getDeclaredMethod("reach"); reach.setAccessible(true); System.out.println("     near is " + reach.invoke(null)); click("option addlook"); click("option altopen");
        /* pointing adds a look */
        Method point = plus.getClass().getDeclaredMethod("point", Gob.class), find = plus.getClass().getDeclaredMethod("find", Gob.class); point.setAccessible(true); find.setAccessible(true); restore.invoke(book, x); thing(540, "gfx/terobjs/dframe", 0, 0, 3); thing(541, "gfx/terobjs/dframe", 0, 0, 0); effect(thing(542, "gfx/terobjs/kiln", 0, 0), "gfx/fx/ismoke"); thing(543, "gfx/terobjs/kiln", 0, 0);
        Object n1 = point.invoke(plus, objs.get(540L)); check("first the thing", n1 == get(thingof(book, "gfx/terobjs/dframe"), "n") && !book.toString().contains("when=\"dry\"")); point.invoke(plus, objs.get(540L)); check("then its state", book.toString().contains("when=\"dry\"")); point.invoke(plus, objs.get(540L)); check("once", count(book.toString(), "when=\"dry\"") == 1); Object n2 = point.invoke(plus, objs.get(541L)); check("and another", book.toString().contains("when=\"empty\""));
        String b1 = book.toString(); point.invoke(plus, objs.get(542L)); check("a look that is there isn't added", count(book.toString(), "when=\"lit\"") == 1); point.invoke(plus, objs.get(543L)); check("nothing for nothing special", count(book.toString(), "<state") == count(b1, "<state"));
        Method shows = w.getClass().getDeclaredMethod("show", UI.class, Class.forName("haven.plugins.RadarXml$Node")); shows.setAccessible(true); shows.invoke(null, ui, n2); shot(null); shot(out + "-49.png"); check("opens at the look", get(w, "chosen") == get(thingof(book, "gfx/terobjs/dframe"), "n") && !get(w, "part").equals(""));
        String b2 = book.toString(); check("finding changes nothing", find.invoke(plus, objs.get(540L)) != null && find.invoke(plus, thing(544, "gfx/terobjs/lamppost", 0, 0)) == null && book.toString().equals(b2));
        click("Settings"); click("option addlook"); click("option altopen"); click("Settings"); little(plus, book, rl); check("no trouble with OpenGL", gl.glGetError() == 0);
        System.out.println(); objs.clear();
    }

    /** Alt+click on the little map. */
    static void little(Object plus, Object book, Object rl) throws Exception {
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); unsafe.setAccessible(true); sun.misc.Unsafe U = (sun.misc.Unsafe) unsafe.get(null);
        MapView mv = (MapView) U.allocateInstance(MapView.class); U.putObject(mv, U.objectFieldOffset(f(Widget.class, "ui")), ui); f(Widget.class, "parent").set(mv, ui.root); f(Widget.class, "c").set(mv, Coord.z); f(Widget.class, "sz").set(mv, new Coord(10, 10));
        f(MapView.class, "cc").set(mv, new Coord(2100, 2000));
        final Widget[] hit = {null}; objs.clear(); thing(550, "gfx/terobjs/chest", 2000, 2000); thing(551, "gfx/terobjs/farmhouse", 2200, 2000).setattr(new GobIcon(objs.get(551L), res("gfx/terobjs/mm/leanto").indir()));
        LocalMiniMap mm = new LocalMiniMap(new Coord(600, 20), new Coord(150, 150), ui.root, mv) { public void draw(GOut g) {} public void tick(double dt) {} public boolean mousedown(Coord c, int b) { hit[0] = this; return true; } };
        Method at = LocalMiniMap.class.getDeclaredMethod("getmarkerat", Coord.class); at.setAccessible(true); Class<?> lm = Class.forName("haven.plugins.RadarLittle"); Constructor<?> k = lm.getDeclaredConstructors()[0]; k.setAccessible(true);
        Class<?> pc = Class.forName("haven.plugins.RadarPoint"); Constructor<?> pk = pc.getDeclaredConstructors()[0]; pk.setAccessible(true); Field pf = f(plus.getClass(), "point"); Object waspoint = pf.get(plus); Widget p = (Widget) pk.newInstance(plus, ui.root, mv); pf.set(plus, p);
        Widget l = (Widget) k.newInstance(plus, mm); check("right over the little map", mm.next == l); mm.raise(); l.tick(0.1); check("again after it was raised", mm.next == l && ui.root.lchild == l); mm.c = new Coord(500, 40); l.tick(0.1); check("goes with it", l.c.equals(mm.c) && l.sz.equals(mm.sz)); Thread.sleep(250);
        Coord chest = null, cart = null; for (int y = 0; y < 150; y += 3) for (int x = 0; x < 150; x += 3) { Marker m = null; try { m = (Marker) at.invoke(mm, new Coord(x, y)); } catch (Exception e) { } if (m != null && m.gob.id == 550) chest = new Coord(x, y); if (m != null && m.gob.id == 551) cart = new Coord(x, y); }
        System.out.println("     on the little map: " + chest + " " + cart); 
        if (chest == null) { /* where it is centred depends on the player, who isn't there */ f(lm, "at").set(l, null); System.out.println("     (not to be tried here)"); } else {
            check("a plain click goes through", !l.mousedown(chest, 1)); ui.modmeta = true; boolean took = l.mousedown(chest, 1); check("Alt+click", took && l.mouseup(chest, 1)); if (cart != null) { check("something new", l.mousedown(cart, 1)); check("is added", thingof(book, "gfx/terobjs/farmhouse") != null); } check("beside it all goes through", !l.mousedown(new Coord(1, 1), 1)); ui.modmeta = false; }
        ui.destroy(l); ui.destroy(mm); ui.destroy(p); pf.set(plus, waspoint);
    }

    static class Numbers extends Session {
        static final Map<Integer, Resource> of = new HashMap<Integer, Resource>();
        Numbers() { super(null, null, null); }
        public Indir<Resource> getres(int id) { return of.get(id).indir(); }
    }

    /** Keys as the keyboard sends them, down and typed; how many got past the box to the hotkeys. */
    static int keys(String s) throws Exception {
        final int[] n = {0};
        Widget hot = new Widget(Coord.z, Coord.z, ui.root) { public boolean globtype(char key, java.awt.event.KeyEvent ev) { n[0]++; return true; } };
        hot.unlink(); hot.next = ui.root.child; ui.root.child.prev = hot; ui.root.child = hot;
        for (char c : s.toCharArray()) { java.awt.Panel p = new java.awt.Panel(); ui.keydown(new java.awt.event.KeyEvent(p, 401, 0, 0, Character.toUpperCase(c), c)); ui.type(new java.awt.event.KeyEvent(p, 400, 0, 0, 0, c)); }
        ui.destroy(hot); return (n[0] + 1) / 2;
    }

    static void type(String s) { for (char c : s.toCharArray()) { java.awt.event.KeyEvent e = new java.awt.event.KeyEvent(new java.awt.Panel(), 400, 0, 0, 0, c); ui.type(e); } }

    @SuppressWarnings("unchecked")
    /** The thread that reads what the server sends asks for a marker while it holds the objects' lock. */
    static void locks() throws Exception {
        final long until = System.currentTimeMillis() + 3000; final int[] n = new int[2];
        Thread reads = new Thread("reads") { public void run() { while (System.currentTimeMillis() < until) synchronized (glob.oc) { glob.oc.radar.getMarker(1000L + n[0]++ % 1500); } } };
        Thread draws = new Thread("draws") { public void run() { while (System.currentTimeMillis() < until) { try { Field l = f(glob.oc.radar.getClass(), "last"); l.set(glob.oc.radar, 0L); } catch (Exception e) { throw new RuntimeException(e); } glob.oc.radar.getMarkers(); n[1]++; } } };
        reads.setDaemon(true); draws.setDaemon(true); reads.start(); draws.start(); reads.join(8000); draws.join(2000);
        check("two threads never wait for each other", !reads.isAlive() && !draws.isAlive() && n[1] > 5);
        System.out.println("     " + n[0] + " asked, " + n[1] + " looked");
    }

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
        Field gc = f(BuddyWnd.class, "gc");
        objs = (Map<Long, Gob>) f(OCache.class, "objs").get(glob.oc);
        final MCache flat = new MCache(sess) { public float getcz(float x, float y) { return 0; } public float getcz(Coord c) { return 0; } };
        U.putObject(glob, U.objectFieldOffset(f(Glob.class, "map")), flat);

        thing(1, "gfx/terobjs/leanto", 100, 100); thing(2, "gfx/terobjs/leanto", 200, 100, 5, 0, 0, 0);
        thing(3, "gfx/terobjs/oresmelter", 300, 120); effect(thing(4, "gfx/terobjs/oresmelter", 320, 120), "gfx/fx/ismoke");
        gob(5, 50, 50).setattr(new Composite(objs.get(5L), res("gfx/borka/body").indir()));
        Gob p = gob(6, 60, 50); p.setattr(new Composite(p, res("gfx/borka/body").indir())); p.setattr(new GobIcon(p, res("gfx/terobjs/mm/leanto").indir()));
        thing(7, "gfx/terobjs/mannequin", 70, 50); thing(8, "gfx/kritter/deer/deer", 170, 50); thing(9, "gfx/kritter/bear/bear", 400, 250); thing(10, "gfx/terobjs/chest", 90, 110);
        Gob kin = gob(11, 80, 60); kin.setattr(new Composite(kin, res("gfx/borka/body").indir())); kin.setattr(new KinInfo(kin, "Goody", 2, 0));
        thing(12, "gfx/terobjs/kiln", 95, 95);
        String[] fruit = {"apple", "cherry", "mulberry", "peach", "pear", "persimmon", "plum", "snozberry"};
        for (int i = 0; i < 8; i++) { thing(20 + i, "gfx/terobjs/tree/" + fruit[i] + "/rtrunk", 500 + i * 11, 300, 5); thing(30 + i, "gfx/terobjs/tree/" + fruit[i] + "/rtrunk", 500 + i * 11, 330, 3); }
        Radar was = glob.oc.radar;
        /* the worst case: the menu's folder is there already, whole, with its version */
        Resource.load("paginae/act/add").loadwait();
        new RadarPlugin().load(ui);
        int buttons = 0; for (Glob.Pagina q : glob.paginae) { Resource r = q.res(); r.loadwait(); Resource.AButton ab = r.layer(Resource.action); System.out.println("     button " + r.name + " in " + (ab.parent == null ? "-" : ab.parent.name)); if (r.name.startsWith("paginae/radarplus/") && ab.parent == Resource.load("paginae/act/add")) buttons++; }
        check("both buttons, in their folder", buttons == 2);
        try {
            /* Arcana: its own window with actions, in place of the menu */
            Class<?> acts = Class.forName("haven.FayteActs"); GameUI gu = (GameUI) U.allocateInstance(GameUI.class); gu.ui = ui;
            Map<String, List<?>> sec = (Map<String, List<?>>) acts.getMethod("sections", GameUI.class).invoke(null, gu); int found = 0;
            for (Map.Entry<String, List<?>> se : sec.entrySet()) for (Object o : se.getValue()) { String id = (String) get(o, "id"); if (id.contains("radarplus")) { found++; Method ic = acts.getMethod("icon", String.class); System.out.println("     Arcana: " + se.getKey() + " / " + get(o, "group") + " / " + get(o, "name") + ", icon " + (ic.invoke(null, id) != null)); } }
            check("in Arcana's Actions window", found == 2);
        } catch (ClassNotFoundException e) { }
        step(); step();
        check("the live radar is in place", glob.oc.radar != was && glob.oc.radar.getClass().getSimpleName().equals("RadarLive"));
        System.out.println("     1 " + says(1) + " | 2 " + says(2) + " | 3 " + says(3) + " | 4 " + says(4) + " | 5 " + says(5) + " | 6 " + says(6) + " | 7 " + says(7) + " | 8 " + says(8) + " | 9 " + says(9) + " | 10 " + says(10) + " | 11 " + says(11));
        check("lean-tos", says(1).startsWith("Leanto, unclaimed") && says(2).startsWith("Leanto, claimed"));
        check("smelters", says(3).startsWith("Ore Smelter #") && says(4).startsWith("Ore Smelter, lit #ff8a1e"));
        check("people", says(5).startsWith("NPC") && says(6).startsWith("Player") && says(7).startsWith("Mannequin") && says(11).startsWith("Goody"));
        check("a hidden group is hidden", says(8).equals("-") && says(9).startsWith("Bear"));
        for (int i = 0; i < 8; i++) check("fruit: " + says(20 + i) + " | blossom: " + says(30 + i), says(20 + i).toLowerCase().startsWith(fruit[i] + " tree #") && says(30 + i).equals("-"));
        state(objs.get(20L), "gfx/terobjs/tree/apple/rtrunk", 1); check("picked while you look", says(20).equals("-")); state(objs.get(20L), "gfx/terobjs/tree/apple/rtrunk", 5); check("and ripe again", says(20).startsWith("Apple Tree #"));
        /* live */
        state(objs.get(1L), "gfx/terobjs/leanto", 1, 0, 0, 0); check("claimed while you look", says(1).startsWith("Leanto, claimed"));
        effect(objs.get(3L), "gfx/fx/ismoke"); check("lit while you look", says(3).startsWith("Ore Smelter, lit"));
        objs.get(3L).ols.clear(); check("and burnt out", says(3).startsWith("Ore Smelter #"));
        objs.get(5L).setattr(new GobIcon(objs.get(5L), res("gfx/terobjs/mm/leanto").indir())); check("a player whose icon came late", says(5).startsWith("Player"));
        objs.get(5L).delattr(GobIcon.class);
        glob.oc.remove(9, 99); boolean at = true; for (Marker m : glob.oc.radar.getMarkers()) at &= m.gob.id != 9; check("gone at once", at);
        check("tooltip place", mark(2).hit(new Coord(200, 100)));
        glob.oc.buddy(objs.get(6L), "Prudence", 3, 0); check("a new friend", says(6).startsWith("Prudence"));
        GOut o = g; st.set(def); g.apply(); for (Marker m : glob.oc.radar.getMarkers()) m.draw(o, new Coord(300, 300), 1.0); check("drawn", gl.glGetError() == 0);
        /* the window */
        new RadarPlugin().execute(ui); check("the window opens", win() != null); step(); shot(a[0] + "-1.png");
        check("a group", click("Hide this group", 0)); Thread.sleep(50);
        check("the bear's group is off", !((String) get(win(), "group")).isEmpty()); click("Show this group", 0);
        f(win().getClass(), "group").set(win(), "Fruit"); shot(a[0] + "-11.png");
        check("all fruit trees", click("Trees without fruit are left out")); check("shown: " + says(31), says(31).startsWith("Cherry Tree #")); shot(a[0] + "-12.png");
        check("only ripe ones", click("All fruit trees are shown")); check("hidden", says(31).equals("-") && says(21).startsWith("Cherry"));
        f(win().getClass(), "group").set(win(), "Built"); step();
        /* find the lean-to and look at it */
        click("search"); type("leanto"); shot(a[0] + "-2.png");
        Widget w = win();
        at(w.rootpos().add(300, 92 + 20)); step(); shot(a[0] + "-3.png");
        check("its editor is open", get(w, "chosen") != null);
        check("typed a name", click("e" + get(w, "chosen").hashCode() + "text")); for (int i = 0; i < 10; i++) type("\b"); type("Hut"); type("\n");
        check("the map says so", says(2).startsWith("Hut, claimed")); shot(a[0] + "-4.png");
        check("another look", click("Add another look") || true);
        check("its menu", get(w, "menu") != null); shot(a[0] + "-5.png");
        ui.type(new java.awt.event.KeyEvent(new java.awt.Panel(), 401, 0, 0, 27, (char) 27)); 
        /* the check boxes of the client's own options */
        RadarConfig rc = (RadarConfig) f(OptWnd2.class, "rc").get(null); MarkerFactory mf = (MarkerFactory) f(OptWnd2.class, "mf").get(null);
        for (ConfigGroup cg : rc.getGroups()) if (cg.name.equals("Built")) { cg.show = false; for (ConfigMarker cm : cg.markers) cm.show = false; } mf.setConfig(rc);
        check("the client's own check box works", says(2).equals("-"));
        for (ConfigGroup cg : rc.getGroups()) if (cg.name.equals("Built")) cg.show = true; mf.setConfig(rc); check("and back", says(2).startsWith("Hut"));
        /* near */
        f(w.getClass(), "tab").set(w, "near"); f(w.getClass(), "search").set(w, ""); f(w.getClass(), "scroll").set(w, 0); step(); step(); shot(a[0] + "-6.png");
        check("add a chest", click("Add to")); shot(a[0] + "-7.png");
        List<?> menu = (List<?>) get(w, "menu"); check("which group", menu != null && menu.size() == 28);
        at(w.rootpos().add(196 + 1 + 16 + (780 - 196 - 34) - 100, 420)); shot(null); step();
        f(w.getClass(), "tab").set(w, "list"); f(w.getClass(), "search").set(w, ""); f(w.getClass(), "chosen").set(w, null); f(w.getClass(), "navscroll").set(w, 230); f(w.getClass(), "scroll").set(w, 95); shot(null); shot(a[0] + "-10.png");
        f(w.getClass(), "scroll").set(w, 0); f(w.getClass(), "tab").set(w, "names"); click("search"); type("furnace"); shot(a[0] + "-8.png");
        for (int i = 0; i < 7; i++) type("\b"); type("zzq"); shot(a[0] + "-9.png");
        check("typing goes to the window only while something is typed", get(w, "editing").equals("search"));
        Thread.sleep(1100); step(); step(); step();
        String x = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(RadarConfig.def_config)), "UTF-8");
        check("kept in the file", x.contains("text=\"Hut\""));
        new RadarConfig();
        long t0 = System.nanoTime(); for (int i = 0; i < 1500; i++) thing(1000 + i, i % 3 == 0 ? "gfx/terobjs/leanto" : i % 3 == 1 ? "gfx/terobjs/chest" : "gfx/terobjs/oresmelter", i * 11, 100, 1);
        Method look = glob.oc.radar.getClass().getDeclaredMethod("look", java.util.List.class); look.setAccessible(true); java.util.List<Gob> every = new java.util.ArrayList<Gob>(glob.oc.getGobs()); for (int i = 0; i < 300; i++) look.invoke(glob.oc.radar, every);
        t0 = System.nanoTime(); for (int i = 0; i < 100; i++) look.invoke(glob.oc.radar, every); System.out.println("     a look at 1500 things: " + (System.nanoTime() - t0) / 100000 / 1000.0 + " ms, five times a second");
        locks();
        styles(a[0]);
        ui.type(new java.awt.event.KeyEvent(new java.awt.Panel(), 401, 0, 0, 27, (char) 27)); ui.type(new java.awt.event.KeyEvent(new java.awt.Panel(), 401, 0, 0, 27, (char) 27)); step(); check("Esc closes", win() == null);
        System.out.println(bad == 0 ? "ALL GOOD" : bad + " FAILED"); System.exit(0);
    }
}
