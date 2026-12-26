package com.vicro.iptv;
import java.util.Locale;

/** Diagnóstico de audio/códec y elección de pista compatible (lógica pura, testeable). */
public class AudioDiag {
    /** Nombre humano del códec según mime/codecs del Format de Media3. */
    public static String codecName(String sampleMimeType,String codecs){
        String s=((sampleMimeType==null?"":sampleMimeType)+" "+(codecs==null?"":codecs))
            .toLowerCase(Locale.ROOT);
        if(s.contains("ec-3")||s.contains("eac3")||s.contains("dolby digital plus")) return "E-AC3 (Dolby Digital Plus)";
        if(s.contains("ac-3")||s.contains("ac3")||s.contains("dolby digital")) return "AC3 (Dolby Digital)";
        if(s.contains("mp4a")||s.contains("aac")) return "AAC";
        if(s.contains("mpeg-l2")||s.contains("mp2")) return "MP2";
        if(s.contains("mpeg-l1")||s.contains("mp1")) return "MP1";
        if(s.contains("mpeg")&&s.contains("audio")) return "MP3";
        if(s.contains("mp3")) return "MP3";
        if(s.contains("opus")) return "Opus";
        if(s.contains("vorbis")) return "Vorbis";
        if(s.contains("flac")) return "FLAC";
        if(s.contains("dts")) return "DTS";
        if(s.contains("truehd")||s.contains("mlp")) return "Dolby TrueHD";
        if(s.contains("audio")) return "Audio ("+(sampleMimeType==null?"desconocido":sampleMimeType)+")";
        return "sin pista de audio";
    }
    /**
     * Índice de pista de audio a forzar, o -1 si no hay que tocar nada.
     * Solo actúa si la seleccionada no es soportada (o no hay ninguna) y existe otra soportada.
     */
    public static int chooseSupportedAudio(boolean[] supported,boolean[] selected){
        if(supported==null||supported.length==0) return -1;
        boolean anySelected=false, selectedSupported=false;
        for(int i=0;i<supported.length;i++){
            if(selected!=null&&i<selected.length&&selected[i]){
                anySelected=true;
                if(supported[i]) selectedSupported=true;
            }
        }
        if(selectedSupported) return -1;
        for(int i=0;i<supported.length;i++) if(supported[i]) return i;
        return -1; // ninguna soportada: no forzar, el error mostrará el códec
    }
    public static String diagLine(String codecName,boolean supported,int channels,int sampleRate){
        StringBuilder b=new StringBuilder("Audio: ").append(codecName);
        if(channels>0) b.append(" · ").append(channels).append(" canales");
        if(sampleRate>0) b.append(" · ").append(sampleRate/1000).append(" kHz");
        b.append(supported?" · compatible":" · NO compatible con este equipo");
        return b.toString();
    }
}
