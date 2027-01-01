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

    /* Arcana doesn't keep which pose something was given. But what moves its model shares a piece with the file of the pose, so the file can be found by it. */
    private static final Field MODS = field(Composited.Poses.class, "mods"), CACHE = field(Resource.class, "cache");
    private static final java.util.Map<Object, String> moves = new java.util.WeakHashMap<Object, String>();

    private static String pose(Object piece) {
        String n = moves.get(piece);
        if (n == null && CACHE != null) {
            try {
                java.util.Map<?, ?> all = (java.util.Map<?, ?>) CACHE.get(null);
                java.util.List<Object> l;
                synchronized (all) {
                    l = new ArrayList<Object>(all.values());
                }
                for (Object o : l) {
                    Resource r = (Resource) o;
                    if (r != null && !r.loading && r.name != null && (r.name.startsWith("gfx/kritter/") || r.name.startsWith("gfx/borka/")))
                        for (Skeleton.ResPose p : r.layers(Skeleton.ResPose.class))
                            moves.put(p.effects, r.name);
                }
            } catch (Exception e) {
            }
            n = moves.get(piece);
            if (n == null)
                moves.put(piece, n = "");
        }
        return n == null || n.isEmpty() ? null : n;
    }

    /** The game calls a mannequin a body like any other, but it has no pose at all; people and NPCs always do something, if only standing. */
    static final String DUMMY = "gfx/terobjs/mannequin";
    private static final Field COMING = field(Composite.class, "nposes");

    private static boolean dummy(Gob g, Composite c) {
        if (c.comp == null || g.getattr(Moving.class) != null || g.getattr(KinInfo.class) != null || MODS == null && POSES == null)
            return false;
        try {
            Collection<?> p = POSES == null ? null : (Collection<?>) POSES.get(c);
            if (p != null && !p.isEmpty() || COMING != null && COMING.get(c) != null && !((Collection<?>) COMING.get(c)).isEmpty())
                return false;
            return MODS == null || c.comp.poses == null || ((Object[]) MODS.get(c.comp.poses)).length == 0;
        } catch (Exception e) {
            return false;
        }
    }

    static String name(Gob g) {
        try {
            Drawable d = g.getattr(Drawable.class);
            Resource r = d instanceof ResDrawable ? ((ResDrawable) d).res.get() : d instanceof Composite ? ((Composite) d).base.get() : null;
            if (r != null && d instanceof Composite && r.name.equals("gfx/borka/body") && dummy(g, (Composite) d))
                return DUMMY;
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

    private static byte[] blob(Gob g) {
        try {
            Drawable d = g.getattr(Drawable.class);
            Message m = SDT == null || !(d instanceof ResDrawable) ? null : (Message) SDT.get(d);
            return m == null || m.blob == null ? new byte[0] : m.blob;
        } catch (Exception e) {
            return new byte[0];
        }
    }

    /** How many parts the model has that can be there or not; for a plant the last of them, counted from 0. */
    private static int parts(Resource r, boolean last) {
        java.util.Set<Integer> s = new java.util.HashSet<Integer>();
        int l = 0;
        for (FastMesh.MeshRes m : r.layers(FastMesh.MeshRes.class))
            if (m.id >= 0) {
                s.add((int) m.id);
                l = Math.max(l, m.id);
            }
        return last ? l : s.size();
    }

    private static int most(Gob g) {
        try {
            return parts(((ResDrawable) g.getattr(Drawable.class)).res.get(), false);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** A field says which plant is on it (the number of its file), and how far that is. */
    private static void crop(Gob g, RadarFacts x) {
        byte[] b = blob(g);
        if (b.length < 2)
            return;
        x.crop = "";
        x.stage = b.length > 2 ? b[2] & 0xff : 0;
        try {
            Resource r = g.glob.sess.getres((short) (b[0] & 0xff | (b[1] & 0xff) << 8)).get();
            x.crop = RadarFacts.last(r.name).toLowerCase(java.util.Locale.ROOT);
            x.last = parts(r, true);
        } catch (RuntimeException e) {
            /* not here yet */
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
        RadarFacts.Kind kind = RadarFacts.kind(res);
        if (kind == RadarFacts.Kind.BOARDS && blob(g).length == 0 && x.parts.isEmpty())
            x.parts.add(16);
        if (kind == RadarFacts.Kind.GATE || kind == RadarFacts.Kind.DOOR) {
            x.hinged = true;
            x.open = (f & 1) != 0;
        }
        if (kind == RadarFacts.Kind.BIN)
            x.most = most(g);
        if (kind == RadarFacts.Kind.FIELD)
            crop(g, x);
        for (int again = 0; again < 3; again++)
            try {
                for (Gob.Overlay o : new ArrayList<Gob.Overlay>(g.ols)) {
                    /* the X that Stump Sort (in the Toolkit) puts on stumps and logs you have looked into */
                    if (o != null && o.spr != null && o.spr.getClass().getName().endsWith("StumpMarks$X"))
                        x.searched = true;
                    if (o != null)
                        add(x.effects, name(o.res));
                }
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
                else if (POSES == null && c.comp != null && MODS != null)
                    for (Skeleton.PoseMod m : (Skeleton.PoseMod[]) MODS.get(c.comp.poses))
                        if (m instanceof Skeleton.TrackMod)
                            add(x.poses, pose(((Skeleton.TrackMod) m).effects));
            } catch (Exception e) {
            }
        }
        return x;
    }
}
