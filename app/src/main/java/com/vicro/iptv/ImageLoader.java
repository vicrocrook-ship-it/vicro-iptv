package com.vicro.iptv;
import android.content.Context;
import android.graphics.*;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/**
 * Caché de portadas en memoria + disco, carga en segundo plano.
 * - Decodifica según el tamaño destino (bounds + inSampleSize calculado, no fijo):
 *   un logo chico no queda borroso y una imagen 8000x8000 no se come la caché.
 * - En disco guarda los bytes originales con límite de tamaño y edad (evicción LRU).
 * - La misma URL pedida por muchas filas se descarga una sola vez (dedupe).
 */
public class ImageLoader {
    private static ImageLoader inst;
    static final long MAX_DISK_BYTES = 40L*1024*1024; // +20MB catálogo = 60MB total
    static final long MAX_DISK_AGE_MS = 30L*24*60*60*1000;
    private static final long MAX_DOWNLOAD_BYTES = 12L*1024*1024;
    private final LruCache<String,Bitmap> mem=new LruCache<String,Bitmap>(24*1024*1024){
        @Override protected int sizeOf(String k,Bitmap v){ return v.getByteCount(); }
    };
    private final ExecutorService pool=Executors.newFixedThreadPool(4);
    private final File dir;
    /** url -> vistas esperando esa descarga (dedupe: una descarga por URL). */
    private final Map<String,List<Object[]>> pending=new ConcurrentHashMap<>();

    private ImageLoader(Context c){
        dir=new File(c.getCacheDir(),"covers"); dir.mkdirs();
        pool.execute(this::pruneDisk);
    }
    public static synchronized ImageLoader get(Context c){ if(inst==null)inst=new ImageLoader(c.getApplicationContext()); return inst; }

    public void load(String url, ImageView iv){ load(url,iv,720,720); }

    /** reqW/reqH: tamaño destino en px (aprox). La caché separa por cubeta de tamaño. */
    public void load(String url, ImageView iv, int reqW, int reqH){
        iv.setTag(url);
        if(url==null||url.isEmpty()){ iv.setImageDrawable(null); return; }
        String key=keyFor(url,reqW,reqH);
        Bitmap b=mem.get(key);
        if(b!=null){ iv.setImageBitmap(b); return; }
        iv.setImageDrawable(null);
        List<Object[]> waiters;
        synchronized(pending){
            waiters=pending.get(url);
            if(waiters!=null){ waiters.add(new Object[]{iv,reqW,reqH}); return; }
            waiters=new ArrayList<>();
            waiters.add(new Object[]{iv,reqW,reqH});
            pending.put(url,waiters);
        }
        pool.execute(()->{
            try{
                File f=fileFor(url);
                if(!f.exists() || f.length()==0){
                    if(!downloadToDisk(url,f)){
                        synchronized(pending){ pending.remove(url); } // no bloquear reintentos futuros
                        return;
                    }
                } else {
                    f.setLastModified(System.currentTimeMillis()); // LRU por uso
                }
                List<Object[]> done;
                synchronized(pending){ done=pending.remove(url); }
                if(done==null) return;
                Map<String,Bitmap> byBucket=new HashMap<>();
                for(Object[] w:done){
                    ImageView target=(ImageView)w[0];
                    int rw=(Integer)w[1], rh=(Integer)w[2];
                    String k=keyFor(url,rw,rh);
                    Bitmap bmp=byBucket.get(k);
                    if(bmp==null){
                        bmp=decodeSampled(f,rw,rh);
                        if(bmp!=null){ byBucket.put(k,bmp); mem.put(k,bmp); }
                    }
                    if(bmp!=null){
                        final Bitmap fb=bmp;
                        Ui.post(()->{ if(url.equals(target.getTag())) target.setImageBitmap(fb); });
                    }
                }
            }catch(Throwable ignored){
                synchronized(pending){ pending.remove(url); }
            }
        });
    }

    private static String keyFor(String url,int reqW,int reqH){
        int m=Math.max(reqW,reqH);
        String bucket = m<=192?"s" : m<=560?"m" : "l";
        return url+"@"+bucket;
    }

    /** inSampleSize (potencia de 2) para que la imagen quede >= destino sin pasarse de grande. */
    static int calculateSampleSize(int srcW,int srcH,int reqW,int reqH){
        int sample=1;
        if(srcW<=0||srcH<=0) return 1;
        while(srcW/(sample*2)>=reqW && srcH/(sample*2)>=reqH) sample*=2;
        // Tope duro: ninguna portada decodificada pasa de ~1600px de lado
        while(srcW/sample>1600 || srcH/sample>1600) sample*=2;
        return sample;
    }

    private Bitmap decodeSampled(File f,int reqW,int reqH){
        try{
            BitmapFactory.Options bounds=new BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(f.getAbsolutePath(),bounds);
            BitmapFactory.Options o=new BitmapFactory.Options();
            o.inSampleSize=calculateSampleSize(bounds.outWidth,bounds.outHeight,reqW,reqH);
            Bitmap bmp=BitmapFactory.decodeFile(f.getAbsolutePath(),o);
            if(bmp==null) f.delete(); // archivo corrupto: fuera, se re-descarga la próxima vez
            return bmp;
        }catch(Throwable e){ return null; }
    }

    private File fileFor(String url){
        try{ MessageDigest md=MessageDigest.getInstance("MD5");
            byte[] d=md.digest(url.getBytes("UTF-8")); StringBuilder s=new StringBuilder();
            for(byte x:d)s.append(String.format("%02x",x));
            return new File(dir,s.toString()+".img");
        }catch(Exception e){ return new File(dir,"x.img"); }
    }

    private boolean downloadToDisk(String url,File dest){
        HttpURLConnection c=null;
        File tmp=new File(dir,dest.getName()+".part");
        try{
            c=(HttpURLConnection)new URL(url).openConnection();
            c.setConnectTimeout(8000); c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent","VicroTV/2.4 (Android)");
            int code=c.getResponseCode();
            if(code<200||code>=300) return false;
            long total=0;
            try(InputStream in=c.getInputStream(); FileOutputStream out=new FileOutputStream(tmp)){
                byte[] buf=new byte[16384]; int n;
                while((n=in.read(buf))!=-1){
                    total+=n;
                    if(total>MAX_DOWNLOAD_BYTES){ tmp.delete(); return false; }
                    out.write(buf,0,n);
                }
            }
            if(total==0){ tmp.delete(); return false; }
            if(dest.exists()) dest.delete();
            boolean ok=tmp.renameTo(dest);
            if(ok) pruneDisk();
            return ok;
        }catch(Throwable e){ tmp.delete(); return false; }
        finally{ if(c!=null)c.disconnect(); }
    }

    /** Logout: fuera portadas en memoria y disco. */
    public void clearAll(){
        mem.evictAll();
        pool.execute(()->{ try{ File[] fs=dir.listFiles();
            if(fs!=null) for(File f:fs) f.delete(); }catch(Throwable ignored){} });
    }
    private volatile long lastPrune=0;
    /** Evicción: fuera lo más viejo que 30 días y lo que pase de 40MB (LRU por último uso).
        Con freno: escanear el directorio tras cada descarga trababa la fluidez. */
    void pruneDisk(){
        long nowMs=System.currentTimeMillis();
        if(nowMs-lastPrune<60000) return;
        lastPrune=nowMs;
        try{
            File[] files=dir.listFiles();
            if(files==null) return;
            long now=System.currentTimeMillis(), total=0;
            List<File> alive=new ArrayList<>();
            for(File f:files){
                if(f.getName().endsWith(".part") || now-f.lastModified()>MAX_DISK_AGE_MS){ f.delete(); continue; }
                alive.add(f); total+=f.length();
            }
            alive.sort((a,b)->Long.compare(a.lastModified(),b.lastModified()));
            for(File f:alive){
                if(total<=MAX_DISK_BYTES) break;
                total-=f.length(); f.delete();
            }
        }catch(Throwable ignored){}
    }
}
