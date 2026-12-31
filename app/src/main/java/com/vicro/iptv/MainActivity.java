package com.vicro.iptv;
import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.source.*;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import org.json.*;
import java.text.Normalizer;
import java.util.*;

/** Vicro TV — «Entretenimiento sin límites». Interfaz propia tipo cine, ExoPlayer Media3, horizontal. */
public class MainActivity extends Activity {
    // Fase 1 Premium: tokens en TvUi; alias para no tocar llamadas existentes.
    static final int BG=TvUi.BG, PANEL=TvUi.PANEL, PANEL2=TvUi.PANEL2, TXT=TvUi.TXT,
        MUT=TvUi.MUT, ORANGE=TvUi.ACCENT, ORANGE2=TvUi.BRAND_VIOLET, RED=TvUi.RED, GREEN=TvUi.GREEN;
    XtreamClient client=new XtreamClient();
    CatalogCache catalogCache; boolean updateChecked=false; Updater.Info pendingUpdate; boolean pendingInstall=false;
    Store store; Models.Account account;
    FrameLayout content; LinearLayout bottomNav; FrameLayout rootFrame;
    View splashView; // arranque breve sobre el contenido; no bloquea la sesión guardada
    String tab="home";
    List<Models.Item> live=new ArrayList<>(), movies=new ArrayList<>(), series=new ArrayList<>();
    List<Models.Category> liveCats=new ArrayList<>(), movieCats=new ArrayList<>(), seriesCats=new ArrayList<>();
    // Caché por categoría del proveedor: tocar una categoría ya cargada no vuelve a la red.
    final Map<String,List<Models.Item>> liveByCat=new HashMap<>(), movieByCat=new HashMap<>(), seriesByCat=new HashMap<>();
    // Etapa 1: una descarga por categoría; todos los solicitantes esperan
    // en pendingCats y reciben aviso al pintar caché y al terminar la red.
    // El token identifica la carga vigente: una respuesta vieja nunca borra
    // el estado de una carga nueva tras refrescar o cerrar sesión.
    final Map<String,Object> loadingCats=new HashMap<>();
    final Map<String,List<Runnable>> pendingCats=new HashMap<>();
    String liveGroup="all", movieGroup="all", seriesGroup="all";
    boolean liveShowCats=false; // rediseño TV: una sola fila de chips (paises o categorias)
    int loadGeneration=0; // respuestas viejas no pintan sobre la sesión/pestaña nueva
    ExoPlayer player; VicroPlayerView playerView;
    Models.Item nowPlaying; String nowUrl=""; int retryCount=0; boolean triedAlt=false;
    Models.Item lastChannel; int playToken=0;
    String lastAudioDiag=""; boolean audioFixTried=false;
    String lastVideoCodec="", lastAudioCodec="";
    boolean inShell=false, pinUnlocked=false, fullscreenOpen=false;
    // Overlay de canales sobre el fullscreen en vivo (referencia Xuper,
    // identidad Vicro): panel hijo del mismo FrameLayout, sin overlay()
    // nuevo ni segundo reproductor; abrir/cerrar no recarga el canal.
    View livePanel=null; ListView livePanelList=null;
    ChannelAdapter livePanelAdapter=null;
    final List<Models.Item> livePanelShown=new ArrayList<>();
    LinearLayout livePanelMenu=null; TextView livePanelTitle=null, livePanelEmpty=null;
    Runnable onChannelPicked=null; boolean panelOpenedByOk=false;
    // Fase A Premium: TV en vivo entra directo a fullscreen (sin
    // miniplayer); BACK sin panel vuelve al inicio/riel.
    boolean liveDirectFullscreen=false; EditText livePanelSearch=null;
    // Series A: contexto en memoria para volver a la misma serie/
    // temporada/episodio (BACK) y calcular el siguiente episodio.
    Models.Item seriesCtxItem=null; String seriesCtxSeason="";
    String seriesCtxEpisodeId=""; int seriesCtxScrollY=0; int seriesCtxToken=0;
    final List<String> seriesCtxSeasons=new ArrayList<>();
    final Map<String,List<Models.Item>> seriesCtxEpisodes=new HashMap<>();
    Button nextEpisodeBtn=null; Models.Item nextEpisodeItem=null;
    int nextEpisodeShownToken=-1;
    // Fase 2 TV Box: foco de origen del overlay y mapa vista->item (MENU/long-OK favorito)
    final java.util.List<View> overlayReturnFocus=new java.util.ArrayList<>(); // admite null (sin foco origen)
    final Map<View,Models.Item> focusItems=new java.util.WeakHashMap<>();
    String pendingFocusKey=null;
    boolean lastInputWasKey=false;
    // Fase 2.1 auditoria: long-OK explicito sobre tarjetas/filas.
    View okDownView=null; Models.Item okDownItem=null; boolean okLongFired=false;
    final Runnable okLongRunnable=()->{
        if(okDownView!=null && okDownItem!=null && getCurrentFocus()==okDownView){
            okLongFired=true;
            toggleFavFromFocus(okDownView,okDownItem);
        }
    };
    HandlerLike ticker=new HandlerLike();
    static class HandlerLike{ android.os.Handler h=new android.os.Handler(android.os.Looper.getMainLooper()); }

    int dp(int v){ return TvUi.dp(this,v); }
    int heightDp(){ return TvUi.heightDp(this); }
    int widthDp(){ return TvUi.widthDp(this); }
    /** Logo profesional aprobado (V dorada con play) en splash/login/cabecera. */
    ImageView logoImage(){
        ImageView iv=new ImageView(this);
        iv.setImageDrawable(new Brand.LogoDrawable(true));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setContentDescription("Logotipo de Vicro TV");
        return iv;
    }
    GradientDrawable round(int color,int r){ return TvUi.round(this,color,r); }
    android.graphics.drawable.StateListDrawable focusBg(int color,int r){ return TvUi.focusBg(this,color,r); }
    GradientDrawable panelStrokeFocus(boolean has){ return TvUi.panelStrokeFocus(this,has); }
    GradientDrawable grad(){ return TvUi.grad(this); }
    TextView tv(String s,int size,int color,boolean bold){ return TvUi.tv(this,s,size,color,bold); }
    Button btn(String s,boolean primary){ return TvUi.btn(this,s,primary); }
    EditText input(String hint,boolean password){ return TvUi.input(this,hint,password); }
    void toast(String s){ TvUi.toast(this,s); }
    static String norm(String s){ return TvUi.norm(s); }
    boolean isTv(){
        int mode=getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_TYPE_MASK;
        if(mode==android.content.res.Configuration.UI_MODE_TYPE_TELEVISION) return true;
        // TV Box baratas: muchas no reportan UI_MODE_TYPE_TELEVISION.
        android.content.pm.PackageManager pm=getPackageManager();
        if(pm!=null && pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)) return true;
        // Sin pantalla tactil = se maneja con control (box/TV), foco D-pad obligatorio.
        return pm!=null && !pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN);
    }
    /** Foco inicial para control remoto: sin toque, el D-pad necesita un foco visible.
     *  No depende de isTv(): boxes economicas con ROM de telefono (touchscreen,
     *  sin leanback) tambien se manejan con mando. En tactil no roba foco. */
    void focusFirst(View root){
        if(root==null) return;
        root.post(()->{
            View cur=getCurrentFocus();
            View ov=rootFrame==null?null:rootFrame.findViewWithTag("overlay");
            if(cur!=null && cur.isShown() && (isDescendant(root,cur) || ov==null)) return;
            View target=findPreferredFocusable(root);
            if(target==null) target=findFocusable(root,true);
            if(target==null) target=findFocusable(root,false);
            if(target!=null){ if(isTv()||lastInputWasKey) target.requestFocusFromTouch(); else target.requestFocus(); }
        });
    }
    boolean isDescendant(View root,View v){
        for(View x=v;x!=null;x=(x.getParent() instanceof View)?(View)x.getParent():null)
            if(x==root) return true;
        return false;
    }
    View findPreferredFocusable(View v){
        if(v==null || v.getVisibility()!=View.VISIBLE) return null;
        if("overlayPreferredFocus".equals(v.getTag()) && v.isFocusable() && v.isEnabled()) return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                View r=findPreferredFocusable(g.getChildAt(i));
                if(r!=null) return r;
            }
        }
        return null;
    }
    View findFocusable(View v){ return findFocusable(v,false); }
    View findFocusable(View v,boolean skipInitial){
        if(v==null || v.getVisibility()!=View.VISIBLE) return null;
        if(v.isFocusable() && v.isEnabled() && !(v instanceof ScrollView)
                && !(v instanceof HorizontalScrollView) && !(v instanceof RecyclerView)
                && !(v instanceof ListView)
                && !(skipInitial && "focusSkipInitial".equals(v.getTag()))) return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                View r=findFocusable(g.getChildAt(i),skipInitial);
                if(r!=null) return r;
            }
        }
        return null;
    }
    String focusKey(View v){
        if(v==null) return null;
        Object tag=v.getTag();
        if(tag instanceof String && (((String)tag).startsWith("chip:")||isTabTag((String)tag)))
            return (String)tag;
        CharSequence cd=v.getContentDescription();
        if(cd!=null && cd.toString().startsWith("item:")) return cd.toString();
        if(v instanceof Button) return "btn:"+((Button)v).getText();
        return null;
    }
    boolean isTabTag(String t){
        return "home".equals(t)||"live".equals(t)||"movie".equals(t)||"series".equals(t)||"profile".equals(t);
    }
    View findByFocusKey(View v,String key){
        if(v==null||key==null||v.getVisibility()!=View.VISIBLE) return null;
        if(key.equals(focusKey(v)) && v.isFocusable() && v.isEnabled()) return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                View r=findByFocusKey(g.getChildAt(i),key);
                if(r!=null) return r;
            }
        }
        return null;
    }
    boolean restoreFocusByKey(View root,String key){
        View t=findByFocusKey(root,key);
        if(t!=null){ if(isTv()||lastInputWasKey) t.requestFocusFromTouch(); else t.requestFocus(); return true; }
        return false;
    }
    /** Tras reconstruir (chips/adapter/refresco/red) restaura el elemento
     *  equivalente; si ya no existe y el foco se perdio, foco util inicial.
     *  Nunca roba foco si el usuario esta en tactil o el foco sigue valido. */
    void restoreFocusAfterRebuild(String key){
        if(rootFrame==null) return;
        rootFrame.post(()->{
            try{
                if(getWindow().getDecorView().isInTouchMode() && !isTv() && !lastInputWasKey) return;
                View overlay=rootFrame.findViewWithTag("overlay");
                View scope=overlay!=null?overlay:(content!=null?content:rootFrame);
                // Chip que desaparece al reconstruir (pais -> categorias):
                // el framework deja el foco en el riel (home) y ABAJO ya no
                // entra a los canales (fallo fisico Ecuador, CI ec0==null
                // con foco en Button/home). Si el foco quedo fuera del
                // contenido, aterrizar en el chip "Todas" de TV en vivo:
                // desde ahi ABAJO entra a la primera fila.
                if(key!=null && key.startsWith("chip:") && scope!=null
                        && findByFocusKey(scope,key)==null){
                    View curChip=getCurrentFocus();
                    View chips=rootFrame.findViewWithTag("liveChips");
                    if((curChip==null || !isDescendant(scope,curChip))
                            && chips instanceof ViewGroup
                            && ((ViewGroup)chips).getChildCount()>0){
                        View target=findByFocusKey(scope,"chip:all");
                        if(target==null) target=((ViewGroup)chips).getChildAt(0);
                        if(target!=null && target.isFocusable()){
                            target.requestFocusFromTouch();
                            return;
                        }
                    }
                }
                View cur=getCurrentFocus();
                if(cur!=null && cur.isShown()) return;
                if(key!=null && scope!=null && restoreFocusByKey(scope,key)) return;
                if(key!=null && bottomNav!=null && restoreFocusByKey(bottomNav,key)) return;
                if(scope!=null) focusFirst(scope);
            }catch(Throwable ignored){}
        });
    }
    /** Trampa de foco del overlay: el D-pad nunca llega al fondo tapado. */
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        lastInputWasKey=false;
        return super.dispatchTouchEvent(event);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(event.getAction()==KeyEvent.ACTION_DOWN) lastInputWasKey=true;
        View overlay=rootFrame==null?null:rootFrame.findViewWithTag("overlay");
        int kc=event.getKeyCode();
        boolean okKey=kc==KeyEvent.KEYCODE_DPAD_CENTER
            ||kc==KeyEvent.KEYCODE_ENTER||kc==KeyEvent.KEYCODE_NUMPAD_ENTER;
        boolean navKey=kc==KeyEvent.KEYCODE_DPAD_UP||kc==KeyEvent.KEYCODE_DPAD_DOWN
            ||kc==KeyEvent.KEYCODE_DPAD_LEFT||kc==KeyEvent.KEYCODE_DPAD_RIGHT||okKey;
        if(navKey && event.getAction()==KeyEvent.ACTION_DOWN && getCurrentFocus()==null){
            // Box economica sin isTv: la primera tecla del mando crea el foco.
            focusFirst(overlay!=null?overlay:(content!=null?content:rootFrame));
            return true;
        }
        boolean dpad=kc==KeyEvent.KEYCODE_DPAD_UP||kc==KeyEvent.KEYCODE_DPAD_DOWN
            ||kc==KeyEvent.KEYCODE_DPAD_LEFT||kc==KeyEvent.KEYCODE_DPAD_RIGHT;
        // Overlay de canales en vivo fullscreen: OK abre la lista sobre el
        // video, IZQUIERDA va a paises, DERECHA vuelve a canales, OK sobre
        // un canal lo reproduce y cierra, BACK cierra el panel (onBackPressed).
        if(fullscreenOpen && overlay!=null && nowPlaying!=null
                && "live".equals(nowPlaying.type) && (dpad||okKey)){
            View f=getCurrentFocus();
            if(livePanelOpen()){
                boolean inList=f!=null && livePanelList!=null && isDescendant(livePanelList,f);
                boolean inMenu=f!=null && livePanelMenu!=null && isDescendant(livePanelMenu,f);
                boolean inSearch=f!=null && f==livePanelSearch;
                if(event.getAction()==KeyEvent.ACTION_DOWN){
                    if(inSearch && (kc==KeyEvent.KEYCODE_DPAD_RIGHT
                            || kc==KeyEvent.KEYCODE_DPAD_DOWN)){ focusPanelRow(); return true; }
                    if(kc==KeyEvent.KEYCODE_DPAD_LEFT && inList){ focusPanelMenu(); return true; }
                    if(kc==KeyEvent.KEYCODE_DPAD_LEFT && inMenu) return true;
                    if(kc==KeyEvent.KEYCODE_DPAD_RIGHT && inMenu){ focusPanelRow(); return true; }
                    if(kc==KeyEvent.KEYCODE_DPAD_RIGHT && inList) return true;
                    if((kc==KeyEvent.KEYCODE_DPAD_UP||kc==KeyEvent.KEYCODE_DPAD_DOWN) && inMenu){
                        movePanelMenu(kc==KeyEvent.KEYCODE_DPAD_DOWN?1:-1); return true;
                    }
                } else if(okKey && panelOpenedByOk){
                    panelOpenedByOk=false; return true; // UP del OK que abrio: no elegir canal
                }
            } else if(okKey && (f==playerView
                    || (f!=null && playerView!=null && isDescendant(playerView,f)))){
                if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0){
                    panelOpenedByOk=true; openLivePanel((FrameLayout)overlay);
                }
                return true;
            }
        }
        // Fase 2.1: la trampa cubre flechas Y OK (CENTER/ENTER/NUMPAD_ENTER).
        // Si el foco quedo fuera del overlay, la tecla se consume (DOWN y UP,
        // para que el UP tampoco active) y el foco entra al overlay: OK nunca
        // activa una vista tapada. BACK no pasa por aqui: restaura como antes.
        if(overlay!=null && (dpad||okKey)){
            View before=getCurrentFocus();
            if(before==null || !isDescendant(overlay,before)){
                if(event.getAction()==KeyEvent.ACTION_DOWN) focusFirst(overlay);
                return true;
            }
            if(dpad && event.getAction()==KeyEvent.ACTION_DOWN){
                boolean handled=super.dispatchKeyEvent(event);
                View after=getCurrentFocus();
                View ov2=rootFrame.findViewWithTag("overlay");
                if(ov2!=null && (after==null || !isDescendant(ov2,after))){
                    before.requestFocus(); // borde del overlay: no escapar al fondo
                    return true;
                }
                return handled;
            }
        }
        // Entrada a la lista de canales: AbsListView.addFocusables() solo
        // expone como candidata la fila seleccionada/enfocada; sin seleccion
        // valida ninguna fila entra en la busqueda de foco y el D-pad salta
        // la lista entera (fallo fisico Ecuador, CI d42f4fa ec0==null).
        // ABAJO desde un chip (fila inmediata sobre la lista) enfoca la
        // primera fila visible; dentro de la lista manda ListView.
        if(kc==KeyEvent.KEYCODE_DPAD_DOWN && event.getAction()==KeyEvent.ACTION_DOWN
                && overlay==null && "live".equals(tab)){
            View f=getCurrentFocus();
            Object tag=f==null?null:f.getTag();
            View left=rootFrame==null?null:rootFrame.findViewWithTag("liveLeftColumn");
            if(f!=null && left!=null && isDescendant(left,f)
                    && focusItems.get(f)==null){
                if(tag instanceof String && ((String)tag).startsWith("chip:")){
                    View lv=rootFrame.findViewWithTag("liveList");
                    if(lv instanceof ListView && lv.getVisibility()==View.VISIBLE
                            && ((ListView)lv).getChildCount()>0){
                        View row=((ListView)lv).getChildAt(0);
                        if(row!=null && row.isFocusable()){
                            // Sin setSelection: relayout de AbsListView puede
                            // reciclar la fila y perder el foco recien dado
                            // (CI: foco en chip:all, ABAJO -> foco en home).
                            // Sin restaurar focusableInTouchMode a false:
                            // si el modo tactil aun consta, eso limpia el foco.
                            row.setFocusableInTouchMode(true);
                            if(!row.requestFocusFromTouch()) row.requestFocus();
                            return true;
                        }
                    }
                } else if("liveSearch".equals(tag)
                        || "Guía".equals(String.valueOf(f.getContentDescription()))
                        || "Favoritos".equals(String.valueOf(f.getContentDescription()))) {
                    // Buscador/iconos -> primer chip (paso previo a la lista)
                    View chips=rootFrame.findViewWithTag("liveChips");
                    if(chips instanceof ViewGroup && ((ViewGroup)chips).getChildCount()>0){
                        View chip=((ViewGroup)chips).getChildAt(0);
                        if(chip!=null && chip.isFocusable()){
                            chip.requestFocusFromTouch();
                            return true;
                        }
                    }
                }
            }
        }
        // Long-OK explicito: no depender de que el framework genere
        // long-click desde DPAD_CENTER. DOWN sobre tarjeta/fila arma un
        // temporizador; si vence, favorito y el UP se consume sin abrir.
        // Si el UP llega antes, es pulsacion corta y abre la ficha/canal.
        if(okKey){
            if(event.getAction()==KeyEvent.ACTION_DOWN){
                if(event.getRepeatCount()>0 && okDownView!=null) return true;
                View f=getCurrentFocus();
                Models.Item it=f==null?null:focusItems.get(f);
                if(it!=null && event.getRepeatCount()==0){
                    okDownView=f; okDownItem=it; okLongFired=false;
                    ticker.h.removeCallbacks(okLongRunnable);
                    ticker.h.postDelayed(okLongRunnable,550);
                    return true;
                }
            }else if(event.getAction()==KeyEvent.ACTION_UP && okDownView!=null){
                ticker.h.removeCallbacks(okLongRunnable);
                View v=okDownView; boolean wasLong=okLongFired;
                okDownView=null; okDownItem=null; okLongFired=false;
                if(!wasLong) v.performClick();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }
    /** Teclas del control TV Box: zapping y play/pausa sin tocar la pantalla. */
    @Override public boolean onKeyDown(int keyCode,KeyEvent event){
        if(event!=null && event.getRepeatCount()>0
                && keyCode!=KeyEvent.KEYCODE_CHANNEL_UP && keyCode!=KeyEvent.KEYCODE_CHANNEL_DOWN)
            return super.onKeyDown(keyCode,event);
        View o=rootFrame==null?null:rootFrame.findViewWithTag("overlay");
        boolean livePlaying=nowPlaying!=null && "live".equals(nowPlaying.type);
        switch(keyCode){
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_CHANNEL_DOWN: {
                if(!livePlaying) break;
                int dir=keyCode==KeyEvent.KEYCODE_CHANNEL_UP?1:-1;
                if(o instanceof FrameLayout && fullscreenOpen){ zap(dir,(FrameLayout)o); return true; }
                if("live".equals(tab)){
                    // Zapping en miniplayer: mismo pool/filtro que zap(), sin overlay.
                    List<Models.Item> pool=filterLive();
                    int idx=-1;
                    for(int i=0;i<pool.size();i++) if(pool.get(i).id.equals(nowPlaying.id)){ idx=i; break; }
                    if(idx<0){ pool=live; for(int i=0;i<pool.size();i++) if(pool.get(i).id.equals(nowPlaying.id)){ idx=i; break; } }
                    if(idx>=0 && !pool.isEmpty()){
                        Models.Item ch=pool.get((idx+dir+pool.size())%pool.size());
                        toast(ch.name);
                        if(landscape()){ liveDirectFullscreen=true; openFullscreen(ch,urlFor(ch)); }
                        else { playUrl(ch,urlFor(ch),true); showLive(); }
                    }
                    return true;
                }
                break;
            }
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE: {
                if(player==null || nowPlaying==null) break;
                try{
                    if(keyCode==KeyEvent.KEYCODE_MEDIA_PLAY) player.play();
                    else if(keyCode==KeyEvent.KEYCODE_MEDIA_PAUSE) player.pause();
                    else if(player.isPlaying()) player.pause(); else player.play();
                }catch(Throwable ignored){}
                return true;
            }
            case KeyEvent.KEYCODE_MENU: {
                View f=getCurrentFocus();
                Models.Item it=f==null?null:focusItems.get(f);
                if(it!=null){ toggleFavFromFocus(f,it); return true; }
                break;
            }
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: {
                if(livePlaying && o instanceof FrameLayout && fullscreenOpen){
                    zap(keyCode==KeyEvent.KEYCODE_MEDIA_NEXT?1:-1,(FrameLayout)o); return true;
                }
                break;
            }
        }
        return super.onKeyDown(keyCode,event);
    }
    void toggleFavFromFocus(View card,Models.Item it){
        boolean n=store.toggleFav(it);
        Object tag=card.getTag();
        if(tag instanceof Object[]){
            Object[] h=(Object[])tag;
            // poster: [img,fav,name,meta]  canal: [num,img,name,fav]
            for(Object x:h) if(x instanceof Button) ((Button)x).setText(n?"❤️":"🤍");
        }
        toast(n?"❤️ Añadido a favoritos":"Quitado de favoritos");
    }
    boolean landscape(){ return getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE; }

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        final Thread.UncaughtExceptionHandler prev=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((th,t)->{
            logError("uncaught",t);
            if(prev!=null)prev.uncaughtException(th,t);
        });
        Updater.init(this);
        store=new Store(this);
        catalogCache=new CatalogCache(new java.io.File(getFilesDir(),"catalog-cache"));
        rootFrame=new FrameLayout(this); rootFrame.setBackgroundColor(BG);
        setContentView(rootFrame);
        showSplash(); // capa visual breve; debajo sigue el flujo normal sin esperar
        initPlayer();
        String srv=store.get("server",""), usr=store.get("user",""), pwd=store.get("pass","");
        if(!srv.isEmpty() && !usr.isEmpty() && !pwd.isEmpty() && store.getB("rememberPass",false)){
            client.set(srv,usr,pwd); store.setCurrentAccount(client.server,client.user);
            catalogCache.setAccount(client.server,client.user);
            showShell(); showLoading("Entrando a Vicro TV…");
            // Arranque directo: contenido de caché al instante, login y refresco detrás.
            catalogCache.loadAsync(snap->{
                if(snap.hasContent() && inShell){ applySnapshot(snap); selectTab(tab); }
            });
            client.login(new XtreamClient.Cb<Models.Account>(){
                public void ok(Models.Account a){ account=a; loadAll(); }
                public void err(String m){
                    if(!live.isEmpty()||!movies.isEmpty()){
                        toast("Sin conexión: estás viendo tu contenido guardado.");
                    } else showLogin(m);
                }
            });
        } else showLogin(null);
    }
    void initPlayer(){
        DefaultTrackSelector ts=new DefaultTrackSelector(this);
        ts.setParameters(ts.buildUponParameters().setMaxVideoSize(3840,2160)
            .setPreferredAudioLanguage("es").setTunnelingEnabled(false)
            .setAllowVideoMixedMimeTypeAdaptiveness(true)
            .setAllowAudioMixedMimeTypeAdaptiveness(true));
        DataSource.Factory ds=new DefaultHttpDataSource.Factory()
            .setUserAgent("VicroTV/"+Updater.currentVersionName(this)+" (Android)")
            .setConnectTimeoutMs(15000).setReadTimeoutMs(30000)
            .setAllowCrossProtocolRedirects(true);
        // v2.6 audio real: extensión FFmpeg de Media3 (AAR publicado
        // org.jellyfin.media3:media3-ffmpeg-decoder 1.5.0+1, decodificadores
        // mp3[=MP1/MP2/MP3]/aac/ac3/eac3/dca/truehd/vorbis/opus/flac/alac/amr)
        // con EXTENSION_RENDERER_MODE_PREFER: suena solo, sin seleccionar nada,
        // también MP2/AC3/E-AC3 que el Motorola no decodifica por hardware.
        // Decoder fallback: si un decodificador falla, prueba otro.
        // v2.7 video: el AAR Jellyfin FFmpeg es SOLO audio (su
        // ExperimentalFfmpegVideoRenderer es un stub: supportsFormat=0,
        // createDecoder=null; la .so solo exporta JNI de audio). El video va
        // por MediaCodec del equipo con TODOS los decodificadores: hardware
        // primero y software del sistema (c2.android HEVC/VP9/AV1/MPEG-2
        // según equipo) como respaldo automático, sin seleccionar nada.
        MediaCodecSelector allDecoders=(mime,secure,tunneling)->{
            List<MediaCodecInfo> infos=new ArrayList<>(
                MediaCodecSelector.DEFAULT.getDecoderInfos(mime,secure,tunneling));
            // Si FFmpeg propio está disponible, no dejar que un decoder MPEG-2
            // de software del sistema (que puede anunciar soporte y fallar/mostrar
            // negro en ciertos Motorola) bloquee la ruta FFmpeg. Hardware real
            // conserva prioridad; si FFmpeg no carga, se mantienen los decoders OEM.
            String m=mime==null?"":mime.toLowerCase(Locale.ROOT);
            boolean mpeg2=m.equals(MimeTypes.VIDEO_MPEG2)||m.equals("video/mpeg")
                ||m.equals("video/mpeg2video")||m.equals("video/mp2v");
            if(mpeg2 && FfmpegVideoRenderer.NativeVideo.supportsCodec("mpeg2video"))
                infos.removeIf(info->!info.hardwareAccelerated);
            infos.sort((a,b)->Boolean.compare(b.hardwareAccelerated,a.hardwareAccelerated));
            return infos;
        };
        // v2.9: video FFmpeg (MPEG-2 etc.) como ÚLTIMO respaldo tras MediaCodec;
        // audio/intro/logo/actualización intactos. Hardware primero siempre.
        DefaultRenderersFactory renderers=new DefaultRenderersFactory(this){
            @Override protected void buildVideoRenderers(android.content.Context context,
                    int extensionRendererMode,
                    androidx.media3.exoplayer.mediacodec.MediaCodecSelector mediaCodecSelector,
                    boolean enableDecoderFallback, android.os.Handler eventHandler,
                    androidx.media3.exoplayer.video.VideoRendererEventListener eventListener,
                    long allowedVideoJoiningTimeMs,
                    java.util.ArrayList<androidx.media3.exoplayer.Renderer> out){
                super.buildVideoRenderers(context,extensionRendererMode,mediaCodecSelector,
                    enableDecoderFallback,eventHandler,eventListener,allowedVideoJoiningTimeMs,out);
                out.add(new FfmpegVideoRenderer(allowedVideoJoiningTimeMs,eventHandler,eventListener));
            }
        }
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector(allDecoders)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER);
        player=new ExoPlayer.Builder(this,renderers).setTrackSelector(ts)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(ds))
            .setLoadControl(new DefaultLoadControl.Builder()
                .setBufferDurationsMs(15000,50000,1500,3000).build())
            .build();
        player.setPlayWhenReady(true);
        player.addListener(new Player.Listener(){
            @Override public void onPlayerError(PlaybackException e){ onPlayError(e); }
            @Override public void onTracksChanged(Tracks tracks){ onAudioTracks(tracks); }
            @Override public void onPlaybackStateChanged(int state){
                if(state==Player.STATE_READY) retryCount=0;
                if(state==Player.STATE_ENDED && nowPlaying!=null && !"live".equals(nowPlaying.type)){
                    store.saveHistory(nowPlaying,0,player.getDuration());
                    handleEpisodeEnded();
                }
            }
        });
        playerView=new VicroPlayerView(this);
        playerView.setPlayer(player);
    }
    /** Si la pista de audio elegida no es compatible (AC3/E-AC3/MP2 en muchos
        celulares) y hay otra compatible, se cambia sola. Diagnóstico guardado. */
    void onAudioTracks(Tracks tracks){
        try{
            for(Tracks.Group g:tracks.getGroups()){
                if(g.getType()==C.TRACK_TYPE_VIDEO){
                    for(int i=0;i<g.length;i++) if(g.isTrackSelected(i)){
                        Format f=g.getTrackFormat(i);
                        lastVideoCodec=PlayDiag.videoCodecName(f.sampleMimeType,f.codecs);
                    }
                    continue;
                }
                if(g.getType()!=C.TRACK_TYPE_AUDIO) continue;
                boolean[] sup=new boolean[g.length], sel=new boolean[g.length];
                for(int i=0;i<g.length;i++){
                    sup[i]=g.isTrackSupported(i); sel[i]=g.isTrackSelected(i);
                    if(sel[i]){
                        Format f=g.getTrackFormat(i);
                        lastAudioCodec=AudioDiag.codecName(f.sampleMimeType,f.codecs);
                        lastAudioDiag=AudioDiag.diagLine(
                            lastAudioCodec,sup[i],f.channelCount,f.sampleRate);
                    }
                }
                int pick=AudioDiag.chooseSupportedAudio(sup,sel);
                if(pick>=0 && !audioFixTried){
                    audioFixTried=true;
                    player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                        .setOverrideForType(new TrackSelectionOverride(g.getMediaTrackGroup(),pick)).build());
                    Format f=g.getTrackFormat(pick);
                    toast("Audio cambiado a pista compatible ("+AudioDiag.codecName(f.sampleMimeType,f.codecs)+")");
                }
                return;
            }
            lastAudioDiag="Audio: sin pista de audio en la fuente";
        }catch(Throwable ignored){}
    }
    /** Formato alternativo en vivo: m3u8<->ts; cualquier otra extension (mpd, mp4, sin ext) -> m3u8. */
    static String altLiveUrl(String url){
        if(url==null) return "";
        int q=url.length();
        for(char sep:new char[]{'?','#'}){ int i=url.indexOf(sep); if(i>=0&&i<q)q=i; }
        String path=url.substring(0,q), rest=url.substring(q);
        String low=path.toLowerCase(Locale.ROOT);
        if(low.endsWith(".m3u8")) return path.substring(0,path.length()-5)+".ts"+rest;
        if(low.endsWith(".ts")) return path.substring(0,path.length()-3)+".m3u8"+rest;
        int dot=path.lastIndexOf('.'), slash=path.lastIndexOf('/');
        if(dot>slash) return path.substring(0,dot)+".m3u8"+rest;
        return path+".m3u8"+rest;
    }
    void onPlayError(PlaybackException e){
        if(nowPlaying==null) return;
        nextEpisodeShownToken=playToken; // error: no ofrecer siguiente
        if(nextEpisodeBtn!=null) nextEpisodeBtn.setVisibility(View.GONE);
        // En vivo: alternar de formato una vez (m3u8<->ts, otra ext -> m3u8)
        if("live".equals(nowPlaying.type) && !triedAlt){
            triedAlt=true;
            String alt=altLiveUrl(nowUrl);
            if(!alt.isEmpty() && !alt.equals(nowUrl)){
                toast("Reintentando con otro formato…");
                playUrl(nowPlaying,alt,false);
                return;
            }
        }
        if(retryCount<3 && PlayDiag.worthRetrying(e.errorCode)){
            retryCount++;
            toast("Se cortó la señal, recuperando… ("+retryCount+"/3)");
            final int token=playToken; final String urlAtError=nowUrl;
            ticker.h.postDelayed(()->{
                if(token==playToken && urlAtError.equals(nowUrl) && player!=null){ player.prepare(); player.play(); }
            },2000L*retryCount);
        } else {
            int http=httpCodeOf(e);
            int kind=PlayDiag.classify(e.errorCode,http,hasInternet());
            logError("playDiag kind="+kind+" code="+e.errorCode+" http="+http,
                new Exception(String.valueOf(e.getMessage())));
            showPlayError(PlayDiag.message(kind,"live".equals(nowPlaying.type),http,
                lastVideoCodec,lastAudioCodec));
        }
    }
    /** Código HTTP real de la causa (404/403/5xx de la fuente), 0 si no hubo respuesta. */
    static int httpCodeOf(Throwable t){
        for(Throwable c=t;c!=null;c=c.getCause())
            if(c instanceof HttpDataSource.InvalidResponseCodeException)
                return ((HttpDataSource.InvalidResponseCodeException)c).responseCode;
        return 0;
    }
    /** ¿Hay red con internet en el equipo? Sin esto no se culpa a la fuente. */
    boolean hasInternet(){
        try{
            android.net.ConnectivityManager cm=(android.net.ConnectivityManager)
                getSystemService(Context.CONNECTIVITY_SERVICE);
            if(cm==null) return true;
            android.net.Network n=cm.getActiveNetwork();
            if(n==null) return false;
            android.net.NetworkCapabilities caps=cm.getNetworkCapabilities(n);
            return caps!=null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
        }catch(Throwable t){ return true; }
    }
    void playUrl(Models.Item it,String url,boolean resetRetry){
        try{
            if(it==null||url==null||url.trim().isEmpty()){ showPlayError("Este título no trae dirección de video."); return; }
            if(it.name==null)it.name="Sin nombre";
            if(it.type==null)it.type="movie";
            // RTSP/SmoothStreaming no van incluidos: DefaultMediaSourceFactory los carga por
            // reflexion (Class.forName sin catch) y un canal asi tumbaba la app. Error con VLC.
            String low=url.trim().toLowerCase(Locale.ROOT);
            if(low.startsWith("rtsp://")||low.startsWith("rtsps://")||low.contains(".ism/")||low.contains("/manifest")){
                try{ player.pause(); }catch(Throwable ignored){}
                nowPlaying=it; nowUrl=url; playToken++;
                showPlayError("Este canal usa un formato (RTSP) que Vicro TV no reproduce directo.");
                return;
            }
            if(nowPlaying!=null && !nowPlaying.key().equals(it.key())) saveProgress();
            nowPlaying=it; nowUrl=url; playToken++;
            try{ player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().clearOverrides().build()); }catch(Throwable ignored){}
            if(resetRetry){ retryCount=0; triedAlt=false; audioFixTried=false; lastVideoCodec=""; lastAudioCodec=""; lastAudioDiag=""; }
            MediaItem.Builder mb=new MediaItem.Builder().setUri(Uri.parse(url))
                .setMediaMetadata(new MediaMetadata.Builder().setTitle(it.name).build());
            String mime=mimeFor(url);
            if(mime!=null) mb.setMimeType(mime);
            MediaItem mi=mb.build();
            player.setMediaItem(mi);
            long resume="live".equals(it.type)?0:store.resumePos(it);
            player.prepare();
            if(resume>5000) player.seekTo(resume);
            player.play();
            if("live".equals(it.type)){ lastChannel=it;
                try{ store.put("lastLiveId:"+client.server+"|"+client.user,it.id); }catch(Throwable ignored){}
            }
        }catch(Throwable t){
            logError("playUrl",t);
            showPlayError("Algo falló al abrir el reproductor. Prueba de nuevo.");
        }
    }
    /** Mime explicito segun extension (sin token): HLS/TS/DASH se reconocen aunque la URL lleve query. */
    static String mimeFor(String url){
        String path=url==null?"":url.toLowerCase(Locale.ROOT);
        int q=path.length();
        for(char sep:new char[]{'?','#'}){ int i=path.indexOf(sep); if(i>=0&&i<q)q=i; }
        path=path.substring(0,q);
        if(path.endsWith(".m3u8")) return MimeTypes.APPLICATION_M3U8;
        if(path.endsWith(".ts")) return MimeTypes.VIDEO_MP2T;
        if(path.endsWith(".mpd")) return MimeTypes.APPLICATION_MPD;
        if(path.endsWith(".mkv")) return MimeTypes.VIDEO_MATROSKA;
        if(path.endsWith(".mp4")||path.endsWith(".m4v")) return MimeTypes.VIDEO_MP4;
        return null;
    }
    void logError(String where,Throwable t){
        try{
            java.io.File f=new java.io.File(getFilesDir(),"vicro-errores.log");
            String line=new java.util.Date()+" "+where+" "+t.getClass().getSimpleName()+": "
                +String.valueOf(t.getMessage())
                    .replaceAll("(?i)(username|password)=[^&\\s]+","$1=***")
                    .replaceAll("(?i)/(live|movie|series)/[^/\\s]+/[^/\\s]+/","/$1/***/***/")+"\n";
            try(java.io.FileWriter w=new java.io.FileWriter(f,true)){ w.write(line); }
        }catch(Throwable ignored){}
    }
    void showPlayError(String msg){
        try{
            if(isFinishing())return;
            LinearLayout box=new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER); box.setPadding(dp(24),dp(24),dp(24),dp(24));
            box.setBackgroundColor(0xE6070B16); box.setTag("playError");
            TextView t=tv("⚠️ "+msg,17,TXT,true); t.setGravity(Gravity.CENTER); box.addView(t);
            if(lastAudioDiag!=null&&!lastAudioDiag.isEmpty()){
                TextView d=tv(lastAudioDiag,13,MUT,false); d.setGravity(Gravity.CENTER);
                d.setPadding(0,dp(10),0,0); box.addView(d);
            }
            Button retry=btn("↻ Reintentar",true);
            retry.setOnClickListener(v->{ removePlayError(); if(nowPlaying!=null)playUrl(nowPlaying,nowUrl,true); });
            Button vlc=btn("Abrir con VLC",false);
            vlc.setOnClickListener(v->{ if(nowPlaying!=null)openVlc(nowUrl,nowPlaying.name); });
            Button back=btn("← Volver",false);
            back.setOnClickListener(v->{ removePlayError(); try{player.stop();}catch(Throwable ignored){} returnFromOverlay(); });
            // VLC solo en películas/series: en canales en vivo no cargaba (2ª conexión).
            Button[] btns=(nowPlaying!=null&&"live".equals(nowPlaying.type))
                ? new Button[]{retry,back} : new Button[]{retry,vlc,back};
            for(Button b:btns){
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(260),-2); lp.topMargin=dp(12); box.addView(b,lp);
            }
            removePlayError();
            rootFrame.addView(box,new FrameLayout.LayoutParams(-1,-1));
        }catch(Throwable t){ toast(msg); }
    }
    void removePlayError(){
        View v=rootFrame.findViewWithTag("playError");
        if(v!=null)rootFrame.removeView(v);
    }
    String urlFor(Models.Item it){
        if(it==null)return "";
        String id=it.id==null?"":it.id.trim(), ext=it.ext==null?"":it.ext;
        if("live".equals(it.type)) return client.liveUrl(id,ext);
        if("series".equals(it.type)||"episode".equals(it.type)) return client.seriesUrl(id,ext);
        return client.movieUrl(id,ext);
    }
    void saveProgress(){
        if(nowPlaying!=null && !"live".equals(nowPlaying.type) && player!=null && player.getDuration()>0)
            store.saveHistory(nowPlaying,player.getCurrentPosition(),player.getDuration());
    }
    @Override protected void onResume(){
        super.onResume();
        if(pendingInstall && pendingUpdate!=null && canInstall()){ pendingInstall=false; installDownloaded(); }
    }
    @Override protected void onPause(){
        super.onPause(); saveProgress();
        // Sin PiP ni servicio: al salir de la app se pausa (nada de audio en segundo plano)
        if(player!=null){ try{ player.pause(); }catch(Throwable ignored){} }
    }
    @Override public void onConfigurationChanged(Configuration newConfig){
        super.onConfigurationChanged(newConfig);
        // configChanges evita recrear la Activity (el reproductor no se reinicia);
        // aqui se reacomoda la pantalla actual: columnas, altos de hero/video.
        if(fullscreenOpen){ hideSystemUi(); return; }
        // Rotar NO reconstruye la pantalla: reconstruir despegaba el SurfaceView
        // y el canal volvía a cargar. Solo se reacomoda el alto del video / columnas.
        if(inShell && content!=null && rootFrame.findViewWithTag("overlay")==null){
            View vb=content.findViewWithTag("liveVideoBox");
            if(vb!=null){
                int vh=landscape()?dp(240):Math.round(getResources().getDisplayMetrics().widthPixels*9f/16f);
                ViewGroup.LayoutParams lp=vb.getLayoutParams(); lp.height=vh; vb.setLayoutParams(lp);
            }
            View gv=content.findViewWithTag("gridView");
            if(gv instanceof RecyclerView && ((RecyclerView)gv).getLayoutManager() instanceof GridLayoutManager)
                ((GridLayoutManager)((RecyclerView)gv).getLayoutManager()).setSpanCount(landscape()||isTv()?6:3);
        }
    }
    @Override protected void onDestroy(){
        saveProgress(); playToken++;
        try{ ticker.h.removeCallbacksAndMessages(null); }catch(Throwable ignored){}
        if(player!=null)player.release();
        super.onDestroy();
    }

    // ---------- ARRANQUE (SPLASH) ----------
    /** Limpia la raíz sin perder el splash, que se vuelve a poner encima al final. */
    void clearRoot(){
        rootFrame.removeAllViews();
    }
    void raiseSplash(){
        if(splashView!=null && splashView.getParent()==null)
            rootFrame.addView(splashView,new FrameLayout.LayoutParams(-1,-1));
        else if(splashView!=null)
            rootFrame.bringChildToFront(splashView);
    }
    /**
     * Pantalla de arranque breve: logotipo + «Entretenimiento sin límites» con
     * fundido suave al login (o a la sesión guardada, que ya está cargando
     * debajo: el splash es solo una capa visual y nunca bloquea la red).
     * Un toque la salta al instante.
     */
    void showSplash(){
        // Intro propia tipo MagisTV (animación nativa liviana, sin video ni
        // assets ajenos, sin audio): logo nuevo entra con zoom+brillo,
        // nombre/eslogan suben, barra de carga; 3 s o toque para saltar.
        // Es solo capa visual: login/caché/catálogo cargan detrás en onCreate.
        FrameLayout splash=new FrameLayout(this);
        splash.setBackground(new Brand.CinemaDrawable());
        splash.setClickable(true);
        splash.setContentDescription("Vicro TV. Entretenimiento sin límites");
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER); col.setPadding(dp(32),dp(32),dp(32),dp(32));
        ImageView logo=logoImage();
        int logoSize=dp(landscape()?140:184);
        LinearLayout.LayoutParams logoLp=new LinearLayout.LayoutParams(logoSize,logoSize);
        logoLp.gravity=Gravity.CENTER_HORIZONTAL;
        col.addView(logo,logoLp);
        TextView name=tv("Vicro TV",46,TXT,true); name.setGravity(Gravity.CENTER);
        name.setPadding(0,dp(24),0,0); col.addView(name);
        TextView slogan=tv("Entretenimiento sin límites",16,ORANGE2,true);
        slogan.setGravity(Gravity.CENTER); slogan.setLetterSpacing(0.08f);
        slogan.setPadding(0,dp(6),0,0); col.addView(slogan);
        View line=new View(this); line.setBackground(grad());
        LinearLayout.LayoutParams lineLp=new LinearLayout.LayoutParams(dp(72),dp(3));
        lineLp.gravity=Gravity.CENTER_HORIZONTAL; lineLp.topMargin=dp(22);
        col.addView(line,lineLp);
        ProgressBar loading=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        loading.setIndeterminate(true);
        loading.setIndeterminateTintList(ColorStateList.valueOf(ORANGE2));
        LinearLayout.LayoutParams loadLp=new LinearLayout.LayoutParams(dp(150),dp(4));
        loadLp.gravity=Gravity.CENTER_HORIZONTAL; loadLp.topMargin=dp(26);
        col.addView(loading,loadLp);
        TextView skip=tv("Toca para entrar",12,MUT,false); skip.setGravity(Gravity.CENTER);
        skip.setPadding(0,dp(14),0,0); col.addView(skip);
        splash.addView(col,new FrameLayout.LayoutParams(-1,-1));
        TextView ver=tv("Vicro TV "+Updater.currentVersionName(this),12,MUT,false); ver.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams verLp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        verLp.bottomMargin=dp(28); splash.addView(ver,verLp);
        splash.setOnClickListener(v->dismissSplash());
        splashView=splash;
        rootFrame.addView(splash,new FrameLayout.LayoutParams(-1,-1));
        // Coreografía: logo zoom desde lejos con leve rebote, textos suben
        // escalonados, línea se expande. Todo ViewPropertyAnimator (GPU).
        android.view.animation.Interpolator dec=new android.view.animation.DecelerateInterpolator();
        logo.setAlpha(0f); logo.setScaleX(0.55f); logo.setScaleY(0.55f);
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(900)
            .setInterpolator(new android.view.animation.OvershootInterpolator(1.25f))
            .withEndAction(()->logo.animate().scaleX(1.045f).scaleY(1.045f)
                .setDuration(350).setInterpolator(dec)
                .withEndAction(()->logo.animate().scaleX(1f).scaleY(1f)
                    .setDuration(450).setInterpolator(dec).start()).start()).start();
        for(View v:new View[]{name,slogan,line,loading,skip}){
            v.setAlpha(0f); v.setTranslationY(dp(26));
        }
        name.animate().alpha(1f).translationY(0).setStartDelay(420).setDuration(600).setInterpolator(dec).start();
        slogan.animate().alpha(1f).translationY(0).setStartDelay(620).setDuration(600).setInterpolator(dec).start();
        line.setScaleX(0f);
        line.animate().alpha(1f).translationY(0).scaleX(1f).setStartDelay(820).setDuration(550).setInterpolator(dec).start();
        loading.animate().alpha(1f).translationY(0).setStartDelay(980).setDuration(500).setInterpolator(dec).start();
        skip.animate().alpha(0.85f).translationY(0).setStartDelay(1250).setDuration(500).setInterpolator(dec).start();
        ticker.h.postDelayed(this::dismissSplash,3000);
    }
    void dismissSplash(){
        if(splashView==null) return;
        final View splash=splashView;
        splashView=null;
        ticker.h.removeCallbacks(this::dismissSplash);
        if(isFinishing()||isDestroyed()){
            if(splash.getParent()!=null) rootFrame.removeView(splash);
            return;
        }
        splash.animate().alpha(0f).setDuration(350)
            .setInterpolator(new android.view.animation.DecelerateInterpolator())
            .withEndAction(()->{ if(splash.getParent()!=null) rootFrame.removeView(splash); })
            .start();
    }

    // ---------- LOGIN ----------
    GradientDrawable panelStroke(int fill,int stroke,int radiusDp){
        GradientDrawable d=new GradientDrawable();
        d.setColor(fill); d.setCornerRadius(dp(radiusDp));
        d.setStroke(Math.max(1,dp(1)),stroke);
        return d;
    }
    EditText loginInput(String hint,boolean password){
        EditText e=input(hint,password);
        e.setBackground(panelStroke(0xFF0D1428,0xFF34466F,16));
        e.setPadding(dp(18),0,dp(18),0);
        e.setOnFocusChangeListener((v,hasFocus)->
            e.setBackground(panelStroke(0xFF0D1526,hasFocus?ORANGE2:0xFF34466F,16)));
        return e;
    }
    void styleCheck(CheckBox c){
        c.setTextColor(TXT); c.setTextSize(14);
        c.setButtonTintList(ColorStateList.valueOf(ORANGE)); c.setBackground(focusBg(Color.TRANSPARENT,10)); c.setFocusable(true);
    }
    void showLogin(String error){
        inShell=false; fullscreenOpen=false; showSystemUi();
        clearRoot();
        FrameLayout page=new FrameLayout(this);
        page.setBackground(new Brand.CinemaDrawable());
        ScrollView sv=new ScrollView(this); sv.setFocusable(false); sv.setFillViewport(true); sv.setFocusable(false);
        LinearLayout outer=new LinearLayout(this); outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER);
        outer.setPadding(dp(20),dp(16),dp(20),dp(16));
        sv.addView(outer,new ScrollView.LayoutParams(-1,-1));
        page.addView(sv,new FrameLayout.LayoutParams(-1,-1));

        // Tarjeta central tipo cine: panel oscuro translúcido, borde ámbar fino.
        // Etapa C TV Box: login horizontal en dos columnas (marca |
        // formulario), mas bajo y proporcionado a 720p/1080p. Vertical igual.
        boolean tvLogin=landscape();
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(tvLogin?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        card.setGravity(tvLogin?Gravity.CENTER_VERTICAL:Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(tvLogin?24:28),dp(tvLogin?16:20),dp(tvLogin?24:28),dp(tvLogin?14:18));
        card.setTag(tvLogin?"loginCardTv":"loginCard");
        LinearLayout brandCol=new LinearLayout(this); brandCol.setOrientation(LinearLayout.VERTICAL);
        brandCol.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout formCol=new LinearLayout(this); formCol.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xF216203A,0xF20A0F1E});
        cardBg.setCornerRadius(dp(28));
        cardBg.setStroke(Math.max(1,dp(1)),0x665B78FF);
        card.setBackground(cardBg);
        card.setElevation(dp(12));
        int w=Math.min(dp(tvLogin?780:520),getResources().getDisplayMetrics().widthPixels-dp(40));
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(w,LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.gravity=Gravity.CENTER_HORIZONTAL;
        outer.addView(card,cardLp);

        ImageView logo=logoImage();
        int logoSize=dp(tvLogin?60:92);
        LinearLayout.LayoutParams logoLp=new LinearLayout.LayoutParams(logoSize,logoSize);
        logoLp.gravity=Gravity.CENTER_HORIZONTAL;
        brandCol.addView(logo,logoLp);
        TextView name=tv("Vicro TV",tvLogin?26:34,TXT,true); name.setGravity(Gravity.CENTER);
        name.setLetterSpacing(0.01f); name.setPadding(0,dp(8),0,0); brandCol.addView(name);
        TextView slogan=tv("Entretenimiento sin límites",15,ORANGE2,true);
        slogan.setGravity(Gravity.CENTER); slogan.setLetterSpacing(0.05f);
        slogan.setPadding(0,dp(4),0,0); brandCol.addView(slogan);
        View line=new View(this); line.setBackground(grad());
        LinearLayout.LayoutParams lineLp=new LinearLayout.LayoutParams(dp(56),dp(3));
        lineLp.gravity=Gravity.CENTER_HORIZONTAL; lineLp.topMargin=dp(10);
        brandCol.addView(line,lineLp);
        TextView sub=tv("Tu entretenimiento, en un solo lugar.",14,MUT,false);
        sub.setGravity(Gravity.CENTER); sub.setLineSpacing(0,1.15f);
        sub.setPadding(dp(4),dp(8),dp(4),dp(10)); brandCol.addView(sub);
        TextView section=tv("INICIA SESIÓN",12,ORANGE2,true);
        section.setLetterSpacing(0.16f); section.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sectionLp=new LinearLayout.LayoutParams(-1,-2);
        sectionLp.topMargin=dp(4); sectionLp.bottomMargin=dp(10); formCol.addView(section,sectionLp);

        EditText srv=loginInput("Servidor  ej: http://tu-servidor:80",false);
        EditText usr=loginInput("Usuario",false);
        LinearLayout passRow=new LinearLayout(this); passRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText pwd=loginInput("Contraseña",true);
        Button eye=btn("👁️",false);
        eye.setBackground(focusBg(0xFF0D1526,16));
        eye.setPadding(0,0,0,0); eye.setTextSize(18); eye.setMinWidth(0);
        eye.setContentDescription("Mostrar u ocultar la contraseña");
        eye.setOnClickListener(v->{
            boolean hidden=(pwd.getInputType() & InputType.TYPE_TEXT_VARIATION_PASSWORD)!=0;
            pwd.setInputType(InputType.TYPE_CLASS_TEXT | (hidden?InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD:InputType.TYPE_TEXT_VARIATION_PASSWORD));
            pwd.setSelection(pwd.getText().length());
        });
        passRow.addView(pwd,new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.MATCH_PARENT,1));
        LinearLayout.LayoutParams eyeLp=new LinearLayout.LayoutParams(dp(56),LinearLayout.LayoutParams.MATCH_PARENT);
        eyeLp.leftMargin=dp(8);
        passRow.addView(eye,eyeLp);
        srv.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        usr.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        pwd.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        srv.setText(store.get("server","")); usr.setText(store.get("user",""));
        if(store.getB("rememberPass",false)) pwd.setText(store.get("pass",""));
        CheckBox remUser=new CheckBox(this); remUser.setText("Recordar servidor y usuario");
        styleCheck(remUser);
        remUser.setChecked(store.getB("rememberUser",true));
        CheckBox remPass=new CheckBox(this); remPass.setText("Recordar también la contraseña (solo en este aparato)");
        styleCheck(remPass);
        remPass.setChecked(store.getB("rememberPass",false));
        TextView err=tv(error==null?"":error,14,RED,false);
        err.setGravity(Gravity.CENTER); err.setPadding(0,dp(10),0,0);
        err.setVisibility(error==null||error.isEmpty()?View.GONE:View.VISIBLE);
        Button enter=btn("▶  Entrar",true); enter.setTextSize(18);
        enter.setTypeface(Typeface.DEFAULT_BOLD); enter.setLetterSpacing(0.02f);
        GradientDrawable enterBg=grad(); enterBg.setCornerRadius(dp(16));
        GradientDrawable enterPressed=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{ORANGE,Brand.EMBER});
        enterPressed.setCornerRadius(dp(16));
        android.graphics.drawable.StateListDrawable enterStates=
            new android.graphics.drawable.StateListDrawable();
        GradientDrawable enterFocused=grad(); enterFocused.setCornerRadius(dp(16));
        enterFocused.setStroke(dp(3),0xFFFFFFFF);
        enterStates.addState(new int[]{android.R.attr.state_focused},enterFocused);
        enterStates.addState(new int[]{android.R.attr.state_pressed},enterPressed);
        enterStates.addState(new int[]{},enterBg);
        enter.setBackground(enterStates);
        enter.setElevation(dp(6));
        enter.setOnClickListener(v->{
            String s=srv.getText().toString().trim(), u=usr.getText().toString().trim(), p=pwd.getText().toString().trim();
            if(s.isEmpty()||u.isEmpty()||p.isEmpty()){ err.setText("Completa servidor, usuario y contraseña."); err.setVisibility(View.VISIBLE); return; }
            enter.setEnabled(false); enter.setText("Conectando…"); err.setText(""); err.setVisibility(View.GONE);
            client.set(s,u,p);
            client.login(new XtreamClient.Cb<Models.Account>(){
                public void ok(Models.Account a){
                    account=a;
                    store.setCurrentAccount(client.server,client.user);
                    if(remUser.isChecked()||remPass.isChecked()){ store.put("server",client.server); store.put("user",client.user); }
                    else { store.remove("server"); store.remove("user"); }
                    store.putB("rememberUser",remUser.isChecked());
                    store.putB("rememberPass",remPass.isChecked());
                    if(remPass.isChecked()) store.put("pass",client.pass); else store.remove("pass");
                    catalogCache.setAccount(client.server,client.user);
                    showShell();
                    catalogCache.loadAsync(snap->{
                        if(snap.hasContent() && inShell){ applySnapshot(snap); selectTab(tab); }
                        loadAll(); // refresco detrás: lo nuevo aparece solo
                    });
                }
                public void err(String m){ enter.setEnabled(true); enter.setText("▶  Entrar"); err.setText(m); err.setVisibility(View.VISIBLE); }
            });
        });
        View[] fields={srv,usr,passRow};
        for(int i=0;i<fields.length;i++){
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,dp(tvLogin?46:52));
            if(i>0)p.topMargin=dp(10);
            formCol.addView(fields[i],p);
        }
        LinearLayout.LayoutParams remLp=new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        remLp.topMargin=dp(8); formCol.addView(remUser,remLp);
        LinearLayout.LayoutParams rem2Lp=new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        formCol.addView(remPass,rem2Lp);
        LinearLayout.LayoutParams enterLp=new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,dp(tvLogin?48:54));
        enterLp.topMargin=dp(12); formCol.addView(enter,enterLp);
        formCol.addView(err,new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT));
        if(tvLogin){
            card.addView(brandCol,new LinearLayout.LayoutParams(0,-2,38));
            LinearLayout.LayoutParams fc=new LinearLayout.LayoutParams(0,-2,62);
            fc.leftMargin=dp(24); card.addView(formCol,fc);
        } else { card.addView(brandCol); card.addView(formCol); }

        TextView footer=tv("Vicro TV "+Updater.currentVersionName(this),12,MUT,false); footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerLp=new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin=dp(14); outer.addView(footer,footerLp);

        rootFrame.addView(page,new FrameLayout.LayoutParams(-1,-1));
        raiseSplash();
        focusFirst(page); // TV Box: foco visible para el control desde el login
        // Entrada suave de la tarjeta (espera a que el splash empiece a salir).
        card.setAlpha(0f); card.setTranslationY(dp(18));
        card.animate().alpha(1f).translationY(0f)
            .setStartDelay(splashView!=null?650:0).setDuration(480)
            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    // ---------- SHELL ----------
    void showShell(){
        inShell=true; showSystemUi();
        clearRoot();
        // Etapa C TV Box: en horizontal, riel lateral izquierdo tipo
        // referencia TV (solo layout, marca/codigo propios); en vertical
        // se conserva la barra inferior. Mismos tabs, clics y D-pad.
        boolean rail=landscape();
        boolean railCompact=rail&&widthDp()<900;
        LinearLayout shell=new LinearLayout(this);
        shell.setOrientation(rail?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        content=new FrameLayout(this);
        bottomNav=new LinearLayout(this);
        bottomNav.setOrientation(rail?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        bottomNav.setBackgroundColor(0xFF0D1322);
        bottomNav.setTag(rail?"sideRail":"bottomNav");
        if(rail){
            bottomNav.setPadding(dp(railCompact?8:14),dp(22),dp(railCompact?8:14),dp(18));
            ImageView railLogo=logoImage();
            LinearLayout.LayoutParams rl=new LinearLayout.LayoutParams(dp(44),dp(44));
            rl.leftMargin=dp(6); bottomNav.addView(railLogo,rl);
            if(!railCompact){
                TextView railName=tv("Vicro TV",19,TXT,true);
                railName.setPadding(dp(6),dp(8),0,dp(2)); bottomNav.addView(railName);
                TextView railSlogan=tv("Entretenimiento sin límites",11,ORANGE2,true);
                railSlogan.setMaxLines(1); railSlogan.setEllipsize(TextUtils.TruncateAt.END);
                railSlogan.setPadding(dp(6),0,0,dp(20)); bottomNav.addView(railSlogan);
            }
        } else bottomNav.setPadding(dp(4),dp(6),dp(4),dp(6));
        String[][] tabs={{"home","🏠\nInicio"},{"live","📺\nTV en vivo"},{"movie","🎬\nPelículas"},{"series","🍿\nSeries"},{"profile","👤\nPerfil"}};
        for(String[] t:tabs){
            Button b=new Button(this);
            b.setText(railCompact?t[1].split("\n")[0]:(rail?t[1].replace("\n","  "):t[1]));
            b.setAllCaps(false); b.setTextSize(rail?15:12);
            b.setTag(t[0]); b.setBackgroundColor(Color.TRANSPARENT); b.setFocusable(true);
            b.setOnClickListener(v->selectTab(t[0]));
            if(rail){
                b.setGravity(railCompact?Gravity.CENTER:(Gravity.CENTER_VERTICAL|Gravity.START));
                b.setPadding(dp(railCompact?0:14),0,dp(railCompact?0:8),0);
                LinearLayout.LayoutParams bl=new LinearLayout.LayoutParams(-1,dp(48));
                bl.bottomMargin=dp(6); bottomNav.addView(b,bl);
            } else bottomNav.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        }
        if(rail){
            shell.addView(bottomNav,new LinearLayout.LayoutParams(dp(railCompact?72:152),-1));
            shell.addView(content,new LinearLayout.LayoutParams(0,-1,1));
        } else {
            shell.addView(content,new LinearLayout.LayoutParams(-1,0,1));
            shell.addView(bottomNav);
        }
        rootFrame.addView(shell);
        raiseSplash();
        paintNav();
        focusFirst(bottomNav); // TV Box: arranca enfocado en la navegacion
        if(!updateChecked){ updateChecked=true; checkUpdate(false); }
    }
    void paintNav(){
        if(bottomNav==null)return;
        for(int i=0;i<bottomNav.getChildCount();i++){
            if(!(bottomNav.getChildAt(i) instanceof Button)) continue; // logo/nombre del riel
            Button b=(Button)bottomNav.getChildAt(i);
            boolean sel=tab.equals(b.getTag());
            b.setTextColor(sel?TXT:MUT);
            b.setBackground(focusBg(sel?PANEL2:Color.TRANSPARENT,12)); // foco D-pad visible
        }
    }
    void selectTab(String t){
        String fk=focusKey(getCurrentFocus());
        // El PIN parental protege el Perfil (cuenta, ajustes, salir): se pide al entrar
        if("profile".equals(t) && store.hasPin() && !pinUnlocked){ pinPrompt(()->selectTab("profile")); return; }
        // Sin audio fantasma: salir de TV en vivo pausa el canal (queda como último canal).
        if(!"live".equals(t) && nowPlaying!=null && "live".equals(nowPlaying.type) && player!=null){
            try{ player.pause(); }catch(Throwable ignored){}
        }
        if(!t.equals(tab)) gridQuery="";
        tab=t; paintNav();
        if(t.equals("home")) showHome();
        else if(t.equals("live")){ if(landscape()) enterLiveDirect(); else showLive(); }
        else if(t.equals("movie")) showGrid("movie");
        else if(t.equals("series")) showGrid("series");
        else showProfile();
        restoreFocusAfterRebuild(fk);
    }
    void showLoading(String msg){
        if(content==null)return;
        content.removeAllViews();
        LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER);
        ProgressBar pb=new ProgressBar(this); c.addView(pb);
        TextView t=tv(msg,16,MUT,false); t.setPadding(0,dp(14),0,0); c.addView(t);
        content.addView(c);
    }
    // ---------- CATEGORÍAS / PAÍSES / TEMAS ----------
    // Grupos detectados desde los nombres REALES de categoría del proveedor.
    // Si el proveedor no trae esa categoría, el grupo simplemente no aparece.
    static final String[][] GROUPS={
        {"ecuador","🇪🇨 Ecuador","ecuador|ec|ecu"},
        {"mexico","🇲🇽 México","mexico|mex|mx"},
        {"colombia","🇨🇴 Colombia","colombia|col|co"},
        {"peru","🇵🇪 Perú","peru|pe"},
        {"argentina","🇦🇷 Argentina","argentina|arg|ar"},
        {"chile","🇨🇱 Chile","chile|cl"},
        {"venezuela","🇻🇪 Venezuela","venezuela|ven|ve"},
        {"bolivia","🇧🇴 Bolivia","bolivia|bo"},
        {"espana","🇪🇸 España","espana|es"},
        {"usa","🇺🇸 USA","usa|eeuu|estados unidos|united states|us"},
        {"deportes","⚽ Deportes","deporte|sport|futbol|football"},
        {"cine","🎬 Cine","cine|movie|pelicula|film"},
        {"noticias","📰 Noticias","noticia|news"},
        {"ninos","🧒 Niños","nino|kids|infantil|cartoon"},
        {"musica","🎵 Música","musica|music"},
        {"series","🍿 Series","serie"},
        {"documentales","🌍 Documentales","documental|discovery|nat geo|national geographic"},
        {"religion","🕊️ Religión","relig|crist|catolic|iglesia"},
    };
    static boolean catInGroup(String catName,String groupId){
        String n=" "+norm(catName).replaceAll("[^a-z0-9]+"," ")+" ";
        // Guardia: categorías adultas nunca entran a grupos (sobre todo Niños).
        if(n.contains(" xxx ")||n.contains(" adult")||n.contains(" 18 ")) return false;
        for(String[] g:GROUPS) if(g[0].equals(groupId)){
            for(String kw:g[2].split("\\|")){
                // Códigos cortos (ec, mx, pe) solo como token aislado: "EC | DEPORTES".
                if(kw.length()<=3){ if(n.contains(" "+kw+" ")) return true; }
                else if(n.contains(" "+kw)) return true;
            }
            return false;
        }
        return false;
    }
    static List<String[]> groupsPresent(List<Models.Category> cats){
        List<String[]> out=new ArrayList<>();
        for(String[] g:GROUPS){
            for(Models.Category c:cats) if(catInGroup(c.name,g[0])){ out.add(g); break; }
        }
        return out;
    }
    static Set<String> groupCatIds(List<Models.Category> cats,String groupId){
        Set<String> out=new HashSet<>();
        if(groupId==null||groupId.equals("all")) return out;
        for(Models.Category c:cats) if(catInGroup(c.name,groupId)) out.add(c.id);
        return out;
    }
    Map<String,List<Models.Item>> cacheFor(String kind){
        return kind.equals("movie")?movieByCat:kind.equals("series")?seriesByCat:liveByCat;
    }
    List<Models.Item> listFor(String kind){ return kind.equals("movie")?movies:kind.equals("series")?series:live; }
    void indexByCat(String kind,List<Models.Item> items){
        Map<String,List<Models.Item>> cache=cacheFor(kind);
        cache.clear();
        for(Models.Item it:items){
            List<Models.Item> l=cache.get(it.categoryId);
            if(l==null){ l=new ArrayList<>(); cache.put(it.categoryId,l); }
            l.add(it);
        }
    }
    void mergeItems(String kind,List<Models.Item> items){
        List<Models.Item> main=listFor(kind);
        Set<String> seen=new HashSet<>();
        for(Models.Item it:main) seen.add(it.key());
        for(Models.Item it:items) if(seen.add(it.key())) main.add(it);
    }
    /** Carga una categoría sola (más liviano que todo el catálogo) y la cachea. */
    void notifyPending(String key,boolean finish){
        List<Runnable> waiting=pendingCats.get(key);
        if(waiting==null) return;
        List<Runnable> snapshot=new ArrayList<>(waiting);
        if(finish) pendingCats.remove(key);
        for(Runnable r:snapshot){ try{ r.run(); }catch(Throwable ignored){} }
    }
    void finishCategory(String key,Object token,int gen,boolean notify){
        if(loadingCats.get(key)!=token) return; // carga vieja: no tocar la nueva
        loadingCats.remove(key);
        if(notify&&gen==loadGeneration) notifyPending(key,true);
        else pendingCats.remove(key);
    }
    void ensureCategory(String kind,String catId,Runnable after){
        if(catId==null||catId.equals("all")){ after.run(); return; }
        if(cacheFor(kind).containsKey(catId)){ after.run(); return; }
        String key=kind+":"+catId;
        if(loadingCats.containsKey(key)){
            // Ya se está descargando: esperar de verdad, no pintar vacío.
            List<Runnable> waiting=pendingCats.get(key);
            if(waiting==null){ waiting=new ArrayList<>(); pendingCats.put(key,waiting); }
            if(!waiting.contains(after)) waiting.add(after);
            return;
        }
        final Object token=new Object();
        loadingCats.put(key,token);
        List<Runnable> waiting=new ArrayList<>(); waiting.add(after);
        pendingCats.put(key,waiting);
        final int gen=loadGeneration;
        // 1) Caché de disco de esa categoría: pinta al instante.
        catalogCache.loadCategoryAsync(kind,catId,cached->{
            if(gen!=loadGeneration||loadingCats.get(key)!=token){
                finishCategory(key,token,gen,false); return;
            }
            if(cached!=null&&!cached.isEmpty()&&!cacheFor(kind).containsKey(catId)){
                cacheFor(kind).put(catId,cached); mergeItems(kind,cached);
                notifyPending(key,false); // pinta ya; la red avisará otra vez
            }
            // 2) Red detrás: solo esa categoría (category_id), nunca todo el catálogo.
            client.streams(kind,catId,new XtreamClient.Cb<List<Models.Item>>(){
                public void ok(List<Models.Item> v){
                    if(gen!=loadGeneration||loadingCats.get(key)!=token){
                        finishCategory(key,token,gen,false); return;
                    }
                    cacheFor(kind).put(catId,v); mergeItems(kind,v);
                    catalogCache.saveCategoryItems(kind,catId,v);
                    finishCategory(key,token,gen,true);
                }
                public void err(String m){
                    if(gen!=loadGeneration||loadingCats.get(key)!=token){
                        finishCategory(key,token,gen,false); return;
                    }
                    boolean hadCache=cacheFor(kind).containsKey(catId);
                    if(!hadCache) toast(m);
                    finishCategory(key,token,gen,true);
                }
            });
        });
    }
    String firstCategoryId(List<Models.Category> cats){
        for(Models.Category c:cats){
            String n=norm(c.name);
            if(n.contains("adult")||n.contains("xxx")||n.contains("+18")) continue;
            return c.id;
        }
        return cats.isEmpty()?"all":cats.get(0).id;
    }
    void applySnapshot(CatalogCache.Snapshot snap){
        if(!snap.liveCats.isEmpty())liveCats=snap.liveCats;
        if(!snap.movieCats.isEmpty())movieCats=snap.movieCats;
        if(!snap.seriesCats.isEmpty())seriesCats=snap.seriesCats;
        if(!snap.live.isEmpty()){ live=snap.live; indexByCat("live",live); liveLoadState="ready"; }
        if(!snap.movies.isEmpty()){ movies=snap.movies; indexByCat("movie",movies); }
        if(!snap.series.isEmpty()){ series=snap.series; indexByCat("series",series); }
    }
    void loadAll(){ refreshCatalog(false); }
    void refreshCatalog(boolean manual){
        final int gen=++loadGeneration;
        // Las cargas de la generación anterior quedan invalidadas: sus
        // respuestas no pintan ni borran el estado de cargas nuevas.
        loadingCats.clear(); pendingCats.clear();
        if(manual){ movieByCat.clear(); seriesByCat.clear(); }
        if(live.isEmpty()&&movies.isEmpty()) showLoading("Cargando tu Vicro TV…");
        else if(manual) toast("Actualizando contenido…");
        // Categorías primero (livianas): los chips de países/temas salen de aquí.
        client.categories("live",new XtreamClient.Cb<List<Models.Category>>(){
            public void ok(List<Models.Category> v){ if(gen==loadGeneration){liveCats=v; catalogCache.saveCats("live",v);} }
            public void err(String m){}
        });
        client.categories("movie",new XtreamClient.Cb<List<Models.Category>>(){
            public void ok(List<Models.Category> v){ if(gen==loadGeneration){movieCats=v; catalogCache.saveCats("movie",v);} }
            public void err(String m){}
        });
        client.categories("series",new XtreamClient.Cb<List<Models.Category>>(){
            public void ok(List<Models.Category> v){ if(gen==loadGeneration){seriesCats=v; catalogCache.saveCats("series",v);} }
            public void err(String m){}
        });
        // Progresivo: en vivo primero y a la pantalla; películas/series detrás,
        // sin bloquear la interfaz ni esperar a que baje todo el catálogo.
        if(live.isEmpty()) liveLoadState="loading";
        client.streams("live","all",new XtreamClient.Cb<List<Models.Item>>(){
            public void ok(List<Models.Item> v){
                if(gen!=loadGeneration)return;
                live=v; indexByCat("live",v); catalogCache.saveItems("live",v);
                liveLoadState="ready"; liveLoadError="";
                if(rootFrame.findViewWithTag("overlay")==null) selectTab(tab);
                loadVod(gen,manual);
            }
            public void err(String m){
                if(gen!=loadGeneration)return;
                // Etapa A: el error se ve en la propia lista con Reintentar,
                // sin expulsar a Inicio ni dejar la pantalla en blanco.
                liveLoadState="error"; liveLoadError=m==null?"":m;
                toast(m);
                if(rootFrame.findViewWithTag("overlay")==null) selectTab(tab);
                loadVod(gen,manual);
            }
        });
    }
    /** v2.5: NUNCA pedir las 21 mil películas de golpe. Solo una categoría
        destacada para Inicio; el resto se carga al tocar su categoría. */
    void loadVod(final int gen,final boolean manual){
        if(manual) toast("Contenido actualizado ✅");
        Runnable featured=()->{
            if(gen!=loadGeneration) return;
            if(movies.isEmpty()&&!movieCats.isEmpty())
                ensureCategory("movie",firstCategoryId(movieCats),()->{
                    if(gen==loadGeneration&&rootFrame.findViewWithTag("overlay")==null
                        &&("home".equals(tab)||"movie".equals(tab))) selectTab(tab);
                });
            if(series.isEmpty()&&!seriesCats.isEmpty())
                ensureCategory("series",firstCategoryId(seriesCats),()->{
                    if(gen==loadGeneration&&rootFrame.findViewWithTag("overlay")==null
                        &&("home".equals(tab)||"series".equals(tab))) selectTab(tab);
                });
        };
        if(!movieCats.isEmpty()&&!seriesCats.isEmpty()){ featured.run(); return; }
        // Categorías aún en camino: esperarlas (son livianas) y luego la destacada.
        client.categories("movie",new XtreamClient.Cb<List<Models.Category>>(){
            public void ok(List<Models.Category> v){
                if(gen!=loadGeneration)return;
                movieCats=v; catalogCache.saveCats("movie",v);
                client.categories("series",new XtreamClient.Cb<List<Models.Category>>(){
                    public void ok(List<Models.Category> v2){
                        if(gen!=loadGeneration)return;
                        seriesCats=v2; catalogCache.saveCats("series",v2); featured.run();
                    }
                    public void err(String m){ featured.run(); }
                });
            }
            public void err(String m){ featured.run(); }
        });
    }

    // ---------- HOME ----------
    LinearLayout header(String title){
        LinearLayout h=new LinearLayout(this); h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(dp(16),dp(12),dp(16),dp(8));
        ImageView logo=logoImage();
        h.addView(logo,new LinearLayout.LayoutParams(dp(36),dp(36)));
        TextView t=tv("  "+title,20,TXT,true);
        h.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        Button search=btn("🔍",false); search.setOnClickListener(v->showSearch());
        h.addView(search);
        return h;
    }
    void showHome(){
        content.removeAllViews();
        ScrollView sv=new ScrollView(this); sv.setFocusable(false);
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        sv.addView(col); content.addView(sv);
        col.addView(header("Vicro TV"));
        // Hero
        Models.Item hero=!movies.isEmpty()?movies.get(new Random().nextInt(Math.min(movies.size(),20))):(!live.isEmpty()?live.get(0):null);
        if(hero!=null){
            FrameLayout heroBox=new FrameLayout(this);
            ImageView img=new ImageView(this); img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ImageLoader.get(this).load(hero.icon,img,dp(720),dp(420));
            heroBox.addView(img,new FrameLayout.LayoutParams(-1,-1));
            LinearLayout over=new LinearLayout(this); over.setOrientation(LinearLayout.VERTICAL);
            over.setGravity(Gravity.BOTTOM); over.setPadding(dp(18),dp(18),dp(18),dp(18));
            over.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.TRANSPARENT,0xE6070B16}));
            over.addView(tv("DESTACADO",11,ORANGE2,true));
            TextView ht=tv(hero.name,landscape()?22:26,TXT,true); ht.setMaxLines(2); over.addView(ht);
            if(!hero.genre.isEmpty()||!hero.year.isEmpty())
                over.addView(tv((hero.year+"  "+hero.genre).trim(),13,MUT,false));
            Button play=btn("▶  Ver ahora",true);
            play.setOnClickListener(v->openItem(hero));
            LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(dp(180),-2); pp.topMargin=dp(10);
            over.addView(play,pp);
            over.setClickable(false); img.setClickable(false);
            heroBox.setClickable(true); heroBox.setFocusable(true);
            heroBox.setFocusableInTouchMode(false);
            heroBox.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            heroBox.setBackground(focusBg(Color.TRANSPARENT,0));
            play.setFocusable(false);
            heroBox.setContentDescription("item:"+hero.key());
            focusItems.put(heroBox,hero);
            heroBox.setOnLongClickListener(v->{ toggleFavFromFocus(v,hero); return true; });
            heroBox.setOnClickListener(v->openItem(hero));
            heroBox.addView(over,new FrameLayout.LayoutParams(-1,-1));
            col.addView(heroBox,new LinearLayout.LayoutParams(-1,dp(landscape()?196:340))); // Etapa C: hero bajo, filas visibles
        }
        // Seguir viendo
        List<Store.Hist> hist=store.history();
        if(!hist.isEmpty()){
            List<Models.Item> items=new ArrayList<>();
            for(Store.Hist h:hist) items.add(h.item);
            addRow(col,"▶ Seguir viendo",items);
        }
        if(!live.isEmpty()) addRow(col,"📺 En vivo ahora",live.subList(0,Math.min(live.size(),16)));
        if(!movies.isEmpty()) addRow(col,"🎬 Películas",movies.subList(0,Math.min(movies.size(),16)));
        if(!series.isEmpty()) addRow(col,"🍿 Series",series.subList(0,Math.min(series.size(),16)));
        // Favoritos
        List<Models.Item> favs=favoriteItems();
        if(!favs.isEmpty()) addRow(col,"❤️ Mis favoritos",favs.subList(0,Math.min(favs.size(),16)));
        if(live.isEmpty()&&movies.isEmpty()&&series.isEmpty()){
            TextView e=tv("Tu cuenta no devolvió contenido todavía. Revisa con tu proveedor o vuelve a entrar.",15,MUT,false);
            e.setPadding(dp(18),dp(30),dp(18),dp(30)); col.addView(e);
            Button retry=btn("Reintentar",true); retry.setOnClickListener(v->loadAll()); col.addView(retry);
        }
    }
    List<Models.Item> favoriteItems(){
        Set<String> f=store.favorites(); List<Models.Item> out=new ArrayList<>();
        for(List<Models.Item> list:Arrays.asList(live,movies,series))
            for(Models.Item it:list) if(f.contains(it.key())) out.add(it);
        return out;
    }
    void addRow(LinearLayout col,String title,List<Models.Item> items){
        boolean tv=landscape(); // Etapa C: filas proporcionadas a TV
        TextView t=tv(title,tv?16:18,TXT,true); t.setPadding(dp(16),dp(tv?12:18),dp(16),dp(6)); col.addView(t);
        HorizontalScrollView hsv=new HorizontalScrollView(this); hsv.setHorizontalScrollBarEnabled(false); hsv.setFocusable(false);
        LinearLayout rowL=new LinearLayout(this); rowL.setOrientation(LinearLayout.HORIZONTAL);
        rowL.setPadding(dp(12),0,dp(12),0);
        for(Models.Item it:items) rowL.addView(posterCard(it,true),new LinearLayout.LayoutParams(dp(tv?112:128),dp(tv?178:205)));
        hsv.addView(rowL);
        col.addView(hsv,new LinearLayout.LayoutParams(-1,dp(tv?186:212)));
    }

    // ---------- TV EN VIVO ----------
    String liveCat="all"; boolean liveFavOnly=false; String liveQuery="";
    /** Configuracion unica de lista de canales (showLive y panel fullscreen):
     *  la fila es la parada D-pad; corazon solo tactil/long-OK/MENU.
     *  OJO: setItemsCanFocus(false) pone FOCUS_BLOCK_DESCENDANTS en el
     *  ListView y anula el foco de todas las filas (fallo fisico Ecuador).
     *  Con true, ListView mueve el foco fila a fila y desplaza al borde. */
    ListView makeChannelList(String tag){
        ListView rv=new ListView(this);
        android.graphics.drawable.ColorDrawable hair=new android.graphics.drawable.ColorDrawable(0xFF1C2742);
        rv.setDivider(hair); rv.setDividerHeight(Math.max(1,dp(1)/2));
        rv.setCacheColorHint(Color.TRANSPARENT);
        rv.setTag(tag);
        rv.setItemsCanFocus(true); rv.setFocusable(false);
        rv.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        rv.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        rv.setChoiceMode(ListView.CHOICE_MODE_NONE);
        rv.setOnItemClickListener(null);
        return rv;
    }
    // Etapa A TV Box: estado real de la lista (carga/vacio/error), nunca
    // una lista en blanco sin explicacion.
    String liveLoadState="loading"; String liveLoadError="";
    /** Fase A Premium: TV en vivo directo a pantalla completa.
     *  Ultimo canal visto (memoria o persistido por cuenta) o el primero.
     *  Sin canales todavia: estado carga/error con reintentar, nunca el
     *  miniplayer. showLive() queda solo para vertical (componentes
     *  compartidos ChannelAdapter/filterLive/makeChannelList intactos). */
    void enterLiveDirect(){
        if(fullscreenOpen && rootFrame.findViewWithTag("overlay")!=null
                && nowPlaying!=null && "live".equals(nowPlaying.type)) return;
        if(live.isEmpty()){
            content.removeAllViews();
            LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER); c.setTag("liveDirectState");
            boolean error="error".equals(liveLoadState);
            TextView t=tv(error?"No se pudieron cargar los canales."
                    +(liveLoadError.isEmpty()?"":"\n"+liveLoadError)
                    :"Cargando canales…",16,MUT,false);
            t.setGravity(Gravity.CENTER); t.setPadding(dp(24),0,dp(24),dp(14)); c.addView(t);
            if(error){
                Button retry=btn("Reintentar",true); retry.setTag("liveDirectRetry");
                retry.setOnClickListener(v->{ liveLoadState="loading"; liveLoadError="";
                    enterLiveDirect(); loadAll(); });
                c.addView(retry);
            } else c.addView(new ProgressBar(this));
            content.addView(c,new FrameLayout.LayoutParams(-1,-1));
            focusFirst(c);
            return;
        }
        Models.Item ch=null;
        if(nowPlaying!=null && "live".equals(nowPlaying.type))
            for(Models.Item it:live) if(it.id!=null&&it.id.equals(nowPlaying.id)){ ch=it; break; }
        if(ch==null && lastChannel!=null)
            for(Models.Item it:live) if(it.id!=null&&it.id.equals(lastChannel.id)){ ch=it; break; }
        if(ch==null){
            String saved=store.get("lastLiveId:"+client.server+"|"+client.user,"");
            if(!saved.isEmpty())
                for(Models.Item it:live) if(saved.equals(it.id)){ ch=it; break; }
        }
        if(ch==null) ch=live.get(0);
        // El overlay debe contener el canal actual: si el filtro guardado
        // lo deja fuera, se limpia el filtro (no el canal).
        boolean inFilter=false;
        for(Models.Item it:filterLive()) if(it.id!=null&&it.id.equals(ch.id)){ inFilter=true; break; }
        if(!inFilter){ liveGroup="all"; liveCat="all"; liveFavOnly=false; liveQuery=""; liveShowCats=false; }
        liveDirectFullscreen=true;
        openFullscreen(ch,urlFor(ch));
    }
    void showLive(){
        content.removeAllViews();
        boolean twoCol=landscape();
        // Etapa A TV Box: en horizontal, dos columnas (canales izquierda,
        // reproductor derecha). La lista ya no compite por el alto con el
        // video/buscador/chips: tenia 0 px visibles en la TV Box real.
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(twoCol?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        root.setTag("liveRoot");
        content.addView(root,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout left=new LinearLayout(this); left.setOrientation(LinearLayout.VERTICAL);
        if(twoCol){ left.setBackgroundColor(PANEL); }
        left.setTag("liveLeftColumn");
        LinearLayout right=new LinearLayout(this); right.setOrientation(LinearLayout.VERTICAL);
        if(twoCol){ right.setBackgroundColor(BG); }
        right.setTag("liveRightColumn");
        if(twoCol){
            int wd=widthDp();
            int channelsW=wd<900?340:(wd>=1200?460:420);
            root.addView(left,new LinearLayout.LayoutParams(dp(channelsW),-1));
            root.addView(right,new LinearLayout.LayoutParams(0,-1,1));
        } else {
            root.addView(right,new LinearLayout.LayoutParams(-1,-2));
            root.addView(left,new LinearLayout.LayoutParams(-1,0,1));
        }
        // Video (derecha en TV, arriba en vertical)
        if(twoCol) right.setPadding(dp(24),dp(20),dp(24),dp(16));
        FrameLayout videoBox=new FrameLayout(this); videoBox.setBackgroundColor(Color.BLACK); videoBox.setTag("liveVideoBox");
        videoBox.setBackground(round(Color.BLACK,12));
        videoBox.setClipToOutline(true);
        attachPlayer(videoBox);
        if(nowPlaying==null||!"live".equals(nowPlaying.type)){
            TextView empty=tv("▶\nElige un canal para ver",18,MUT,true);
            empty.setGravity(Gravity.CENTER); empty.setTag("liveEmpty");
            videoBox.addView(empty,new FrameLayout.LayoutParams(-1,-1));
        }
        Button fs=btn("⛶",false);
        fs.setOnClickListener(v->{ if(nowPlaying!=null) openFullscreen(nowPlaying,nowUrl); else toast("Elige un canal primero"); });
        FrameLayout.LayoutParams fsp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END);
        fsp.setMargins(0,dp(8),dp(8),0); videoBox.addView(fs,fsp);
        if(twoCol){
            int wd2=widthDp();
            int railW=wd2<900?72:152, chW=wd2<900?340:(wd2>=1200?460:420);
            int videoW=Math.max(280,wd2-railW-chW-48);
            int vh2=Math.min(videoW*9/16,Math.max(180,heightDp()*58/100));
            right.addView(videoBox,new LinearLayout.LayoutParams(-1,dp(vh2)));
        }
        else {
            int vh=Math.round(getResources().getDisplayMetrics().widthPixels*9f/16f);
            right.addView(videoBox,new LinearLayout.LayoutParams(-1,vh));
        }
        // Ahora suena + EPG bajo el video
        TextView now=tv(nowPlaying!=null&&nowPlaying.type.equals("live")?nowPlaying.name:"TV en vivo",20,TXT,true);
        now.setPadding(0,dp(14),0,0); now.setTag("nowLabel"); now.setMaxLines(1);
        now.setEllipsize(TextUtils.TruncateAt.END); right.addView(now);
        TextView epg=tv("",13,MUT,false); epg.setPadding(0,dp(4),0,dp(10)); epg.setTag("epgLabel");
        epg.setMaxLines(2); right.addView(epg);
        if(nowPlaying!=null&&nowPlaying.type.equals("live")) loadEpg(nowPlaying,epg);
        if(twoCol){
            LinearLayout actions=new LinearLayout(this); actions.setOrientation(LinearLayout.HORIZONTAL);
            Button aFs=btn("⛶ Pantalla completa",true); aFs.setTag("liveActionFs");
            aFs.setOnClickListener(v->{ if(nowPlaying!=null) openFullscreen(nowPlaying,nowUrl); else toast("Elige un canal primero"); });
            actions.addView(aFs,new LinearLayout.LayoutParams(-2,dp(44)));
            Button aGuide=btn("🗓 Guía",false); aGuide.setTag("liveActionGuide");
            aGuide.setOnClickListener(v->showGuide());
            LinearLayout.LayoutParams agp=new LinearLayout.LayoutParams(-2,dp(44)); agp.leftMargin=dp(10);
            actions.addView(aGuide,agp);
            Button aFav=btn(nowPlaying!=null&&store.isFav(nowPlaying)?"❤️ Favorito":"🤍 Favorito",false);
            aFav.setTag("liveActionFav");
            aFav.setOnClickListener(v->{ if(nowPlaying!=null){ boolean n=store.toggleFav(nowPlaying);
                aFav.setText(n?"❤️ Favorito":"🤍 Favorito"); } else toast("Elige un canal primero"); });
            LinearLayout.LayoutParams afp=new LinearLayout.LayoutParams(-2,dp(44)); afp.leftMargin=dp(10);
            actions.addView(aFav,afp);
            right.addView(actions);
        }
        // Buscador + guia/favoritos (columna de canales, compacto)
        // Cabecera en 2 filas: buscador+iconos / una fila de chips.
        LinearLayout tools=new LinearLayout(this); tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setPadding(dp(16),dp(14),dp(16),dp(8));
        EditText q=input("Buscar canal…",false); q.setText(liveQuery); q.setTag("liveSearch");
        q.setTextSize(15); q.setPadding(dp(16),dp(10),dp(16),dp(10));
        tools.addView(q,new LinearLayout.LayoutParams(0,dp(44),1));
        Button guide=btn("🗓",false); guide.setContentDescription("Guía");
        guide.setPadding(0,0,0,0);
        guide.setOnClickListener(v->showGuide());
        LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(44),dp(44)); gp.leftMargin=dp(8);
        tools.addView(guide,gp);
        Button fav=btn(liveFavOnly?"❤️":"🤍",liveFavOnly); fav.setContentDescription("Favoritos");
        fav.setPadding(0,0,0,0);
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(dp(44),dp(44)); fp.leftMargin=dp(8);
        tools.addView(fav,fp);
        left.addView(tools);
        // Grupos (paises/temas) + categorias reales del proveedor
        HorizontalScrollView hsv=new HorizontalScrollView(this); hsv.setHorizontalScrollBarEnabled(false); hsv.setFocusable(false);
        hsv.setTag("liveChipsScroll");
        LinearLayout chips=new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setTag("liveChips");
        chips.setPadding(dp(16),dp(2),dp(16),dp(10));
        hsv.addView(chips); left.addView(hsv);
        // Estado carga/vacio/error dentro de la columna de canales
        TextView state=tv("",15,MUT,false); state.setTag("liveState");
        state.setPadding(dp(16),dp(18),dp(16),dp(8)); state.setVisibility(View.GONE);
        left.addView(state);
        Button retry=btn("Reintentar",true); retry.setTag("liveRetry");
        retry.setVisibility(View.GONE);
        retry.setOnClickListener(v->{ liveLoadState="loading"; liveLoadError=""; showLive(); loadAll(); });
        LinearLayout retryRow=new LinearLayout(this); retryRow.setPadding(dp(12),0,dp(12),dp(8));
        retryRow.addView(retry); left.addView(retryRow);
        ListView rv=makeChannelList("liveList");
        left.addView(rv,new LinearLayout.LayoutParams(-1,0,1));
        // Un solo adaptador reutilizado: setAdapter() en cada refresco
        // destruye las filas hijas hasta el siguiente layout y el D-pad
        // no encuentra fila a la que entrar (ec0==null en CI).
        List<Models.Item> shown=new ArrayList<>();
        ChannelAdapter channelAdapter=new ChannelAdapter(shown);
        rv.setAdapter(channelAdapter);
        Runnable refresh=()->{
            String fk=focusKey(getCurrentFocus());
            List<Models.Item> filtered=filterLive();
            shown.clear(); shown.addAll(filtered);
            channelAdapter.notifyDataSetChanged();
            boolean catLoading=!"all".equals(liveCat)&&loadingCats.containsKey("live:"+liveCat);
            if(!filtered.isEmpty()){
                state.setVisibility(View.GONE); retry.setVisibility(View.GONE);
                rv.setVisibility(View.VISIBLE);
            } else if(catLoading||"loading".equals(liveLoadState)){
                state.setText("Cargando canales…"); state.setVisibility(View.VISIBLE);
                retry.setVisibility(View.GONE); rv.setVisibility(View.GONE);
            } else if("error".equals(liveLoadState)&&live.isEmpty()){
                state.setText("No se pudieron cargar los canales."
                    +(liveLoadError.isEmpty()?"":"\n"+liveLoadError));
                state.setVisibility(View.VISIBLE); retry.setVisibility(View.VISIBLE);
                rv.setVisibility(View.GONE);
            } else {
                state.setText(liveFavOnly?"Sin canales favoritos en este filtro."
                    :!liveQuery.trim().isEmpty()?"Sin canales para «"+liveQuery.trim()+"»."
                    :"Sin canales en este filtro.");
                state.setVisibility(View.VISIBLE);
                retry.setVisibility(live.isEmpty()?View.VISIBLE:View.GONE);
                rv.setVisibility(View.GONE);
            }
            restoreFocusAfterRebuild(fk);
        };
        final Runnable[] paintChips=new Runnable[1];
        paintChips[0]=()->{
            chips.removeAllViews();
            if(!liveShowCats){
                addChip(chips,"Todos","all",liveGroup,id->{ liveGroup=id; liveCat="all"; paintChips[0].run(); refresh.run(); });
                for(String[] g:groupsPresent(liveCats))
                    addChip(chips,g[1],g[0],liveGroup,id->{ liveGroup=id; liveCat="all"; liveShowCats=true; paintChips[0].run(); refresh.run(); });
                addChip(chips,"Categorías ▸","__cats","",id->{ liveShowCats=true; paintChips[0].run(); });
            } else {
                addChip(chips,"← Países","__back","",id->{ liveShowCats=false; paintChips[0].run(); });
                addChip(chips,"Todas","all",liveCat,id->{ liveCat=id; paintChips[0].run(); refresh.run(); });
                Set<String> inGroup=groupCatIds(liveCats,liveGroup);
                for(Models.Category c:liveCats){
                    if(!liveGroup.equals("all")&&!inGroup.contains(c.id)) continue;
                    addChip(chips,c.name,c.id,liveCat,id->{
                        liveCat=id; paintChips[0].run(); refresh.run();
                        ensureCategory("live",id,refresh);
                    });
                }
            }
        };
        paintChips[0].run();
        fav.setOnClickListener(v->{
            liveFavOnly=!liveFavOnly;
            fav.setText(liveFavOnly?"❤️":"🤍");
            refresh.run();
        });
        q.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                liveQuery=s.toString();
                final String snapshot=liveQuery;
                ticker.h.postDelayed(()->{ if(snapshot.equals(liveQuery)) refresh.run(); },120);
            }
            public void afterTextChanged(Editable s){}
        });
        refresh.run();
        if(lastChannel!=null && (nowPlaying==null||!nowPlaying.id.equals(lastChannel.id))){
            Button last=btn("↩ Último canal: "+lastChannel.name,false);
            last.setMaxLines(1); last.setEllipsize(TextUtils.TruncateAt.END);
            last.setOnClickListener(v->{ playUrl(lastChannel,urlFor(lastChannel),true); showLive(); });
            left.addView(last);
        }
    }
    List<Models.Item> filterLive(){
        Set<String> favs=liveFavOnly?store.favorites():null;
        Set<String> inGroup=groupCatIds(liveCats,liveGroup);
        List<Models.Item> out=new ArrayList<>();
        String q=norm(liveQuery);
        // Fuente: la categoría cacheada si se eligió una; si no, todo lo cargado.
        List<Models.Item> src=live;
        if(!liveCat.equals("all")&&liveByCat.containsKey(liveCat)) src=liveByCat.get(liveCat);
        for(Models.Item it:src){
            if(!liveCat.equals("all") && !liveCat.equals(it.categoryId)) continue;
            if(!liveGroup.equals("all") && !inGroup.contains(it.categoryId)) continue;
            if(favs!=null && !favs.contains(it.key())) continue;
            if(!q.isEmpty() && !it.normName.contains(q)) continue;
            out.add(it);
        }
        return out;
    }
    void addChip(LinearLayout parent,String label,String id,String selected,java.util.function.Consumer<String> cb){
        Button b=btn(label,id.equals(selected)); b.setTextSize(13);
        b.setPadding(dp(14),0,dp(14),0); b.setMinHeight(dp(36)); b.setMinimumHeight(dp(36));
        b.setTag("chip:"+id);
        b.setOnClickListener(v->{ pendingFocusKey="chip:"+id; cb.accept(id);
            restoreFocusAfterRebuild(pendingFocusKey); });
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(36)); p.rightMargin=dp(8);
        parent.addView(b,p);
    }
    /** Guía tipo cable básica: canales visibles con Ahora/Luego (primeros 30). */
    void showGuide(){
        FrameLayout o=overlay();
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        o.addView(col);
        LinearLayout top=new LinearLayout(this); top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(dp(12),dp(12),dp(12),dp(8));
        Button back=btn("←",false); back.setTag("focusSkipInitial"); back.setOnClickListener(v->{ closeOverlay(); selectTab(tab); });
        top.addView(back); top.addView(tv("  🗓 Guía de TV",19,TXT,true));
        col.addView(top);
        ScrollView sv=new ScrollView(this); sv.setFocusable(false);
        LinearLayout rows=new LinearLayout(this); rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(12),0,dp(12),dp(20)); sv.addView(rows); col.addView(sv);
        List<Models.Item> pool=filterLive();
        int n=Math.min(pool.size(),30);
        if(n==0) rows.addView(tv("Sin canales en este filtro.",15,MUT,false));
        for(int i=0;i<n;i++){
            Models.Item ch=pool.get(i);
            LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(focusBg(PANEL,12)); row.setPadding(dp(12),dp(10),dp(12),dp(10));
            TextView name=tv((ch.num>0?ch.num:i+1)+"  "+ch.name,15,TXT,true);
            TextView epg=tv("Cargando guía…",13,MUT,false);
            name.setClickable(false); epg.setClickable(false);
            row.addView(name); row.addView(epg);
            row.setClickable(true); row.setFocusable(true); row.setFocusableInTouchMode(false);
            row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            row.setContentDescription("item:"+ch.key()); focusItems.put(row,ch);
            row.setOnClickListener(v->{ closeOverlay(); tab="live"; paintNav();
                if(landscape()){ liveDirectFullscreen=true; openFullscreen(ch,urlFor(ch)); }
                else { playUrl(ch,urlFor(ch),true); showLive(); } });
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.bottomMargin=dp(8);
            rows.addView(row,p);
            // EPG por canal visible; precarga también la guía del siguiente en zapping.
            client.epg(ch.id,new XtreamClient.Cb<List<Models.EpgEntry>>(){
                public void ok(List<Models.EpgEntry> list){
                    long nowS=System.currentTimeMillis()/1000;
                    Models.EpgEntry cur=null,next=null;
                    for(Models.EpgEntry e:list){
                        if(e.start<=nowS&&e.end>nowS)cur=e;
                        else if(e.start>nowS&&next==null)next=e;
                    }
                    StringBuilder sb=new StringBuilder();
                    if(cur!=null)sb.append("Ahora: ").append(cur.title);
                    if(next!=null){
                        if(sb.length()>0)sb.append("\n");
                        sb.append("Luego ").append(new java.text.SimpleDateFormat("HH:mm",Locale.ROOT)
                            .format(new Date(next.start*1000L))).append(": ").append(next.title);
                    }
                    epg.setText(sb.length()==0?"Sin guía":sb.toString());
                }
                public void err(String m){ epg.setText("Sin guía"); }
            });
        }
    }
    void loadEpg(Models.Item ch,TextView label){
        label.setTag("epg:"+ch.id);
        client.epg(ch.id,new XtreamClient.Cb<List<Models.EpgEntry>>(){
            public void ok(List<Models.EpgEntry> list){
                if(!("epg:"+ch.id).equals(label.getTag())) return; // respuesta vieja no pinta
                if(nowPlaying==null||!nowPlaying.id.equals(ch.id)) return;
                long nowS=System.currentTimeMillis()/1000;
                Models.EpgEntry current=null, next=null;
                for(Models.EpgEntry e:list){
                    if(e.start<=nowS && e.end>nowS) current=e;
                    else if(e.start>nowS && next==null) next=e;
                }
                StringBuilder sb=new StringBuilder();
                if(current!=null) sb.append("Ahora: ").append(current.title);
                if(next!=null){
                    if(sb.length()>0) sb.append("\n");
                    String hora=new java.text.SimpleDateFormat("HH:mm",Locale.ROOT).format(new Date(next.start*1000L));
                    sb.append("Luego ").append(hora).append(": ").append(next.title);
                }
                label.setText(sb.length()==0?"Sin guía para este canal":sb.toString());
            }
            public void err(String m){ if(("epg:"+ch.id).equals(label.getTag())) label.setText(""); }
        });
    }
    void attachPlayer(ViewGroup parent){
        if(playerView.getParent()!=null) ((ViewGroup)playerView.getParent()).removeView(playerView);
        parent.addView(playerView,new FrameLayout.LayoutParams(-1,-1));
    }

    void setupPosterGrid(RecyclerView rv){
        // CAUSA RAÍZ (auditoría primer póster): GridView/AbsListView mantiene
        // selección interna (posición 0 al cambiar de categoría/adapter) y su
        // maquinaria de foco/selección intercepta el primer toque sobre el
        // ítem seleccionado: la tarjeta se marca pero el click no llega a
        // openItem. Las demás posiciones no están seleccionadas y sí abren.
        // Corrección única: las grillas de pósters dejan de usar AbsListView.
        // RecyclerView no tiene selección de ítem ni selector: el toque va
        // directo a la tarjeta (única ruta de apertura) y el corazón conserva
        // su propio click. En TV la tarjeta/corazón siguen focusables D-pad.
        rv.setLayoutManager(new GridLayoutManager(this,landscape()||isTv()?6:3));
        rv.setHasFixedSize(true);
        rv.setItemAnimator(null);
        rv.setFocusable(false); // paradas = tarjetas, tambien sin isTv()
        rv.setFocusableInTouchMode(false);
        rv.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        rv.setClipToPadding(false);
    }
    // ---------- PELÍCULAS / SERIES ----------
    String gridCatMovie="all", gridCatSeries="all", gridQuery="";
    void showGrid(String kind){
        content.removeAllViews();
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        content.addView(col);
        col.addView(header(kind.equals("movie")?"Películas":"Series"));
        LinearLayout tools=new LinearLayout(this); tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setPadding(dp(12),dp(4),dp(12),dp(4));
        EditText q=input(kind.equals("movie")?"Buscar película…":"Buscar serie…",false);
        q.setText(gridQuery);
        tools.addView(q,new LinearLayout.LayoutParams(0,-2,1)); col.addView(tools);
        HorizontalScrollView hsvG=new HorizontalScrollView(this); hsvG.setHorizontalScrollBarEnabled(false); hsvG.setFocusable(false);
        LinearLayout groupChips=new LinearLayout(this); groupChips.setOrientation(LinearLayout.HORIZONTAL);
        groupChips.setPadding(dp(12),dp(4),dp(12),dp(2)); hsvG.addView(groupChips); col.addView(hsvG);
        HorizontalScrollView hsv=new HorizontalScrollView(this); hsv.setHorizontalScrollBarEnabled(false); hsv.setFocusable(false);
        LinearLayout chips=new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(dp(12),dp(2),dp(12),dp(8)); hsv.addView(chips); col.addView(hsv);
        RecyclerView rv=new RecyclerView(this); rv.setTag("gridView"); setupPosterGrid(rv);
        rv.setPadding(dp(8),0,dp(8),dp(8));
        col.addView(rv,new LinearLayout.LayoutParams(-1,0,1));
        Button more=btn("Cargar más",false);
        more.setVisibility(View.GONE);
        col.addView(more);
        List<Models.Category> cats=kind.equals("movie")?movieCats:seriesCats;
        // Categorías primero: sin categoría elegida se abre la primera (solo esa
        // se descarga), no todo el catálogo del proveedor.
        String curCat=kind.equals("movie")?gridCatMovie:gridCatSeries;
        if(curCat.equals("all")&&gridQuery.isEmpty()&&!cats.isEmpty()){
            String first=firstCategoryId(cats);
            if(kind.equals("movie"))gridCatMovie=first; else gridCatSeries=first;
        }
        final List<Models.Item> filtered=new ArrayList<>();
        final PosterAdapter[] adapterBox=new PosterAdapter[1];
        final int[] shown={0};
        Runnable paintMore=()->{
            int left=filtered.size()-shown[0];
            more.setVisibility(left>0?View.VISIBLE:View.GONE);
            if(left>0) more.setText("Cargar más ("+left+" restantes)");
        };
        more.setOnClickListener(v->{
            int end=Math.min(filtered.size(),shown[0]+300);
            if(adapterBox[0]!=null && end>shown[0]){
                int start=shown[0];
                adapterBox[0].items.addAll(filtered.subList(start,end));
                shown[0]=end;
                adapterBox[0].notifyItemRangeInserted(start,end-start);
            }
            paintMore.run();
        });
        Runnable refresh=()->{
            String fk=focusKey(getCurrentFocus());
            String cat=kind.equals("movie")?gridCatMovie:gridCatSeries;
            String group=kind.equals("movie")?movieGroup:seriesGroup;
            Set<String> inGroup=groupCatIds(cats,group);
            String query=norm(q.getText().toString());
            List<Models.Item> src=listFor(kind);
            if(!cat.equals("all")&&cacheFor(kind).containsKey(cat)) src=cacheFor(kind).get(cat);
            filtered.clear();
            for(Models.Item it:src){
                if(!cat.equals("all")&&!cat.equals(it.categoryId))continue;
                if(!group.equals("all")&&!inGroup.contains(it.categoryId))continue;
                if(!query.isEmpty()&&!it.normName.contains(query))continue;
                filtered.add(it);
            }
            // Primera pagina de 600; el resto llega con "Cargar mas" (sin tope duro)
            shown[0]=Math.min(filtered.size(),300);
            adapterBox[0]=new PosterAdapter(new ArrayList<>(filtered.subList(0,shown[0])),false);
            rv.setAdapter(adapterBox[0]);
            paintMore.run();
            restoreFocusAfterRebuild(fk);
        };
        final Runnable[] paintChips=new Runnable[1];
        paintChips[0]=()->{
            groupChips.removeAllViews(); chips.removeAllViews();
            String group=kind.equals("movie")?movieGroup:seriesGroup;
            String sel=kind.equals("movie")?gridCatMovie:gridCatSeries;
            addChip(groupChips,"Todos","all",group,id->{
                if(kind.equals("movie")){movieGroup=id;gridCatMovie="all";}else{seriesGroup=id;gridCatSeries="all";}
                paintChips[0].run(); refresh.run();
            });
            for(String[] g:groupsPresent(cats))
                addChip(groupChips,g[1],g[0],group,id->{
                    if(kind.equals("movie")){movieGroup=id;gridCatMovie="all";}else{seriesGroup=id;gridCatSeries="all";}
                    paintChips[0].run(); refresh.run();
                });
            addChip(chips,"Todas","all",sel,id->{
                if(kind.equals("movie"))gridCatMovie=id; else gridCatSeries=id;
                paintChips[0].run(); refresh.run();
            });
            Set<String> inGroup=groupCatIds(cats,group);
            for(Models.Category c:cats){
                if(!group.equals("all")&&!inGroup.contains(c.id)) continue;
                addChip(chips,c.name,c.id,sel,id->{
                    if(kind.equals("movie"))gridCatMovie=id; else gridCatSeries=id;
                    paintChips[0].run();
                    ensureCategory(kind,id,refresh);
                });
            }
        };
        paintChips[0].run();
        String selCat=kind.equals("movie")?gridCatMovie:gridCatSeries;
        if(!selCat.equals("all")) ensureCategory(kind,selCat,refresh);
        q.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                gridQuery=s.toString();
                final String snapshot=gridQuery;
                ticker.h.postDelayed(()->{ if(snapshot.equals(gridQuery)) refresh.run(); },120);
            }
            public void afterTextChanged(Editable s){}
        });
        refresh.run();
    }

    // ---------- FICHA / DETALLE ----------
    boolean seriesCtxMatches(Models.Item ep){
        return ep!=null && "episode".equals(ep.type) && seriesCtxItem!=null
            && seriesCtxItem.id!=null && seriesCtxItem.id.equals(ep.seriesId)
            && episodeInCtx(ep);
    }
    boolean episodeInCtx(Models.Item ep){
        if(ep==null) return false;
        for(String season:seriesCtxSeasons){
            List<Models.Item> list=seriesCtxEpisodes.get(season);
            if(list==null) continue;
            for(Models.Item e:list) if(e.id!=null && e.id.equals(ep.id)) return true;
        }
        return false;
    }
    String seasonOfEpisode(Models.Item ep){
        if(ep==null) return "";
        if(ep.season!=null && !ep.season.isEmpty()) return ep.season;
        for(String season:seriesCtxSeasons){
            List<Models.Item> list=seriesCtxEpisodes.get(season);
            if(list==null) continue;
            for(Models.Item e:list) if(e.id!=null && e.id.equals(ep.id)) return season;
        }
        return "";
    }
    /** Siguiente en orden real (temporadas ordenadas, episodios por
     *  episode_num); fin de temporada -> primero de la siguiente. */
    Models.Item nextEpisodeAfter(Models.Item ep){
        if(ep==null) return null;
        boolean found=false;
        for(String season:seriesCtxSeasons){
            List<Models.Item> list=seriesCtxEpisodes.get(season);
            if(list==null) continue;
            for(Models.Item e:list){
                if(found) return e;
                if(e.id!=null && e.id.equals(ep.id)) found=true;
            }
        }
        return null;
    }

    /** Series C: al terminar, boton manual "Siguiente episodio".
     *  playToken protege contra doble avance (STATE_ENDED repetido o
     *  tras error). Sin precarga ni conexion adicional. */
    void handleEpisodeEnded(){
        if(!fullscreenOpen || !seriesCtxMatches(nowPlaying)) return;
        if(nextEpisodeShownToken==playToken) return;
        Models.Item next=nextEpisodeAfter(nowPlaying);
        if(next==null || nextEpisodeBtn==null) return;
        nextEpisodeShownToken=playToken;
        nextEpisodeItem=next;
        nextEpisodeBtn.setText("Siguiente episodio ▶  T"+next.season+" E"+next.episodeNum);
        nextEpisodeBtn.setVisibility(View.VISIBLE);
        nextEpisodeBtn.requestFocusFromTouch();
    }
    void playNextEpisode(){
        Models.Item next=nextEpisodeItem;
        if(next==null) return;
        nextEpisodeItem=null;
        if(nextEpisodeBtn!=null) nextEpisodeBtn.setVisibility(View.GONE);
        seriesCtxSeason=next.season; seriesCtxEpisodeId=next.id;
        openFullscreen(next,client.seriesUrl(next.id,next.ext));
    }
    void openItem(Models.Item it){
        if(BuildConfig.DEBUG) Log.d("VicroPoster","openItem id="+(it==null?"null":it.id)+" name="+(it==null?"null":it.name)+" type="+(it==null?"null":it.type));
        if(it==null||it.id==null||it.id.trim().isEmpty()){ toast("Este título viene incompleto del servidor"); return; }
        if("live".equals(it.type)){ tab="live"; paintNav();
            if(landscape()){ liveDirectFullscreen=true; openFullscreen(it,urlFor(it)); }
            else { playUrl(it,urlFor(it),true); showLive(); } }
        else if("movie".equals(it.type)) showMovieDetail(it);
        else if("episode".equals(it.type)) openFullscreen(it,urlFor(it)); // Seguir viendo: el episodio suena, no abre ficha con id de episodio
        else showSeriesDetail(it);
    }
    FrameLayout overlay(){
        View old=rootFrame.findViewWithTag("overlay");
        if(old==null){
            View cur=getCurrentFocus();
            overlayReturnFocus.add(cur); // origen a restaurar al cerrar (puede ser null)
        }
        // Si ya habia overlay (ficha->fullscreen, buscador->ficha) se conserva
        // el origen original: cerrar vuelve a la pantalla de fondo, no a una
        // vista ya destruida del overlay anterior.
        if(old!=null) rootFrame.removeView(old); // un solo overlay: ficha, buscador o fullscreen
        FrameLayout o=new FrameLayout(this); o.setBackgroundColor(BG); o.setTag("overlay");
        o.setClickable(true); // el toque tampoco atraviesa al fondo
        o.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        rootFrame.addView(o,new FrameLayout.LayoutParams(-1,-1));
        // El contenido se añade sincronicamente tras overlay(): el post corre
        // despues y deja el foco dentro (preferido o primer elemento util).
        // Sin FOCUS_BLOCK_DESCENDANTS en el shell: la trampa es dispatchKeyEvent
        // y siempre se garantiza un enfocable (boton volver/preferido).
        focusFirst(o);
        return o;
    }
    void closeOverlay(){
        onChannelPicked=null; panelOpenedByOk=false;
        livePanel=null; livePanelList=null; livePanelAdapter=null;
        livePanelMenu=null; livePanelTitle=null; livePanelEmpty=null; livePanelSearch=null;
        if(playerView!=null) playerView.setControlsListener(null);
        View o=rootFrame.findViewWithTag("overlay");
        if(o!=null) rootFrame.removeView(o);
        fullscreenOpen=false;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        showSystemUi();
        // Sin audio fantasma: pelicula/episodio se pausa al volver; el vivo solo
        // sigue si volvemos a la pestana TV, donde el miniplayer queda visible.
        if(nowPlaying!=null && player!=null
            && (!"live".equals(nowPlaying.type) || !"live".equals(tab))){
            saveProgress();
            try{ player.pause(); }catch(Throwable ignored){}
        }
        View origin=overlayReturnFocus.isEmpty()?null:overlayReturnFocus.remove(overlayReturnFocus.size()-1);
        String key=focusKey(origin);
        rootFrame.post(()->{
            try{
                if(getWindow().getDecorView().isInTouchMode() && !isTv() && !lastInputWasKey) return;
                View cur=getCurrentFocus();
                if(cur!=null && cur.isShown()
                        && rootFrame.findViewWithTag("overlay")==null
                        && isDescendant(rootFrame,cur)
                        && !(content!=null && !isDescendant(content,cur)
                             && bottomNav!=null && !isDescendant(bottomNav,cur))) return;
                if(origin!=null && origin.isShown() && ((isTv()||lastInputWasKey)?origin.requestFocusFromTouch():origin.requestFocus())) return;
                if(key!=null && content!=null && restoreFocusByKey(content,key)) return;
                if(key!=null && bottomNav!=null && restoreFocusByKey(bottomNav,key)) return;
                if(content!=null) focusFirst(content);
                else if(bottomNav!=null) focusFirst(bottomNav);
            }catch(Throwable ignored){}
        });
    }
    /** Volver del fullscreen. Fase A: si TV entro directo, BACK sin panel
     *  regresa al inicio/riel (selectTab pausa el canal: sin audio
     *  fantasma) y el foco queda en "TV en vivo" del riel. */
    void returnFromOverlay(){
        boolean direct=liveDirectFullscreen;
        liveDirectFullscreen=false;
        // Series B: BACK desde un episodio con contexto vuelve a la
        // misma serie/temporada/foco, no al catalogo general. El
        // origen del catalogo se conserva para el BACK final de la
        // ficha. Seguir viendo sin contexto: comportamiento anterior.
        if(fullscreenOpen && seriesCtxMatches(nowPlaying)){
            seriesCtxSeason=seasonOfEpisode(nowPlaying);
            seriesCtxEpisodeId=nowPlaying.id;
            View origin=overlayReturnFocus.isEmpty()?null
                :overlayReturnFocus.get(overlayReturnFocus.size()-1);
            closeOverlay();
            showSeriesDetail(seriesCtxItem);
            if(!overlayReturnFocus.isEmpty())
                overlayReturnFocus.set(overlayReturnFocus.size()-1,origin);
            return;
        }
        closeOverlay();
        if(content==null) return; // sin shell (login) no hay pestaña que repintar
        if(direct){
            selectTab("home");
            if(bottomNav!=null) bottomNav.post(()->{
                View b=bottomNav.findViewWithTag("live");
                if(b!=null && !b.requestFocusFromTouch()) b.requestFocus();
            });
            return;
        }
        if("live".equals(tab) && content!=null){
            View vb=content.findViewWithTag("liveVideoBox");
            if(vb instanceof ViewGroup){ attachPlayer((ViewGroup)vb); return; }
        }
        selectTab(tab);
    }
    void showSystemUi(){
        try{ getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE); }
        catch(Throwable ignored){}
    }
    LinearLayout detailScaffold(FrameLayout o,Models.Item it){
        ScrollView sv=new ScrollView(this); sv.setFocusable(false); sv.setTag("detailScroll");
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        sv.addView(col); o.addView(sv);
        FrameLayout hero=new FrameLayout(this);
        ImageView img=new ImageView(this); img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ImageLoader.get(this).load(it.icon,img,dp(720),dp(420));
        hero.addView(img,new FrameLayout.LayoutParams(-1,-1));
        Button back=btn("← Volver",false); back.setTag("focusSkipInitial"); back.setOnClickListener(v->closeOverlay());
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);
        bp.setMargins(dp(12),dp(12),0,0); hero.addView(back,bp);
        col.addView(hero,new LinearLayout.LayoutParams(-1,dp(landscape()?240:360)));
        LinearLayout body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18),dp(14),dp(18),dp(30)); col.addView(body);
        TextView t=tv(it.name,26,TXT,true); body.addView(t);
        String meta=((it.year.isEmpty()?"":it.year+"  ")+(it.rating.isEmpty()?"":"⭐ "+it.rating+"  ")+it.genre).trim();
        if(!meta.isEmpty()) body.addView(tv(meta,14,ORANGE2,false));
        return body;
    }
    void showMovieDetail(Models.Item it){
        FrameLayout o=overlay();
        LinearLayout body=detailScaffold(o,it);
        TextView plot=tv(it.plot.isEmpty()?"":it.plot,15,MUT,false); // ficha instantánea con lo guardado
        plot.setPadding(0,dp(10),0,dp(10)); body.addView(plot);
        TextView extra=tv("",13,MUT,false); body.addView(extra);
        LinearLayout actions=new LinearLayout(this); actions.setOrientation(LinearLayout.HORIZONTAL);
        Button play=btn("▶ Reproducir",true);
        // Al tiro: activo desde el primer toque con la extensión de la lista
        // (container_extension del proveedor); vodInfo completa detrás y
        // ajusta extensión/id sin bloquear.
        play.setTag("overlayPreferredFocus"); play.setOnClickListener(v->openFullscreen(it,urlFor(it)));
        Button fav=btn(store.isFav(it)?"❤️ Favorito":"🤍 Favorito",false);
        fav.setOnClickListener(v->{ boolean n=store.toggleFav(it); fav.setText(n?"❤️ Favorito":"🤍 Favorito"); });
        Button vlc=btn("VLC",false);
        vlc.setOnClickListener(v->openVlc(urlFor(it),it.name));
        actions.addView(play); actions.addView(fav); actions.addView(vlc);
        body.addView(actions);
        client.vodInfo(it.id,new XtreamClient.Cb<Models.Item>(){
            public void ok(Models.Item info){
                if(!info.plot.isEmpty()){ it.plot=info.plot; plot.setText(info.plot); }
                if(info.ext!=null&&!info.ext.trim().isEmpty()) it.ext=info.ext;
                if(info.id!=null&&!info.id.trim().isEmpty()) it.id=info.id.trim();
                StringBuilder sb=new StringBuilder();
                if(!info.duration.isEmpty())sb.append("Duración: ").append(info.duration).append("\n");
                if(!info.director.isEmpty())sb.append("Dirección: ").append(info.director).append("\n");
                if(!info.cast.isEmpty())sb.append("Reparto: ").append(info.cast);
                extra.setText(sb.toString());
            }
            public void err(String m){ if(it.plot.isEmpty())plot.setText("Sin sinopsis."); }
        });
    }
    void showSeriesDetail(Models.Item it){
        FrameLayout o=overlay();
        LinearLayout body=detailScaffold(o,it);
        TextView plot=tv(it.plot.isEmpty()?"Cargando temporadas…":it.plot,15,MUT,false);
        plot.setPadding(0,dp(10),0,dp(10)); body.addView(plot);
        Button fav=btn(store.isFav(it)?"❤️ Favorito":"🤍 Favorito",false);
        fav.setTag("overlayPreferredFocus");
        fav.setOnClickListener(v->{ boolean n=store.toggleFav(it); fav.setText(n?"❤️ Favorito":"🤍 Favorito"); });
        body.addView(fav);
        LinearLayout seasonsBox=new LinearLayout(this); seasonsBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(seasonsBox);
        // Contexto vivo de la misma serie: render inmediato sin red,
        // restaurando temporada, scroll y foco del episodio anterior.
        if(seriesCtxItem!=null && seriesCtxItem.id!=null && seriesCtxItem.id.equals(it.id)
                && !seriesCtxSeasons.isEmpty()){
            seriesCtxItem=it;
            if(!it.plot.isEmpty()) plot.setText(it.plot);
            renderSeriesSeasons(o,it,seasonsBox);
            return;
        }
        seriesCtxItem=it; seriesCtxSeason=""; seriesCtxEpisodeId="";
        seriesCtxScrollY=0; seriesCtxSeasons.clear(); seriesCtxEpisodes.clear();
        final int tok=++seriesCtxToken;
        client.seriesInfo(it.id,new XtreamClient.Cb<JSONObject>(){
            public void ok(JSONObject root){
                if(tok!=seriesCtxToken || seriesCtxItem==null
                        || !it.id.equals(seriesCtxItem.id)) return; // respuesta vieja
                JSONObject info=root.optJSONObject("info");
                if(info!=null && plot.getText().toString().startsWith("Cargando"))
                    plot.setText(info.optString("plot","Sin sinopsis."));
                JSONObject eps=root.optJSONObject("episodes");
                if(eps==null){ seasonsBox.addView(tv("Sin episodios.",14,MUT,false)); return; }
                List<String> seasons=new ArrayList<>();
                Iterator<String> k=eps.keys(); while(k.hasNext())seasons.add(k.next());
                Collections.sort(seasons,(a,b)->{
                    try{return Integer.compare(Integer.parseInt(a),Integer.parseInt(b));}catch(Exception e){return a.compareTo(b);}
                });
                seriesCtxSeasons.clear(); seriesCtxSeasons.addAll(seasons);
                seriesCtxEpisodes.clear();
                for(String season:seasons){
                    JSONArray arr=eps.optJSONArray(season);
                    List<JSONObject> list=new ArrayList<>();
                    if(arr!=null) for(int i=0;i<arr.length();i++){
                        JSONObject e=arr.optJSONObject(i); if(e!=null)list.add(e);
                    }
                    list.sort((a,b)->Integer.compare(a.optInt("episode_num",0),b.optInt("episode_num",0)));
                    List<Models.Item> items=new ArrayList<>();
                    for(JSONObject e:list){
                        Models.Item ep=new Models.Item(); ep.type="episode"; ep.seriesId=it.id;
                        ep.id=e.optString("id",""); ep.ext=XtreamClient.cleanExt(e.optString("container_extension",""),"mp4");
                        ep.season=season; ep.episodeNum=e.optInt("episode_num",0);
                        ep.name=it.name+" · T"+season+" E"+ep.episodeNum;
                        ep.icon=it.icon;
                        ep.plot=e.optString("title","Episodio "+ep.episodeNum);
                        items.add(ep);
                    }
                    seriesCtxEpisodes.put(season,items);
                }
                renderSeriesSeasons(o,it,seasonsBox);
            }
            public void err(String m){ if(tok==seriesCtxToken) plot.setText(m); }
        });
    }
    void renderSeriesSeasons(FrameLayout o,Models.Item it,LinearLayout seasonsBox){
        seasonsBox.removeAllViews();
        if(seriesCtxSeasons.isEmpty()){
            seasonsBox.addView(tv("Sin episodios.",14,MUT,false)); return;
        }
        String initial=seriesCtxSeasons.contains(seriesCtxSeason)
            ?seriesCtxSeason:seriesCtxSeasons.get(0);
        HorizontalScrollView hsv=new HorizontalScrollView(this); hsv.setFocusable(false);
        LinearLayout chips=new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(chips); seasonsBox.addView(hsv);
        LinearLayout epBox=new LinearLayout(this); epBox.setOrientation(LinearLayout.VERTICAL);
        epBox.setTag("seriesEpisodes");
        seasonsBox.addView(epBox);
        java.util.function.Consumer<String> showSeason=season->{
            seriesCtxSeason=season;
            epBox.removeAllViews();
            List<Models.Item> list=seriesCtxEpisodes.get(season);
            if(list==null)return;
            for(Models.Item ep:list){
                String title=ep.plot==null||ep.plot.isEmpty()
                    ?"Episodio "+ep.episodeNum:ep.plot;
                Button b=btn("▶  "+title,false);
                b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                b.setContentDescription("item:episode:"+ep.id);
                b.setOnClickListener(v->{
                    seriesCtxSeason=ep.season; seriesCtxEpisodeId=ep.id;
                    View sv=o.findViewWithTag("detailScroll");
                    if(sv instanceof ScrollView)
                        seriesCtxScrollY=((ScrollView)sv).getScrollY();
                    openFullscreen(ep,client.seriesUrl(ep.id,ep.ext));
                });
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
                lp.topMargin=dp(8);
                epBox.addView(b,lp);
            }
        };
        for(String season:seriesCtxSeasons)
            addChip(chips,"Temporada "+season,season,initial,showSeason);
        showSeason.accept(initial);
        // Restaurar scroll y foco del episodio anterior (tras BACK).
        if(!seriesCtxEpisodeId.isEmpty()){
            final String epId=seriesCtxEpisodeId; final int scrollY=seriesCtxScrollY;
            o.post(()->{
                View sv=o.findViewWithTag("detailScroll");
                if(sv instanceof ScrollView && scrollY>0)
                    ((ScrollView)sv).scrollTo(0,scrollY);
                restoreFocusByKey(o,"item:episode:"+epId);
            });
        }
    }

    // ---------- REPRODUCTOR PANTALLA COMPLETA ----------
    void openFullscreen(Models.Item it,String url){
      try{
        if(it==null){ toast("Título no válido"); return; }
        FrameLayout o=overlay(); o.setBackgroundColor(Color.BLACK);
        fullscreenOpen=true;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        attachPlayer(o);
        playerView.setTag("overlayPreferredFocus");
        // Mismo canal/película que ya suena: solo agrandar, sin setMediaItem/prepare
        // (eso era la recarga al poner horizontal). Solo se carga si es otro título.
        boolean same=nowPlaying!=null && nowPlaying.key().equals(it.key())
            && url!=null && url.equals(nowUrl)
            && player.getPlaybackState()!=Player.STATE_IDLE;
        if(same){ try{ player.play(); }catch(Throwable ignored){} }
        else playUrl(it,url,true);
        LinearLayout top=new LinearLayout(this); top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(dp(12),dp(10),dp(12),dp(10));
        Button back=btn("←",false);
        back.setOnClickListener(v->{ saveProgress(); returnFromOverlay(); });
        LinearLayout titleCol=new LinearLayout(this); titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView title=tv("  "+it.name,17,TXT,true); title.setMaxLines(1); title.setEllipsize(TextUtils.TruncateAt.END);
        title.setTag("fsTitle"); titleCol.addView(title);
        TextView epgLabel=tv("",12,MUT,false); epgLabel.setMaxLines(2); epgLabel.setTag("fsEpg");
        epgLabel.setPadding(dp(8),0,0,0); titleCol.addView(epgLabel);
        if("live".equals(it.type)) loadEpg(it,epgLabel);
        Button tracks=btn("⚙️ Calidad/Audio",false); tracks.setOnClickListener(v->showTrackDialog());
        top.addView(back); top.addView(titleCol,new LinearLayout.LayoutParams(0,-2,1));
        top.addView(tracks);
        // Sin VLC en canales en vivo (pedido de Bryan); solo películas/series.
        if(!"live".equals(it.type)){
            Button vlc=btn("VLC",false);
            vlc.setOnClickListener(v->{ if(nowPlaying!=null)openVlc(nowUrl,nowPlaying.name); });
            top.addView(vlc);
        }
        top.setTag("fsTop");
        o.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        // Zapping en vivo con botones laterales
        if("live".equals(it.type)){
            Button prev=btn("▲",false), next=btn("▼",false);
            prev.setTag("fsZapPrev"); next.setTag("fsZapNext");
            prev.setOnClickListener(v->zap(-1,o)); next.setOnClickListener(v->zap(1,o));
            FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.CENTER_VERTICAL);
            pp.setMargins(0,0,dp(10),dp(70)); o.addView(prev,pp);
            FrameLayout.LayoutParams np=new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.CENTER_VERTICAL);
            np.setMargins(0,dp(70),dp(10),0); o.addView(next,np);
        }
        if("live".equals(it.type)) buildLivePanel(o);
        // Series C: boton siguiente episodio (oculto hasta STATE_ENDED)
        nextEpisodeBtn=btn("Siguiente episodio ▶",true);
        nextEpisodeBtn.setTag("nextEpisode");
        nextEpisodeBtn.setVisibility(View.GONE);
        nextEpisodeBtn.setOnClickListener(v->playNextEpisode());
        FrameLayout.LayoutParams nbp=new FrameLayout.LayoutParams(-2,-2,
            Gravity.END|Gravity.BOTTOM);
        nbp.setMargins(0,0,dp(28),dp(96));
        o.addView(nextEpisodeBtn,nbp);
        if(seriesCtxMatches(it)){
            seriesCtxSeason=seasonOfEpisode(it); seriesCtxEpisodeId=it.id;
        }
        // Etapa B: la barra superior y el zapping se ocultan/muestran
        // junto con los controles del reproductor (3,5 s / OK).
        // Con el panel de canales abierto, el chrome queda oculto.
        playerView.setControlsListener(visible->{
            boolean show=visible && !livePanelOpen();
            top.setVisibility(show?View.VISIBLE:View.GONE);
            View pv=o.findViewWithTag("fsZapPrev"), nv=o.findViewWithTag("fsZapNext");
            if(pv!=null) pv.setVisibility(show?View.VISIBLE:View.GONE);
            if(nv!=null) nv.setVisibility(show?View.VISIBLE:View.GONE);
            if(!visible && (top.hasFocus()||(pv!=null&&pv.hasFocus())||(nv!=null&&nv.hasFocus()))){
                if(!playerView.requestFocus()) playerView.requestFocusFromTouch();
            }
        });
        playerView.showControls();
        hideSystemUi();
      }catch(Throwable t){ logError("fullscreen",t); showPlayError("No se pudo abrir la pantalla completa."); }
    }
    void zap(int dir,FrameLayout o){
        if(nowPlaying==null||live.isEmpty())return;
        // Zapping dentro de la categoría/filtro que Bryan está viendo, no de todo el catálogo.
        List<Models.Item> pool=filterLive();
        int idx=-1;
        for(int i=0;i<pool.size();i++) if(pool.get(i).id.equals(nowPlaying.id)){ idx=i; break; }
        if(idx<0){ pool=live; for(int i=0;i<pool.size();i++) if(pool.get(i).id.equals(nowPlaying.id)){ idx=i; break; } }
        if(idx<0||pool.isEmpty())return;
        Models.Item ch=pool.get((idx+dir+pool.size())%pool.size());
        String fk=focusKey(getCurrentFocus());
        playUrl(ch,urlFor(ch),true);
        updateFsHeader(o,ch);
        toast(ch.name);
        if(livePanelOpen()){ refreshLivePanel(); restoreFocusAfterRebuild(fk); }
    }
    void updateFsHeader(FrameLayout o,Models.Item ch){
        if(o==null||ch==null) return;
        View title=o.findViewWithTag("fsTitle");
        if(title instanceof TextView) ((TextView)title).setText("  "+ch.name);
        View epgLabel=o.findViewWithTag("fsEpg");
        if(epgLabel instanceof TextView){ ((TextView)epgLabel).setText("Cargando guía…"); loadEpg(ch,(TextView)epgLabel); }
    }
    // ---------- Overlay de canales sobre la reproduccion ----------
    boolean livePanelOpen(){
        View o=rootFrame==null?null:rootFrame.findViewWithTag("overlay");
        return livePanel!=null && livePanel.getVisibility()==View.VISIBLE
            && o!=null && isDescendant(o,livePanel);
    }
    String panelSection(){ return liveFavOnly?"__fav":liveGroup; }
    void buildLivePanel(FrameLayout o){
        int wd=widthDp();
        int panelW=wd<900?520:(wd>=1200?680:600);
        int menuW=wd<900?170:210;
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setTag("liveChannelPanel");
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xF20A0E1A,0xD9111827});
        panel.setBackground(bg);
        panel.setVisibility(View.GONE);
        // Menu izquierdo: secciones y paises
        LinearLayout menuCol=new LinearLayout(this);
        menuCol.setOrientation(LinearLayout.VERTICAL);
        menuCol.setBackgroundColor(0xB30A0E1A);
        menuCol.setPadding(dp(14),dp(18),dp(10),dp(14));
        menuCol.addView(tv("Vicro TV",18,TXT,true));
        TextView sub=tv("Canales en vivo",12,MUT,false);
        sub.setPadding(0,dp(2),0,dp(14)); menuCol.addView(sub);
        ScrollView menuScroll=new ScrollView(this);
        menuScroll.setFocusable(false); menuScroll.setVerticalScrollBarEnabled(false);
        livePanelMenu=new LinearLayout(this);
        livePanelMenu.setOrientation(LinearLayout.VERTICAL);
        livePanelMenu.setTag("livePanelMenu");
        menuScroll.addView(livePanelMenu);
        menuCol.addView(menuScroll,new LinearLayout.LayoutParams(-1,0,1));
        addPanelMenuItem("🔍 Buscar","__search");
        addPanelMenuItem("☰ Lista de canales","all");
        addPanelMenuItem("⭐ Favoritos","__fav");
        for(String[] g:groupsPresent(liveCats)) addPanelMenuItem(g[1],g[0]);
        panel.addView(menuCol,new LinearLayout.LayoutParams(dp(menuW),-1));
        // Lista central de canales del filtro elegido
        LinearLayout listCol=new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        listCol.setPadding(dp(10),dp(18),dp(14),dp(12));
        livePanelSearch=input("Buscar canal…",false);
        livePanelSearch.setTag("livePanelSearch"); livePanelSearch.setText(liveQuery);
        livePanelSearch.setTextSize(15);
        livePanelSearch.setPadding(dp(16),dp(10),dp(16),dp(10));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(46));
        sp.setMargins(dp(4),0,dp(4),dp(10)); listCol.addView(livePanelSearch,sp);
        livePanelSearch.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                liveQuery=s.toString(); refreshLivePanel();
            }
            public void afterTextChanged(Editable s){}
        });
        livePanelTitle=tv("Canales",17,TXT,true);
        livePanelTitle.setTag("livePanelTitle"); livePanelTitle.setMaxLines(1);
        livePanelTitle.setEllipsize(TextUtils.TruncateAt.END);
        livePanelTitle.setPadding(dp(8),0,0,dp(8));
        listCol.addView(livePanelTitle);
        livePanelEmpty=tv("Sin canales en este filtro.",14,MUT,false);
        livePanelEmpty.setTag("livePanelEmpty");
        livePanelEmpty.setPadding(dp(8),dp(14),0,0);
        livePanelEmpty.setVisibility(View.GONE);
        listCol.addView(livePanelEmpty);
        livePanelList=makeChannelList("livePanelList");
        livePanelShown.clear(); livePanelShown.addAll(filterLive());
        livePanelAdapter=new ChannelAdapter(livePanelShown);
        livePanelList.setAdapter(livePanelAdapter);
        listCol.addView(livePanelList,new LinearLayout.LayoutParams(-1,0,1));
        panel.addView(listCol,new LinearLayout.LayoutParams(0,-1,1));
        livePanel=panel;
        o.addView(panel,new FrameLayout.LayoutParams(dp(panelW),-1,Gravity.START));
        paintPanelMenu(); refreshLivePanel();
    }
    void addPanelMenuItem(String label,String id){
        Button b=btn(label,false);
        b.setTextSize(14); b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        b.setPadding(dp(12),0,dp(8),0);
        b.setTag("panelMenu:"+id); b.setContentDescription(label);
        b.setOnClickListener(v->selectPanelSection(id));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(48));
        p.bottomMargin=dp(4);
        livePanelMenu.addView(b,p);
    }
    void paintPanelMenu(){
        if(livePanelMenu==null) return;
        String sel=panelSection();
        for(int i=0;i<livePanelMenu.getChildCount();i++){
            View c=livePanelMenu.getChildAt(i);
            if(!(c instanceof Button)) continue;
            Object tag=c.getTag();
            String id=tag instanceof String?((String)tag).substring("panelMenu:".length()):"";
            boolean isSel=id.equals(sel);
            ((Button)c).setText((isSel?"▸ ":"")+c.getContentDescription());
            c.setBackground(focusBg(isSel?0xFF1B3A6B:Color.TRANSPARENT,10));
        }
    }
    void selectPanelSection(String id){
        if("__search".equals(id)){
            if(livePanelSearch!=null && !livePanelSearch.requestFocusFromTouch())
                livePanelSearch.requestFocus();
            return;
        }
        if("__fav".equals(id)){ liveFavOnly=true; }
        else{
            liveFavOnly=false; liveGroup=id; liveCat="all";
            liveShowCats=!"all".equals(id);
        }
        liveQuery="";
        if(livePanelSearch!=null && livePanelSearch.getText().length()>0)
            livePanelSearch.setText("");
        paintPanelMenu(); refreshLivePanel();
    }
    void refreshLivePanel(){
        if(livePanelAdapter==null) return;
        livePanelShown.clear(); livePanelShown.addAll(filterLive());
        livePanelAdapter.notifyDataSetChanged();
        if(livePanelEmpty!=null)
            livePanelEmpty.setVisibility(livePanelShown.isEmpty()?View.VISIBLE:View.GONE);
        if(livePanelList!=null)
            livePanelList.setVisibility(livePanelShown.isEmpty()?View.GONE:View.VISIBLE);
        if(livePanelTitle!=null){
            String name="Canales";
            if(liveFavOnly) name="⭐ Favoritos";
            else if(!"all".equals(liveGroup))
                for(String[] g:GROUPS) if(g[0].equals(liveGroup)) name=g[1];
            livePanelTitle.setText(name+"  ·  "+livePanelShown.size());
        }
    }
    void openLivePanel(FrameLayout o){
        if(livePanel==null) buildLivePanel(o);
        paintPanelMenu(); refreshLivePanel();
        livePanel.setVisibility(View.VISIBLE);
        onChannelPicked=()->{
            updateFsHeader(o,nowPlaying);
            closeLivePanel();
        };
        if(playerView!=null) playerView.setControls(false);
        View top=o.findViewWithTag("fsTop");
        if(top!=null) top.setVisibility(View.GONE);
        View pv=o.findViewWithTag("fsZapPrev"), nv=o.findViewWithTag("fsZapNext");
        if(pv!=null) pv.setVisibility(View.GONE);
        if(nv!=null) nv.setVisibility(View.GONE);
        focusPanelRow();
    }
    void closeLivePanel(){
        onChannelPicked=null; panelOpenedByOk=false;
        if(livePanel!=null) livePanel.setVisibility(View.GONE);
        if(playerView!=null){
            playerView.setControls(false);
            if(!playerView.requestFocus()) playerView.requestFocusFromTouch();
        }
    }
    void focusPanelMenu(){
        if(livePanelMenu==null) return;
        View target=livePanelMenu.findViewWithTag("panelMenu:"+panelSection());
        if(target==null && livePanelMenu.getChildCount()>0)
            target=livePanelMenu.getChildAt(0);
        if(target!=null && !target.requestFocusFromTouch()) target.requestFocus();
    }
    void movePanelMenu(int dir){
        if(livePanelMenu==null) return;
        View f=getCurrentFocus();
        int idx=-1;
        for(int i=0;i<livePanelMenu.getChildCount();i++)
            if(livePanelMenu.getChildAt(i)==f) idx=i;
        int next=Math.max(0,Math.min(livePanelMenu.getChildCount()-1,idx+dir));
        View target=livePanelMenu.getChildAt(next);
        if(target!=null && !target.requestFocusFromTouch()) target.requestFocus();
    }
    void focusPanelRow(){
        if(livePanelList==null) return;
        livePanelList.post(()->{
            if(!livePanelOpen()) return;
            if(livePanelShown.isEmpty()){ focusPanelMenu(); return; }
            int idx=0;
            if(nowPlaying!=null)
                for(int i=0;i<livePanelShown.size();i++)
                    if(livePanelShown.get(i).id!=null
                            && livePanelShown.get(i).id.equals(nowPlaying.id)){ idx=i; break; }
            final int target=idx;
            if(target<livePanelList.getFirstVisiblePosition()
                    || target>livePanelList.getLastVisiblePosition())
                livePanelList.setSelectionFromTop(target,dp(160));
            livePanelList.post(()->{
                if(!livePanelOpen()) return;
                int child=target-livePanelList.getFirstVisiblePosition();
                View row=(child>=0&&child<livePanelList.getChildCount())
                    ?livePanelList.getChildAt(child):null;
                if(row==null && livePanelList.getChildCount()>0)
                    row=livePanelList.getChildAt(0);
                if(row!=null){
                    row.setFocusableInTouchMode(true);
                    if(!row.requestFocusFromTouch()) row.requestFocus();
                } else focusPanelMenu();
            });
        });
    }
    void hideSystemUi(){
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }
    void showTrackDialog(){
        try{
            Tracks tracks=player.getCurrentTracks();
            List<String> labels=new ArrayList<>();
            List<Tracks.Group> groups=new ArrayList<>();
            for(Tracks.Group g:tracks.getGroups()){
                int type=g.getType();
                String kind=type==C.TRACK_TYPE_VIDEO?"Video":type==C.TRACK_TYPE_AUDIO?"Audio":type==C.TRACK_TYPE_TEXT?"Subtítulos":"Otro";
                for(int i=0;i<g.length;i++){
                    Format f=g.getTrackFormat(i);
                    String codec=type==C.TRACK_TYPE_AUDIO
                        ? AudioDiag.codecName(f.sampleMimeType,f.codecs)+" "
                        : type==C.TRACK_TYPE_VIDEO
                        ? PlayDiag.videoCodecName(f.sampleMimeType,f.codecs)+" " : "";
                    String desc=kind+": "+codec+(f.width>0?f.width+"×"+f.height+" ":"")
                        +(f.language!=null?f.language+" ":"")+(f.label!=null?f.label:"")
                        +(g.isTrackSupported(i)?"":"  (no compatible)")
                        +(g.isTrackSelected(i)?"  ✓":"");
                    labels.add(desc.trim()); groups.add(g);
                }
            }
            if(labels.isEmpty()){ toast("Este stream no trae pistas para elegir"); return; }
            new AlertDialog.Builder(this).setTitle("Calidad / Audio / Subtítulos")
                .setItems(labels.toArray(new String[0]),(d,which)->{
                    // selección por grupo: aplicar override del grupo elegido
                    int acc=0;
                    for(Tracks.Group g:tracks.getGroups()){
                        if(which<acc+g.length){
                            int idx=which-acc;
                            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                                .setOverrideForType(new TrackSelectionOverride(g.getMediaTrackGroup(),idx)).build());
                            toast("Pista aplicada");
                            return;
                        }
                        acc+=g.length;
                    }
                }).show();
        }catch(Exception e){ toast("No se pudieron leer las pistas"); }
    }
    void openVlc(String url,String title){
        // Pausar el interno antes: si no, VLC pide 2ª conexión y el panel la rechaza.
        saveProgress();
        try{ if(player!=null)player.pause(); }catch(Throwable ignored){}
        String mime=mimeFor(url); if(mime==null)mime="video/*";
        try{
            Intent i=new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Uri.parse(url),mime);
            i.setPackage("org.videolan.vlc");
            i.putExtra("title",title);
            startActivity(i);
        }catch(Exception e){
            try{
                Intent i=new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(Uri.parse(url),mime);
                startActivity(Intent.createChooser(i,"Abrir con…"));
            }catch(Exception e2){ toast("Instala VLC para usar el respaldo"); }
        }
    }

    // ---------- BUSCADOR GLOBAL ----------
    void showSearch(){
        FrameLayout o=overlay();
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        o.addView(col);
        LinearLayout top=new LinearLayout(this); top.setOrientation(LinearLayout.HORIZONTAL);
        top.setPadding(dp(12),dp(12),dp(12),dp(8));
        Button back=btn("←",false); back.setTag("focusSkipInitial"); back.setOnClickListener(v->closeOverlay());
        EditText q=input("Buscar canales, películas, series…",false); q.setTag("overlayPreferredFocus");
        top.addView(back); top.addView(q,new LinearLayout.LayoutParams(0,-2,1));
        col.addView(top);
        RecyclerView rv=new RecyclerView(this); setupPosterGrid(rv);
        col.addView(rv,new LinearLayout.LayoutParams(-1,0,1));
        q.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                String query=norm(s.toString());
                List<Models.Item> out=new ArrayList<>();
                if(query.length()>=2){
                    for(List<Models.Item> list:Arrays.asList(live,movies,series)){
                        int found=0;
                        for(Models.Item it:list){
                            if(it.normName.contains(query)){ out.add(it); if(++found>=100)break; }
                        }
                    }
                }
                String fk=focusKey(getCurrentFocus());
                rv.setAdapter(new PosterAdapter(out,false));
                if(fk!=null && fk.startsWith("item:")) restoreFocusAfterRebuild(fk);
            }
            public void afterTextChanged(Editable s){}
        });
        q.requestFocus();
    }


    // ---------- ACTUALIZADOR ----------
    boolean canInstall(){
        return android.os.Build.VERSION.SDK_INT<26 || getPackageManager().canRequestPackageInstalls();
    }
    void checkUpdate(boolean manual){
        Updater.check(this,new Updater.Cb(){
            public void ok(Updater.Info info){
                if(info.newerThanCurrent()){
                    pendingUpdate=info;
                    String msg="Vicro TV "+info.versionName+" ya está disponible."
                        +(info.notes.isEmpty()?"":"\n\n"+info.notes)
                        +"\n\nSe instala encima, sin perder tus datos.";
                    new AlertDialog.Builder(MainActivity.this)
                        .setTitle("⬆️ Hay una actualización")
                        .setMessage(msg)
                        .setPositiveButton("Actualizar",(d,w)->downloadUpdate(info))
                        .setNegativeButton("Después",null).show();
                } else if(manual) toast("Ya tienes la última versión ("+Updater.currentVersionName(MainActivity.this)+") ✅");
            }
            public void err(String m){ if(manual)toast(m); }
        });
    }
    void downloadUpdate(Updater.Info info){
        ProgressDialog pd=new ProgressDialog(this);
        pd.setTitle("Descargando Vicro TV "+info.versionName);
        pd.setMessage("No cierres la app…");
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100); pd.setCancelable(false); pd.show();
        java.io.File dest=new java.io.File(new java.io.File(getCacheDir(),"updates"),"vicro-iptv.apk");
        Updater.downloadAsync(info,dest,
            pct->Ui.post(()->pd.setProgress(pct)),
            new Updater.Cb(){
                public void ok(Updater.Info i){ pd.dismiss(); pendingUpdate=i; installDownloaded(); }
                public void err(String m){ pd.dismiss(); toast(m); }
            });
    }
    void installDownloaded(){
        if(!canInstall()){
            pendingInstall=true;
            new AlertDialog.Builder(this)
                .setTitle("Permiso para instalar")
                .setMessage("Android pide permitir que Vicro TV instale actualizaciones.\n\nToca Permitir, activa «Permitir desde esta fuente» y vuelve: la instalación sigue sola.")
                .setPositiveButton("Permitir",(d,w)->{
                    try{
                        Intent i=new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:"+getPackageName()));
                        startActivity(i);
                    }catch(Exception e){ toast("Abre Ajustes > Apps > Vicro TV > Instalar apps desconocidas"); }
                })
                .setNegativeButton("Cancelar",(d,w)->pendingInstall=false).show();
            return;
        }
        try{
            Uri uri=Uri.parse("content://"+getPackageName()+".apkprovider/vicro-iptv.apk");
            Intent i=new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri,"application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        }catch(Exception e){ toast("No se pudo abrir el instalador. Inténtalo desde Perfil > Buscar actualización."); }
    }

    // ---------- PERFIL ----------
    void showProfile(){
        content.removeAllViews();
        ScrollView sv=new ScrollView(this); sv.setFocusable(false);
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18),dp(8),dp(18),dp(30)); sv.addView(col); content.addView(sv);
        col.addView(header("Perfil"));
        LinearLayout card=new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(PANEL,18)); card.setPadding(dp(18),dp(16),dp(18),dp(16));
        card.addView(tv("👤 "+client.user,20,TXT,true));
        card.addView(tv("Servidor: "+client.server,13,MUT,false));
        if(account!=null){
            if(!account.status.isEmpty())card.addView(tv("Estado: "+account.status,14,TXT,false));
            if(!account.expDate.isEmpty())card.addView(tv("Renueva: "+account.expDate,14,TXT,false));
            if(!account.maxConn.isEmpty())card.addView(tv("Conexiones: "+account.activeConn+" / "+account.maxConn,14,TXT,false));
        }
        card.addView(tv("📺 "+live.size()+" canales · 🎬 "+movies.size()+" películas · 🍿 "+series.size()+" series",14,MUT,false));
        card.addView(tv("❤️ "+favoriteItems().size()+" favoritos",14,MUT,false));
        col.addView(card);
        Button favs=btn("❤️ Ver favoritos",false);
        favs.setOnClickListener(v->showFavorites());
        Button pin=btn(store.hasPin()?"🔒 Cambiar PIN parental":"🔒 Crear PIN parental",false);
        pin.setOnClickListener(v->pinDialog());
        Button reload=btn("🔄 Actualizar contenido",false);
        reload.setOnClickListener(v->refreshCatalog(true));
        Button upd=btn("⬆️ Buscar actualización de la app",false);
        upd.setOnClickListener(v->checkUpdate(true));
        Button logout=btn("Salir de la cuenta",true);
        logout.setOnClickListener(v->logout());
        for(Button b:new Button[]{favs,pin,reload,upd,logout}){
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.topMargin=dp(12); col.addView(b,p);
        }
        TextView ver=tv("Vicro TV "+Updater.currentVersionName(this)+" · Entretenimiento sin límites · ExoPlayer Media3 + respaldo VLC",12,MUT,false);
        ver.setGravity(Gravity.CENTER); ver.setPadding(0,dp(20),0,0); col.addView(ver);
    }
    /** Favoritos de todo tipo (vivo, peliculas y series), no solo TV. */
    void showFavorites(){
        FrameLayout o=overlay();
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        o.addView(col);
        LinearLayout top=new LinearLayout(this); top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(dp(12),dp(12),dp(12),dp(8));
        Button back=btn("←",false); back.setTag("focusSkipInitial"); back.setOnClickListener(v->{ closeOverlay(); selectTab(tab); });
        top.addView(back); top.addView(tv("  ❤️ Mis favoritos",19,TXT,true));
        col.addView(top);
        List<Models.Item> favs=favoriteItems();
        if(favs.isEmpty()){
            TextView e=tv("Todavía no tienes favoritos. Toca el 🤍 en un canal, película o serie.",15,MUT,false);
            e.setPadding(dp(18),dp(24),dp(18),dp(24)); col.addView(e);
        } else {
            RecyclerView rv=new RecyclerView(this); setupPosterGrid(rv);
            rv.setPadding(dp(8),0,dp(8),dp(8));
            rv.setAdapter(new PosterAdapter(new ArrayList<>(favs),false));
            col.addView(rv,new LinearLayout.LayoutParams(-1,0,1));
        }
    }
    void logout(){
        saveProgress();
        try{ player.stop(); }catch(Throwable ignored){}
        nowPlaying=null; nowUrl=""; lastChannel=null; account=null;
        catalogCache.clearCurrent(); ImageLoader.get(this).clearAll();
        client.clearCredentials();
        store.clearSession(); // servidor/usuario/clave recordados fuera
        live.clear(); movies.clear(); series.clear();
        liveCats.clear(); movieCats.clear(); seriesCats.clear();
        loadGeneration++; liveByCat.clear(); movieByCat.clear(); seriesByCat.clear(); loadingCats.clear(); pendingCats.clear();
        liveCat="all"; gridCatMovie="all"; gridCatSeries="all"; gridQuery=""; liveQuery=""; liveFavOnly=false;
        liveGroup="all"; movieGroup="all"; seriesGroup="all";
        pinUnlocked=false; tab="home";
        View o=rootFrame.findViewWithTag("overlay");
        if(o!=null) rootFrame.removeView(o);
        showLogin(null);
    }
    EditText pinInput(String hint){
        EditText e=input(hint,true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        return e;
    }
    /** Pide el PIN parental (protege el Perfil: cuenta, ajustes y salir). */
    void pinPrompt(Runnable onOk){
        EditText e=pinInput("PIN parental de 4 números");
        new AlertDialog.Builder(this).setTitle("🔒 PIN parental").setView(e)
            .setPositiveButton("Entrar",(d,w)->{
                if(store.checkPin(e.getText().toString().trim())){ pinUnlocked=true; onOk.run(); }
                else toast("PIN incorrecto");
            }).setNegativeButton("Cancelar",null).show();
    }
    void pinDialog(){
        if(store.hasPin() && !pinUnlocked){ pinPrompt(this::pinDialog); return; }
        EditText e=pinInput("PIN nuevo de 4 números");
        new AlertDialog.Builder(this).setTitle("PIN parental").setView(e)
            .setPositiveButton("Guardar",(d,w)->{
                String pin=e.getText().toString().trim();
                if(pin.matches("\\d{4}")){ store.setPin(pin); pinUnlocked=true; toast("PIN guardado"); showProfile(); }
                else toast("El PIN debe tener 4 números");
            }).setNegativeButton("Cancelar",null).show();
    }

    @Override public void onBackPressed(){
        if(livePanelOpen()){ closeLivePanel(); return; }
        if(rootFrame.findViewWithTag("playError")!=null){ removePlayError(); return; }
        View o=rootFrame.findViewWithTag("overlay");
        if(o!=null){ saveProgress(); returnFromOverlay(); return; }
        if(inShell && !"home".equals(tab)){ selectTab("home"); return; }
        super.onBackPressed();
    }

    // ---------- ADAPTADORES ----------
    View posterCard(Models.Item it,boolean row){
        View card=createPosterCard(row);
        bindPosterCard(card,it,row);
        return card;
    }
    View createPosterCard(boolean row){
        LinearLayout card=new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(focusBg(PANEL,14)); card.setPadding(dp(6),dp(6),dp(6),dp(8));
        card.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS); // tarjeta = unica parada D-pad
        FrameLayout imgBox=new FrameLayout(this);
        ImageView img=new ImageView(this); img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setClickable(false); img.setFocusable(false);
        img.setBackground(round(PANEL2,10));
        imgBox.addView(img,new FrameLayout.LayoutParams(-1,-1));
        Button fav=new Button(this); fav.setTextSize(13); fav.setBackground(focusBg(0xAA070B16,20));
        fav.setPadding(dp(4),0,dp(4),0);
        fav.setFocusable(false); fav.setFocusableInTouchMode(false); fav.setClickable(true); // corazon tactil, nunca D-pad
        fav.setContentDescription("Favorito");
        FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(dp(38),dp(38),Gravity.TOP|Gravity.END);
        fp.setMargins(0,dp(4),dp(4),0); imgBox.addView(fav,fp);
        card.addView(imgBox,new LinearLayout.LayoutParams(-1,dp(row?140:150)));
        TextView name=tv("",13,TXT,true); name.setClickable(false); name.setFocusable(false); name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END); name.setPadding(dp(4),dp(6),dp(4),0);
        card.addView(name);
        TextView meta=tv("",11,MUT,false); meta.setClickable(false); meta.setFocusable(false);
        meta.setPadding(dp(4),0,dp(4),0); card.addView(meta);
        card.setTag(new Object[]{img,fav,name,meta});
        return card;
    }
    void bindPosterCard(View card,Models.Item it){ bindPosterCard(card,it,false,-1); }
    void bindPosterCard(View card,Models.Item it,boolean row){ bindPosterCard(card,it,row,-1); }
    void bindPosterCard(View card,Models.Item it,boolean row,int position){
        Object[] h=(Object[])card.getTag();
        ImageView img=(ImageView)h[0]; Button fav=(Button)h[1];
        TextView name=(TextView)h[2], meta=(TextView)h[3];
        boolean tv=isTv();
        fav.setText(store.isFav(it)?"❤️":"🤍");
        fav.setOnClickListener(v->{ boolean n=store.toggleFav(it); fav.setText(n?"❤️":"🤍");
            toast(n?"❤️ Añadido a favoritos":"Quitado de favoritos"); });
        name.setText(it.name);
        String kind="live".equals(it.type)?"📺 En vivo":"movie".equals(it.type)?"🎬 Película"
            :"episode".equals(it.type)?"🍿 Episodio":"🍿 Serie";
        meta.setText(kind+(it.rating==null||it.rating.isEmpty()?"":"  ⭐"+it.rating));
        ImageLoader.get(this).load(it.icon,img,dp(192),dp(240));
        // Una sola ruta: la tarjeta abre con toque y con OK. Siempre
        // focusable (sin depender de isTv): boxes con ROM de telefono y
        // mando navegan igual; focusableInTouchMode=false protege el
        // primer toque en movil. Corazon: tactil; favorito con mando =
        // pulsacion larga de OK o tecla MENU sobre la tarjeta.
        ((ViewGroup)card).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        fav.setFocusable(false);
        fav.setFocusableInTouchMode(false);
        card.setClickable(true);
        card.setFocusable(true);
        card.setFocusableInTouchMode(false);
        card.setContentDescription("item:"+it.key());
        focusItems.put(card,it);
        card.setOnLongClickListener(v->{ toggleFavFromFocus(v,it); return true; });
        card.setOnClickListener(v->{
            if(BuildConfig.DEBUG) Log.d("VicroPoster","cardClick pos="+position+" id="+it.id+" name="+it.name+" type="+it.type);
            openItem(it);
        });
    }
    class PosterAdapter extends RecyclerView.Adapter<PosterAdapter.Holder> {
        final List<Models.Item> items; final boolean row;
        PosterAdapter(List<Models.Item> items,boolean row){ this.items=new ArrayList<>(items); this.row=row; }
        class Holder extends RecyclerView.ViewHolder { Holder(View v){ super(v); } }
        public Holder onCreateViewHolder(ViewGroup parent,int viewType){
            View card=createPosterCard(row);
            card.setLayoutParams(new RecyclerView.LayoutParams(-1,dp(215)));
            return new Holder(card);
        }
        public void onBindViewHolder(Holder h,int p){ bindPosterCard(h.itemView,items.get(p),row,p); }
        public int getItemCount(){ return items.size(); }
    }
    class ChannelAdapter extends BaseAdapter {
        final List<Models.Item> items;
        ChannelAdapter(List<Models.Item> items){ this.items=items; }
        public int getCount(){ return items.size(); }
        public Object getItem(int p){ return items.get(p); }
        public long getItemId(int p){ return p; }
        public View getView(int p,View convert,ViewGroup parent){
            Models.Item it=items.get(p);
            LinearLayout rowL; Object[] h;
            if(convert!=null && convert.getTag() instanceof Object[]){
                rowL=(LinearLayout)convert; h=(Object[])rowL.getTag(); // recicla la fila
            } else {
                rowL=new LinearLayout(MainActivity.this); rowL.setOrientation(LinearLayout.HORIZONTAL);
                rowL.setGravity(Gravity.CENTER_VERTICAL);
                rowL.setPadding(dp(16),0,dp(12),0);
                rowL.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS); // fila = unica parada D-pad
                TextView num=tv("",14,MUT,true); num.setClickable(false); num.setFocusable(false); num.setGravity(Gravity.CENTER);
                rowL.addView(num,new LinearLayout.LayoutParams(dp(40),-2));
                ImageView img=new ImageView(MainActivity.this);
                img.setClickable(false); img.setFocusable(false);
                img.setScaleType(ImageView.ScaleType.FIT_CENTER); img.setBackground(round(0xFF1A2438,8));
                LinearLayout.LayoutParams ilp=new LinearLayout.LayoutParams(dp(64),dp(44)); ilp.leftMargin=dp(6);
                rowL.addView(img,ilp);
                LinearLayout texts=new LinearLayout(MainActivity.this); texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(14),0,dp(8),0);
                TextView name=tv("",16,TXT,true); name.setClickable(false); name.setFocusable(false);
                name.setMaxLines(1); name.setEllipsize(TextUtils.TruncateAt.END);
                texts.addView(name);
                TextView sub=tv("",12,MUT,false); sub.setClickable(false); sub.setFocusable(false);
                sub.setMaxLines(1); sub.setEllipsize(TextUtils.TruncateAt.END);
                texts.addView(sub);
                rowL.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
                Button fav=new Button(MainActivity.this);
                fav.setBackground(focusBg(Color.TRANSPARENT,12));
                fav.setFocusable(false); fav.setFocusableInTouchMode(false); fav.setClickable(true); // corazon tactil
                fav.setContentDescription("Favorito");
                rowL.addView(fav,new LinearLayout.LayoutParams(dp(40),dp(40)));
                h=new Object[]{num,img,name,fav,sub};
                rowL.setTag(h);
            }
            boolean playing=nowPlaying!=null&&"live".equals(nowPlaying.type)&&nowPlaying.id!=null&&nowPlaying.id.equals(it.id);
            rowL.setBackground(focusBg(playing?0xFF14213D:Color.TRANSPARENT,0));
            ((TextView)h[0]).setText(String.valueOf(it.num>0?it.num:p+1));
            String catName="TV en vivo";
            for(Models.Category c:liveCats) if(c.id!=null&&c.id.equals(it.categoryId)){ catName=c.name; break; }
            ((TextView)h[4]).setText(playing?"▶ Reproduciendo":catName);
            TextView name=(TextView)h[2];
            name.setText(it.name);
            name.setTextColor(playing?0xFF7FB2FF:TXT);
            Button fav=(Button)h[3];
            boolean isFav=store.isFav(it);
            fav.setText(isFav?"❤️":"🤍");
            fav.setVisibility(isFav?View.VISIBLE:View.INVISIBLE);
            rowL.setOnFocusChangeListener((v,has)->fav.setVisibility(isFav||has?View.VISIBLE:View.INVISIBLE));
            fav.setOnClickListener(v->{ boolean n=store.toggleFav(it); fav.setText(n?"❤️":"🤍");
                toast(n?"❤️ Añadido a favoritos":"Quitado de favoritos"); });
            ImageLoader.get(MainActivity.this).load(it.icon,(ImageView)h[1],dp(112),dp(84));
            // Un solo camino de reproducción: toque en la fila. El corazón
            // sigue siendo un control independiente y no inicia el canal.
            rowL.setClickable(true);
            rowL.setFocusable(true);
            // true: la entrada D-pad y el movimiento fila a fila de
            // ListView deben poder enfocar aunque conste modo tactil;
            // tocar la fila ya reproduce, enfocarla no cambia nada.
            rowL.setFocusableInTouchMode(true);
            rowL.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            rowL.setContentDescription("item:"+it.key());
            focusItems.put(rowL,it);
            rowL.setOnLongClickListener(v->{ toggleFavFromFocus(v,it); return true; });
            rowL.setOnClickListener(v->{
                View empty=rootFrame.findViewWithTag("liveEmpty");
                if(empty!=null) empty.setVisibility(View.GONE);
                playUrl(it,urlFor(it),true);
                nowPlaying=it;
                if(parent instanceof ListView && ((ListView)parent).getAdapter()!=null)
                    ((BaseAdapter)((ListView)parent).getAdapter()).notifyDataSetChanged();
                // notifyDataSetChanged puede reciclar la fila enfocada y
                // perder el foco: restaurar el mismo canal si se perdio.
                restoreFocusAfterRebuild("item:"+it.key());
                if(onChannelPicked!=null) onChannelPicked.run();
            });
            rowL.setLayoutParams(new AbsListView.LayoutParams(-1,dp(64)));
            return rowL;
        }
    }
}

