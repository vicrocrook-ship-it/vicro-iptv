package com.vicro.iptv;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.SubtitleView;
import androidx.media3.common.text.CueGroup;

/** Vista de reproductor propia sobre ExoPlayer Media3: superficie + controles. */
public class VicroPlayerView extends FrameLayout {
    private ExoPlayer player;
    private final SurfaceView surface;
    private final ProgressBar buffering;
    private final LinearLayout controls;
    private final Button playBtn;
    private final SeekBar seek;
    private final TextView time;
    private final SubtitleView subtitleView;
    private boolean seeking=false, controlsVisible=true;
    private long lastSeekEventTime=0; private int lastSeekKeyCode=0;
    int seekCountForTest=0;
    private int videoWidth=0, videoHeight=0;
    private float pixelRatio=1f;
    private final android.os.Handler h=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tick=new Runnable(){
        @Override public void run(){ update(); h.postDelayed(this,500); }
    };
    // Etapa B TV Box: auto-ocultar a los 3,5 s aunque un control tenga
    // foco (antes el menu de pausa quedaba fijo para siempre en peliculas).
    // Al ocultar, el foco vuelve a esta vista: OK/flechas reabren sin que
    // el foco caiga a una vista GONE ni escape del overlay.
    private java.util.function.Consumer<Boolean> controlsListener=null;
    void setControlsListener(java.util.function.Consumer<Boolean> l){ controlsListener=l; }
    private final Runnable hide=new Runnable(){
        @Override public void run(){
            if(player!=null&&!player.isPlaying()&&!player.getPlayWhenReady()){
                // Pausado de verdad: controles visibles; rechequear tras
                // reanudar. En buffering con playWhenReady si se ocultan.
                h.postDelayed(this,3500); return;
            }
            boolean hadFocus=controls.hasFocus();
            setControls(false);
            if(hadFocus && !requestFocus()) requestFocusFromTouch();
        }
    };
    int dp(int v){ return Math.round(v*getResources().getDisplayMetrics().density); }

    public VicroPlayerView(Context c){
        super(c);
        setBackgroundColor(Color.BLACK); setKeepScreenOn(true);
        setFocusable(true); setFocusableInTouchMode(false);
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        surface=new SurfaceView(c);
        surface.setFocusable(false); surface.setClickable(false);
        addView(surface,new LayoutParams(-1,-1,Gravity.CENTER));
        // Subtitulos reales: vista que pinta los cues de Media3 (antes la
        // pista se podia elegir pero nada la presentaba en pantalla).
        subtitleView=new SubtitleView(c);
        subtitleView.setFocusable(false); subtitleView.setClickable(false);
        addView(subtitleView,new LayoutParams(-1,-1));
        buffering=new ProgressBar(c);
        addView(buffering,new LayoutParams(dp(56),dp(56),Gravity.CENTER));
        controls=new LinearLayout(c); controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(dp(12),dp(8),dp(12),dp(10));
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.TRANSPARENT,0xCC000000});
        controls.setBackground(bg);
        playBtn=new Button(c); playBtn.setText("⏸"); playBtn.setTextSize(20);
        playBtn.setTextColor(Color.WHITE);
        GradientDrawable pf=new GradientDrawable(); pf.setCornerRadius(dp(12));
        pf.setColor(0x66000000); pf.setStroke(dp(3),0xFF9B7BFF);
        GradientDrawable pn=new GradientDrawable(); pn.setCornerRadius(dp(12));
        pn.setColor(Color.TRANSPARENT);
        android.graphics.drawable.StateListDrawable pst=new android.graphics.drawable.StateListDrawable();
        pst.addState(new int[]{android.R.attr.state_focused},pf);
        pst.addState(new int[]{},pn);
        playBtn.setBackground(pst);
        playBtn.setFocusable(true); playBtn.setFocusableInTouchMode(false);
        playBtn.setContentDescription("Reproducir o pausar");
        playBtn.setOnClickListener(v->{ if(player!=null){ if(player.isPlaying())player.pause(); else player.play(); update(); showControls(); }});
        controls.addView(playBtn,new LinearLayout.LayoutParams(dp(56),dp(52)));
        time=new TextView(c); time.setTextColor(Color.WHITE); time.setTextSize(12);
        controls.addView(time);
        seek=new SeekBar(c); seek.setMax(1000); // sin esto el seek solo llegaba al 10%
        seek.setFocusable(true); seek.setFocusableInTouchMode(false);
        seek.setContentDescription("Buscar en el video");
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean fromUser){
                if(fromUser && !s.isInTouchMode()){ /* D-pad: commit en dispatch */ }
            }
            public void onStartTrackingTouch(SeekBar s){ seeking=true; }
            public void onStopTrackingTouch(SeekBar s){
                seeking=false;
                if(player!=null&&player.getDuration()>0&&player.getDuration()!=androidx.media3.common.C.TIME_UNSET)
                    player.seekTo(player.getDuration()*s.getProgress()/1000);
            }
        });
        controls.addView(seek,new LinearLayout.LayoutParams(0,-2,1));
        addView(controls,new LayoutParams(-1,-2,Gravity.BOTTOM));
        setOnClickListener(v->{ setControls(!controlsVisible); if(controlsVisible)showControls(); });
    }
    public void setPlayer(ExoPlayer p){
        player=p;
        if(p!=null){
            p.setVideoSurfaceView(surface);
            p.addListener(new Player.Listener(){
                @Override public void onVideoSizeChanged(VideoSize vs){
                    handleVideoSize(vs.width,vs.height,vs.pixelWidthHeightRatio);
                }
                @Override public void onCues(CueGroup cueGroup){
                    subtitleView.setCues(cueGroup.cues);
                }
                @Override public void onPlaybackStateChanged(int s){ update(); }
                @Override public void onIsPlayingChanged(boolean playing){ update(); }
            });
        }
        h.removeCallbacks(tick); h.post(tick);
        showControls();
    }
    /** Relacion de aspecto real (incl. anamorfico): la superficie se
     *  encuadra centrada sin estirar 4:3/vertical; el resto es negro. */
    void handleVideoSize(int w,int h,float ratio){
        videoWidth=w; videoHeight=h; pixelRatio=ratio>0?ratio:1f;
        requestLayout();
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        super.onLayout(changed,l,t,r,b);
        int W=r-l,H=b-t;
        if(W<=0||H<=0||videoWidth<=0||videoHeight<=0) return;
        float aspect=(videoWidth*pixelRatio)/videoHeight;
        int w=W,h=Math.round(W/aspect);
        if(h>H){ h=H; w=Math.round(H*aspect); }
        int left=(W-w)/2, top=(H-h)/2;
        surface.layout(left,top,left+w,top+h);
        subtitleView.layout(left,top,left+w,top+h);
    }
    boolean isVod(){
        return player!=null && !player.isCurrentMediaItemLive()
            && player.getDuration()>0
            && player.getDuration()!=androidx.media3.common.C.TIME_UNSET;
    }
    /** Fase 2.1: mantener la tecla no debe saltar en exceso. La pulsacion
     *  inicial (repeatCount 0) busca al instante; las repeticiones se
     *  limitan a una cada 400 ms por tecla. */
    boolean seekThrottled(KeyEvent event,long deltaMs){
        long t=event.getEventTime();
        if(event.getRepeatCount()>0 && event.getKeyCode()==lastSeekKeyCode
                && t-lastSeekEventTime<400) return false;
        lastSeekEventTime=t; lastSeekKeyCode=event.getKeyCode();
        seekCountForTest++;
        seekBy(deltaMs);
        return true;
    }
    void seekBy(long deltaMs){
        if(!isVod()) return;
        long target=Math.max(0,Math.min(player.getDuration()-1000,
            player.getCurrentPosition()+deltaMs));
        player.seekTo(target);
        update(); showControls();
    }
    /** Controles D-pad del reproductor. OK muestra controles; flechas
     *  buscan en VOD; FF/REW saltan 30s. Media3/FFmpeg intactos. */
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(event.getAction()==KeyEvent.ACTION_DOWN){
            if(!controlsVisible){
                int kc=event.getKeyCode();
                if(kc==KeyEvent.KEYCODE_DPAD_LEFT||kc==KeyEvent.KEYCODE_MEDIA_REWIND){
                    seekThrottled(event,kc==KeyEvent.KEYCODE_MEDIA_REWIND?-30000:-10000);
                    showControls(); focusControl(seek.getVisibility()==VISIBLE?seek:playBtn);
                    return true;
                }
                if(kc==KeyEvent.KEYCODE_DPAD_RIGHT||kc==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD){
                    seekThrottled(event,kc==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD?30000:10000);
                    showControls(); focusControl(seek.getVisibility()==VISIBLE?seek:playBtn);
                    return true;
                }
                if(kc==KeyEvent.KEYCODE_DPAD_CENTER||kc==KeyEvent.KEYCODE_ENTER
                        ||kc==KeyEvent.KEYCODE_NUMPAD_ENTER||kc==KeyEvent.KEYCODE_DPAD_UP
                        ||kc==KeyEvent.KEYCODE_DPAD_DOWN){
                    showControls(); focusControl(playBtn); return true;
                }
            }
            switch(event.getKeyCode()){
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if(!controlsVisible){
                        showControls(); focusControl(playBtn); return true;
                    }
                    break; // visible: OK activa el control enfocado
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    // Con SeekBar enfocada, LEFT/RIGHT ajustan la posicion;
                    // el retorno a Play es con UP (ver abajo), sin sacrificar
                    // ni la navegacion entre controles ni el salto de tiempo.
                    if(seek.isFocused() || isVod()){ seekThrottled(event,-10000); return true; }
                    showControls(); break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if(playBtn.isFocused() && seek.getVisibility()==VISIBLE){
                        showControls(); focusControl(seek); return true;
                    }
                    if(seek.isFocused() || isVod()){ seekThrottled(event,10000); return true; }
                    showControls(); break;
                case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                    seekThrottled(event,30000); return true;
                case KeyEvent.KEYCODE_MEDIA_REWIND:
                    seekThrottled(event,-30000); return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    showControls();
                    if(seek.isFocused()){ focusControl(playBtn); return true; }
                    break;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    showControls();
                    if(playBtn.isFocused() && seek.getVisibility()==VISIBLE){
                        focusControl(seek); return true;
                    }
                    break;
            }
        }
        return super.dispatchKeyEvent(event);
    }
    boolean controlsAreVisible(){ return controlsVisible; }
    void setControls(boolean v){
        boolean changed=controlsVisible!=v;
        controlsVisible=v; controls.setVisibility(v?VISIBLE:GONE);
        if(changed&&controlsListener!=null) controlsListener.accept(v);
    }
    void showControls(){
        setControls(true);
        h.removeCallbacks(hide); h.postDelayed(hide,3500);
    }
    void showControlsAndFocus(){
        showControls(); focusControl(playBtn);
    }
    void focusControl(View v){ if(!v.requestFocus()) v.requestFocusFromTouch(); }
    static String fmt(long ms){
        if(ms<0)ms=0; long s=ms/1000;
        return String.format("%d:%02d:%02d",s/3600,(s%3600)/60,s%60);
    }
    void update(){
      try{
        if(player==null){ buffering.setVisibility(GONE); return; }
        buffering.setVisibility(player.getPlaybackState()==Player.STATE_BUFFERING?VISIBLE:GONE);
        playBtn.setText(player.isPlaying()?"⏸":"▶");
        long dur=player.getDuration(), pos=player.getCurrentPosition();
        boolean live=player.isCurrentMediaItemLive();
        seek.setVisibility(live||dur<=0?GONE:VISIBLE);
        if(!seeking&&dur>0) seek.setProgress((int)(pos*1000/dur));
        time.setText(live?"🔴 EN VIVO":fmt(pos)+" / "+fmt(dur));
      }catch(Throwable ignored){}
    }
    @Override protected void onDetachedFromWindow(){
        h.removeCallbacks(tick); h.removeCallbacks(hide);
        super.onDetachedFromWindow();
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        if(player!=null){ player.setVideoSurfaceView(surface); h.removeCallbacks(tick); h.post(tick); }
    }
}
