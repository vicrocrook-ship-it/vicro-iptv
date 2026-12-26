package com.vicro.iptv;
import java.util.Locale;

/**
 * Diagnóstico de reproducción (lógica pura, testeable): separa "la fuente no
 * vale" de "tu internet", "códec no soportado" y otros fallos, para avisar
 * claro en pantalla tras reintentos y alternancia m3u8/ts.
 * Códigos = PlaybackException.ERROR_CODE_* de Media3 1.5.
 */
public class PlayDiag {
    public static final int KIND_SOURCE=1, KIND_NO_INTERNET=2, KIND_CODEC=3,
        KIND_TIMEOUT_SOURCE=4, KIND_EMPTY_SOURCE=5, KIND_UNKNOWN=6;

    /** Nombre humano del códec de video según mime/codecs del Format. */
    public static String videoCodecName(String sampleMimeType,String codecs){
        String s=((sampleMimeType==null?"":sampleMimeType)+" "+(codecs==null?"":codecs))
            .toLowerCase(Locale.ROOT);
        if(s.contains("hevc")||s.contains("h265")||s.contains("h.265")||s.contains("hev1")||s.contains("hvc1")) return "HEVC/H.265";
        if(s.contains("av01")||s.contains("av1")) return "AV1";
        if(s.contains("vp09")||s.contains("vp9")) return "VP9";
        if(s.contains("vp08")||s.contains("vp8")) return "VP8";
        if(s.contains("avc")||s.contains("h264")||s.contains("h.264")) return "H.264";
        if(s.contains("mp2v")||s.contains("mpeg2")||s.contains("mpeg-2")) return "MPEG-2";
        if(s.contains("vc1")||s.contains("vc-1")||s.contains("wvc1")) return "VC-1";
        if(s.contains("mp4v")||s.contains("mpeg4")||s.contains("mpeg-4")) return "MPEG-4";
        if(s.contains("h263")||s.contains("h.263")) return "H.263";
        if(s.contains("video")) return "video ("+(sampleMimeType==null?"desconocido":sampleMimeType)+")";
        return "video desconocido";
    }

    /**
     * Clasifica el fallo final (ya se reintentó y, en vivo, se alternó formato).
     * @param errorCode PlaybackException.errorCode
     * @param httpCode código HTTP de la causa, o 0 si no hubo respuesta HTTP
     * @param hasInternet red activa con capacidad de internet en el equipo
     */
    public static int classify(int errorCode,int httpCode,boolean hasInternet){
        // Códec: no es la fuente ni la red, es el formato contra este equipo.
        if(errorCode==4001||errorCode==4002||errorCode==4003||errorCode==4004||errorCode==4005)
            return KIND_CODEC;
        if(errorCode==3003||errorCode==3004) return KIND_CODEC; // contenedor/manifiesto no soportado
        // Sin internet local: nunca culpar a la fuente.
        if(!hasInternet) return KIND_NO_INTERNET;
        // La fuente respondió rechazando: no está / no entrega / sin permiso.
        if(httpCode==404||httpCode==410||httpCode==403||httpCode==401||httpCode>=500)
            return KIND_SOURCE;
        if(errorCode==2004||errorCode==2005||errorCode==2006) return KIND_SOURCE;
        // Playlist vacía / sin datos / fuera de ventana en vivo.
        if(errorCode==3001||errorCode==3002||errorCode==1002||errorCode==-109)
            return KIND_EMPTY_SOURCE;
        if(errorCode==2003) return KIND_EMPTY_SOURCE; // la fuente entregó algo que no es video
        // Timeout con internet activo: el servidor no respondió a tiempo.
        if(errorCode==2002||errorCode==1003) return KIND_TIMEOUT_SOURCE;
        if(errorCode==2001||errorCode==2000) return KIND_SOURCE; // no se pudo conectar a la fuente
        return KIND_UNKNOWN;
    }

    /** ¿Vale la pena reintentar el mismo stream? Códec/no-soportado no se arregla reintentando. */
    public static boolean worthRetrying(int errorCode){
        return !(errorCode==4001||errorCode==4002||errorCode==4004||errorCode==4005
            ||errorCode==3003||errorCode==3004);
    }

    /** Mensaje final claro para pantalla, con Reintentar/Volver. */
    public static String message(int kind,boolean live,int httpCode,String videoCodec,String audioCodec){
        String what=live?"Este canal":"Esta película";
        switch(kind){
            case KIND_NO_INTERNET:
                return "Sin conexión a internet en este equipo. Revisa tu Wi-Fi o datos y reintenta; no es el canal.";
            case KIND_CODEC: {
                String c=(videoCodec!=null&&!videoCodec.isEmpty())?videoCodec
                    :(audioCodec!=null&&!audioCodec.isEmpty()?audioCodec:"desconocido");
                return what+" usa un códec ("+c+") que este equipo no puede reproducir. "
                    +"No es tu internet: es el formato de la fuente para este aparato.";
            }
            case KIND_EMPTY_SOURCE:
                return what+" no está disponible en la fuente: el servidor entrega la lista vacía o sin datos. "
                    +"Prueba otro canal o avísale a tu proveedor.";
            case KIND_TIMEOUT_SOURCE:
                return what+" no está disponible en la fuente: el servidor no respondió a tiempo "
                    +"(tu internet sí está activo). Prueba de nuevo o elige otro.";
            case KIND_SOURCE:
                if(httpCode==403||httpCode==401)
                    return what+" no está disponible en la fuente: el servidor rechazó el acceso ("+httpCode+"). "
                        +"Puede ser límite de conexiones o cuenta vencida; revisa con tu proveedor.";
                return what+" no está disponible en la fuente"+(httpCode>0?" (el servidor respondió "+httpCode+")":"")
                    +". Ya se reintentó y se probó el otro formato; prueba otro o avísale a tu proveedor.";
            default:
                return "No se pudo reproducir. Ya se reintentó; si otros canales sí cargan, "
                    +"este no está disponible en la fuente.";
        }
    }
}
