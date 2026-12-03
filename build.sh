#!/usr/bin/env bash
# Builds earcfix.apk without Gradle: aapt2 + javac + d8 + apksigner.
# Needs JDK 17+ and Android SDK with build-tools;34.0.0 and platforms;android-34.
#   ANDROID_HOME  path to the Android SDK            (required)
#   KEYSTORE      signing keystore (default: ./release.jks, created if missing)
#   KS_PASS       keystore password (default: android)
set -euo pipefail
: "${ANDROID_HOME:?set ANDROID_HOME to your Android SDK}"
BT="$ANDROID_HOME/build-tools/34.0.0"; AJ="$ANDROID_HOME/platforms/android-34/android.jar"
KEYSTORE="${KEYSTORE:-release.jks}"; KS_PASS="${KS_PASS:-android}"
cd "$(dirname "$0")"; rm -rf out; mkdir -p out/classes out/dex
"$BT/aapt2" link -o out/base.apk -I "$AJ" --manifest app/AndroidManifest.xml --min-sdk-version 29 --target-sdk-version 33
javac --release 11 -classpath "$AJ" -d out/classes $(find app/src -name '*.java')
"$BT/d8" --lib "$AJ" --min-api 29 --output out/dex $(find out/classes -name '*.class')
cp out/base.apk out/unsigned.apk
python3 -c "import zipfile;zipfile.ZipFile('out/unsigned.apk','a').write('out/dex/classes.dex','classes.dex')"
"$BT/zipalign" -f 4 out/unsigned.apk out/aligned.apk
[ -f "$KEYSTORE" ] || keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KS_PASS" -keypass "$KS_PASS" -alias k -keyalg RSA -keysize 2048 -validity 10000 -dname CN=earcfix >/dev/null
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --out earcfix.apk out/aligned.apk
echo "built $(pwd)/earcfix.apk"
