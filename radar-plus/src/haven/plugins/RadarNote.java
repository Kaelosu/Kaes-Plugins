package haven.plugins;

import haven.*;

/** Says for a few seconds what was put on the radar, with a way to change it or take it back. */
final class RadarNote extends Widget {
    private static RadarNote now;
    private final RadarPlus plus;
    private final String text, undo;
    private final RadarXml.Node n;
    private double left = 7;
    private boolean gone, over;
    private int edit = -1, back = -1, mx = -1;

    /** Undo: the list as it was, or null. */
    static void say(RadarPlus plus, String text, RadarXml.Node n, String undo) {
        if (now != null)
            now.gone = true;
        Widget in = plus.ui.gui != null ? plus.ui.gui : plus.ui.root;
        now = new RadarNote(in, plus, text, n, undo);
    }

    private RadarNote(Widget in, RadarPlus plus, String text, RadarXml.Node n, String undo) {
        super(Coord.z, new Coord(1, 34), in);
        this.plus = plus;
        this.text = text;
        this.n = n;
        this.undo = undo;
        int x = 14 + RadarWindow.wide(text) + 18;
        if (n != null) {
            edit = x;
            x += RadarWindow.wide("Change it") + 18;
        }
        if (undo != null) {
            back = x;
            x += RadarWindow.wide("Undo") + 18;
        }
        sz = new Coord(x, 34);
        c = new Coord((in.sz.x - x) / 2, 112);
    }

    public void tick(double dt) {
        super.tick(dt);
        if (!over)
            left -= dt;
        if (left <= 0 || gone)
            ui.destroy(this);
    }

    public void draw(GOut g) {
        RadarWindow.plate(g, 0, 0, sz.x, sz.y);
        RadarWindow.write(g, text, RadarWindow.TEXT, 14, 17);
        if (edit >= 0)
            RadarWindow.write(g, "Change it", at(mx, edit, back >= 0 ? back : sz.x) ? RadarWindow.TEXT : RadarWindow.TEAL, edit, 17);
        if (back >= 0)
            RadarWindow.write(g, "Undo", at(mx, back, sz.x) ? RadarWindow.TEXT : RadarWindow.TEAL, back, 17);
    }

    private static boolean at(int x, int from, int to) { return x >= from - 8 && x < to - 8; }

    public void mousemove(Coord c) {
        over = c.x >= 0 && c.y >= 0 && c.x < sz.x && c.y < sz.y;
        mx = over ? c.x : -1;
    }

    public boolean mousedown(Coord c, int button) {
        if (edit >= 0 && at(c.x, edit, back >= 0 ? back : sz.x))
            RadarWindow.show(ui, n);
        else if (back >= 0 && at(c.x, back, sz.x))
            plus.back(undo);
        gone = true;
        return true;
    }

    public boolean mouseup(Coord c, int button) { return true; }
}
