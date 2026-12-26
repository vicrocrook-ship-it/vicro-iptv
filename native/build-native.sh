#!/usr/bin/env bash
# Build de FFmpeg propio y mínimo para el respaldo MPEG-1/2 de Vicro.
# No enlaza la .so de Jellyfin (esa extensión es de audio y no garantiza
# que exporte decodificadores de vídeo). El audio Jellyfin sigue intacto.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
NDK="${ANDROID_NDK_HOME:-${ANDROID_HOME:-$HOME/Android/Sdk}/ndk/26.3.11579264}"
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
SYSROOT="$NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot"
FFSRC="${FFSRC:-/tmp/ffmpeg-6.0}"
[ -f "$FFSRC/configure" ] || { echo "ERROR: falta el código fuente FFmpeg 6.0 en $FFSRC"; exit 1; }
[ -x "$TC/aarch64-linux-android26-clang" ] || { echo "ERROR: NDK r26 no encontrado"; exit 1; }

build_one() {
  local abi="$1" arch="$2" cpu="$3" cc="$4" cflags="$5"
  local out="$ROOT/app/src/main/jniLibs/$abi/libvicro_video.so"
  local b="$ROOT/build/ffmpeg-$abi"
  local prefix="$b/install"
  rm -rf "$b"
  mkdir -p "$b"
  pushd "$FFSRC" >/dev/null
  make distclean >/dev/null 2>&1 || true
  ./configure \
    --prefix="$prefix" \
    --target-os=android --arch="$arch" --cpu="$cpu" \
    --enable-cross-compile --sysroot="$SYSROOT" \
    --cc="$cc" --ar="$TC/llvm-ar" --ranlib="$TC/llvm-ranlib" \
    --strip="$TC/llvm-strip" \
    --extra-cflags="$cflags -O2 -fPIC" --extra-ldflags="-fPIC" \
    --disable-shared --enable-static --enable-pic --enable-small \
    --disable-programs --disable-doc --disable-network --disable-autodetect \
    --disable-avdevice --disable-avformat --disable-swresample --disable-swscale \
    --disable-postproc --disable-avfilter --disable-iconv \
    --disable-zlib --disable-bzlib --disable-lzma --disable-everything \
    --enable-decoder=mpeg2video --enable-decoder=mpeg1video \
    --enable-parser=mpegvideo
  make -j"$(nproc)"
  make install-libs install-headers
  "$TC/llvm-nm" "$prefix/lib/libavcodec.a" | grep -q "ff_mpeg2video_decoder" || { echo "ERROR: MPEG-2 decoder no quedó compilado"; exit 1; }
  popd >/dev/null

  mkdir -p "$(dirname "$out")"
  "$cc" -O2 -fPIC -shared \
    -I"$prefix/include" -I"$b" -I"$FFSRC" \
    -o "$out" "$ROOT/native/vicro_video.c" \
    "$prefix/lib/libavcodec.a" "$prefix/lib/libavutil.a" \
    -landroid -llog -lm -Wl,--no-undefined -Wl,-soname,libvicro_video.so
  test -s "$out"
  echo "OK $abi: $(stat -c%s "$out") bytes; decoders MPEG-1/2 compilados"
}

build_one arm64-v8a aarch64 generic "$TC/aarch64-linux-android26-clang" ""
build_one armeabi-v7a arm armv7-a "$TC/armv7a-linux-androideabi26-clang" "-march=armv7-a -mfloat-abi=softfp -mfpu=vfpv3-d16"
