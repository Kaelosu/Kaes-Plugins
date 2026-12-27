#!/bin/sh
# Builds radarplus.jar from src/. Needs JDK 9+ (javac, jar); compiled for Java 8.
# Usage: ./build.sh [path/to/tsalem.jar]
set -e
cd "$(dirname "$0")"
CLIENT="${1:-tsalem.jar}"
[ -f "$CLIENT" ] || { echo "Can't find $CLIENT - pass the path to the client jar as the first argument."; exit 1; }
rm -rf build stage radarplus.jar
mkdir -p build stage/META-INF/services stage/res/paginae/add stage/res/paginae/radarplus
javac --release 8 -proc:none -encoding UTF-8 -nowarn -Xlint:-options -cp "$CLIENT${GL:+:$GL}" -d build src/haven/plugins/*.java
cp -r build/haven stage/
cp res/paginae/add/*.res stage/res/paginae/add/
cp res/paginae/radarplus/*.res stage/res/paginae/radarplus/
cp res/radarplus-names.txt res/radarplus-pictures.txt res/radarplus-sounds.txt stage/haven/plugins/
printf 'haven.plugins.RadarPlugin\n' > stage/META-INF/services/haven.plugins.Plugin
jar --create --file radarplus.jar --no-manifest -C stage .
echo "Built radarplus.jar - copy it into your Salem/Plugins folder, and to ../downloads to share it."
