#!/usr/bin/env bash
set -e
SDK="$HOME/android-sdk"
BT="$SDK/build-tools/33.0.2"
AJ="$SDK/platforms/android-33/android.jar"
cd "$(dirname "$0")"
: "${WATCHDESK_STORE_PASS:?请先 export WATCHDESK_STORE_PASS}"
KEY_PASS="${WATCHDESK_KEY_PASS:-$WATCHDESK_STORE_PASS}"
export JAVA_HOME="$HOME/jdk17"
export PATH="$JAVA_HOME/bin:$PATH"

rm -rf build
mkdir -p build/gen build/classes build/dex

echo "[1/6] aapt2 compile"
"$BT/aapt2" compile --dir res -o build/res.zip

echo "[2/6] aapt2 link"
"$BT/aapt2" link -o build/base.apk -I "$AJ" \
  --manifest AndroidManifest.xml -R build/res.zip \
  --java build/gen --auto-add-overlay \
  --min-sdk-version 21 --target-sdk-version 33

echo "[3/6] javac"
javac --release 8 -nowarn -Xlint:none -classpath "$AJ" \
  -d build/classes $(find src build/gen -name '*.java')

echo "[4/6] dex"
(cd build/classes && jar cf ../classes.jar .)
"$BT/d8" --min-api 21 --lib "$AJ" --output build/dex build/classes.jar

echo "[5/6] package"
cp build/base.apk build/unaligned.apk
cp build/dex/classes.dex build/classes.dex
(cd build && zip -q unaligned.apk classes.dex)
"$BT/zipalign" -f 4 build/unaligned.apk build/aligned.apk

echo "[6/6] sign"
if [ ! -f keystore.jks ]; then
  keytool -genkeypair -keystore keystore.jks -alias watchdesk -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass "$WATCHDESK_STORE_PASS" -keypass "$KEY_PASS" \
    -dname "CN=WatchDesk, OU=Personal, O=WatchDesk, L=Baoji, ST=Shaanxi, C=CN" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks keystore.jks --ks-pass pass:"$WATCHDESK_STORE_PASS" --key-pass pass:"$KEY_PASS" \
  --out WatchDesk.apk build/aligned.apk

echo "OK -> WatchDesk.apk"
ls -lh WatchDesk.apk
