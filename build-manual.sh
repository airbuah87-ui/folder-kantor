#!/bin/bash
# Folder Kantor PoC — MANUAL APK build (no Gradle daemon).
#
# Why manual: this VM's sandbox blocks loopback TCP for JVM processes
# (Muse permission "other_tcp: Deny"), and the Gradle daemon needs exactly
# that (client JVM <-> daemon JVM over 127.0.0.1). Gradle therefore fails
# with "Could not receive a message from the daemon". This script does the
# same steps AGP does, with the raw tools: kotlinc, aapt2, d8, zipalign,
# apksigner. When the sandbox gate is lifted, ./gradlew assembleDebug is
# the supported build (see README.md).
set -euo pipefail
cd "$(dirname "$0")"

source ~/workspace/android-sdk/env.sh
SDK="$ANDROID_HOME"
AAPT="$SDK/build-tools/34.0.0/aapt2"
D8="$SDK/build-tools/35.0.1/d8"          # 34.0.0 NPE-crashes on appcompat 1.7.0
ZIPALIGN="$SDK/build-tools/34.0.0/zipalign"
APKSIGNER="$SDK/build-tools/34.0.0/apksigner"
KOTLINC="$SDK/kotlin-compiler-2.0.20/kotlinc/bin/kotlinc"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
DEPS="manual-deps"

OUT="manual-build"
rm -rf "$OUT"; mkdir -p "$OUT/compiled-res" "$OUT/gen" "$OUT/classes" "$OUT/dex" "$OUT/aar"

# 1. Extract AARs (classes.jar + res/ + manifest package) -------------------
echo "== extract AARs =="
LIB_PKGS=""
LIB_FLATS=()
LIB_JARS=()
while IFS=: read -r g a v ext; do
  # Stdlib comes from the Kotlin compiler itself (2.0.20), not the closure's
  # older 1.8.x stdlib — mixing both would duplicate classes in the dex.
  case "$g:$a" in
    org.jetbrains.kotlin:kotlin-stdlib|org.jetbrains.kotlin:kotlin-stdlib-common|org.jetbrains.kotlin:kotlin-stdlib-jdk7|org.jetbrains.kotlin:kotlin-stdlib-jdk8)
      continue ;;
    # androidx.annotation:annotation is metadata-only (commonMain); the real
    # classes live in annotation-jvm.
    androidx.annotation:annotation) continue ;;
  esac
  [ "$ext" = "aar" ] || { [ "$ext" = "jar" ] && LIB_JARS+=("$DEPS/$g/$a/$v/$a-$v.jar"); continue; }
  d="$OUT/aar/$a"
  mkdir -p "$d"
  unzip -q -o "$DEPS/$g/$a/$v/$a-$v.aar" -d "$d"
  LIB_JARS+=("$d/classes.jar")
  # AAR manifests (AGP 8) are plain-text XML: package is readable directly.
  pkg=$(grep -oE 'package="[^"]+"' "$d/AndroidManifest.xml" 2>/dev/null | head -1 | sed -E 's/package="([^"]+)"/\1/' || true)
  [ -n "$pkg" ] && LIB_PKGS="$LIB_PKGS:$pkg"
  if [ -d "$d/res" ]; then
    "$AAPT" compile --dir "$d/res" -o "$OUT/compiled-res/$a.zip" 2>/dev/null
    LIB_FLATS+=("$OUT/compiled-res/$a.zip")
  fi
done < manual-deps.txt
LIB_PKGS="${LIB_PKGS#:}"
echo "lib packages: $LIB_PKGS"
echo "lib jars: ${#LIB_JARS[@]}"

# 2. Compile app resources ----------------------------------------------------
echo "== aapt2 compile (app res) =="
"$AAPT" compile --dir app/src/main/res -o "$OUT/compiled-res/app.zip"

# 3. Link ---------------------------------------------------------------------
echo "== aapt2 link =="
# aapt2 link needs a 'package' attribute, which AGP 8 projects omit from the
# source manifest (namespace lives in build.gradle.kts). Inject it into a
# link-time copy only; the source manifest stays Gradle-clean.
sed 's|<manifest |<manifest package="id.magang.folderkantor" |' \
  app/src/main/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
LINK_ARGS=(
  -o "$OUT/app-unaligned.apk"
  --manifest "$OUT/AndroidManifest.xml"
  -I "$ANDROID_JAR"
  --min-sdk-version 26 --target-sdk-version 34
  --version-code 11 --version-name 0.6.4-poc
  --java "$OUT/gen"
  --auto-add-overlay
)
[ -n "$LIB_PKGS" ] && LINK_ARGS+=(--extra-packages "$LIB_PKGS")
for f in "$OUT/compiled-res/app.zip" "${LIB_FLATS[@]}"; do LINK_ARGS+=(-R "$f"); done
"$AAPT" link "${LINK_ARGS[@]}"
ls -la "$OUT/app-unaligned.apk"

# 4. Compile Kotlin + generated R.java ----------------------------------------
echo "== kotlinc =="
CP="$ANDROID_JAR"
for j in "${LIB_JARS[@]}"; do CP="$CP:$j"; done
CP="$CP:$SDK/kotlin-compiler-2.0.20/kotlinc/lib/kotlin-stdlib.jar"
R_JAVA=$(find "$OUT/gen" -name "R.java")
echo "R.java files: $(echo "$R_JAVA" | wc -l)"
"$KOTLINC" app/src/main/java/id/magang/folderkantor/*.kt $R_JAVA \
  -cp "$CP" -d "$OUT/classes" -jvm-target 17 -no-stdlib
echo "compiled classes:"; find "$OUT/classes" -name "*.class" | head

# 5. Dex ----------------------------------------------------------------------
echo "== d8 =="
# d8 does not accept a directory of .class files — jar them first.
"$JAVA_HOME/bin/jar" --create --file "$OUT/app-classes.jar" -C "$OUT/classes" .
DEX_INPUTS=("$OUT/app-classes.jar")
for j in "${LIB_JARS[@]}"; do DEX_INPUTS+=("$j"); done
DEX_INPUTS+=("$SDK/kotlin-compiler-2.0.20/kotlinc/lib/kotlin-stdlib.jar")
"$D8" --release --min-api 26 --lib "$ANDROID_JAR" --output "$OUT/dex" "${DEX_INPUTS[@]}"
ls -la "$OUT/dex"

# 6. Pack dex, align, sign ----------------------------------------------------
echo "== pack + align + sign =="
cp "$OUT/app-unaligned.apk" "$OUT/app.apk"
(cd "$OUT/dex" && zip -q -r ../app.apk classes*.dex)
if [ ! -f debug.keystore ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -noprompt -keystore debug.keystore \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android \
    -dname "CN=Android Debug,O=Android,C=US" 2>/dev/null
fi
"$ZIPALIGN" -f 4 "$OUT/app.apk" "$OUT/app-aligned.apk"
"$APKSIGNER" sign --ks debug.keystore --ks-pass pass:android \
  --key-pass pass:android --ks-key-alias androiddebugkey \
  --out "$OUT/app-debug.apk" "$OUT/app-aligned.apk"
"$APKSIGNER" verify --verbose "$OUT/app-debug.apk"
"$AAPT" dump badging "$OUT/app-debug.apk" | grep -E "^(package|sdkVersion|targetSdkVersion|uses-permission|application-label:)" | head -20
ls -la "$OUT/app-debug.apk"
echo "BUILD OK: $OUT/app-debug.apk"
# Place a copy at the standard Gradle output path the task expects.
mkdir -p app/build/outputs/apk/debug
cp "$OUT/app-debug.apk" app/build/outputs/apk/debug/app-debug.apk
echo "COPY: app/build/outputs/apk/debug/app-debug.apk"
