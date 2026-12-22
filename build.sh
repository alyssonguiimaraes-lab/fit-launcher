#!/usr/bin/env bash
# Compila o Fit Launcher sem Gradle: aapt2 + javac + d8 + zipalign + apksigner.
# Requer JDK 17 e Android SDK com platforms;android-33 e build-tools;33.0.2.
# Uso: JAVA_HOME=... ANDROID_HOME=... ./build.sh
set -euo pipefail
cd "$(dirname "$0")"

JAVA_HOME="${JAVA_HOME:-$PWD/tools/jdk17}"
ANDROID_HOME="${ANDROID_HOME:-$PWD/tools/android-sdk}"
BT="$ANDROID_HOME/build-tools/33.0.2"
ANDROID_JAR="$ANDROID_HOME/platforms/android-33/android.jar"
export JAVA_HOME
PATH="$JAVA_HOME/bin:$PATH"

rm -rf build && mkdir -p build/gen build/classes build/dex

# 1. Recursos
"$BT/aapt2" compile --dir app/src/main/res -o build/res.zip
"$BT/aapt2" link -o build/unsigned.apk \
  -I "$ANDROID_JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  --java build/gen \
  --min-sdk-version 23 --target-sdk-version 33 \
  --version-code 36 --version-name 6.5.6 \
  build/res.zip

# 2. Código Java -> .class (bytecode Java 8, compatível com Android antigo)
find app/src/main/java build/gen -name '*.java' > build/sources.txt
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -d build/classes @build/sources.txt

# 3. .class -> classes.dex
"$BT/d8" --min-api 23 --lib "$ANDROID_JAR" --output build/dex \
  $(find build/classes -name '*.class')

# 4. Junta o dex no APK, alinha e assina (chave debug local)
cd build/dex && zip -q ../unsigned.apk classes.dex && cd ../..
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk

if [ ! -f debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Fit Launcher Debug,O=Alysson,C=BR"
fi
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android \
  --key-pass pass:android --out FitLauncher-v6.5.6.apk build/aligned.apk

echo "OK: $(pwd)/FitLauncher-v6.5.6.apk"
