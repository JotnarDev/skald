#!/bin/bash
# Regenera el perfil de arranque en UN dispositivo: scripts/baseline-profile.sh <serie>
# (las tareas de Gradle lo harían en todos los conectados). Mejor un emulador con cuentas de prueba ya
# puestas, para que recorra pantallas con contenido. Android 13 o posterior.
set -euo pipefail
cd "$(dirname "$0")/.."
[ $# -eq 1 ] || { echo "Uso: $0 <serie de adb>" >&2; exit 1; }
SDK=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties)}
A=("$SDK/platform-tools/adb" -s "$1")
ABI=$("${A[@]}" shell getprop ro.product.cpu.abi | tr -d '\r')

./gradlew -q :app:assembleNonMinifiedRelease :baselineprofile:assembleNonMinifiedRelease

APK=app/build/outputs/apk/nonMinifiedRelease/app-$ABI-nonMinifiedRelease.apk
# Con la clave propia a mano se firma igual que las releases, para no tener que desinstalar la app.
if grep -qs '^SKALD_KEYSTORE=' "$HOME/.gradle/gradle.properties"; then
    tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
    mkdir "$tmp/in" && cp "$APK" "$tmp/in/"
    scripts/sign-release.sh "$tmp/in" "$tmp/out" >/dev/null
    APK=$tmp/out/$(basename "$APK")
fi
"${A[@]}" install -r "$APK"
"${A[@]}" install -r -t baselineprofile/build/outputs/apk/nonMinifiedRelease/baselineprofile-nonMinifiedRelease.apk

OUT=/sdcard/Android/media/dev.jotnar.skald.baselineprofile
"${A[@]}" shell "rm -rf $OUT && mkdir -p $OUT"
"${A[@]}" shell am instrument -w -e androidx.benchmark.enabledRules BaselineProfile \
    dev.jotnar.skald.baselineprofile/androidx.test.runner.AndroidJUnitRunner

DEST=app/src/release/generated/baselineProfiles
mkdir -p "$DEST"
# El recorrido cuenta para el arranque, así que la librería da un solo archivo que vale para los dos.
"${A[@]}" pull "$OUT/Generator_startupAndBrowsing-startup-prof.txt" "$DEST/baseline-prof.txt"
cp "$DEST/baseline-prof.txt" "$DEST/startup-prof.txt"
"${A[@]}" uninstall dev.jotnar.skald.baselineprofile
wc -l "$DEST"/*.txt
