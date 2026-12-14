#!/usr/bin/env bash
# 不依赖 Gradle 的确定性构建脚本：aapt2 -> javac -> d8 -> zipalign -> apksigner
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK_ROOT:-/opt/android-sdk}"
BT="$SDK/build-tools/34.0.0"
PLATFORM_JAR="$SDK/platforms/android-34/android.jar"
MAIN="$ROOT/app/src/main"
BUILD="$ROOT/build"
OUT="${1:-$ROOT/../KnoStack-v1.0.0.apk}"

export JAVA_HOME="${JAVA_HOME:-/root/.sdkman/candidates/java/current}"
JAVAC="$JAVA_HOME/bin/javac"
JAVA="$JAVA_HOME/bin/java"
KEYTOOL="$JAVA_HOME/bin/keytool"

# 0. 重新生成内嵌页面
python3 "$ROOT/tools/build_web.py"

rm -rf "$BUILD/res.zip" "$BUILD/unsigned.apk" "$BUILD/aligned.apk" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$ROOT/keystore"

# 1. 编译资源
"$BT/aapt2" compile --dir "$MAIN/res" -o "$BUILD/res.zip"

# 2. 链接资源 + 清单 + assets，生成 R.java
"$BT/aapt2" link \
  -o "$BUILD/unsigned.apk" \
  -I "$PLATFORM_JAR" \
  --manifest "$MAIN/AndroidManifest.xml" \
  -R "$BUILD/res.zip" \
  -A "$MAIN/assets" \
  --java "$BUILD/gen" \
  --auto-add-overlay \
  --min-sdk-version 26 \
  --target-sdk-version 34

# 3. 编译 Java
find "$MAIN/java" "$BUILD/gen" -name "*.java" > "$BUILD/sources.txt"
"$JAVAC" -source 8 -target 8 -encoding UTF-8 -Xlint:-options \
  -classpath "$PLATFORM_JAR" -d "$BUILD/classes" @"$BUILD/sources.txt" 2>&1 | grep -v "bootstrap class path" || true

# 4. dx -> classes.dex
find "$BUILD/classes" -name "*.class" > "$BUILD/classes.txt"
"$BT/d8" --release --lib "$PLATFORM_JAR" --min-api 26 --output "$BUILD/dex" @"$BUILD/classes.txt"
( cd "$BUILD/dex" && zip -q -X "$BUILD/unsigned.apk" classes.dex )

# 5. 对齐
"$BT/zipalign" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

# 6. 签名（首次自动生成演示用发布密钥）
KS="$ROOT/keystore/knstack-release.jks"
if [ ! -f "$KS" ]; then
  "$KEYTOOL" -genkeypair -v -keystore "$KS" -alias knostack \
    -keyalg RSA -keysize 2048 -validity 10950 \
    -storepass knostack2026 -keypass knostack2026 \
    -dname "CN=KnoStack, OU=Mobile, O=KnoStack, L=Shenzhen, ST=Guangdong, C=CN" >/dev/null 2>&1
fi

mkdir -p "$(dirname "$OUT")"
"$BT/apksigner" sign \
  --ks "$KS" --ks-key-alias knostack \
  --ks-pass pass:knostack2026 --key-pass pass:knostack2026 \
  --out "$OUT" "$BUILD/aligned.apk"

"$BT/apksigner" verify --verbose "$OUT" | head -6
echo "APK -> $OUT"
ls -lh "$OUT"
