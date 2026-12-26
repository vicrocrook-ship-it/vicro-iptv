package com.vicro.iptv;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;

/** Vista de reproductor propia sobre ExoPlayer Media3: superficie + controles. */
public class VicroPlayerView extends FrameLayout {
    private ExoPlayer player;
    private final SurfaceView surface;
    private final ProgressBar buffering;
    private final LinearLayout controls;
    private final Button playBtn;
    private final SeekBar seek;
    private final TextView time;
    private boolean seeking=false, controlsVisible=true;
    private final android.os.Handler h=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tick=new Runnable(){
        @Override public void run(){ update(); h.postDelayed(this,500); }
    };
    private final Runnable hide=new Runnable(){
        @Override public void run(){ if(player!=null&&player.isPlaying()) setControls(false); }
    };
    int dp(int v){ return Math.round(v*getResources().getDisplayMetrics().density); }

    public VicroPlayerView(Context c){
        super(c);
        setBackgroundColor(Color.BLACK); setKeepScreenOn(true);
        surface=new SurfaceView(c);
        addView(surface,new LayoutParams(-1,-1,Gravity.CENTER));
        buffering=new ProgressBar(c);
        addView(buffering,new LayoutParams(dp(56),dp(56),Gravity.CENTER));
        controls=new LinearLayout(c); controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(dp(12),dp(8),dp(12),dp(10));
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.TRANSPARENT,0xCC000000});
        controls.setBackground(bg);
        playBtn=new Button(c); playBtn.setText("⏸"); playBtn.setTextSize(20);
        playBtn.setTextColor(Color.WHITE); playBtn.setBackgroundColor(Color.TRANSPARENT);
        playBtn.setOnClickListener(v->{ if(player!=null){ if(player.isPlaying())player.pause(); else player.play(); update(); showControls(); }});
        controls.addView(playBtn,new LinearLayout.LayoutParams(dp(56),dp(52)));
        time=new TextView(c); time.setTextColor(Color.WHITE); time.setTextSize(12);
        controls.addView(time);
        seek=new SeekBar(c); seek.setMax(1000); // sin esto el seek solo llegaba al 10%
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean fromUser){}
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
                @Override public void onVideoSizeChanged(VideoSize vs){ requestLayout(); }
                @Override public void onPlaybackStateChanged(int s){ update(); }
                @Override public void onIsPlayingChanged(boolean playing){ update(); }
            });
        }
        h.removeCallbacks(tick); h.post(tick);
        showControls();
    }
    void setControls(boolean v){ controlsVisible=v; controls.setVisibility(v?VISIBLE:GONE); }
    void showControls(){
        setControls(true);
        h.removeCallbacks(hide); h.postDelayed(hide,3500);
    }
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
