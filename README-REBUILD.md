# Vicro TV — reconstrucción nativa (rama vicro-native-rebuild)
Android Java nativo (sin WebView), paquete com.vicro.iptv, debug con sufijo .debug (no instala encima de 2.9).
Reproductor híbrido: Media3 ExoPlayer 1.5.0 (hardware primero) + FFmpeg Jellyfin 1.5.0+1 (audio MP2/AC3/E-AC3) + renderer video propio MPEG-2/HEVC (native/vicro_video.c, enlazado a libffmpegJNI.so del AAR de Maven Central).
Sin keystore ni credenciales de firma en el repo. Release se firmará fuera del repo cuando Bryan autorice.
CI: .github/workflows/android-debug.yml compila nativo (NDK del runner + headers FFmpeg 6.0 oficiales) y sube APK debug como artifact.
Local: gradle :app:assembleDebug (requiere .so en app/src/main/jniLibs, generadas por native/build-native.sh).

Nota: el workflow .github/workflows/android-debug.yml está en el ZIP/local; la integración GitHub actual no tiene permiso workflows para subirlo (403). Bryan/ChatGPT debe pegarlo una vez en la rama o ampliar permiso.
