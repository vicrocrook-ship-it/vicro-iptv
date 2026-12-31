# Vicro TV móvil estable: ofuscado R8 sin romper JNI/FFmpeg ni Media3.
# Los métodos nativos deben conservar nombre (enlace JNI por nombre).
-keepclasseswithmembernames class * {
    native <methods>;
}
# Renderizador FFmpeg propio (MPEG-2/MP2) y decodificador FFmpeg de Media3.
-keep class com.vicro.iptv.FfmpegVideoRenderer { *; }
-keep class androidx.media3.decoder.ffmpeg.** { *; }
# Créditos de autoría: la clase y su texto quedan identificables.
-keep class com.vicro.iptv.Credits { *; }
