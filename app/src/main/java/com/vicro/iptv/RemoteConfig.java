package com.vicro.iptv;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/**
 * Configuración remota de temporada (Navidad, Halloween, etc.) sin actualizar la APK.
 * Lee config-temporada.json público de la rama móvil en GitHub, lo cachea en el
 * teléfono y, si no hay internet o el archivo falla, la app sigue con su diseño
 * normal. Nunca bloquea el arranque ni toca reproducción/catálogo.
 * Para cambiar la temporada basta editar ese JSON en GitHub (activo/tema/mensaje/
 * banner_url/color_acento/color_fondo); las apps lo toman al abrir.
 */
public class RemoteConfig {
    public static final String CONFIG_URL =
        "https://raw.githubusercontent.com/vicrocrook-ship-it/vicro-iptv/vicro-native-rebuild/config-temporada.json";
    private static final String PREFS="vicro_remote_config";
    private static final ExecutorService NET=Executors.newSingleThreadExecutor();

    public static class Season {
        public boolean activo=false;
        public String tema="", mensaje="", bannerUrl="";
        public int colorAcento=0, colorFondo=0; // 0 = usar color normal de la app
        public boolean visible(){ return activo && (!mensaje.isEmpty() || !bannerUrl.isEmpty()); }
        String fingerprint(){ return activo+"|"+tema+"|"+mensaje+"|"+bannerUrl+"|"+colorAcento+"|"+colorFondo; }
    }
    public interface Cb { void on(Season s, boolean changed); }

    /** Parseo puro y defensivo: cualquier dato raro cae al diseño normal. */
    public static Season parse(String json){
        Season s=new Season();
        try{
            JSONObject o=new JSONObject(json==null?"{}":json);
            s.activo=o.optBoolean("activo",false);
            s.tema=clean(o.optString("tema",""),40);
            s.mensaje=clean(o.optString("mensaje",""),160);
            String b=o.optString("banner_url","").trim();
            // Solo https: nada de http ni esquemas raros en una imagen remota.
            s.bannerUrl=(b.startsWith("https://") && b.length()<=500)?b:"";
            s.colorAcento=parseColor(o.optString("color_acento",""));
            s.colorFondo=parseColor(o.optString("color_fondo",""));
        }catch(Exception ignored){ return new Season(); }
        if(!s.activo) return new Season();
        return s;
    }
    private static String clean(String v,int max){
        if(v==null) return "";
        v=v.replaceAll("[\\p{Cntrl}]"," ").trim();
        return v.length()>max?v.substring(0,max):v;
    }
    static int parseColor(String v){
        try{
            v=v==null?"":v.trim();
            if(!v.matches("#[0-9a-fA-F]{6}")) return 0;
            return Color.parseColor(v);
        }catch(Exception e){ return 0; }
    }

    /** Última config buena guardada: se aplica al instante, sin esperar red. */
    public static Season cached(Context ctx){
        try{
            SharedPreferences p=ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
            return parse(p.getString("json",""));
        }catch(Exception e){ return new Season(); }
    }

    /** Refresco en segundo plano al abrir. Fallo de red = se queda la caché/normal. */
    public static void refresh(Context ctx,Cb cb){
        final Context app=ctx.getApplicationContext();
        final String before=cached(app).fingerprint();
        NET.execute(()->{
            Season s=null;
            HttpURLConnection c=null;
            try{
                c=(HttpURLConnection)new URL(CONFIG_URL).openConnection();
                c.setConnectTimeout(4000); c.setReadTimeout(4000);
                c.setRequestProperty("User-Agent",Updater.userAgent());
                c.setRequestProperty("Cache-Control","no-cache");
                if(c.getResponseCode()==200){
                    StringBuilder sb=new StringBuilder();
                    try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
                        String line; while((line=r.readLine())!=null && sb.length()<16384) sb.append(line);
                    }
                    String json=sb.toString();
                    Season parsed=parse(json);
                    // Solo se cachea JSON válido; uno roto no borra la última buena.
                    new JSONObject(json);
                    app.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit()
                        .putString("json",json).putLong("ts",System.currentTimeMillis()).apply();
                    s=parsed;
                }
            }catch(Exception ignored){ s=null; }
            finally{ if(c!=null)c.disconnect(); }
            if(s!=null && cb!=null){
                final Season out=s; final boolean changed=!out.fingerprint().equals(before);
                Ui.post(()->cb.on(out,changed));
            }
        });
    }
}
