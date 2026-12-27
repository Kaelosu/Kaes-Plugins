#!/bin/sh
# Builds qol.jar from src/. Needs JDK 9+ (javac, jar); compiled for Java 8.
# Usage: ./build.sh [path/to/tsalem.jar]
set -e
cd "$(dirname "$0")"
CLIENT="${1:-tsalem.jar}"
[ -f "$CLIENT" ] || { echo "Can't find $CLIENT - pass the path to the client jar as the first argument."; exit 1; }
rm -rf build stage qol.jar
mkdir -p build stage/META-INF/services stage/res/paginae/qol
javac --release 8 -proc:none -encoding UTF-8 -nowarn -Xlint:-options -cp "$CLIENT${GL:+:$GL}" -d build src/haven/plugins/*.java
cp -r build/haven stage/
cp res/paginae/qol/*.res stage/res/paginae/qol/
cp res/silence.ogg stage/haven/plugins/
printf 'haven.plugins.QolPlugin\n' > stage/META-INF/services/haven.plugins.Plugin
jar --create --file qol.jar --no-manifest -C stage .
echo "Built qol.jar - copy it into your Salem/Plugins folder, and to ../downloads to share it."
