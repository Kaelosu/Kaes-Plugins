package haven.plugins;

import haven.*;
import haven.minimap.Marker;

import java.lang.reflect.Method;

/** Lies on the little map, for Alt+click and pointing there; all other clicks go through to it. */
final class RadarLittle extends Widget {
    private final RadarPlus plus;
    private final LocalMiniMap map;
    private Method at;
    private boolean took;

    RadarLittle(RadarPlus plus, LocalMiniMap map) {
        super(map.c, map.sz, map.parent);
        this.plus = plus;
        this.map = map;
        try {
            at = LocalMiniMap.class.getDeclaredMethod("getmarkerat", Coord.class);
            at.setAccessible(true);
        } catch (Exception e) {
            plus.once("NOTE\tnothing can be pointed at on the little map: " + e);
        }
        settle();
    }

    boolean fits(LocalMiniMap m) { return map == m && parent == m.parent; }

    /** Right over the map, wherever that is now. */
    private void settle() {
        c = map.c;
        sz = map.sz;
        if (map.next == this || map.parent != parent)
            return;
        synchronized (ui) {
            unlink();
            prev = map;
            next = map.next;
            if (map.next != null)
                map.next.prev = this;
            else
                parent.lchild = this;
            map.next = this;
        }
    }

    public void tick(double dt) {
        super.tick(dt);
        settle();
    }

    public void draw(GOut g) {}

    private Gob hit(Coord c) {
        try {
            Marker m = at == null ? null : (Marker) at.invoke(map, c);
            return m == null ? null : m.gob;
        } catch (Exception e) {
            return null;
        }
    }

    public boolean mousedown(Coord c, int button) {
        took = false;
        RadarPoint p = plus.point;
        if (p == null || !map.visible || !(p.picking && button == 1) && !RadarPoint.alt(ui, button))
            return false;
        Gob g = hit(c);
        /* beside everything, the map does what it always does */
        if (g == null)
            return false;
        p.got(g, ui.modshift);
        return took = true;
    }

    public boolean mouseup(Coord c, int button) {
        boolean t = took;
        took = false;
        return t;
    }
}
