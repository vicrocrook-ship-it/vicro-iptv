package com.vicro.iptv;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.concurrent.*;

/**
 * Actualizador propio: lee version.json público del repo, compara versionCode,
 * descarga el APK y verifica tamaño + SHA-256 antes de abrir el instalador.
 * Sin hash/tamaño en el JSON también actualiza, pero si vienen y no cuadran, NO instala.
 */
public class Updater {
    // Versión real instalada, leída de PackageManager (nunca constantes
    // manuales: quedaron viejas en 2.6 y el aviso se repetía en bucle).
    private static volatile int currentCode=0;
    private static volatile String currentName="";
    public static void init(Context ctx){
        try{
            PackageInfo pi=ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0);
            currentCode=(int)(Build.VERSION.SDK_INT>=28?pi.getLongVersionCode():pi.versionCode);
            currentName=pi.versionName==null?"":pi.versionName;
        }catch(Exception ignored){}
    }
    public static int currentVersionCode(Context ctx){ if(currentCode==0)init(ctx); return currentCode; }
    public static String currentVersionName(Context ctx){ if(currentName.isEmpty())init(ctx); return currentName; }
    static String userAgent(){ return "VicroTV/"+(currentName.isEmpty()?"Android":currentName)+" (Android)"; }
    public static final String VERSION_URL =
        "https://raw.githubusercontent.com/vicrocrook-ship-it/vicro-iptv/main/version.json";
    private static final ExecutorService NET = Executors.newSingleThreadExecutor();

    public static class Info {
        public int versionCode=0; public String versionName="", apkUrl="", sha256="", notes="";
        public long size=0;
        public boolean newerThan(int installedCode){ return installedCode>0 && versionCode>installedCode && apkUrl.startsWith("https://") && size>0 && sha256.matches("[0-9a-f]{64}"); }
        public boolean newerThanCurrent(){ return newerThan(currentCode); }
    }
    public interface Cb { void ok(Info info); void err(String msg); }
    public interface Progress { void on(int pct); }

    public static Info parse(String json) throws Exception {
        JSONObject o=new JSONObject(json);
        Info i=new Info();
        i.versionCode=o.optInt("versionCode",0);
        i.versionName=o.optString("versionName","");
        i.apkUrl=o.optString("apk_url","").trim();
        i.sha256=o.optString("sha256","").trim().toLowerCase(java.util.Locale.ROOT);
        i.size=o.optLong("size",0);
        i.notes=o.optString("notes","");
        return i;
    }
    public static void check(Context ctx,Cb cb){
        init(ctx);
        // Las APK de pruebas nunca deben consultar el canal público de producción.
        if(BuildConfig.DEBUG){ Ui.post(()->cb.err("Canal de pruebas: actualizaciones automáticas desactivadas.")); return; }
        NET.execute(()->{
            try{
                String body=httpGetText(VERSION_URL);
                Info info=parse(body);
                Ui.post(()->cb.ok(info));
            }catch(Exception e){ Ui.post(()->cb.err("No se pudo revisar actualizaciones.")); }
        });
    }
    static String httpGetText(String url) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(10000); c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent",userAgent());
        c.setRequestProperty("Cache-Control","no-cache");
        int code=c.getResponseCode();
        if(code<200||code>=300) throw new IOException("http"+code);
        try(InputStream in=c.getInputStream()){
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] buf=new byte[8192]; int n;
            while((n=in.read(buf))!=-1){ out.write(buf,0,n); if(out.size()>1024*1024)throw new IOException("enorme"); }
            return out.toString(StandardCharsets.UTF_8.name());
        } finally { c.disconnect(); }
    }
    /** Descarga y verifica. Devuelve el archivo solo si tamaño/hash cuadran. */
    public static File download(Info info,File dest,Progress progress) throws Exception {
        if(info==null || info.size<=0 || !info.sha256.matches("[0-9a-f]{64}") || !info.apkUrl.startsWith("https://"))
            throw new IOException("Metadatos de actualización incompletos o inseguros. No se instala.");
        dest.getParentFile().mkdirs();
        File tmp=new File(dest.getParentFile(),dest.getName()+".part");
        URLConnection conn=new URL(info.apkUrl).openConnection();
        conn.setConnectTimeout(15000); conn.setReadTimeout(60000);
        conn.setRequestProperty("User-Agent",userAgent());
        if(conn instanceof HttpURLConnection){
            HttpURLConnection hc=(HttpURLConnection)conn;
            hc.setInstanceFollowRedirects(true);
            int code=hc.getResponseCode();
            if(code<200||code>=300) throw new IOException("La descarga respondió http"+code);
        }
        long total=conn.getContentLengthLong();
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        long done=0;
        try(InputStream in=conn.getInputStream(); OutputStream out=new FileOutputStream(tmp)){
            byte[] buf=new byte[65536]; int n;
            while((n=in.read(buf))!=-1){
                out.write(buf,0,n); md.update(buf,0,n); done+=n;
                if(progress!=null && total>0) progress.on((int)Math.min(100,done*100/total));
            }
        } finally { if(conn instanceof HttpURLConnection)((HttpURLConnection)conn).disconnect(); }
        if(info.size>0 && done!=info.size){ tmp.delete();
            throw new IOException("La descarga quedó incompleta (tamaño no cuadra). No se instala."); }
        if(!info.sha256.isEmpty()){
            String got=hex(md.digest());
            if(!got.equals(info.sha256)){ tmp.delete();
                throw new IOException("La descarga no pasó la verificación de seguridad (hash). No se instala."); }
        }
        try{ Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.REPLACE_EXISTING); }
        catch(Exception e){ if(dest.exists())dest.delete(); if(!tmp.renameTo(dest))throw e; }
        if(progress!=null) progress.on(100);
        return dest;
    }
    public static void downloadAsync(Info info,File dest,Progress progress,Cb cb){
        NET.execute(()->{
            try{ download(info,dest,progress); Ui.post(()->cb.ok(info)); }
            catch(Exception e){ String m=e.getMessage()==null?"No se pudo descargar la actualización.":e.getMessage();
                Ui.post(()->cb.err(m)); }
        });
    }
    static String hex(byte[] b){ StringBuilder s=new StringBuilder();
        for(byte x:b)s.append(String.format("%02x",x)); return s.toString(); }
}
