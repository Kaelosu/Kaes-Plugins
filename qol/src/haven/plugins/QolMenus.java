package haven.plugins;

import haven.*;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Takes the "Extend" options out of the menu of a wall's corner. Shift while clicking leaves them in. */
final class QolMenus {
    private final Field opts;
    private final Method place;
    private FlowerMenu last;

    QolMenus() {
        Field f = null;
        Method m = null;
        try {
            f = FlowerMenu.class.getDeclaredField("opts");
            f.setAccessible(true);
            for (Method k : FlowerMenu.class.getDeclaredMethods())
                if (k.getName().startsWith("organize") && k.getParameterTypes().length == 1) {
                    k.setAccessible(true);
                    m = k;
                }
        } catch (Exception e) {
            Qol.once("NOTE\tmenus can't be changed in this client: " + e);
        }
        opts = f;
        place = m;
    }

    static boolean extend(String option) {
        String s = option.trim().toLowerCase(Locale.ROOT);
        return s.equals("extend") || s.startsWith("extend ");
    }

    void look(UI ui) throws Exception {
        if (opts == null)
            return;
        FlowerMenu m = find(ui.root);
        if (m == last || m == null) {
            last = m;
            return;
        }
        last = m;
        FlowerMenu.Petal[] was = (FlowerMenu.Petal[]) opts.get(m);
        if (was == null)
            return;
        List<FlowerMenu.Petal> stay = new ArrayList<FlowerMenu.Petal>();
        StringBuilder names = new StringBuilder();
        for (FlowerMenu.Petal p : was) {
            names.append(names.length() == 0 ? "" : ", ").append(p.name);
            if (!extend(p.name))
                stay.add(p);
        }
        /* what else a corner's menu says, should the game call it something else */
        if (names.toString().toLowerCase(Locale.ROOT).matches(".*(extend|north|south|east|west).*"))
            Qol.once("MENU\t" + names);
        if (stay.size() == was.length || !Qol.on("extend") || ui.modshift)
            return;
        for (FlowerMenu.Petal p : was)
            if (!stay.contains(p))
                ui.destroy(p);
        FlowerMenu.Petal[] now = stay.toArray(new FlowerMenu.Petal[0]);
        opts.set(m, now);
        if (now.length == 0)
            m.choose(null);
        else if (place != null)
            place.invoke(null, (Object) now);
    }

    private static FlowerMenu find(Widget in) {
        for (Widget w = in.lchild; w != null; w = w.prev) {
            if (w instanceof FlowerMenu)
                return (FlowerMenu) w;
            if (w instanceof GameUI) {
                FlowerMenu m = find(w);
                if (m != null)
                    return m;
            }
        }
        return null;
    }
}
