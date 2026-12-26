#!/bin/bash
# Compila libvicro_video.so enlazada a libffmpegJNI.so del AAR Jellyfin (Maven Central).
# Requiere NDK (ANDROID_NDK_HOME) y headers FFmpeg 6.0 (FFSRC, checkout oficial).
set -euo pipefail
cd "$(dirname "$0")"
NDK="${ANDROID_NDK_HOME:-${NDK:-$HOME/workspace/tools/android-ndk-r26d}}"
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
FFSRC="${FFSRC:-/tmp/ffmpeg-6.0}"
AAR="${FFMPEG_AAR:-/tmp/media3-ffmpeg-decoder.aar}"
if [ ! -f "$AAR" ]; then
  curl -fL -o "$AAR" "https://repo1.maven.org/maven2/org/jellyfin/media3/media3-ffmpeg-decoder/1.5.0+1/media3-ffmpeg-decoder-1.5.0+1.aar"
fi
for abi in arm64-v8a armeabi-v7a; do
  if [ "$abi" = "arm64-v8a" ]; then CC="$TC/aarch64-linux-android26-clang"; else CC="$TC/armv7a-linux-androideabi26-clang"; fi
  mkdir -p "../app/src/main/jniLibs/$abi" "/tmp/vicro-native-$abi"
  unzip -qo "$AAR" "jni/$abi/libffmpegJNI.so" -d "/tmp/vicro-native-$abi"
  "$CC" -O2 -fPIC -shared -Iinclude -I"$FFSRC" -o "../app/src/main/jniLibs/$abi/libvicro_video.so" vicro_video.c \
    -L"/tmp/vicro-native-$abi/jni/$abi" -lffmpegJNI -landroid -llog -lm -Wl,-soname,libvicro_video.so -Wl,--no-undefined
  echo "OK $abi"
done
