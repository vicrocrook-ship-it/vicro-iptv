package com.vicro.iptv;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.GZIPInputStream;

/** Cliente Xtream Codes directo al servidor del usuario. Sin proxies, sin logs de credenciales. */
public class XtreamClient {
    public String server="", user="", pass="";
    private final ExecutorService net = Executors.newFixedThreadPool(4);
    private final Map<String,String> cookies = new ConcurrentHashMap<>();
    private static final String UA_APP = "VicroTV/2.0 (Android)";
    private static final String UA_WEB = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";
    public interface Cb<T>{ void ok(T v); void err(String msg); }

    public static String normalizeServer(String s){
        if(s==null) return "";
        s=s.trim().replaceAll("\\s+","");
        s=s.replaceAll("(?i)/player_api\\.php.*$","");
        s=s.replaceAll("/+$","");
        if(!s.isEmpty() && !s.toLowerCase(Locale.ROOT).startsWith("http://") && !s.toLowerCase(Locale.ROOT).startsWith("https://"))
            s="http://"+s;
        // quita credenciales incrustadas usuario:clave@
        s=s.replaceAll("^(https?://)[^/@]+@","$1");
        return s;
    }
    public void set(String srv,String u,String p){ server=normalizeServer(srv); user=u==null?"":u.trim(); pass=p==null?"":p.trim(); }
    /** Logout completo: sin credenciales ni cookies en memoria. */
    public void clearCredentials(){ server=""; user=""; pass=""; cookies.clear(); }

    private String apiUrl(String action, Map<String,String> extra){
        StringBuilder b=new StringBuilder(server).append("/player_api.php?username=")
            .append(enc(user)).append("&password=").append(enc(pass));
        if(action!=null && !action.isEmpty()) b.append("&action=").append(enc(action));
        if(extra!=null) for(Map.Entry<String,String> e:extra.entrySet())
            b.append("&").append(enc(e.getKey())).append("=").append(enc(e.getValue()));
        return b.toString();
    }
    static String enc(String s){ try{ return URLEncoder.encode(s==null?"":s,"UTF-8"); }catch(Exception e){ return ""; } }
    public String liveUrl(String id,String ext){ return server+"/live/"+enc(user)+"/"+enc(pass)+"/"+id+"."+cleanExt(ext,"m3u8"); }
    public String movieUrl(String id,String ext){ return server+"/movie/"+enc(user)+"/"+enc(pass)+"/"+id+"."+cleanExt(ext,"mp4"); }
    public String seriesUrl(String id,String ext){ return server+"/series/"+enc(user)+"/"+enc(pass)+"/"+id+"."+cleanExt(ext,"mp4"); }
    static String cleanExt(String e,String def){
        if(e==null) return def;
        e=e.trim().toLowerCase(Locale.ROOT);
        // "mkv?token=x" / "mp4#t=1": la extension es lo de antes del token
        int cut=e.length();
        for(char sep:new char[]{'?','#','/','\\','&'}){ int i=e.indexOf(sep); if(i>=0&&i<cut)cut=i; }
        e=e.substring(0,cut).replaceAll("[^a-z0-9]","");
        if(e.isEmpty()||e.equals("null")||e.length()>8) return def;
        return e;
    }

    /** GET con reintento UA navegador ante 401/403, redirects manuales conservando query, cookies por host. */
    String httpGet(String urlStr) throws Exception {
        Exception last=null;
        String[] uas={UA_APP, UA_WEB};
        for(int attempt=0; attempt<uas.length; attempt++){
            String current=urlStr;
            for(int hop=0; hop<6; hop++){
                HttpURLConnection c=null;
                try{
                    URL u=new URL(current);
                    c=(HttpURLConnection)u.openConnection();
                    c.setConnectTimeout(15000); c.setReadTimeout(30000);
                    c.setInstanceFollowRedirects(false);
                    c.setRequestProperty("User-Agent",uas[attempt]);
                    c.setRequestProperty("Accept","application/json,*/*");
                    c.setRequestProperty("Accept-Language","es");
                    c.setRequestProperty("Accept-Encoding","gzip");
                    String ck=cookies.get(u.getHost());
                    if(ck!=null) c.setRequestProperty("Cookie",ck);
                    int code=c.getResponseCode();
                    saveCookies(u.getHost(),c);
                    if(code>=300 && code<400){
                        String loc=c.getHeaderField("Location");
                        if(loc==null||loc.isEmpty()) throw new IOException("http"+code);
                        URL next=new URL(u,loc);
                        String nq=next.getQuery();
                        if((nq==null||nq.isEmpty()) && u.getQuery()!=null && !u.getQuery().isEmpty())
                            current=next.getProtocol()+"://"+next.getAuthority()+next.getPath()+"?"+u.getQuery();
                        else current=next.toString();
                        continue;
                    }
                    if((code==401||code==403) && attempt==0){ last=new IOException("http"+code); break; }
                    if(code<200||code>=300) throw new IOException("http"+code);
                    InputStream in=c.getInputStream();
                    String encH=c.getContentEncoding();
                    if(encH!=null && encH.toLowerCase(Locale.ROOT).contains("gzip")) in=new GZIPInputStream(in);
                    ByteArrayOutputStream out=new ByteArrayOutputStream();
                    byte[] buf=new byte[16384]; int n; long total=0;
                    while((n=in.read(buf))!=-1){ total+=n; if(total>64L*1024*1024) throw new IOException("respuesta enorme"); out.write(buf,0,n); }
                    in.close();
                    return out.toString(StandardCharsets.UTF_8.name());
                }catch(IOException e){ last=e; if(e.getMessage()!=null && e.getMessage().startsWith("http")) { if(attempt==0 && (e.getMessage().equals("http401")||e.getMessage().equals("http403"))) break; throw e; } throw e; }
                finally{ if(c!=null) c.disconnect(); }
            }
        }
        throw last!=null?last:new IOException("network");
    }
    private void saveCookies(String host, HttpURLConnection c){
        try{
            List<String> set=c.getHeaderFields().get("Set-Cookie");
            if(set==null) return; StringBuilder b=new StringBuilder();
            for(String s:set){ String pair=s.split(";")[0].trim(); if(!pair.isEmpty()){ if(b.length()>0)b.append("; "); b.append(pair);} }
            if(b.length()>0) cookies.put(host,b.toString());
        }catch(Exception ignored){}
    }
    private <T> void async(Callable<T> job, Cb<T> cb){
        net.execute(()->{
            try{ T v=job.call(); Ui.post(()->cb.ok(v)); }
            catch(Exception e){ String m=friendly(e); Ui.post(()->cb.err(m)); }
        });
    }
    static String friendly(Exception e){
        String m=e.getMessage()==null?"":e.getMessage();
        if(m.equals("cuenta-vencida")) return "Tu cuenta venció o está desactivada. Renueva con tu proveedor para seguir viendo.";
        if(m.equals("http401")) return "El servidor no aceptó el ingreso (401). Revisa usuario y contraseña con el ojo 👁️.";
        if(m.equals("http403")) return "El servidor bloqueó el ingreso (403). No es tu clave: puede ser bloqueo del proveedor.";
        if(m.startsWith("http")) return "El servidor respondió con error ("+m+"). Revisa la dirección.";
        if(e instanceof SocketTimeoutException) return "El servidor no respondió a tiempo. Revisa tu internet o el servidor.";
        if(e instanceof UnknownHostException) return "No se encontró ese servidor. Revisa la dirección.";
        if(m.contains("JSON")||e instanceof JSONException) return "Ese servidor no respondió como Xtream Codes.";
        return "No se pudo conectar. Revisa servidor e internet.";
    }

    public void login(Cb<Models.Account> cb){
        async(()->{
            String body=httpGet(apiUrl(null,null));
            JSONObject o=new JSONObject(body);
            JSONObject ui=o.optJSONObject("user_info");
            Models.Account a=new Models.Account();
            long exp=0;
            if(ui!=null){
                // auth llega como 1, "1", true o "true" segun el panel
                Object av=ui.opt("auth");
                a.auth = av instanceof Boolean ? (Boolean)av
                    : av instanceof Number ? ((Number)av).intValue()!=0
                    : av!=null && ("1".equals(av.toString().trim())||"true".equalsIgnoreCase(av.toString().trim()));
                a.status=ui.optString("status","");
                a.maxConn=ui.optString("max_connections","");
                a.activeConn=ui.optString("active_cons","");
                exp=longVal(ui.opt("exp_date"));
                if(exp>0) a.expDate=new java.text.SimpleDateFormat("dd/MM/yyyy",Locale.ROOT).format(new Date(exp*1000L));
            }
            if(!a.auth) throw new IOException("http401");
            // Cuenta vencida/desactivada: avisar aqui, no entrar a un catalogo que fallara sin explicacion.
            // Margen de 1 dia por reloj/zona del panel; exp_date=0 o ausente = sin vencimiento.
            String st=a.status.trim().toLowerCase(Locale.ROOT);
            if(st.equals("expired")||st.equals("banned")||st.equals("disabled")
                || (exp>0 && exp < System.currentTimeMillis()/1000 - 86400))
                throw new IOException("cuenta-vencida");
            return a;
        },cb);
    }
    public void categories(String kind, Cb<List<Models.Category>> cb){
        String action = kind.equals("movie")?"get_vod_categories":kind.equals("series")?"get_series_categories":"get_live_categories";
        async(()->{
            JSONArray arr=toArray(httpGet(apiUrl(action,null)));
            List<Models.Category> out=new ArrayList<>();
            for(int i=0;i<arr.length();i++){ JSONObject o=arr.optJSONObject(i); if(o==null)continue;
                Models.Category c=new Models.Category();
                c.id=o.optString("category_id",""); c.name=o.optString("category_name","");
                if(!c.id.isEmpty()) out.add(c);
            }
            return out;
        },cb);
    }
    public void streams(String kind, String catId, Cb<List<Models.Item>> cb){
        String action = kind.equals("movie")?"get_vod_streams":kind.equals("series")?"get_series":"get_live_streams";
        Map<String,String> extra=new HashMap<>();
        if(catId!=null && !catId.isEmpty() && !catId.equals("all")) extra.put("category_id",catId);
        async(()->{
            JSONArray arr=toArray(httpGet(apiUrl(action,extra)));
            List<Models.Item> out=new ArrayList<>(arr.length());
            for(int i=0;i<arr.length();i++){ JSONObject o=arr.optJSONObject(i); if(o==null)continue;
                Models.Item it=new Models.Item(); it.type=kind;
                it.id = kind.equals("series")? o.optString("series_id","") : o.optString("stream_id","");
                if(it.id.isEmpty()) continue;
                it.name=o.optString("name","Sin nombre"); it.normName=normName(it.name);
                it.icon=o.optString(kind.equals("series")?"cover":"stream_icon","");
                it.categoryId=o.optString("category_id","");
                it.ext=cleanExt(o.optString("container_extension",""), kind.equals("live")?"m3u8":"mp4");
                it.num=o.optInt("num",i+1);
                it.plot=o.optString("plot",""); it.genre=o.optString("genre","");
                it.year=o.optString("releaseDate",o.optString("release_date",""));
                it.rating=o.optString("rating","");
                it.cast=o.optString("cast",""); it.director=o.optString("director","");
                out.add(it);
            }
            return out;
        },cb);
    }
    public void vodInfo(String id, Cb<Models.Item> cb){
        Map<String,String> e=new HashMap<>(); e.put("vod_id",id);
        async(()->{
            JSONObject o=new JSONObject(httpGet(apiUrl("get_vod_info",e)));
            JSONObject info=o.optJSONObject("info"); Models.Item it=new Models.Item(); it.type="movie"; it.id=id;
            if(info!=null){
                it.name=info.optString("name",""); it.icon=info.optString("movie_image","");
                it.plot=info.optString("plot",info.optString("description",""));
                it.genre=info.optString("genre",""); it.year=info.optString("releasedate","");
                it.rating=info.optString("rating",""); it.cast=info.optString("cast","");
                it.director=info.optString("director",""); it.duration=info.optString("duration","");
            }
            JSONObject md=o.optJSONObject("movie_data");
            if(md!=null){
                it.ext=cleanExt(md.optString("container_extension",""),"mp4");
                String sid=md.optString("stream_id","");
                if(sid!=null&&!sid.trim().isEmpty()&&!"null".equals(sid)) it.id=sid.trim();
                if(it.name.isEmpty())it.name=md.optString("name","");
            } else it.ext="mp4";
            return it;
        },cb);
    }
    public void seriesInfo(String id, Cb<JSONObject> cb){
        Map<String,String> e=new HashMap<>(); e.put("series_id",id);
        async(()->new JSONObject(httpGet(apiUrl("get_series_info",e))),cb);
    }
    public void epg(String streamId, Cb<List<Models.EpgEntry>> cb){
        Map<String,String> e=new HashMap<>(); e.put("stream_id",streamId); e.put("limit","8");
        async(()->{
            JSONObject o=new JSONObject(httpGet(apiUrl("get_short_epg",e)));
            JSONArray arr=o.optJSONArray("epg_listings");
            List<Models.EpgEntry> out=new ArrayList<>();
            if(arr!=null) for(int i=0;i<arr.length();i++){ JSONObject x=arr.optJSONObject(i); if(x==null)continue;
                Models.EpgEntry en=new Models.EpgEntry();
                en.title=b64(x.optString("title","")); en.desc=b64(x.optString("description",""));
                en.start=x.optLong("start_timestamp",0); en.end=x.optLong("stop_timestamp",0);
                out.add(en);
            }
            Collections.sort(out,(a,b)->Long.compare(a.start,b.start));
            return out;
        },cb);
    }
    static String normName(String s){
        if(s==null) return "";
        return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT),java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}","");
    }
    static long longVal(Object v){
        if(v instanceof Number) return ((Number)v).longValue();
        if(v!=null){ try{ return Long.parseLong(v.toString().trim()); }catch(Exception ignored){} }
        return 0;
    }
    static String b64(String s){
        if(s==null||s.isEmpty()) return "";
        try{ return new String(Base64.getDecoder().decode(s),StandardCharsets.UTF_8); }
        catch(Exception e){ return s; }
    }
    static JSONArray toArray(String body) throws Exception {
        body=body.trim();
        if(body.startsWith("[")) return new JSONArray(body);
        JSONObject o=new JSONObject(body);
        // algunos paneles devuelven objeto indexado
        JSONArray arr=new JSONArray();
        Iterator<String> keys=o.keys();
        while(keys.hasNext()) arr.put(o.get(keys.next()));
        return arr;
    }
}
