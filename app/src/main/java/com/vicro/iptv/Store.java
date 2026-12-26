package com.vicro.iptv;
import android.content.*;
import org.json.*;
import java.util.*;
import java.security.MessageDigest;
import java.security.SecureRandom;

/** Datos locales: sesión recordada (opcional), favoritos, historial/seguir viendo, PIN parental. */
public class Store {
    private final SharedPreferences p;
    public Store(Context c){ p=c.getSharedPreferences("vicrotv",Context.MODE_PRIVATE); }
    public String get(String k,String d){ return p.getString(k,d); }
    public void put(String k,String v){ p.edit().putString(k,v).apply(); }
    public boolean getB(String k,boolean d){ return p.getBoolean(k,d); }
    public void putB(String k,boolean v){ p.edit().putBoolean(k,v).apply(); }
    public void remove(String k){ p.edit().remove(k).apply(); }

    private String currentAccount=null;
    /** Cuenta de la sesión actual (aunque no se recuerde): favoritos/historial no se mezclan. */
    public void setCurrentAccount(String server,String user){
        currentAccount=(server==null?"":server)+"|"+(user==null?"":user);
        synchronized(this){ favCache=null; favCacheKey=null; }
    }
    private String accountKey(){ return currentAccount!=null?currentAccount:get("server","")+"|"+get("user",""); }

    // Cache de favoritos: isFav() se llama por cada fila de listas de miles;
    // re-parsear el JSONArray en cada llamada costaba ~0.4s por pantalla.
    private Set<String> favCache=null; private String favCacheKey=null;
    private synchronized Set<String> favSet(){
        String k=accountKey();
        if(favCache==null||!k.equals(favCacheKey)){
            favCache=new HashSet<>(); favCacheKey=k;
            try{ JSONArray a=new JSONArray(p.getString("fav:"+k,"[]"));
                for(int i=0;i<a.length();i++)favCache.add(a.optString(i));
            }catch(Exception ignored){}
        }
        return favCache;
    }
    public Set<String> favorites(){ return new HashSet<>(favSet()); }
    public boolean isFav(Models.Item it){ return it!=null&&favSet().contains(it.key()); }
    public boolean toggleFav(Models.Item it){
        Set<String> s=favSet(); boolean now;
        if(s.contains(it.key())){ s.remove(it.key()); now=false; } else { s.add(it.key()); now=true; }
        JSONArray a=new JSONArray(); for(String x:s)a.put(x);
        p.edit().putString("fav:"+accountKey(),a.toString()).apply();
        return now;
    }
    public static class Hist { public Models.Item item; public long pos=0,dur=0,when=0; }
    public List<Hist> history(){
        List<Hist> out=new ArrayList<>();
        try{ JSONArray a=new JSONArray(p.getString("hist:"+accountKey(),"[]"));
            for(int i=0;i<a.length();i++){ JSONObject o=a.optJSONObject(i); if(o==null)continue;
                Hist h=new Hist(); Models.Item it=new Models.Item();
                it.id=o.optString("id"); it.name=o.optString("name"); it.icon=o.optString("icon");
                it.type=o.optString("type","movie"); it.ext=o.optString("ext","mp4");
                // Historial viejo: el episodio se guardaba como type=series con id de episodio
                if("series".equals(it.type)&&it.name!=null&&it.name.matches(".* · T\\d+ E\\d+.*")) it.type="episode";
                h.item=it; h.pos=o.optLong("pos"); h.dur=o.optLong("dur"); h.when=o.optLong("when");
                if(h.pos<=0) continue; // terminada o sin avance: no es "seguir viendo"
                out.add(h);
            }
        }catch(Exception ignored){}
        Collections.sort(out,(x,y)->Long.compare(y.when,x.when));
        return out;
    }
    public void saveHistory(Models.Item it,long pos,long dur){
        List<Hist> list=history();
        list.removeIf(h->h.item.key().equals(it.key()));
        // Terminada (pos 0 al acabar o faltan <15s): sale de Seguir viendo, no queda pendiente
        boolean finished = pos<=0 || (dur>0 && pos>dur-15000);
        if(!finished){
            Hist h=new Hist(); h.item=it; h.pos=pos; h.dur=dur; h.when=System.currentTimeMillis();
            list.add(0,h);
        }
        while(list.size()>40) list.remove(list.size()-1);
        JSONArray a=new JSONArray();
        for(Hist x:list){ JSONObject o=new JSONObject();
            try{ o.put("id",x.item.id); o.put("name",x.item.name); o.put("icon",x.item.icon);
                 o.put("type",x.item.type); o.put("ext",x.item.ext);
                 o.put("pos",x.pos); o.put("dur",x.dur); o.put("when",x.when); }catch(Exception ignored){}
            a.put(o);
        }
        p.edit().putString("hist:"+accountKey(),a.toString()).apply();
    }
    // ---- PIN parental: solo hash con sal (SHA-256), nunca texto plano ----
    public boolean hasPin(){
        if(!get("pinHash","").isEmpty()) return true;
        String legacy=get("pin","");
        if(!legacy.isEmpty()){ setPin(legacy); remove("pin"); return true; } // migra el PIN plano viejo
        return false;
    }
    public void setPin(String pin){
        byte[] salt=new byte[16]; new SecureRandom().nextBytes(salt);
        put("pinHash",hex(salt)+":"+hex(sha256(salt,pin)));
        remove("pin");
    }
    public boolean checkPin(String pin){
        if(pin==null||!hasPin()) return false;
        String[] parts=get("pinHash","").split(":");
        if(parts.length!=2) return false;
        String calc=hex(sha256(unhex(parts[0]),pin));
        return MessageDigest.isEqual(calc.getBytes(),parts[1].getBytes());
    }
    private static byte[] sha256(byte[] salt,String pin){
        try{ MessageDigest md=MessageDigest.getInstance("SHA-256");
            md.update(salt); return md.digest(pin.getBytes("UTF-8"));
        }catch(Exception e){ return new byte[0]; }
    }
    private static String hex(byte[] b){ StringBuilder s=new StringBuilder(); for(byte x:b)s.append(String.format("%02x",x)); return s.toString(); }
    private static byte[] unhex(String s){
        try{
            byte[] b=new byte[s.length()/2];
            for(int i=0;i<b.length;i++) b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);
            return b;
        }catch(Exception e){ return new byte[0]; } // pinHash corrupto no tumba la app
    }
    /** Logout completo: fuera servidor/usuario/clave recordados (favoritos e historial quedan por cuenta). */
    public void clearSession(){
        p.edit().remove("server").remove("user").remove("pass")
            .putBoolean("rememberUser",false).putBoolean("rememberPass",false).apply();
        synchronized(this){ favCache=null; favCacheKey=null; }
    }
    public long resumePos(Models.Item it){
        for(Hist h:history()) if(h.item.key().equals(it.key()))
            return (h.dur>0 && h.pos>h.dur-15000)?0:h.pos;
        return 0;
    }
}
