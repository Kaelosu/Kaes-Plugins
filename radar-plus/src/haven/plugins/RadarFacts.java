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
        if (orchard(name)) {
            add(b, parts.contains(2) ? "fruit" : "!fruit");
            if (parts.contains(1))
                add(b, "blossom");
        } else
            for (int p : parts)
                add(b, "part:" + p);
        for (String e : effects)
            if (!burns(e))
                add(b, "effect:" + last(e));
        if (health < 4)
            add(b, "damaged");
        if (b.length() == 0)
            add(b, "bare");
        return b.toString();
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
            String s = w.equals("extras") ? lean ? "claimed" : "with extra parts" : w.equals("bare") ? lean ? "unclaimed" : "with nothing extra"
                : w.equals("fruit") ? not ? "without fruit" : "with fruit" : w.equals("blossom") ? not ? "without blossom" : "in blossom"
                : w.equals("npc") ? "NPC" : w.equals("me") ? "you" : w.equals("kin") ? "on your kin list" : w.equals("villager") ? "in your village"
                : w.startsWith("part:") ? "shows part " + w.substring(5).trim() : w.startsWith("effect:") ? "has " + w.substring(7).trim()
                : w.startsWith("wears:") ? "wears " + w.substring(6).trim() : w.startsWith("pose:") ? "does " + w.substring(5).trim()
                : w.startsWith("kingroup:") ? "in kin group " + w.substring(9).trim() : w;
            b.append(b.length() == 0 ? "" : ", ").append(not && !s.startsWith("without") ? "not " : "").append(s);
        }
        return b.toString();
    }
}
