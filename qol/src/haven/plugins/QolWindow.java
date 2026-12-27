package haven.plugins;

import haven.*;

/** The switches, in a window as the client itself has them. */
final class QolWindow extends Window {
    private static QolWindow open;

    static void toggle(UI ui) {
        if (open != null && open.ui == ui && open.parent != null && open.visible) {
            ui.destroy(open);
            return;
        }
        open = new QolWindow(ui.gui != null ? ui.gui : ui.root);
    }

    private int y;

    private QolWindow(Widget parent) {
        super(new Coord(300, 200), new Coord(280, 10), parent, "Quality of Life");
        justclose = true;
        head("Farm animals and turkeys");
        box("still", "Stand still (no animations)");
        head("Mute");
        for (String[] a : QolMute.ANIMALS)
            box("mute." + a[0], a[1]);
        head("Walls");
        box("extend", "Hide \"Extend\" on wall corners");
        new Label(new Coord(22, y), this, "Hold Shift when you click to see it");
        y += 20;
        pack();
    }

    private void head(String s) {
        if (y > 0)
            y += 8;
        new Label(new Coord(0, y), this, s);
        y += 20;
    }

    private void box(final String key, String s) {
        CheckBox b = new CheckBox(new Coord(8, y), this, s) {
            public void changed(boolean v) {
                Qol.set(key, v);
            }
        };
        b.a = Qol.on(key);
        y += Math.max(24, b.sz.y + 4);
    }

    public void destroy() {
        if (open == this)
            open = null;
        super.destroy();
    }
}
