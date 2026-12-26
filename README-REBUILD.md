# Vicro TV — reconstrucción nativa (rama vicro-native-rebuild)
Android Java nativo (sin WebView), paquete com.vicro.iptv, debug con sufijo .debug (no instala encima de 2.9).
Reproductor híbrido: Media3 ExoPlayer 1.5.0 (hardware primero) + FFmpeg Jellyfin 1.5.0+1 (audio MP2/AC3/E-AC3) + renderer de video propio MPEG-1/2 (native/vicro_video.c, FFmpeg 6.0 mínimo compilado por native/build-native.sh; no enlaza la .so de Jellyfin).
Sin keystore ni credenciales de firma en el repo. Release se firmará fuera del repo cuando Bryan autorice.
CI: .github/workflows/android-debug.yml compila nativo (NDK del runner + headers FFmpeg 6.0 oficiales) y sube APK debug como artifact en cada push a esta rama.
Local: gradle :app:assembleDebug (requiere .so en app/src/main/jniLibs, generadas por native/build-native.sh).

Versión: la única fuente para la app es app/build.gradle (versionCode/versionName).
version.json es el canal de actualización de PRODUCCIÓN (main/release v2.9); no se toca desde esta rama.
Patrón de toque: cuadrícula abre solo por GridView.onItemClick y ningún descendiente es focusable; filas de Inicio abren por la tarjeta y el corazón es alcanzable con D-pad. No mezclar ambos caminos.
La web heredada (index.html/README.md) vive para main/Pages; app.js muerto fue eliminado de esta rama.
