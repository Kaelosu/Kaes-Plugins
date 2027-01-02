# Radar Plus

A better minimap radar for Custom Salem. **[Download radarplus.jar](https://github.com/Kaelosu/Kaes-Plugins/raw/main/downloads/radarplus.jar)**, version 1.7 ([changes](CHANGELOG.md)).

![Editing a lean-to in the Radar window](pictures/edit.png)

## Features

- **Shows what state things are in.** Lean-tos show as claimed or unclaimed, smelters, kilns and other fires as lit or unlit, berry bushes with or without berries, gates open or shut, drying frames, hay and boards dry or not, fields ripe or growing, animals alive or dead. Players, NPCs and mannequins each get their own marker.
- **Fruit trees only when they have fruit.** One switch in the "Fruit" group hides every fruit tree with nothing on it.
- **Edit your radar in the game.** Search the list, turn things or whole groups on and off, and change names, colors and shapes. No more editing `radar.xml` by hand.
- **Different looks for each state.** Each state can have its own name, color, shape, picture and sound, or be hidden. A new one starts as a copy of the thing itself.
- **Make it yours.** Every group, thing and look can have its own size, border color and sound. Use any of the game's pictures as an icon, with a border around it or in a circle, square or diamond, with or without the small colored dot.
- **Sounds.** Give something a sound and it rings when one comes into view, or when it changes, such as a smelter going out. Use one of the plugin's own or about 200 of the game's, set how loud each one is, and give each color of your kin list a sound or none. Things, or only their borders, can also blink while you are near them.
- **Add things three ways.** Alt+click an object in the world or on the minimap, use "Point at something" and click it (Shift+click for several), or pick from what is near you or by name.
- **Keeps your list.** Your `radar.xml` is used as it is. A backup is saved the first time.

![The switch for fruit trees](pictures/fruit.png)

![Pointing at something in the world](pictures/point.png)

![Choosing a picture](pictures/pictures.png)

## Install

1. Close Salem completely.
2. Put `radarplus.jar` in `C:\Users\<your name>\Salem\Plugins`. Create the folder if it isn't there.
3. Start Salem.

## Where to find it

- **Custom Salem:** in the action menu at the bottom right, under **Xtended** (X).
- **Arcana:** open **Actions** (Alt+A), then **Unsorted**. You can drag the buttons onto an action bar.

## Good to know

- Alt+click normally points an object out in chat. With this plugin it adds the object to your radar instead. Under "Settings" in the Radar window you can have it open the object's settings instead, or as well. With both switches off, Alt+click works as it did before.
- To remove the plugin, close Salem and delete the jar. To get your old list back too, delete `radar.xml` in the `Salem` folder and rename `radar.xml.before-radarplus` to `radar.xml`.
- If something goes wrong, `radarplus.log` in the `Salem` folder usually says why.

## Build it yourself

You need a JDK, version 9 or newer, and the jar of your client:

    ./build.sh path/to/tsalem.jar

This makes `radarplus.jar`. If the compiler says that JOGL classes are missing, name those jars too: `GL=jogl-all.jar:gluegen-rt.jar ./build.sh path/to/tsalem.jar`.

The code is in `src/haven/plugins`. It starts in `RadarPlugin`; `RadarFacts` decides what state a thing is in, `RadarBook` holds the list, and `RadarWindow` is the window. The programs in `test` run it inside the real client and need the game's files; `PointTry` also needs a test scene that isn't in this repository.
