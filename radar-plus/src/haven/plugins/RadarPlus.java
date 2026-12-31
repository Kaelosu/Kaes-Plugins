package haven.plugins;

import haven.*;
import haven.minimap.Radar;
import haven.minimap.RadarConfig;

import java.awt.Color;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.lang.reflect.Field;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Puts the live radar in the client's place, keeps radar.xml, and writes down what states there are. */
final class RadarPlus extends Widget {
    static final String VERSION = "1.5.1";
    private static final long MOST = 4000000;

    RadarBook book;
    private RadarLive live;
    private final Field radar;
    private double acc = 1, wait = -1;
    private int turns;
    private final Set<String> said = new HashSet<String>(), noted = new HashSet<String>();

    static void start(UI ui) throws Exception {
        for (Widget w = ui.root.child, n; w != null; w = n) {
            n = w.next;
            if (w.getClass().getName().equals(RadarPlus.class.getName()))
                ui.destroy(w);
        }
        new RadarPlus(ui.root);
    }

    static RadarPlus of(UI ui) {
        for (Widget w = ui == null ? null : ui.root.child; w != null; w = w.next)
            if (w instanceof RadarPlus)
                return (RadarPlus) w;
        return null;
    }

    private RadarPlus(Widget parent) throws Exception {
        super(Coord.z, Coord.z, parent);
        radar = OCache.class.getDeclaredField("radar");
        radar.setAccessible(true);
        /* the client writes the file if there is none */
        new RadarConfig();
        book = new RadarBook(new File(RadarConfig.def_config));
        log("START\tRadar Plus " + VERSION + ", " + book.groups.size() + " groups");
        boolean first = !book.toString().contains("radarplus=\"");
        if (book.begin(npc()))
            book.save();
        if (first) {
            log("LIST\tstates added for people, lean-tos and fires; the file as it was is radar.xml.before-radarplus");
        }
    }

    /** The colour the client gives NPCs, if this one does. */
    private static Color npc() {
        try {
            Field f = Radar.class.getField("npcColour");
            Color c = (Color) f.get(null);
            if (c != null && (c.getRGB() & 0xffffff) != 0)
                return c;
        } catch (Exception e) {
        }
        return new Color(0xffb14a);
    }

    long me() {
        try {
            return ui.gui.map.plgob;
        } catch (NullPointerException e) {
            return -1;
        }
    }

    Glob glob() { return ui == null || ui.sess == null ? null : ui.sess.glob; }

    public void tick(double dt) {
        super.tick(dt);
        if (wait >= 0 && (wait -= dt) < 0)
            keep();
        acc += dt;
        if (acc < 0.5)
            return;
        acc = 0;
        Glob g = glob();
        if (g == null || g.oc == null)
            return;
        try {
            if (g.oc.radar != live) {
                live = new RadarLive(this, g);
                radar.set(g.oc, live);
                if (g.oc.radar != live)
                    throw new IllegalStateException("the client kept its own");
                log("RADAR\tin place");
            }
            if (ui.gui != null && ui.gui.map != null) {
                if (point == null || !point.fits(ui.gui, ui.gui.map)) {
                    if (point != null)
                        ui.destroy(point);
                    point = new RadarPoint(this, ui.gui, ui.gui.map);
                }
                point.settle();
                if (ui.gui.mmap != null && (little == null || !little.fits(ui.gui.mmap))) {
                    if (little != null && little.parent != null)
                        ui.destroy(little);
                    little = new RadarLittle(this, ui.gui.mmap);
                }
            }
            /* sounds are for when the map isn't on the screen too */
            live.getMarkers();
            if (++turns % 4 == 0 && book.fresh()) {
                log("LIST\tchanged outside, read again");
                live.tell();
            }
            if (turns % 6 == 0)
                note(g);
        } catch (Exception e) {
            once("ERROR\t" + e);
        }
    }

    /** Written a moment after the last change, not for every letter. */
    void changed(boolean tell) {
        wait = 1;
        this.tell |= tell;
    }

    private boolean tell;

    private void keep() {
        try {
            book.save();
        } catch (IOException e) {
            log("ERROR\tradar.xml wasn't saved: " + e);
        }
        if (tell && live != null)
            live.tell();
        tell = false;
    }

    void reread() {
        try {
            if (book.dirty)
                book.save();
            else if (book.fresh() && live != null)
                live.tell();
        } catch (IOException e) {
            once("ERROR\tradar.xml: " + e.getMessage());
        }
    }

    public void destroy() {
        if (book != null && book.dirty)
            keep();
        if (point != null && point.parent != null)
            ui.destroy(point);
        if (little != null && little.parent != null)
            ui.destroy(little);
        super.destroy();
    }

    /* ---- pointing at things ---- */

    RadarPoint point;
    private RadarLittle little;
    static final String FINDS = "My finds";

    /** True if the next click is for the radar. */
    boolean pick(boolean back) {
        if (point == null)
            return false;
        point.pick(back);
        return true;
    }

    boolean shown(Gob g) {
        haven.minimap.Marker m = live == null ? null : live.getMarker(g.id);
        return m != null && m.template.visible;
    }

    String into() { return setting("into", FINDS); }

    /** Puts a thing on the radar, or shows it again if it was hidden. */
    RadarXml.Node point(Gob g) {
        String res = g == null || g.id < 0 ? null : Seen.name(g);
        if (res == null) {
            RadarNote.say(this, g == null ? "Nothing there but ground." : "That is only for looks; the radar can't see it.", null, null);
            return null;
        }
        RadarBook.Entry e = book.own(res);
        String was = book.toString();
        if (e == null) {
            RadarBook.Group r = book.group(into());
            if (r == null) {
                book.addgroup(into());
                r = book.group(into());
            }
            String name = RadarWindow.pretty(res);
            RadarXml.Node n = book.add(r, RadarWindow.whole(res), name);
            if (!book.of(n).show())
                book.show(book.of(n), true);
            changed(true);
            log("ADDED\t" + res + " to " + into());
            RadarNote.say(this, name + " is on the radar now, in " + into() + ".", n, was);
            return n;
        }
        RadarFacts x = Seen.look(g, res, me());
        String now = x.lasting();
        if (setting("addlook", "off").equals("on") && !now.equals("bare") && !x.me) {
            boolean known = false;
            for (RadarBook.State s : e.states)
                known |= s.when().equals(now);
            if (!known) {
                RadarXml.Node n = book.add(e, now, null, null);
                if (!book.of(n).show())
                    book.show(book.of(n), true);
                changed(true);
                log("LOOK\t" + res + " when " + now);
                RadarNote.say(this, e.title() + " has a look of its own now when it is " + RadarFacts.say(now, res) + ".", n, was);
                return n;
            }
        }
        if (shown(g)) {
            RadarNote.say(this, e.title() + " is already on the radar, in " + e.g.name() + ".", e.n, null);
            return e.n;
        }
        if (!e.show())
            book.show(e, true);
        e = book.of(e.n);
        for (RadarBook.State s : e.states)
            if (x.in(s.when())) {
                if (!s.show())
                    book.set(s.n, "show", null);
                break;
            }
        changed(true);
        log("SHOWN\t" + res + " in " + e.g.name());
        RadarNote.say(this, e.title() + " was on your list but hidden. It shows now.", e.n, was);
        return e.n;
    }

    /** Only finds it on the list, and changes nothing. */
    RadarXml.Node find(Gob g) {
        String res = g == null || g.id < 0 ? null : Seen.name(g);
        RadarBook.Entry e = res == null ? null : book.own(res);
        if (res != null && e == null)
            RadarNote.say(this, RadarWindow.pretty(res) + " isn't on your list.", null, null);
        return e == null ? null : e.n;
    }

    /** What Alt+click does: put it on the list, open its settings, or both. */
    static boolean adds() { return !setting("alt", "on").equals("off"); }
    static boolean opens() { return setting("altopen", "off").equals("on"); }

    /** How many tiles away is near. */
    static int reach() { return Math.max(3, Math.min(60, RadarBook.number(setting("reach", null), 15))); }

    void back(String s) {
        book.restore(s);
        changed(true);
    }

    /* ---- what is around ---- */

    static final class Near {
        String res;
        int n;
        double far = 1e9;
        /** The states they are in, and how many are. */
        final java.util.Map<String, Integer> states = new java.util.TreeMap<String, Integer>();
    }

    List<Near> near() {
        java.util.Map<String, Near> m = new java.util.HashMap<String, Near>();
        Glob g = glob();
        if (g == null)
            return new ArrayList<Near>();
        List<Gob> all;
        synchronized (g.oc) {
            all = new ArrayList<Gob>(g.oc.getGobs());
        }
        long me = me();
        Gob p = me < 0 ? null : g.oc.getgob(me);
        for (Gob o : all) {
            String res = Seen.name(o);
            if (res == null || o.id == me)
                continue;
            Near x = m.get(res);
            if (x == null) {
                m.put(res, x = new Near());
                x.res = res;
            }
            x.n++;
            if (p != null)
                x.far = Math.min(x.far, Math.hypot(o.rc.x - p.rc.x, o.rc.y - p.rc.y) / 11);
            String s = Seen.look(o, res, me).when();
            Integer c = x.states.get(s);
            x.states.put(s, c == null ? 1 : c + 1);
        }
        List<Near> l = new ArrayList<Near>(m.values());
        java.util.Collections.sort(l, new java.util.Comparator<Near>() {
            public int compare(Near a, Near b) { return a.far != b.far ? Double.compare(a.far, b.far) : a.res.compareTo(b.res); }
        });
        return l;
    }

    /** Each kind of state of each kind of thing once: what tells a mannequin from an NPC is found so. No names of people. */
    private void note(Glob g) {
        if (noted.size() > 4000)
            return;
        List<Gob> all;
        synchronized (g.oc) {
            all = new ArrayList<Gob>(g.oc.getGobs());
        }
        long me = me();
        for (Gob o : all) {
            String res = Seen.name(o), pic = RadarPics.of(o);
            if (res != null && pic != null && noted.add(res.startsWith("gfx/borka/") ? pic : RadarWindow.whole(res) + "\t" + pic)) {
                RadarPics.saw(pic);
                log("PICTURE\t" + RadarWindow.whole(res) + "\t" + pic);
            }
            if (res == null || res.startsWith("gfx/terobjs/items/") || res.startsWith("gfx/terobjs/herbs/"))
                continue;
            RadarFacts x = Seen.look(o, res, me);
            for (String e : x.effects)
                if (e.startsWith("sfx/"))
                    RadarSound.saw(e);
            if (!x.person && x.parts.isEmpty() && x.effects.isEmpty() && !x.hinged && x.crop == null && !x.in("dead"))
                continue;
            String s = res + "\tparts " + x.parts + "\teffects " + x.effects + (x.person ? "\t" + (x.me ? "me" : x.kin ? "kin" : "not kin") + (x.icon ? ", icon" : ", no icon") + (x.moving ? ", moving" : "")
                + "\tdoes " + x.poses + "\twears " + x.wears.size() + " " + x.wears : "") + "\t= " + x.when();
            if (noted.add(s))
                log("SEEN\t" + s);
        }
    }

    /* ---- where the window was ---- */

    private static java.util.Properties settings;

    private static java.util.Properties settings() {
        if (settings == null) {
            settings = new java.util.Properties();
            try (java.io.InputStream in = new java.io.FileInputStream(new File(Config.userhome, "radarplus.properties"))) {
                settings.load(in);
            } catch (IOException e) {
            }
        }
        return settings;
    }

    static String setting(String k, String or) { return settings().getProperty(k, or); }

    static void set(String k, String v) {
        settings().setProperty(k, v);
        try (FileOutputStream o = new FileOutputStream(new File(Config.userhome, "radarplus.properties"))) {
            settings().store(o, "Radar Plus");
        } catch (IOException e) {
        }
    }

    /* ---- the log ---- */

    void once(String s) {
        if (said.add(s))
            log(s);
    }

    void log(String s) { log0(s); }

    static synchronized void log0(String s) {
        File f = new File(Config.userhome, "radarplus.log");
        if (f.length() > MOST) {
            File o = new File(Config.userhome, "radarplus-1.log");
            o.delete();
            f.renameTo(o);
        }
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f, true), "UTF-8")) {
            w.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + "\t" + s + "\r\n");
        } catch (IOException e) {
        }
    }
}
