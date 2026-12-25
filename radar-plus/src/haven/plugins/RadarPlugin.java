package haven.plugins;

import haven.Glob;
import haven.Resource;
import haven.UI;

import java.lang.reflect.Field;

/** Radar Plus: things look as they are on the map (claimed, lit, NPC), and the list is edited in the game. */
public class RadarPlugin extends Plugin {
    @Override
    public void load(UI ui) {
        try {
            RadarPlus.start(ui);
        } catch (Throwable t) {
            RadarPlus.log0("ERROR\tcouldn't start: " + t);
        }
        if (ui != null && ui.sess != null && ui.sess.glob != null) {
            button(ui.sess.glob, "window", "radarplus", this);
            button(ui.sess.glob, "point", "radarpoint", new RadarPointPlugin());
        }
    }

    /**
     * Puts a button into the menu's folder for plugins. A button's file can only name a folder along with its version, and
     * the client refuses the button if the folder is there already in another version; so the file names none, and it is
     * put in here. They aren't called paginae/add/..., as the Actions window of the Arcana client leaves those out. A button that isn't whole never gets to the menu, which would stop the game.
     */
    private static void button(Glob glob, String res, String key, Plugin p) {
        try {
            Resource r = Resource.load("paginae/radarplus/" + res), folder = Resource.load("paginae/act/add");
            r.loadwait();
            folder.loadwait();
            Resource.AButton b = r.layer(Resource.action);
            if (b == null || r.layer(Resource.imgc) == null || folder.layer(Resource.action) == null)
                throw new RuntimeException("not whole");
            Field f = Resource.AButton.class.getDeclaredField("parent");
            f.setAccessible(true);
            f.set(b, folder);
            XTendedPaginae.registerPlugin(key, p);
            glob.paginae.add(glob.paginafor(r));
        } catch (Throwable t) {
            RadarPlus.log0("NOTE\tno menu button " + key + ": " + t);
        }
    }

    @Override
    public void execute(UI ui) {
        RadarWindow.toggle(ui);
    }
}
