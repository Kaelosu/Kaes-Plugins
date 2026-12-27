package haven.plugins;

import haven.Glob;
import haven.Resource;
import haven.UI;

import java.lang.reflect.Field;

/** Quality of Life: small switches for things that get on one's nerves. */
public class QolPlugin extends Plugin {
    @Override
    public void load(UI ui) {
        try {
            Qol.start(ui);
        } catch (Throwable t) {
            Qol.log("ERROR\tcouldn't start: " + t);
        }
        if (ui == null || ui.sess == null || ui.sess.glob == null)
            return;
        /* The button's file names no folder: one that named another version of the folder than the client has would stop the game. */
        try {
            Glob glob = ui.sess.glob;
            Resource r = Resource.load("paginae/qol/window"), folder = Resource.load("paginae/act/add");
            r.loadwait();
            folder.loadwait();
            Resource.AButton b = r.layer(Resource.action);
            if (b == null || r.layer(Resource.imgc) == null || folder.layer(Resource.action) == null)
                throw new RuntimeException("not whole");
            Field f = Resource.AButton.class.getDeclaredField("parent");
            f.setAccessible(true);
            f.set(b, folder);
            XTendedPaginae.registerPlugin("qol", this);
            glob.paginae.add(glob.paginafor(r));
        } catch (Throwable t) {
            Qol.log("NOTE\tno menu button: " + t);
        }
    }

    @Override
    public void execute(UI ui) {
        QolWindow.toggle(ui);
    }
}
