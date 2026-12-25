package haven.plugins;

import haven.UI;

/** The menu button that makes the next click put a thing on the radar. */
final class RadarPointPlugin extends Plugin {
    @Override
    public void execute(UI ui) {
        RadarPlus p = RadarPlus.of(ui);
        if (p != null)
            p.pick(false);
    }
}
