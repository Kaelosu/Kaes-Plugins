package haven.plugins;

import haven.*;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Farm animals that don't fidget. They still stand, walk about and fall over: only what goes round and round is held. */
final class QolStill {
    private static final Set<String> FARM = new HashSet<String>(Arrays.asList("bull", "cow", "calf", "pigmale", "pigfemale", "piglet", "goatmale", "goatfemale", "kid",
        "sheepmale", "sheepfemale", "lamb", "mare", "stallion", "foal", "turkey"));

    private final Field mods;
    /** What was moving before it was held. */
    private final Map<Composited.Poses, Boolean> held = new WeakHashMap<Composited.Poses, Boolean>();

    QolStill() {
        Field f = null;
        try {
            f = Composited.Poses.class.getDeclaredField("mods");
            f.setAccessible(true);
        } catch (Exception e) {
            Qol.once("NOTE\tanimals can't be held in this client: " + e);
        }
        mods = f;
    }

    static boolean farm(String res) {
        String[] p = res.split("/");
        return p.length > 2 && p[0].equals("gfx") && p[1].equals("kritter") && FARM.contains(p[2]);
    }

    void look(OCache oc) throws Exception {
        if (mods == null)
            return;
        if (!Qol.on("still")) {
            for (Composited.Poses p : held.keySet())
                p.stat = false;
            held.clear();
            return;
        }
        List<Gob> all = new ArrayList<Gob>();
        synchronized (oc) {
            all.addAll(oc.getGobs());
        }
        for (Gob g : all) {
            Drawable d = g.getattr(Drawable.class);
            Composited c = d instanceof Composite ? ((Composite) d).comp : null;
            Composited.Poses p = c == null ? null : c.poses;
            if (p == null || p.stat)
                continue;
            String res;
            try {
                res = ((Composite) d).base.get().name;
            } catch (Loading l) {
                continue;
            }
            if (farm(res) && round(p)) {
                p.stat = true;
                held.put(p, true);
            }
        }
    }

    /** A cow that is knocked out has to come down, so what plays once does play. */
    private boolean round(Composited.Poses p) throws Exception {
        for (Skeleton.PoseMod m : (Skeleton.PoseMod[]) mods.get(p))
            if (!m.stat() && (!(m instanceof Skeleton.TrackMod) || ((Skeleton.TrackMod) m).mode == WrapMode.ONCE))
                return false;
        return true;
    }
}
