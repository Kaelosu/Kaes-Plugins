package haven.plugins;

import haven.*;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

/** Sits unseen in the window and sees to it, picture by picture, that what is switched on is so. */
final class Qol extends Widget {
    static final String VERSION = "1.0";
    private static final Set<String> said = new HashSet<String>();

    private final QolStill still = new QolStill();
    private final QolMute mute = new QolMute();
    private final QolMenus menus = new QolMenus();

    static void start(UI ui) {
        for (Widget w = ui.root.child, n; w != null; w = n) {
            n = w.next;
            if (w.getClass().getName().equals(Qol.class.getName()))
                ui.destroy(w);
        }
        new Qol(ui.root);
        log("START\tQuality of Life " + VERSION + " " + settings());
    }

    private Qol(Widget parent) { super(Coord.z, Coord.z, parent); }

    public void tick(double dt) {
        super.tick(dt);
        try {
            mute.look();
        } catch (Exception e) {
            once("ERROR\tsounds: " + e);
        }
        try {
            menus.look(ui);
        } catch (Exception e) {
            once("ERROR\tmenus: " + e);
        }
        try {
            if (ui.sess != null && ui.sess.glob != null)
                still.look(ui.sess.glob.oc);
        } catch (Exception e) {
            once("ERROR\tanimals: " + e);
        }
    }

    /** The files of the game stay loaded after this window is gone. */
    public void destroy() {
        mute.all(false);
        super.destroy();
    }

    /* ---- settings ---- */

    private static Properties settings;

    private static synchronized Properties settings() {
        if (settings == null) {
            settings = new Properties();
            try (InputStream in = new FileInputStream(new File(Config.userhome, "qol.properties"))) {
                settings.load(in);
            } catch (IOException | IllegalArgumentException e) {
                /* none yet */
            }
        }
        return settings;
    }

    static boolean on(String k) { return "on".equals(settings().getProperty(k)); }

    static synchronized void set(String k, boolean v) {
        settings().setProperty(k, v ? "on" : "off");
        try (OutputStream o = new FileOutputStream(new File(Config.userhome, "qol.properties"))) {
            settings().store(o, "Quality of Life");
        } catch (IOException e) {
            once("ERROR\tthe settings weren't saved: " + e);
        }
    }

    /* ---- log ---- */

    static synchronized void once(String s) {
        if (said.size() < 300 && said.add(s))
            log(s);
    }

    static synchronized void log(String s) {
        File f = new File(Config.userhome, "qol.log");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f, f.length() < 500000), "UTF-8")) {
            w.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + "\t" + s + "\r\n");
        } catch (IOException e) {
        }
    }
}
