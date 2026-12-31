#!/bin/bash
set -e
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/gen build/classes
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I $JAR
javac -nowarn --release 8 -d build/stubs stubs/android/app/WallpaperColors.java -cp $JAR
javac -nowarn -encoding utf-8 --release 8 -cp $JAR:build/stubs -d build/classes src/com/presente/app/*.java build/gen/com/presente/app/R.java
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/classes
aapt package -f -0 arsc -0 jpg --min-sdk-version 26 --target-sdk-version 34 -M AndroidManifest.xml -S res -A assets -I $JAR -F build/u.apk
(cd build && aapt add u.apk classes.dex >/dev/null)
zipalign -f 4 build/u.apk build/a.apk
# La firma y su clave no van al repositorio.
: "${CLAVE:?falta la clave de la firma}"
apksigner sign --ks presente.keystore --ks-pass env:CLAVE --out Presente.apk build/a.apk
