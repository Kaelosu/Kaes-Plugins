# Quality of Life

Small switches for things that get on your nerves, for Custom Salem and Arcana. Version 1.0. Everything is off until you turn it on.

- **Farm animals and turkeys stand still.** No idle or walking animations. An animal that is knocked out still falls over.
- **Mute** crickets, turkeys, frogs and toads, or crows. Dangerous animals can't be muted.
- **Hide "Extend" on wall corners**, so you don't click it by accident. Hold Shift when you click to see it.

## Install

1. Close Salem completely.
2. Put `qol.jar` in `C:\Users\<your name>\Salem\Plugins`.
3. Start Salem. The "Quality of Life" button is in the action menu under **Xtended** (X); in Arcana it is in **Actions** (Alt+A), under **Unsorted**.

To remove it, close Salem and delete the jar. If something goes wrong, `qol.log` in the `Salem` folder usually says why.

## Build it yourself

`./build.sh path/to/tsalem.jar`, with JDK 9 or newer. If JOGL classes are missing: `GL=jogl-all.jar:gluegen-rt.jar ./build.sh path/to/tsalem.jar`.
