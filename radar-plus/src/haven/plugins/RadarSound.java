package haven.plugins;

import haven.Audio;

import java.util.HashMap;
import java.util.Map;

/** Short sounds, made here: 44100 Hz, 16 bits, two channels, as the client plays. */
final class RadarSound {
    private RadarSound() {
    }

    static final String[] NAMES = {"Ping", "Chime", "Two notes up", "Two notes down", "Three notes", "Bell", "Knock", "Alarm"};
    static final String[] LOUD = {"off", "quiet", "normal", "loud"};
    private static final double[] VOLUME = {0, 0.35, 0.8, 1.5};
    private static final Map<String, byte[]> made = new HashMap<String, byte[]>();

    static String loud() { return RadarPlus.setting("sounds", "normal"); }

    /** False if there is no sound of that name. */
    static boolean play(String name) {
        byte[] b = of(name);
        if (b == null)
            return false;
        double v = VOLUME[2];
        for (int i = 0; i < LOUD.length; i++)
            if (LOUD[i].equals(loud()))
                v = VOLUME[i];
        if (v > 0)
            try {
                Audio.play(b, v, 1.0);
            } catch (Throwable t) {
                RadarPlus.log0("NOTE\tno sound: " + t);
            }
        return true;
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
