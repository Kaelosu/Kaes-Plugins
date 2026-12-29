package haven.plugins;

import haven.Audio;
import haven.Resource;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/** What rings: sounds of the game, and short ones made here: 44100 Hz, 16 bits, two channels, as the client plays. */
final class RadarSound {
    private RadarSound() {
    }

    static final String[] NAMES = {"Ping", "Chime", "Two notes up", "Two notes down", "Three notes", "Bell", "Knock", "Alarm"};
    private static final Map<String, byte[]> made = new HashMap<String, byte[]>();

    /** In percent; before 1.4 there were four words for it. */
    static int volume() {
        String v = RadarPlus.setting("volume", null), old = RadarPlus.setting("sounds", "normal");
        return v != null ? Math.max(0, Math.min(200, RadarBook.number(v, 100))) : old.equals("off") ? 0 : old.equals("quiet") ? 45 : old.equals("loud") ? 190 : 100;
    }

    private static final Executor player = Executors.newSingleThreadExecutor(new ThreadFactory() {
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "Radar Plus sounds");
            t.setDaemon(true);
            return t;
        }
    });

    /** One of the sounds made here, or one of the game's ("sfx/..."), which may have to be fetched first. False if there is no sound of that name. */
    static boolean play(String name) { return play(name, 100); }

    /** With a loudness of its own, in percent of what is set for all. */
    static boolean play(final String name, int own) {
        final double v = volume() * 0.008 * Math.max(0, Math.min(200, own)) / 100;
        if (name != null && name.startsWith("sfx/")) {
            if (v > 0)
                player.execute(new Runnable() {
                    public void run() {
                        try {
                            byte[] b = game(name);
                            if (b != null)
                                Audio.play(b, v, 1.0);
                        } catch (Throwable t) {
                            if (told.add(name))
                                RadarPlus.log0("NOTE\tno sound " + name + ": " + t);
                        }
                    }
                });
            return true;
        }
        byte[] b = of(name);
        if (b == null)
            return false;
        if (v > 0)
            try {
                Audio.play(b, v, 1.0);
            } catch (Throwable t) {
                RadarPlus.log0("NOTE\tno sound: " + t);
            }
        return true;
    }

    /* ---- the game's own ---- */

    private static final Set<String> told = new HashSet<String>();
    /** An alert, not a concert. */
    private static final int MOST = 6 * 44100 * 4;

    /** The Quality of Life plugin mutes animals by putting silence in place of their sounds, and keeps what was there: an alert still rings. */
    private static Resource.Audio whole(Resource r, Resource.Audio a) {
        Object kept = System.getProperties().get("qol.sounds");
        Object was = kept instanceof Map ? ((Map<?, ?>) kept).get(a) : null;
        return was instanceof byte[] ? r.new Audio((byte[]) was, a.id) : a;
    }

    /** Some have several takes, of which the game plays any. */
    static byte[] game(String name) throws IOException {
        Resource r = Resource.load(name);
        r.loadwait();
        List<Resource.Audio> l = new ArrayList<Resource.Audio>(r.layers(Resource.audio));
        if (l.isEmpty())
            throw new IOException("nothing to hear in it");
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        try (InputStream in = whole(r, l.get((int) (Math.random() * l.size()))).pcmstream()) {
            for (int k; o.size() < MOST && (k = in.read(b)) > 0;)
                o.write(b, 0, k);
        }
        byte[] c = o.toByteArray();
        if (c.length < MOST)
            return c;
        /* fades at the end */
        c = java.util.Arrays.copyOf(c, MOST);
        int n = 44100 / 2;
        for (int i = 0; i < n; i++)
            for (int k = 0; k < 2; k++) {
                int at = MOST - (i * 2 + k + 1) * 2, x = (short) (c[at] & 0xff | c[at + 1] << 8) * i / n;
                c[at] = (byte) x;
                c[at + 1] = (byte) (x >> 8);
            }
        return c;
    }

    private static List<String[]> known;
    private static final List<String> seen = new ArrayList<String>();

    /** One that is heard around here: newer ones aren't in the list. */
    static synchronized void saw(String name) {
        if (!seen.contains(name))
            seen.add(name);
    }

    /** The name, and words to find it by. */
    static synchronized List<String[]> all() {
        if (known == null) {
            known = new ArrayList<String[]>();
            try (InputStream in = RadarSound.class.getResourceAsStream("radarplus-sounds.txt"); BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
                for (String s; (s = r.readLine()) != null;)
                    if (!s.isEmpty())
                        known.add(new String[] {"sfx/" + s.split(" ")[0], s.replace('/', ' ')});
            } catch (Exception e) {
                RadarPlus.log0("NOTE\tno list of sounds: " + e);
            }
        }
        List<String[]> l = new ArrayList<String[]>();
        for (String s : seen)
            l.add(new String[] {s, s});
        for (String[] s : known)
            if (!seen.contains(s[0]))
                l.add(s);
        return l;
    }

    /** "sfx/kritter/roar-1" is "Roar 1". */
    static String called(String name) {
        if (name == null || !name.startsWith("sfx/"))
            return name;
        String s = RadarFacts.last(name).replace('-', ' ').trim();
        return s.isEmpty() ? name : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static synchronized byte[] of(String name) {
        byte[] b = made.get(name);
        if (b == null && (b = make(name)) != null)
            made.put(name, b);
        return b;
    }

    private static byte[] make(String n) {
        if (n == null) return null;
        if (n.equals("Ping")) return notes(0, 9, 0.3, 1568);
        if (n.equals("Chime")) return notes(0, 6, 0.3, 880);
        if (n.equals("Two notes up")) return notes(0.15, 6, 0.3, 784, 1175);
        if (n.equals("Two notes down")) return notes(0.15, 6, 0.3, 1175, 784);
        if (n.equals("Three notes")) return notes(0.14, 6, 0.3, 659, 988, 1319);
        if (n.equals("Bell")) return notes(0, 3.2, 0.8, 587);
        if (n.equals("Knock")) return notes(0.16, 32, 0.5, 196, 196);
        if (n.equals("Alarm")) return notes(0.13, 9, 0.5, 988, 740, 988, 740, 988, 740);
        return null;
    }

    /** Notes some time apart, that fade that fast, with so much of the tones above them. */
    private static byte[] notes(double apart, double fade, double above, double... notes) {
        int step = (int) (44100 * apart), n = step * (notes.length - 1) + (int) (44100 * Math.min(1.4, 4.2 / fade));
        double[] s = new double[n];
        for (int k = 0; k < notes.length; k++)
            for (int i = k * step; i < n; i++) {
                double t = (i - k * step) / 44100.0, w = 2 * Math.PI * notes[k] * t;
                s[i] += Math.min(1, t / 0.004) * Math.exp(-t * fade) * (Math.sin(w) + above * Math.sin(2 * w) * Math.exp(-t * fade) + above * 0.4 * Math.sin(2.76 * w) * Math.exp(-t * fade * 2));
            }
        byte[] b = new byte[n * 4];
        for (int i = 0; i < n; i++) {
            int v = (int) (Math.max(-1, Math.min(1, s[i] * 0.4 * Math.min(1, (n - i) / 1500.0))) * 32767);
            b[i * 4] = b[i * 4 + 2] = (byte) v;
            b[i * 4 + 1] = b[i * 4 + 3] = (byte) (v >> 8);
        }
        return b;
    }
}
