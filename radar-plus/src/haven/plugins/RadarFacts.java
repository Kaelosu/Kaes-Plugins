package haven.plugins;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What can be told about a thing in the world, and whether it is in a certain state. */
final class RadarFacts {
    String name = "";
    /** Yourself; a figure like a person; the picture the server has the map show (real players have one); on your kin list. */
    boolean me, person, icon, kin, villager, moving;
    int kingroup;
    /** Which of the parts of its model that aren't always there are shown. */
    List<Integer> parts = new ArrayList<Integer>();
    /** Smoke and the like; what it has on or holds; what it does. */
    List<String> effects = new ArrayList<String>(), wears = new ArrayList<String>(), poses = new ArrayList<String>();
    /** In quarters; 4 is whole. */
    int health = 4;
    /** A gate, a chest: something that stands open or not. */
    boolean hinged, open;
    /** A stump or an old log that Stump Sort has marked as looked into. */
    boolean searched;
    /** How many parts its model has that aren't always there. */
    int most;
    /** What grows on a field (null: nothing; "": not known yet), how far it is, and how far it can get. */
    String crop;
    int stage, last;

    private static final String[] BURNS = {"smoke", "fire", "flame", "spark", "ember", "torch", "candle", "burn", "glow", "light"};

    private static boolean any(List<String> in, String what) {
        for (String s : in)
            if (s.contains(what))
                return true;
        return false;
    }

    boolean lit() {
        for (String e : effects)
            if (burns(e))
                return true;
        return false;
    }

    boolean mannequin() { return name.contains("mannequin") || any(wears, "mannequin") || any(effects, "mannequin") || any(poses, "mannequin"); }

    private static final java.util.regex.Pattern ORCHARD = java.util.regex.Pattern.compile("/trees?\\??/(apple|cherry|mulberry|peach|pear|persimmon|plum|snozberry)/");

    /** A tree that bears fruit; its model has leaves (part 0), blossom (1) and fruit (2). */
    static boolean orchard(String res) { return ORCHARD.matcher(res).find(); }

    /** What Stump Sort marks. */
    static boolean searchable(String res) { return res.contains("oldstump") || res.contains("oldtreelog"); }

    /* ---- what the parts of a model mean ---- */

    enum Kind { FRAME, HAY, BOARDS, BUSH, TORCH, BRAZIER, BIN, GATE, DOOR, FIELD, POT, BEAST, OTHER }

    /** By the name alone; "gfx/kritter/bear/.+" will do too. */
    static Kind kind(String res) {
        if (res.startsWith("gfx/kritter/")) return Kind.BEAST;
        String s = last(res);
        if (!res.startsWith("gfx/terobjs/") || res.indexOf('/', 12) >= 0) return Kind.OTHER;
        if (s.equals("dframe") || s.equals("hunterdframe")) return Kind.FRAME;
        if (s.equals("haystack")) return Kind.HAY;
        if (s.equals("boardpile")) return Kind.BOARDS;
        if (s.endsWith("berrybush") || s.equals("thornbush")) return Kind.BUSH;
        if (s.equals("torchpost")) return Kind.TORCH;
        if (s.equals("brazier") || s.equals("babybrazier")) return Kind.BRAZIER;
        if (s.endsWith("bin") || s.equals("shed")) return Kind.BIN;
        /* the model of a company gate is one piece */
        if (s.endsWith("gate") && !s.equals("companygate")) return Kind.GATE;
        if (s.equals("chest") || s.equals("cupboard")) return Kind.DOOR;
        if (s.equals("field")) return Kind.FIELD;
        if (s.equals("herbpot") || s.equals("gardenerpot")) return Kind.POT;
        return Kind.OTHER;
    }

    private boolean some(int... of) {
        for (int p : of)
            if (parts.contains(p))
                return true;
        return false;
    }

    /** A drying frame has two sides: parts 0 and 1 are a dry hide on one and the other, 2 and 3 a raw one, 4 and 5 dry fish, 6 and 7 fresh fish. */
    private boolean drying(Kind k) {
        return k == Kind.FRAME ? some(2, 3, 6, 7) : k == Kind.HAY ? some(0, 1, 2, 3) : k == Kind.BOARDS && some(16) && !some(0);
    }

    private boolean dry(Kind k) {
        return !drying(k) && (k == Kind.FRAME ? some(0, 1, 4, 5) : k == Kind.HAY ? some(4, 5, 6, 7) : k == Kind.BOARDS && some(0));
    }

    private boolean oneside() { return some(0, 2, 4, 6) != some(1, 3, 5, 7); }

    /** A pot has soil (part 0) and water in the saucer (part 1); what grows in it is put on top. */
    private boolean plant() { return any(effects, "eqres"); }

    private boolean empty(Kind k) {
        return k == Kind.POT ? parts.isEmpty() && !plant() : k == Kind.FIELD ? crop == null : (k == Kind.FRAME || k == Kind.HAY || k == Kind.BOARDS || k == Kind.TORCH || k == Kind.BRAZIER || k == Kind.BIN) && parts.isEmpty();
    }

    private boolean ripe() { return crop != null && last > 0 && stage >= last; }

    /** Knocked out, dead or skinned: what the game's own files call it. */
    private static final String[] DOWN = {"knock", "dead", "death", "die", "dying", "skinned"};

    private boolean down(boolean skinned) {
        for (String p : poses) {
            String s = last(p);
            for (String d : DOWN)
                if (s.startsWith(d) && (!skinned || d.equals("skinned")))
                    return true;
        }
        return false;
    }

    /** How much a state says: of all that are so, the one that says the most counts. */
    static int weight(String when) {
        int r = 0;
        for (String w : when.split(",")) {
            w = w.trim();
            if (w.isEmpty())
                continue;
            if (w.startsWith("!"))
                w = w.substring(1).trim();
            r += w.startsWith("kingroup") ? 6 : w.equals("dead") || w.equals("skinned") ? 8 : w.equals("player") || w.equals("moving") || w.equals("still") || w.equals("whole") || w.equals("extras") || w.equals("bare") ? 2 : 3;
            if (w.equals("skinned"))
                r++;
        }
        return r;
    }

    /** One of the words of a state; unknown ones are never so. */
    private boolean is(String w) {
        int c = w.indexOf(':');
        String k = c < 0 ? w : w.substring(0, c).trim(), v = c < 0 ? "" : w.substring(c + 1).trim().toLowerCase(Locale.ROOT);
        if (k.equals("claimed") || k.equals("extras")) return !parts.isEmpty();
        if (k.equals("unclaimed") || k.equals("bare")) return parts.isEmpty();
        if (k.equals("fruit")) return orchard(name) && parts.contains(2);
        if (k.equals("blossom")) return orchard(name) && parts.contains(1);
        if (k.equals("lit")) return lit();
        if (k.equals("unlit")) return !lit();
        if (k.equals("searched")) return searched;
        if (k.equals("me")) return me;
        if (k.equals("mannequin")) return mannequin();
        if (k.equals("player")) return person && !me && (icon || kin) && !mannequin();
        if (k.equals("stranger")) return person && !me && icon && !kin && !mannequin();
        if (k.equals("npc")) return person && !me && !icon && !kin && !mannequin();
        if (k.equals("kin")) return kin;
        if (k.equals("villager")) return villager;
        if (k.equals("moving")) return moving;
        if (k.equals("still")) return !moving;
        if (k.equals("damaged")) return health < 4;
        if (k.equals("whole")) return health >= 4;
        Kind t = kind(name);
        if (k.equals("empty")) return empty(t);
        if (k.equals("filled")) return (t == Kind.TORCH || t == Kind.BRAZIER || t == Kind.BIN) && !parts.isEmpty();
        if (k.equals("full")) return t == Kind.BIN && !parts.isEmpty() && parts.size() >= most;
        if (k.equals("dry")) return dry(t);
        if (k.equals("drying")) return drying(t);
        if (k.equals("room")) return t == Kind.FRAME && oneside();
        if (k.equals("berries")) return t == Kind.BUSH && parts.contains(0);
        if (k.equals("open")) return hinged && open;
        if (k.equals("closed")) return hinged && !open;
        if (k.equals("planted")) return t == Kind.POT ? plant() : t == Kind.FIELD && crop != null;
        if (k.equals("soil")) return t == Kind.POT && parts.contains(0);
        if (k.equals("water")) return t == Kind.POT && parts.contains(1);
        if (k.equals("ripe")) return ripe();
        if (k.equals("dead")) return down(false);
        if (k.equals("skinned")) return down(true);
        if (k.equals("parts")) return parts(parts).equals(v);
        if (k.equals("crop")) return crop != null && !v.isEmpty() && crop.equals(v);
        if (v.isEmpty()) return false;
        try {
            if (k.equals("part")) return parts.contains(Integer.valueOf(v));
            if (k.equals("kingroup")) return kin && kingroup == Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return false;
        }
        if (k.equals("effect")) return any(effects, v);
        if (k.equals("wears")) return any(wears, v);
        if (k.equals("pose")) return any(poses, v);
        return false;
    }

    private static String parts(List<Integer> l) {
        StringBuilder b = new StringBuilder();
        for (int p : l)
            b.append(b.length() == 0 ? "" : "+").append(p);
        return b.toString();
    }

    /** All of the words, that commas are between; "!" before one is the opposite. */
    boolean in(String when) {
        boolean some = false;
        for (String w : when.split(",")) {
            w = w.trim();
            if (w.isEmpty())
                continue;
            some = true;
            boolean not = w.startsWith("!");
            if (is(not ? w.substring(1).trim() : w) == not)
                return false;
        }
        return some;
    }

    /** The state as a "when" of its own. */
    String when() {
        StringBuilder b = new StringBuilder();
        if (person)
            add(b, me ? "me" : mannequin() ? "mannequin" : kin ? "kin" : icon ? "stranger" : "npc");
        if (lit())
            add(b, "lit");
        if (searched)
            add(b, "searched");
        if (orchard(name)) {
            add(b, parts.contains(2) ? "fruit" : "!fruit");
            if (parts.contains(1))
                add(b, "blossom");
        } else {
            Kind k = kind(name);
            if (empty(k))
                add(b, "empty");
            else if (k == Kind.FRAME || k == Kind.HAY || k == Kind.BOARDS) {
                add(b, drying(k) ? "drying" : "dry");
                if (k == Kind.FRAME && oneside())
                    add(b, "room");
            } else if (k == Kind.BUSH)
                add(b, parts.contains(0) ? "berries" : "!berries");
            else if (k == Kind.TORCH || k == Kind.BRAZIER)
                add(b, "filled");
            else if (k == Kind.BIN)
                add(b, parts.size() >= most ? "full" : "filled");
            else if (k == Kind.FIELD) {
                add(b, ripe() ? "ripe" : "planted");
                if (!crop.isEmpty())
                    add(b, "crop:" + crop);
            } else if (k == Kind.POT) {
                add(b, plant() ? "planted" : parts.contains(0) ? "soil,!planted" : "!soil");
                add(b, parts.contains(1) ? "water" : "!water");
            } else if (hinged)
                add(b, open ? "open" : "closed");
            else if (!parts.isEmpty())
                add(b, name.contains("leanto") ? "claimed" : "parts:" + parts(parts));
            if (down(false))
                add(b, down(true) ? "skinned" : "dead");
        }
        for (String e : effects)
            if (!burns(e) && !e.startsWith("sfx/") && !(kind(name) == Kind.POT && e.contains("eqres")))
                add(b, "effect:" + last(e));
        if (health < 4)
            add(b, "damaged");
        if (b.length() == 0)
            add(b, "bare");
        return b.toString();
    }

    /** The same without what comes and goes; "bare" if there is nothing to tell. */
    String lasting() {
        StringBuilder b = new StringBuilder();
        for (String w : when().split(","))
            if (!w.startsWith("effect:"))
                add(b, w);
        return b.length() == 0 ? "bare" : b.toString();
    }

    private static boolean burns(String e) {
        for (String b : BURNS)
            if (e.contains(b))
                return true;
        return false;
    }

    private static void add(StringBuilder b, String s) { b.append(b.length() == 0 ? "" : ",").append(s); }

    static String last(String res) { return res.substring(res.lastIndexOf('/') + 1); }

    /** For people. */
    static String say(String when, String name) {
        StringBuilder b = new StringBuilder();
        for (String w : when.split(",")) {
            w = w.trim();
            if (w.isEmpty())
                continue;
            boolean not = w.startsWith("!");
            if (not)
                w = w.substring(1).trim();
            boolean lean = name.contains("leanto");
            Kind k = kind(name);
            boolean dries = k == Kind.FRAME || k == Kind.HAY || k == Kind.BOARDS;
            String own = meaning(k, name, w, not);
            if (own != null) {
                b.append(b.length() == 0 ? "" : ", ").append(own);
                continue;
            }
            String s = w.equals("extras") ? lean ? "claimed" : dries ? "with something on it" : "with any extra part showing" : w.equals("bare") ? lean ? "unclaimed" : dries ? "empty" : "with no extra part showing"
                : w.equals("fruit") ? not ? "without fruit" : "with fruit" : w.equals("blossom") ? not ? "without blossom" : "in blossom"
                : w.equals("npc") ? "NPC" : w.equals("me") ? "you" : w.equals("kin") ? "on your kin list" : w.equals("villager") ? "in your village"
                : w.startsWith("part:") ? "with part " + w.substring(5).trim() + " showing" : w.startsWith("parts:") ? "with only part" + (w.contains("+") ? "s " : " ") + and(w.substring(6).trim()) + " showing" : w.equals("dead") ? "knocked out or dead" : w.equals("closed") ? "shut" : w.startsWith("effect:") ? "has " + w.substring(7).trim()
                : w.startsWith("wears:") ? "wears " + w.substring(6).trim() : w.startsWith("pose:") ? "does " + w.substring(5).trim()
                : w.startsWith("kingroup:") ? kin(w.substring(9).trim()) : w;
            b.append(b.length() == 0 ? "" : ", ").append(not && !s.startsWith("without") ? "not " : "").append(s);
        }
        return b.toString();
    }

    private static String and(String parts) {
        int i = parts.lastIndexOf('+');
        return i < 0 ? parts : parts.substring(0, i).replace("+", ", ") + " and " + parts.substring(i + 1);
    }

    /** The colours of the kin list. */
    static final String[] KIN = {"white", "green", "red", "blue", "cyan", "yellow", "purple", "orange"};

    private static String kin(String n) {
        try {
            return KIN[Integer.parseInt(n)] + " on your kin list";
        } catch (RuntimeException e) {
            return "in kin group " + n;
        }
    }

    /** A word as it is for this kind of thing, or null. */
    private static String meaning(Kind k, String name, String w, boolean not) {
        if (w.equals("berries")) return (not ? "without " : "with ") + (name.contains("thornbush") ? "flowers" : "berries");
        if (w.equals("empty")) return not ? "not empty" : k == Kind.FIELD ? "with nothing planted" : "empty";
        if (w.equals("filled") && !not) return k == Kind.TORCH ? "with a torch" : k == Kind.BRAZIER ? "with coal" : "with something in it";
        if (k == Kind.POT) {
            if (w.equals("planted")) return not ? "without a plant" : "with a plant";
            if (w.equals("soil") || w.equals("part:0")) return not ? "without soil" : "with soil";
            if (w.equals("water") || w.equals("part:1")) return not ? "not watered" : "watered";
        }
        if (w.startsWith("crop:")) return (not ? "without " : "with ") + w.substring(5).trim();
        if (not) return null;
        if (w.equals("drying")) return k == Kind.HAY || k == Kind.BOARDS ? "still fresh" : "still drying";
        if (w.equals("room")) return "one side free";
        if (w.equals("extras") && k == Kind.BUSH) return "with or without berries (always so)";
        if (w.equals("extras") && (k == Kind.TORCH || k == Kind.BRAZIER || k == Kind.BIN)) return meaning(k, name, "filled", false);
        if (w.equals("bare") && (k == Kind.TORCH || k == Kind.BRAZIER || k == Kind.BIN)) return "empty";
        if (!w.startsWith("part:")) return null;
        int p;
        try {
            p = Integer.parseInt(w.substring(5).trim());
        } catch (NumberFormatException e) {
            return null;
        }
        if (k == Kind.FRAME && p < 8) return (p < 2 ? "dry hide" : p < 4 ? "raw hide" : p < 6 ? "dry fish" : "fresh fish") + (p % 2 == 0 ? " on the first side" : " on the second side");
        if (k == Kind.HAY && p < 8) return (p < 4 ? "fresh" : "dry") + ", " + (p % 4 + 1) + " of 4 or more";
        if (k == Kind.BUSH && p < 2) return p == 0 ? meaning(k, name, "berries", false) : "with or without berries (always so)";
        return null;
    }
}
