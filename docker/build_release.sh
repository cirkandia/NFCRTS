#!/usr/bin/env bash
set -euo pipefail

mkdir -p keystore
if [ ! -f keystore/nfcrts-release.jks ] || [ ! -f keystore/signing.properties ]; then
  PASS="$(head -c 32 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 24)"
  rm -f keystore/nfcrts-release.jks
  keytool -genkeypair \
    -keystore keystore/nfcrts-release.jks \
    -alias nfcrts \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -storepass "$PASS" \
    -keypass "$PASS" \
    -dname "CN=NFCRTS Personal, OU=Experimental, O=Private, L=Local, ST=Local, C=CO"
  printf 'storeFile=nfcrts-release.jks\nstorePassword=%s\nkeyAlias=nfcrts\nkeyPassword=%s\n' "$PASS" "$PASS" > keystore/signing.properties
  echo "Keystore privado generado en keystore/nfcrts-release.jks"
fi

# Ejecutar pruebas y compilación release de forma secuencial para mantener bajo uso de RAM en Docker
gradle testDebugUnitTest --rerun-tasks --no-daemon --max-workers=2
gradle assembleRelease --no-daemon --max-workers=2

APK="app/build/outputs/apk/release/app-release.apk"
echo "=== APKSIGNER ==="
/opt/android-sdk/build-tools/35.0.0/apksigner verify --verbose "$APK"

echo "=== PERMISSIONS ==="
/opt/android-sdk/build-tools/35.0.0/aapt2 dump permissions "$APK"

echo "=== SECURITY FLAGS ==="
/opt/android-sdk/build-tools/35.0.0/aapt2 dump badging "$APK" | grep -E "package:|sdkVersion:|targetSdkVersion:|application:|application-debuggable" || true
if /opt/android-sdk/build-tools/35.0.0/aapt2 dump badging "$APK" | grep -qi "application-debuggable"; then
  echo "ERROR: APK IS DEBUGGABLE"
  exit 1
else
  echo "OK: NOT DEBUGGABLE"
fi
