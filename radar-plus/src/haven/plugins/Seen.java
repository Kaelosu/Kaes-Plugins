package haven.plugins;

import haven.*;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;

/** Reads out of the client what is known of a thing. What a version of the client doesn't have is left out. */
final class Seen {
    private Seen() {
    }

    private static Field field(Class<?> c, String n) {
        try {
            Field f = c.getDeclaredField(n);
            f.setAccessible(true);
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    private static final Field SDT = field(ResDrawable.class, "sdt"), HP = field(GobHealth.class, "hp"), POSES = field(Composite.class, "rusty_lastposes");

    static String name(Gob g) {
        try {
            Drawable d = g.getattr(Drawable.class);
            Resource r = d instanceof ResDrawable ? ((ResDrawable) d).res.get() : d instanceof Composite ? ((Composite) d).base.get() : null;
            return r == null || r.name == null || r.name.isEmpty() ? null : r.name;
        } catch (RuntimeException e) {
            /* not here yet */
            return null;
        }
    }

    private static String name(Indir<Resource> r) {
        try {
            Resource x = r == null ? null : r.get();
            return x == null ? null : x.name;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void add(java.util.List<String> l, String s) {
        if (s != null && !l.contains(s))
            l.add(s);
    }

    /** The number that says which parts of the model are shown. */
    private static long flags(Gob g) {
        try {
            Drawable d = g.getattr(Drawable.class);
            Message m = SDT == null || !(d instanceof ResDrawable) ? null : (Message) SDT.get(d);
            if (m == null || m.blob == null || m.blob.length == 0)
                return 0;
            long r = 0;
            for (int i = Math.min(3, m.blob.length - 1); i >= 0; i--)
                r = r << 8 | m.blob[i] & 0xff;
            return r;
        } catch (Exception e) {
            return 0;
        }
    }

    static RadarFacts look(Gob g, String res, long me) {
        RadarFacts x = new RadarFacts();
        x.name = res;
        x.me = g.id == me;
        x.person = res.startsWith("gfx/borka/");
        x.icon = g.getattr(GobIcon.class) != null;
        x.moving = g.getattr(Moving.class) != null;
        KinInfo k = g.getattr(KinInfo.class);
        if (k != null) {
            x.kin = k.name != null && !k.name.isEmpty();
            x.villager = (k.type & 2) != 0;
            x.kingroup = k.group;
        }
        GobHealth h = g.getattr(GobHealth.class);
        if (h != null && HP != null)
            try {
                x.health = HP.getInt(h);
            } catch (Exception e) {
            }
        long f = flags(g);
        if (f != 0)
            try {
                for (FastMesh.MeshRes m : ((ResDrawable) g.getattr(Drawable.class)).res.get().layers(FastMesh.MeshRes.class))
                    if (m.id >= 0 && m.id < 32 && (f >> m.id & 1) != 0 && !x.parts.contains(m.id))
                        x.parts.add(m.id);
                java.util.Collections.sort(x.parts);
            } catch (RuntimeException e) {
            }
        for (int again = 0; again < 3; again++)
            try {
                for (Gob.Overlay o : new ArrayList<Gob.Overlay>(g.ols))
                    if (o != null)
                        add(x.effects, name(o.res));
                break;
            } catch (java.util.ConcurrentModificationException e) {
                /* the game is just at it */
            }
        Composite c = g.getattr(Drawable.class) instanceof Composite ? (Composite) g.getattr(Drawable.class) : null;
        if (c != null) {
            try {
                if (c.comp != null) {
                    for (Composited.MD m : new ArrayList<Composited.MD>(c.comp.cmod))
                        add(x.wears, name(m.mod));
                    for (Composited.ED e : new ArrayList<Composited.ED>(c.comp.cequ))
                        add(x.wears, name(e.res));
                }
            } catch (RuntimeException e) {
            }
            try {
                Collection<?> p = POSES == null ? null : (Collection<?>) POSES.get(c);
                if (p != null)
                    for (Object o : new ArrayList<Object>(p))
                        add(x.poses, name(((ResData) o).res));
            } catch (Exception e) {
            }
        }
        return x;
    }
}
