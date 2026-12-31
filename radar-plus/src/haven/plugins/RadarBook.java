package haven.plugins;

import java.awt.Color;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** radar.xml: groups of things to show, and, as this plugin adds, how they look in one state or another. */
final class RadarBook {
    static final String[] SHAPES = {"circle", "square", "diamond", "up", "down", "pentagon"};

    /**
     * What else a look has: size, border, frame, icon (a picture of the game), dot, sound. A state's own counts first,
     * then the thing's, then its group's. The client takes no notice of these.
     */
    static String of(State s, Entry e, String k) {
        String v = s == null ? null : s.n.get(k);
        return v != null ? v : e.n.get(k) != null ? e.n.get(k) : e.g.n.get(k);
    }

    static final class State {
        final RadarXml.Node n;
        final Entry of;
        final int weight;

        State(RadarXml.Node n, Entry of) {
            this.n = n;
            this.of = of;
            weight = RadarFacts.weight(when());
        }

        /** Says nothing of how it looks, only how it sounds. */
        boolean mute() {
            for (String k : n.attrs.keySet())
                if (!k.equals("when") && !k.equals("sound"))
                    return false;
            return n.get("sound") != null;
        }

        String when() { return or(n.get("when"), ""); }
        String text() { return or(n.get("text"), or(of.text(), "")); }
        Color color() { return or(RadarBook.color(n.get("color")), of.color()); }
        String shape() { return or(n.get("shape"), of.shape()); }
        boolean show() { return n.get("show") == null ? of.show() : n.get("show").equals("true"); }
        boolean icon() { return n.get("showicon") == null ? of.icon() : n.get("showicon").equals("true"); }
    }

    static final class Entry {
        final RadarXml.Node n;
        final Group g;
        final String match;
        final boolean pattern;
        private Pattern rx;
        final List<State> states = new ArrayList<State>();

        Entry(RadarXml.Node n, Group g) {
            this.n = n;
            this.g = g;
            pattern = n.get("match") == null;
            match = or(pattern ? n.get("pattern") : n.get("match"), "");
            if (pattern)
                try {
                    rx = Pattern.compile(match);
                } catch (PatternSyntaxException e) {
                    rx = null;
                }
            for (RadarXml.Node k : n.kids)
                if (k.name.equals("state"))
                    states.add(new State(k, this));
        }

        boolean fits(String res) { return pattern ? rx != null && !match.isEmpty() && rx.matcher(res).matches() : match.equals(res); }

        /** For everything there is ("gfx/.+"), not for a thing. */
        boolean broad() { return pattern && (fits("gfx/~/~") || fits("gfx/terobjs/~") || fits("gfx/kritter/~/~")); }

        String text() { return n.get("text") == null || n.get("text").isEmpty() ? null : n.get("text"); }
        String title() { return or(text(), RadarFacts.last(match)); }
        /* the group's word counts where there is none of its own, as in the client */
        boolean show() { return n.get("show") == null ? g.show() : n.get("show").equals("true"); }
        Color color() { return or(RadarBook.color(n.get("color")), or(RadarBook.color(g.n.get("color")), Color.WHITE)); }
        String shape() { return or(n.get("shape"), g.shape()); }
        boolean icon() { return n.get("showicon") == null ? g.icon() : n.get("showicon").equals("true"); }
        int order() { return number(n.get("order"), g.order()); }
    }

    static final class Group {
        final RadarXml.Node n;
        final List<Entry> entries = new ArrayList<Entry>();

        Group(RadarXml.Node n) { this.n = n; }

        String name() { return or(n.get("name"), "?"); }
        boolean show() { return !"false".equals(n.get("show")); }
        Color color() { return or(RadarBook.color(n.get("color")), Color.WHITE); }
        String shape() { return or(n.get("shape"), "circle"); }
        boolean icon() { return n.get("showicon") == null || n.get("showicon").equals("true"); }
        int order() { return number(n.get("order"), 0); }
    }

    static <T> T or(T a, T b) { return a == null ? b : a; }

    static int number(String s, int or) {
        try {
            return s == null ? or : Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return or;
        }
    }

    static boolean same(Object a, Object b) { return a == null ? b == null : a.equals(b); }

    private static final Map<String, Color> colors = new ConcurrentHashMap<String, Color>();

    static Color color(String s) {
        if (s == null || s.isEmpty())
            return null;
        Color c = colors.get(s);
        if (c == null)
            try {
                c = Color.decode(s.matches("[0-9a-fA-F]{6}") ? "#" + s : s);
                if (colors.size() > 2000)
                    colors.clear();
                colors.put(s, c);
            } catch (NumberFormatException e) {
            }
        return c;
    }

    static String hex(Color c) { return String.format("#%06x", c.getRGB() & 0xffffff); }

    /* ---- the file ---- */

    final File file;
    private RadarXml xml;
    List<Group> groups = new ArrayList<Group>();
    /** Goes up with every change: what was worked out from the list before is old. */
    int turn;
    boolean dirty;
    private long stamp, size;

    RadarBook(File f) throws IOException {
        file = f;
        load();
    }

    private static String read(File f) throws IOException {
        byte[] b = new byte[(int) f.length()];
        try (InputStream in = new FileInputStream(f)) {
            for (int n = 0, k; n < b.length; n += k)
                if ((k = in.read(b, n, b.length - n)) < 0)
                    throw new IOException("short file");
        }
        return new String(b, "UTF-8");
    }

    private void load() throws IOException {
        long s = file.lastModified(), z = file.length();
        try {
            xml = new RadarXml(read(file));
        } catch (IllegalArgumentException e) {
            throw new IOException("radar.xml: " + e.getMessage());
        }
        stamp = s;
        size = z;
        dirty = false;
        sort();
    }

    /** Changed by somebody else (by hand, or the other game window): what is there now counts. */
    boolean fresh() throws IOException {
        if (dirty || file.lastModified() == stamp && file.length() == size)
            return false;
        load();
        return true;
    }

    private void sort() {
        List<Group> l = new ArrayList<Group>();
        for (RadarXml.Node n : xml.root.kids)
            if (n.name.equals("group")) {
                Group g = new Group(n);
                for (RadarXml.Node k : n.kids)
                    if (k.name.equals("marker"))
                        g.entries.add(new Entry(k, g));
                l.add(g);
            }
        groups = l;
        turn++;
    }

    void save() throws IOException {
        if (!dirty)
            return;
        File old = new File(file.getPath() + ".before-radarplus");
        if (!old.exists())
            copy(read(file), old);
        File tmp = new File(file.getPath() + ".new");
        copy(xml.toString(), tmp);
        java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        stamp = file.lastModified();
        size = file.length();
        dirty = false;
    }

    private static void copy(String s, File to) throws IOException {
        try (OutputStream o = new FileOutputStream(to)) {
            o.write(s.getBytes("UTF-8"));
        }
    }

    public String toString() { return xml.toString(); }

    private void changed() {
        dirty = true;
        sort();
    }

    /** The list as it was at some time. */
    void restore(String s) {
        xml = new RadarXml(s);
        changed();
    }

    /* ---- changes; what is held of the list before one is old after it ---- */

    void set(RadarXml.Node n, String k, String v) {
        xml.set(n, k, v);
        changed();
    }

    /** With the group, all in it that went their own way: what the client's own check box does. */
    void show(Group g, boolean v) {
        for (Entry e : g.entries)
            if (e.n.get("show") != null)
                xml.set(e.n, "show", null);
        xml.set(g.n, "show", v ? "true" : "false");
        changed();
    }

    void show(Entry e, boolean v) { set(e.n, "show", v == e.g.show() ? null : v ? "true" : "false"); }

    RadarXml.Node add(Group g, String res, String text) {
        RadarXml.Node n = xml.add(g.n, "marker", res.endsWith(".+") ? "pattern" : "match", res, "text", text);
        changed();
        return n;
    }

    RadarXml.Node add(Entry e, String when, String text, Color c) {
        RadarXml.Node n = xml.add(e.n, "state", "when", when, "text", text, "color", c == null ? null : hex(c));
        changed();
        return n;
    }

    RadarXml.Node addgroup(String name) {
        RadarXml.Node n = xml.add(xml.root, "group", "name", name, "show", "true", "showicon", "true", "shape", "circle", "tooltip", "true", "color", "#2dd4bf");
        changed();
        return n;
    }

    /** The sound for those in one colour of the kin list; null: as for everybody. */
    void kinsound(Entry e, int group, String sound) {
        State s = kin(e, group);
        if (s != null && sound == null && s.mute())
            xml.remove(s.n);
        else if (s != null)
            xml.set(s.n, "sound", sound);
        else if (sound != null)
            xml.add(e.n, "state", "when", "kingroup:" + group, "sound", sound);
        changed();
    }

    static State kin(Entry e, int group) {
        for (State s : e.states)
            if (s.when().equals("kingroup:" + group))
                return s;
        return null;
    }

    void remove(RadarXml.Node n) {
        xml.remove(n);
        changed();
    }

    RadarXml.Node move(Entry e, Group to) {
        List<String> a = new ArrayList<String>();
        for (java.util.Map.Entry<String, String> x : e.n.attrs.entrySet()) {
            a.add(x.getKey());
            a.add(x.getValue());
        }
        RadarXml.Node n = xml.add(to.n, "marker", a.toArray(new String[0]));
        for (State s : e.states) {
            List<String> b = new ArrayList<String>();
            for (java.util.Map.Entry<String, String> x : s.n.attrs.entrySet()) {
                b.add(x.getKey());
                b.add(x.getValue());
            }
            xml.add(n, "state", b.toArray(new String[0]));
        }
        xml.remove(e.n);
        changed();
        return n;
    }

    /** As the client looks: whole names first (the last of them), then patterns (the first). */
    Entry find(String res) {
        Entry r = null;
        for (Group g : groups)
            for (Entry e : g.entries)
                if (!e.pattern && e.match.equals(res))
                    r = e;
        if (r != null)
            return r;
        for (Group g : groups)
            for (Entry e : g.entries)
                if (e.pattern && e.fits(res))
                    return e;
        return null;
    }

    /** The same, but for what is for everything. */
    Entry own(String res) {
        Entry e = find(res);
        return e == null || e.broad() ? null : e;
    }

    /** The thing of a node of its own or of one of its looks. */
    Entry of(RadarXml.Node n) {
        for (Group g : groups)
            for (Entry e : g.entries)
                if (e.n == n || n != null && e.n.kids.contains(n))
                    return e;
        return null;
    }

    Group group(String name) {
        for (Group g : groups)
            if (g.name().equals(name))
                return g;
        return null;
    }

    /* ---- fruit trees ---- */

    static List<Entry> orchard(Group g) {
        List<Entry> l = new ArrayList<Entry>();
        for (Entry e : g.entries)
            if (RadarFacts.orchard(e.match))
                l.add(e);
        return l;
    }

    private static State fruitless(Entry e) {
        for (State s : e.states)
            if (s.when().equals("!fruit"))
                return s;
        return null;
    }

    /** Whether trees of the group are shown only while they have fruit. */
    static boolean ripe(Group g) {
        for (Entry e : orchard(g)) {
            State s = fruitless(e);
            if (s == null || !"false".equals(s.n.get("show")))
                return false;
        }
        return true;
    }

    void ripe(Group g, boolean v) {
        for (Entry e : orchard(g)) {
            State s = fruitless(e);
            if (v)
                xml.set(s != null ? s.n : xml.add(e.n, "state", "when", "!fruit", "text", e.title() + ", without fruit"), "show", "false");
            else if (s != null)
                xml.remove(s.n);
        }
        changed();
    }

    /**
     * A list that goes around has them as match="gfx/terobjs/trees/apple/.+", which is a pattern where a whole
     * name goes, and the game calls them gfx/terobjs/tree/apple/rtrunk: they never were on the map.
     */
    private void orchards() {
        for (Group g : groups)
            for (Entry e : orchard(g))
                if (!e.pattern && e.match.startsWith("gfx/terobjs/trees/") && e.match.endsWith("/.+")) {
                    xml.set(e.n, "pattern", "gfx/terobjs/trees?/" + e.match.substring(18, e.match.length() - 3) + "/(?!.*(stump|log|falling)).+");
                    xml.set(e.n, "match", null);
                }
        changed();
        for (Group g : new ArrayList<Group>(groups))
            if (!orchard(g).isEmpty())
                ripe(group(g.name()), true);
    }

    /** For a list that has no fruit trees. */
    private void plant() {
        for (Group g : groups)
            if (!orchard(g).isEmpty())
                return;
        String[][] trees = {{"apple", "#a40000"}, {"cherry", "#8b0000"}, {"mulberry", "#4682b4"}, {"peach", "#ff8c69"}, {"pear", "#adff2f"}, {"persimmon", "#ff8c00"}, {"plum", "#663399"}, {"snozberry", "#800080"}};
        String name = group("Fruit") == null ? "Fruit" : "Fruit trees";
        if (group(name) == null)
            addgroup(name);
        for (String[] s : trees)
            xml.add(group(name).n, "marker", "pattern", "gfx/terobjs/trees?/" + s[0] + "/(?!.*(stump|log|falling)).+", "text", Character.toUpperCase(s[0].charAt(0)) + s[0].substring(1) + " Tree", "color", s[1]);
        changed();
        ripe(group(name), true);
    }

    /** A mannequin was a state of a person until 1.5; it is a thing of its own, with no part in the alert for players. */
    private void dummies() {
        for (Group g : new ArrayList<Group>(groups))
            for (Entry e : g.entries)
                for (State s : e.states)
                    if (e.fits("gfx/borka/body") && s.when().equals("mannequin")) {
                        boolean show = s.show();
                        Entry own = own(Seen.DUMMY);
                        RadarXml.Node n;
                        if (own == null) {
                            n = xml.add(g.n, "marker", "match", Seen.DUMMY, "text", or(s.n.get("text"), "Mannequin"));
                            for (java.util.Map.Entry<String, String> x : s.n.attrs.entrySet())
                                if (!x.getKey().equals("when") && !x.getKey().equals("text"))
                                    xml.set(n, x.getKey(), x.getValue());
                            xml.set(n, "show", show == g.show() ? null : show ? "true" : "false");
                        } else if (show && !own.show())
                            xml.set(own.n, "show", own.g.show() ? null : "true");
                        xml.remove(s.n);
                        changed();
                    }
    }

    /* ---- the first time ---- */

    static final String FIRES = "Fires and furnaces";

    /** States for what is told apart most, once; what somebody takes out again stays out. */
    boolean begin(Color npc) {
        /* 1.0 called a look for players "Player, player" */
        Entry b = own("gfx/borka/body");
        boolean named = false;
        for (State s : b == null ? new ArrayList<State>() : b.states) {
            String old = b.title() + ", " + RadarFacts.say(s.when(), b.match);
            if (old.equals(s.n.get("text")) && !old.isEmpty()) {
                String t = RadarFacts.say(s.when(), b.match);
                xml.set(s.n, "text", Character.toUpperCase(t.charAt(0)) + t.substring(1));
                named = true;
            }
        }
        if (named)
            changed();
        String made = xml.root.get("radarplus");
        if ("3".equals(made)) {
            dummies();
            set(xml.root, "radarplus", "4");
            return true;
        }
        if (made != null && !made.equals("1") && !made.equals("2"))
            return named;
        if (!"2".equals(made))
            orchards();
        plant();
        if (made != null) {
            dummies();
            set(xml.root, "radarplus", "4");
            return true;
        }
        Entry p = own("gfx/borka/body");
        if (p != null && p.states.isEmpty()) {
            xml.set(add(p, "npc", "NPC", npc), "shape", "diamond");
            if (own("gfx/terobjs/mannequin") == null) {
                RadarXml.Node n = add(of(p.n).g, "gfx/terobjs/mannequin", "Mannequin");
                xml.set(n, "color", "#9aa3ad");
                xml.set(n, "shape", "square");
            }
        }
        Entry l = own("gfx/terobjs/leanto");
        if (l != null && l.states.isEmpty()) {
            String t = l.title();
            add(l, "claimed", t + ", claimed", null);
            Color c = l.color();
            /* the client's own list has it black */
            boolean dark = Math.max(c.getRed(), Math.max(c.getGreen(), c.getBlue())) < 100;
            add(of(l.n), "unclaimed", t + ", unclaimed", dark ? new Color(0xa8b4b8) : c.darker().darker());
        }
        String[][] fires = {{"gfx/terobjs/oresmelter", "Ore Smelter"}, {"gfx/terobjs/kiln", "Kiln"}, {"gfx/terobjs/oven", "Oven"}, {"gfx/terobjs/cementationfurnace", "Cementation Furnace"},
            {"gfx/terobjs/coalclamp", null}, {"gfx/terobjs/wildsmelter", null}, {"gfx/terobjs/brazier", null}, {"gfx/terobjs/babybrazier", null}};
        for (String[] f : fires) {
            Entry e = own(f[0]);
            if (e == null && f[1] != null) {
                if (group(FIRES) == null) {
                    RadarXml.Node g = addgroup(FIRES);
                    xml.set(g, "shape", "pentagon");
                    xml.set(g, "color", "#8b98a5");
                    changed();
                }
                e = of(add(group(FIRES), f[0], f[1]));
            }
            if (e != null && e.states.isEmpty())
                add(e, "lit", e.title() + ", lit", new Color(0xff8a1e));
        }
        set(xml.root, "radarplus", "4");
        return true;
    }
}
