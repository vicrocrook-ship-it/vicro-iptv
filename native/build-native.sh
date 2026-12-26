#!/bin/bash
# Compila libvicro_video.so enlazada a libffmpegJNI.so del AAR Jellyfin
# org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1 (Maven Central, verificable).
# Headers: FFmpeg 6.0 oficial (tag n6.0 de git.ffmpeg.org), via FFSRC.
# Requiere NDK r26 (ANDROID_NDK_HOME). Sin librerias inventadas ni vacias:
# el AAR se verifica por SHA-256 y los headers deben existir o falla.
set -euo pipefail
cd "$(dirname "$0")"
NDK="${ANDROID_NDK_HOME:-${NDK:-$HOME/workspace/tools/android-ndk-r26d}}"
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
FFSRC="${FFSRC:-/tmp/ffmpeg-6.0}"
AAR="${FFMPEG_AAR:-/tmp/media3-ffmpeg-decoder-1.5.0+1.aar}"
AAR_URL="https://repo1.maven.org/maven2/org/jellyfin/media3/media3-ffmpeg-decoder/1.5.0+1/media3-ffmpeg-decoder-1.5.0+1.aar"
AAR_SHA256="6b58e4576492be77fc8f9540db0a38793df45319d0659039904f161f7780a328"
[ -x "$TC/aarch64-linux-android26-clang" ] || { echo "ERROR: NDK no encontrado en $NDK"; exit 1; }
for h in libavcodec/avcodec.h libavutil/frame.h libavutil/pixfmt.h libavutil/mem.h; do
  [ -f "$FFSRC/$h" ] || { echo "ERROR: falta header FFmpeg 6.0 $FFSRC/$h (clonar tag n6.0 oficial)"; exit 1; }
done
if [ ! -f "$AAR" ]; then
  curl -fL -o "$AAR" "$AAR_URL"
fi
echo "$AAR_SHA256  $AAR" | sha256sum -c -
for abi in arm64-v8a armeabi-v7a; do
  if [ "$abi" = "arm64-v8a" ]; then CC="$TC/aarch64-linux-android26-clang"; else CC="$TC/armv7a-linux-androideabi26-clang"; fi
  mkdir -p "../app/src/main/jniLibs/$abi" "/tmp/vicro-native-$abi"
  unzip -qo "$AAR" "jni/$abi/libffmpegJNI.so" -d "/tmp/vicro-native-$abi"
  test -s "/tmp/vicro-native-$abi/jni/$abi/libffmpegJNI.so"
  "$CC" -O2 -fPIC -shared -Iinclude -I"$FFSRC" -o "../app/src/main/jniLibs/$abi/libvicro_video.so" vicro_video.c \
    -L"/tmp/vicro-native-$abi/jni/$abi" -lffmpegJNI -landroid -llog -lm -Wl,-soname,libvicro_video.so -Wl,--no-undefined
  test -s "../app/src/main/jniLibs/$abi/libvicro_video.so"
  echo "OK $abi $(stat -c%s "../app/src/main/jniLibs/$abi/libvicro_video.so") bytes"
done
