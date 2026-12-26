package com.vicro.iptv;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/**
 * Caché de catálogo en disco, separado por servidor+usuario.
 * Nunca guarda la contraseña: la carpeta es el SHA-256 de servidor|usuario.
 * Presupuesto: 20MB de catálogo + 40MB de portadas (ImageLoader) = 60MB total.
 */
public class CatalogCache {
    static final long MAX_CATALOG_BYTES = 20L*1024*1024;
    private final File root;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private volatile String accountDir = "";

    public CatalogCache(File root){ this.root=root; }
    public void setAccount(String server,String user){ accountDir=accountKey(server,user); }
    public static String accountKey(String server,String user){
        return sha256Hex(((server==null?"":server.trim())+"|"+(user==null?"":user.trim()))
            .getBytes(StandardCharsets.UTF_8));
    }
    private File dir(){ return new File(root,accountDir); }
    private File file(String name){ return new File(dir(),name+".json"); }

    public static class Snapshot {
        public List<Models.Category> liveCats=new ArrayList<>(), movieCats=new ArrayList<>(), seriesCats=new ArrayList<>();
        public List<Models.Item> live=new ArrayList<>(), movies=new ArrayList<>(), series=new ArrayList<>();
        public boolean hasContent(){ return !live.isEmpty()||!movies.isEmpty()||!series.isEmpty(); }
    }

    /** Carga síncrona (llamar fuera del hilo UI). Corrupto = se borra y se sigue sin caché. */
    public Snapshot load(){
        Snapshot s=new Snapshot();
        if(accountDir.isEmpty()) return s;
        s.liveCats=readCats(file("live-cats")); s.movieCats=readCats(file("movie-cats"));
        s.seriesCats=readCats(file("series-cats"));
        s.live=readItems(file("live"));
        // v2.5: NO leer las 21 mil películas al arrancar. Solo categorías ya
        // tocadas (archivos por categoría), con tope para inicio/buscador.
        s.movies=readCategoryItems("movie",2000);
        s.series=readCategoryItems("series",2000);
        return s;
    }
    public void loadAsync(java.util.function.Consumer<Snapshot> cb){
        io.execute(()->{ Snapshot s; try{ s=load(); }catch(Throwable t){ s=new Snapshot(); }
            final Snapshot fs=s; Ui.post(()->cb.accept(fs)); });
    }
    public void saveCats(String kind,List<Models.Category> cats){
        if(accountDir.isEmpty()||cats==null) return;
        final String dirName=accountDir; final List<Models.Category> copy=new ArrayList<>(cats);
        io.execute(()->writeJson(new File(new File(root,dirName),kind+"-cats.json"),catsToJson(copy)));
    }
    public void saveItems(String kind,List<Models.Item> items){
        if(accountDir.isEmpty()||items==null) return;
        final String dirName=accountDir; final List<Models.Item> copy=new ArrayList<>(items);
        io.execute(()->writeJson(new File(new File(root,dirName),kind+".json"),itemsToJson(copy)));
    }
    private File catFile(String kind,String catId){
        String safe=(catId==null?"":catId).replaceAll("[^A-Za-z0-9_-]","_");
        return new File(dir(),kind+"-cat-"+safe+".json");
    }
    public void saveCategoryItems(String kind,String catId,List<Models.Item> items){
        if(accountDir.isEmpty()||items==null||catId==null||catId.equals("all")) return;
        final String dirName=accountDir; final List<Models.Item> copy=new ArrayList<>(items);
        final String safe=catId.replaceAll("[^A-Za-z0-9_-]","_");
        io.execute(()->writeJson(new File(new File(root,dirName),kind+"-cat-"+safe+".json"),itemsToJson(copy)));
    }
    public void loadCategoryAsync(String kind,String catId,java.util.function.Consumer<List<Models.Item>> cb){
        if(accountDir.isEmpty()){ Ui.post(()->cb.accept(new ArrayList<>())); return; }
        final File f=catFile(kind,catId);
        io.execute(()->{ List<Models.Item> v; try{ v=readItems(f); }catch(Throwable t){ v=new ArrayList<>(); }
            final List<Models.Item> fv=v; Ui.post(()->cb.accept(fv)); });
    }
    private List<Models.Item> readCategoryItems(String kind,int cap){
        List<Models.Item> out=new ArrayList<>();
        try{
            File[] fs=dir().listFiles();
            if(fs==null) return out;
            Arrays.sort(fs,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
            for(File f:fs){
                if(out.size()>=cap) break;
                if(f.getName().startsWith(kind+"-cat-")&&f.getName().endsWith(".json"))
                    out.addAll(readItems(f));
            }
            if(out.size()>cap) out=new ArrayList<>(out.subList(0,cap));
        }catch(Throwable ignored){}
        return out;
    }
    /** Logout: fuera el caché de esta cuenta. */
    public void clearCurrent(){
        if(accountDir.isEmpty()) return;
        final File d=dir(); accountDir="";
        io.execute(()->deleteTree(d));
    }
    public long sizeBytes(){ return treeSize(root); }

    private void writeJson(File f,String json){
        try{
            f.getParentFile().mkdirs();
            File tmp=new File(f.getParentFile(),f.getName()+".part");
            Files.write(tmp.toPath(),json.getBytes(StandardCharsets.UTF_8));
            try{ Files.move(tmp.toPath(),f.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE); }
            catch(Exception e){ Files.move(tmp.toPath(),f.toPath(),StandardCopyOption.REPLACE_EXISTING); }
            prune();
        }catch(Throwable ignored){}
    }
    /** Límite duro del catálogo: fuera archivos más viejos hasta bajar de 20MB. */
    void prune(){
        try{
            List<File> files=new ArrayList<>(); collect(root,files);
            long total=0; for(File f:files) total+=f.length();
            files.sort(Comparator.comparingLong(File::lastModified));
            for(File f:files){ if(total<=MAX_CATALOG_BYTES) break; total-=f.length(); f.delete(); }
        }catch(Throwable ignored){}
    }
    private static void collect(File d,List<File> out){
        File[] fs=d.listFiles(); if(fs==null)return;
        for(File f:fs){ if(f.isDirectory())collect(f,out); else out.add(f); }
    }
    private static long treeSize(File d){ List<File> l=new ArrayList<>(); collect(d,l);
        long t=0; for(File f:l)t+=f.length(); return t; }
    private static void deleteTree(File d){
        File[] fs=d.listFiles(); if(fs!=null)for(File f:fs){ if(f.isDirectory())deleteTree(f); else f.delete(); }
        d.delete();
    }

    static String catsToJson(List<Models.Category> cats){
        JSONArray a=new JSONArray();
        for(Models.Category c:cats){ JSONObject o=new JSONObject();
            try{ o.put("id",c.id); o.put("name",c.name); }catch(Exception ignored){} a.put(o); }
        return a.toString();
    }
    static String itemsToJson(List<Models.Item> items){
        JSONArray a=new JSONArray();
        for(Models.Item it:items){ JSONObject o=new JSONObject();
            try{
                o.put("id",it.id); o.put("name",it.name); o.put("icon",it.icon);
                o.put("categoryId",it.categoryId); o.put("ext",it.ext); o.put("type",it.type);
                o.put("seriesId",it.seriesId); o.put("plot",it.plot); o.put("genre",it.genre);
                o.put("year",it.year); o.put("rating",it.rating); o.put("cast",it.cast);
                o.put("director",it.director); o.put("duration",it.duration); o.put("num",it.num);
            }catch(Exception ignored){}
            a.put(o);
        }
        return a.toString();
    }
    private List<Models.Category> readCats(File f){
        List<Models.Category> out=new ArrayList<>();
        try{
            if(!f.exists()) return out;
            JSONArray a=new JSONArray(new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));
            for(int i=0;i<a.length();i++){ JSONObject o=a.optJSONObject(i); if(o==null)continue;
                Models.Category c=new Models.Category();
                c.id=o.optString("id",""); c.name=o.optString("name","");
                if(!c.id.isEmpty()) out.add(c);
            }
        }catch(Throwable t){ f.delete(); return new ArrayList<>(); }
        return out;
    }
    private List<Models.Item> readItems(File f){
        List<Models.Item> out=new ArrayList<>();
        try{
            if(!f.exists()) return out;
            JSONArray a=new JSONArray(new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));
            for(int i=0;i<a.length();i++){ JSONObject o=a.optJSONObject(i); if(o==null)continue;
                Models.Item it=new Models.Item();
                it.id=o.optString("id",""); if(it.id.isEmpty())continue;
                it.name=o.optString("name","Sin nombre"); it.normName=XtreamClient.normName(it.name);
                it.icon=o.optString("icon",""); it.categoryId=o.optString("categoryId","");
                it.ext=o.optString("ext",""); it.type=o.optString("type","live");
                it.seriesId=o.optString("seriesId",""); it.plot=o.optString("plot","");
                it.genre=o.optString("genre",""); it.year=o.optString("year","");
                it.rating=o.optString("rating",""); it.cast=o.optString("cast","");
                it.director=o.optString("director",""); it.duration=o.optString("duration","");
                it.num=o.optInt("num",i+1);
                out.add(it);
            }
        }catch(Throwable t){ f.delete(); return new ArrayList<>(); }
        return out;
    }
    static String sha256Hex(byte[] data){
        try{ byte[] d=MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder s=new StringBuilder(); for(byte x:d)s.append(String.format("%02x",x));
            return s.toString();
        }catch(Exception e){ return "cuenta"; }
    }
}
