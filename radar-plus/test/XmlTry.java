package haven.plugins;

import haven.minimap.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** radar.xml read, changed and written: what isn't touched stays letter for letter, and the client reads it as before. Argument: a radar.xml. */
public class XmlTry {
    static int bad;
    static void check(String n, boolean ok) { System.out.println((ok ? "ok   " : "FAIL ") + n); if (!ok) bad++; }

    static Map<String, String> client(File f) throws Exception {
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (ConfigGroup g : new RadarConfig(f).getGroups())
            for (ConfigMarker c : g.markers)
                m.put(g.name + " / " + c.match, c.show + " " + c.color.getRGB() + " " + c.shape + " " + c.order + " " + c.showicon + " " + c.text + " " + c.ispattern + " " + g.show);
        return m;
    }

    public static void main(String[] a) throws Exception {
        String was = new String(Files.readAllBytes(Paths.get(a[0])), "UTF-8");
        check("read and written is the same", new RadarXml(was).toString().equals(was));
        File f = File.createTempFile("radar", ".xml");
        Files.write(f.toPath(), was.getBytes("UTF-8"));
        Map<String, String> before = client(f);
        RadarBook b = new RadarBook(f);
        int n = 0;
        for (RadarBook.Group g : b.groups) n += g.entries.size();
        check(b.groups.size() + " groups, " + n + " things", b.groups.size() > 5 && n > 100);
        check("the first time", b.begin(new java.awt.Color(0xffb14a)));
        b.save();
        String now = new String(Files.readAllBytes(f.toPath()), "UTF-8");
        List<String> x = new ArrayList<String>(Arrays.asList(was.split("\r\n"))), y = Arrays.asList(now.split("\r\n"));
        int same = 0, i = 0;
        for (String s : y) if (i < x.size() && x.get(i).equals(s)) { i++; same++; } else if (i < x.size() && y.indexOf(x.get(i)) < 0) i++;
        List<String> gone = new ArrayList<String>(x); gone.removeAll(y);
        System.out.println("     lines of the old file not in the new: " + gone.size()); for (String s : gone) System.out.println("       - " + s.trim());
        List<String> more = new ArrayList<String>(y); more.removeAll(x); for (String s : more) System.out.println("       + " + s.replace("\t", "  "));
        check("only lines with something added are different", gone.size() <= 15);
        Map<String, String> after = client(f);
        boolean kept = true;
        for (Map.Entry<String, String> e : before.entrySet()) if (!e.getValue().equals(after.get(e.getKey())) && !RadarFacts.orchard(e.getKey())) { kept = false; System.out.println("       " + e + " now " + after.get(e.getKey())); }
        check("the plain client reads all " + before.size() + " as before, and " + (after.size() - before.size()) + " new", kept);
        check("not a second time", !new RadarBook(f).begin(java.awt.Color.RED));
        check("the old file is kept", new String(Files.readAllBytes(Paths.get(f.getPath() + ".before-radarplus")), "UTF-8").equals(was));
        for (String s : new String[] {"oresmelter", "kiln", "oven", "cementationfurnace"}) check(s + " lit", b.own("gfx/terobjs/" + s) != null && b.own("gfx/terobjs/" + s).states.size() == 1);
        check("mannequin", b.own("gfx/terobjs/mannequin") != null);
        check("a catch-all isn't a thing", b.own("gfx/terobjs/nothing") == null);
        /* changes, and back */
        b = new RadarBook(f);
        RadarBook.Group g = b.group("Built");
        RadarXml.Node k = b.add(g, "gfx/terobjs/test", "A \"test\" <&> \u00e9");
        b.save();
        check("odd letters", client(f).get("Built / gfx/terobjs/test").contains("A \"test\" <&> \u00e9"));
        b.remove(k); b.save();
        check("added and removed: as it was", new String(Files.readAllBytes(f.toPath()), "UTF-8").equals(now));
        RadarBook.Entry l = b.find("gfx/terobjs/leanto");
        RadarXml.Node m = b.move(l, b.group("Eggs"));
        b.save();
        check("moved with its states", b.of(m).states.size() == 2 && b.find("gfx/terobjs/leanto").g.name().equals("Eggs") && client(f).containsKey("Eggs / gfx/terobjs/leanto") && !client(f).containsKey("Built / gfx/terobjs/leanto"));
        b.show(b.group("Eggs"), false); b.save();
        boolean off = true; for (Map.Entry<String, String> e : client(f).entrySet()) if (e.getKey().startsWith("Eggs /")) off &= e.getValue().startsWith("false");
        check("a group switched off", off);
        RadarBook.Entry e1 = b.group("Eggs").entries.get(0); b.show(e1, true); b.save();
        check("one of it on again", client(f).get("Eggs / " + e1.match).startsWith("true"));
        RadarXml.Node ng = b.addgroup("Mine"); b.add(b.group("Mine"), "gfx/kritter/bear/.+", "Bears"); b.save();
        check("a new group", client(f).get("Mine / gfx/kritter/bear/.+") != null && client(f).get("Mine / gfx/kritter/bear/.+").contains("true true"));
        b.remove(ng); b.save();
        for (String s : new String[] {"<radarConfig>\n</radarConfig>", "<radarConfig/>", "<radarConfig><group name='x'/></radarConfig>"}) {
            Files.write(f.toPath(), s.getBytes("UTF-8")); b = new RadarBook(f); b.addgroup("A"); b.add(b.group("A"), "q", "Q"); b.add(b.group("A"), "r", "R"); b.save();
            check("a bare file: " + s.replace("\n", "\\n"), client(f).size() == 2);
        }
        for (String s : new String[] {"<radarConfig><group></radarConfig>", "", "<a", "<a b=c></a>"}) {
            Files.write(f.toPath(), s.getBytes("UTF-8")); boolean t = false; try { new RadarBook(f); } catch (IOException e) { t = true; }
            check("a broken file is said to be: " + s, t);
        }
        /* states */
        RadarFacts q = new RadarFacts(); q.name = "gfx/terobjs/leanto";
        check("bare lean-to", q.in("unclaimed") && !q.in("claimed") && q.when().equals("bare")); q.parts.add(0); q.parts.add(2);
        check("claimed", q.in("claimed") && q.in("claimed,!lit") && q.in("part:2") && !q.in("part:1") && !q.in("!claimed"));
        q = new RadarFacts(); q.name = "gfx/terobjs/oldtreelog"; q.health = 4; check("a log", q.in("!searched") && !q.in("searched") && q.when().equals("bare")); q.searched = true; check("searched: " + q.when() + ", " + RadarFacts.say("searched", q.name) + ", " + RadarFacts.say("!searched", q.name), q.in("searched") && q.when().equals("searched"));
        q = new RadarFacts(); q.name = "gfx/terobjs/oresmelter"; check("cold", q.in("unlit") && !q.in("lit")); q.effects.add("gfx/fx/ismoke"); check("lit", q.in("lit") && q.when().equals("lit") && q.in("effect:smoke"));
        q = new RadarFacts(); q.name = "gfx/borka/body"; q.person = true; check("npc", q.in("npc") && !q.in("player")); q.icon = true; check("a stranger", q.in("player") && q.in("stranger") && !q.in("npc")); q.kin = true; check("kin", q.in("player") && !q.in("stranger")); q.me = true; check("me", !q.in("player") && !q.in("npc"));
        q = new RadarFacts(); q.person = true; q.wears.add("gfx/borka/mannequin"); check("mannequin", q.in("mannequin") && !q.in("npc") && !q.in("rubbish") && !q.in("") && q.in("!rubbish"));
        /* from 1.4: a mannequin was a look of a person */
        String[][] old = {{"<state when=\"mannequin\" text=\"Dummy\" color=\"#9aa3ad\" shape=\"square\"/><state when=\"npc\" text=\"NPC\"/>", "", "true Dummy"}, {"<state when=\"mannequin\" show=\"false\"/>", "", "false Mannequin"}, {"<state when=\"mannequin\" show=\"true\"/>", "<marker match=\"gfx/terobjs/mannequin\" text=\"Mine\" show=\"false\"/>", "true Mine"}, {"", "", "-"}};
        for (String[] o : old) {
            Files.write(f.toPath(), ("<radarConfig radarplus=\"3\"><group name=\"P\" show=\"true\"><marker pattern=\"gfx/borka/body\" text=\"Player\" sound=\"Bell\">" + o[0] + "</marker>" + o[1] + "</group></radarConfig>").getBytes("UTF-8"));
            b = new RadarBook(f); check("changed once", b.begin(java.awt.Color.RED)); RadarBook.Entry dummy = b.own("gfx/terobjs/mannequin");
            check("mannequin: " + (dummy == null ? "-" : dummy.show() + " " + dummy.title()), (dummy == null ? "-" : dummy.show() + " " + dummy.title()).equals(o[2]) && !b.toString().contains("when=\"mannequin\"") && (dummy == null || RadarBook.of(null, dummy, "sound") == null) && b.own("gfx/borka/body").states.size() == (o[0].contains("npc") ? 1 : 0)); check("not again", !b.begin(java.awt.Color.RED));
        }
        System.out.println(bad == 0 ? "ALL GOOD" : bad + " FAILED");
    }
}
