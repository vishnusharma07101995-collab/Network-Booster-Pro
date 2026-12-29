#!/bin/sh
# बिना Gradle के APK बनाता है। Ubuntu/Debian पर:
#   sudo apt-get install android-sdk-platform-23 aapt apksigner zipalign dalvik-exchange default-jdk
set -eu
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
KEYSTORE=${KEYSTORE:-debug.keystore}
rm -rf build && mkdir -p build/classes build/test build/gen

javac -encoding utf-8 -d build/test app/src/main/java/com/vishnu/networkbooster/Logic.java tests/LogicTest.java
java -cp build/test com.vishnu.networkbooster.LogicTest

# पुराना aapt package नाम और SDK version manifest/flags से लेता है
aapt package -f -m -J build/gen -M app/src/main/AndroidManifest.xml -S app/src/main/res -I "$JAR" \
    --min-sdk-version 26 --target-sdk-version 34 --version-code 1 --version-name 1.0 \
    -F build/app.unaligned.apk
javac -encoding utf-8 --release 8 -cp "$JAR" -d build/classes $(find app/src/main/java build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/classes
(cd build && aapt add app.unaligned.apk classes.dex >/dev/null)
zipalign -f 4 build/app.unaligned.apk build/app.aligned.apk
[ -f "$KEYSTORE" ] || keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android \
    -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Network Booster Pro Debug"
apksigner sign --ks "$KEYSTORE" --ks-pass pass:android --out build/NetworkBoosterPro.apk build/app.aligned.apk
apksigner verify build/NetworkBoosterPro.apk
echo "APK: build/NetworkBoosterPro.apk"
