#!/bin/bash
# Firma los APK de release con la clave propia, rotando desde la clave de depuración para que se
# instalen encima de las versiones anteriores. Uso: ./gradlew assembleRelease && scripts/sign-release.sh
#
# Necesita SKALD_KEYSTORE y SKALD_KEYSTORE_PASSWORD (en el entorno o en ~/.gradle/gradle.properties) y la
# clave de depuración con la que se publicó hasta la 0.4.1. Salida: app/build/outputs/apk/signed/
# Con dos argumentos (carpeta de entrada y de salida) firma otros APK de la app.
set -euo pipefail
cd "$(dirname "$0")/.."

prop() { sed -n "s/^$1=//p" "$HOME/.gradle/gradle.properties" 2>/dev/null | tail -1; }
KS=${SKALD_KEYSTORE:-$(prop SKALD_KEYSTORE)}
export SKALD_PW=${SKALD_KEYSTORE_PASSWORD:-$(prop SKALD_KEYSTORE_PASSWORD)}
[ -f "$KS" ] && [ -n "$SKALD_PW" ] || { echo "Falta SKALD_KEYSTORE o SKALD_KEYSTORE_PASSWORD" >&2; exit 1; }
OLD_KS=${SKALD_OLD_KEYSTORE:-$HOME/.android/debug.keystore}
[ -f "$OLD_KS" ] || { echo "Falta la clave anterior: $OLD_KS" >&2; exit 1; }
LINEAGE=$(dirname "$KS")/skald.lineage

SDK=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties)}
APKSIGNER=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)/apksigner

OLD=(--ks "$OLD_KS" --ks-pass pass:android --ks-key-alias androiddebugkey)
NEW=(--ks "$KS" --ks-pass env:SKALD_PW --ks-key-alias skald)

# La primera vez: la clave antigua certifica a la nueva. La antigua pierde la capacidad de volver atrás.
[ -f "$LINEAGE" ] || "$APKSIGNER" rotate --out "$LINEAGE" --old-signer "${OLD[@]}" --new-signer "${NEW[@]}"

IN=${1:-app/build/outputs/apk/release}
OUT=${2:-app/build/outputs/apk/signed}
rm -rf "$OUT" && mkdir -p "$OUT"
for apk in "$IN"/*.apk; do
    out=$OUT/$(basename "$apk")
    # rotation-min-sdk-version 28: sin él, la clave nueva solo se aplicaría desde Android 13.
    "$APKSIGNER" sign "${OLD[@]}" --next-signer "${NEW[@]}" --lineage "$LINEAGE" --rotation-min-sdk-version 28 --out "$out" "$apk"
    "$APKSIGNER" verify "$out"
    rm -f "$out.idsig"
    echo "firmado: $out"
done
