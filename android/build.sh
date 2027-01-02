#!/bin/bash
# Debian/Ubuntu: apt install aapt apksigner zipalign dalvik-exchange libandroid-23-java default-jdk
set -e; cd "$(dirname "$0")"
J=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf bin; mkdir -p bin/c
javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath $J -d bin/c src/com/gt7dash/direct/*.java
dalvik-exchange --dex --min-sdk-version=23 --output=bin/classes.dex bin/c
aapt package -f -M AndroidManifest.xml -S res -A assets -I $J -0 arsc -F bin/u.apk
(cd bin && zip -q u.apk classes.dex)
zipalign -f -p 4 bin/u.apk bin/a.apk
[ -f gt7dash.keystore ] || keytool -genkeypair -keystore gt7dash.keystore -storepass gt7dash -keypass gt7dash -alias gt7 -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=GT7 Dashboard"
apksigner sign --ks gt7dash.keystore --ks-pass pass:gt7dash --out GT7-Dashboard.apk bin/a.apk
apksigner verify -v GT7-Dashboard.apk
