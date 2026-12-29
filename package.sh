#!/bin/bash
set -eu
cd "$(dirname "$0")"
: "${ANDROID_JAR:?}" "${BUILD_TOOLS:?}" "${SIGN_KEY:?}" "${KEY_PASS:?}"
export PATH="$BUILD_TOOLS:$JAVA_HOME/bin:$PATH"
work=$(mktemp -d)
echo "$work"
mkdir "$work/classes" "$work/gen"
sed 's/<manifest /<manifest package="app.doneyet" android:versionCode="5" android:versionName="3.0" /' src/main/AndroidManifest.xml > "$work/AndroidManifest.xml"
aapt2 compile --dir src/main/res -o "$work/resources.zip"
aapt2 link -o "$work/app.apk" -I "$ANDROID_JAR" --manifest "$work/AndroidManifest.xml" --java "$work/gen" -A src/main/assets "$work/resources.zip"
javac -encoding UTF-8 --release 8 -classpath "$ANDROID_JAR" -d "$work/classes" "$work/gen/app/doneyet/R.java" src/main/java/app/doneyet/*.java
d8 --min-api 26 --lib "$ANDROID_JAR" --output "$work" "$work/classes/app/doneyet/"*.class
zip -qj "$work/app.apk" "$work/classes.dex"
zipalign -p -f 4 "$work/app.apk" "$work/aligned.apk"
if [ ! -f "$SIGN_KEY" ]; then
 keytool -genkeypair -keystore "$SIGN_KEY" -storepass:env KEY_PASS -keypass:env KEY_PASS -alias doneyet -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=DoneYet Local'
fi
apksigner sign --ks "$SIGN_KEY" --ks-pass env:KEY_PASS --out "$work/DoneYet.apk" "$work/aligned.apk"
apksigner verify --verbose --print-certs "$work/DoneYet.apk"
zipalign -c -p 4 "$work/DoneYet.apk"
cp "$work/DoneYet.apk" ./DoneYet.apk
