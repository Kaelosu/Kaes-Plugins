package haven.plugins;

import haven.Resource;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Quiet animals. The game plays a sound the moment it is told to, so there is no time to stop one; instead the sound itself is
 * changed for silence, in memory only, and put back when it is switched on again.
 */
final class QolMute {
    /** The setting, what it is called, the sounds. */
    static final String[][] ANIMALS = {
        {"crickets", "Crickets", "sfx/kritter/cricket/chirp"},
        {"turkeys", "Turkeys", "sfx/kritter/turkey/gobble"},
        {"frogs", "Frogs and toads", "sfx/kritter/frog", "sfx/kritter/toad"},
        {"crows", "Crows", "sfx/kritter/crow/caw", "sfx/kritter/crow/wingflap"}};

    private final Field cache;
    private final byte[] silence;
    private final Map<Resource.Audio, byte[]> was = kept();

    /** The sounds as they were. Every login loads the plugin anew, while the game's files stay: so this is kept where the next one finds it. */
    @SuppressWarnings("unchecked")
    private static Map<Resource.Audio, byte[]> kept() {
        java.util.Properties p = System.getProperties();
        synchronized (p) {
            Object o = p.get("qol.sounds");
            if (o == null)
                p.put("qol.sounds", o = new IdentityHashMap<Resource.Audio, byte[]>());
            return (Map<Resource.Audio, byte[]>) o;
        }
    }

    QolMute() {
        Field f = null;
        byte[] s = null;
        try (InputStream in = QolMute.class.getResourceAsStream("silence.ogg")) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0;)
                o.write(b, 0, n);
            s = o.toByteArray();
            f = Resource.class.getDeclaredField("cache");
            f.setAccessible(true);
        } catch (Exception e) {
            f = null;
            Qol.once("NOTE\tanimals can't be muted in this client: " + e);
        }
        cache = f;
        silence = s;
    }

    /** Looked at all the time: a sound is loaded when it is first heard, and may be loaded anew. */
    void look() throws Exception {
        if (cache == null)
            return;
        Map<?, ?> all = (Map<?, ?>) cache.get(null);
        for (String[] a : ANIMALS) {
            boolean on = Qol.on("mute." + a[0]);
            for (int i = 2; i < a.length; i++) {
                Resource r;
                synchronized (all) {
                    r = (Resource) all.get(a[i]);
                }
                if (r != null && !r.loading)
                    set(r, on);
            }
        }
    }

    private void set(Resource r, boolean on) {
        for (Resource.Audio s : r.layers(Resource.audio)) {
            byte[] b = was.get(s);
            if (on && b == null) {
                was.put(s, s.coded);
                s.coded = silence;
            } else if (!on && b != null) {
                s.coded = b;
                was.remove(s);
            }
        }
    }

    void all(boolean on) {
        if (!on) {
            for (Map.Entry<Resource.Audio, byte[]> e : was.entrySet())
                e.getKey().coded = e.getValue();
            was.clear();
        }
    }
}
