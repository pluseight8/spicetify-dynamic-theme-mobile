package app.spicetify.extension.spotify.settings;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.media.MediaBrowserService;
import android.view.Gravity;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import app.spicetify.extension.spotify.extensions.StudioData;
import app.spicetify.extension.spotify.studio.StudioAnalysis;
import app.spicetify.extension.spotify.studio.StudioGlowView;
import app.spicetify.extension.spotify.studio.StudioLyrics;
import app.spicetify.extension.spotify.studio.StudioLyricsView;
import app.spicetify.extension.spotify.studio.StudioVisualizerView;
import app.spicetify.extension.spotify.theme.StudioArtwork;
import app.spicetify.extension.spotify.theme.ThemeRuntime;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** A separate native Now Playing companion screen; never replaces Spotify's own player. */
final class StudioScreen implements Application.ActivityLifecycleCallbacks {
    private static final String SERVICE="com.spotify.mediabrowserservice.mediabrowserservice.SpotifyMediaBrowserService";
    private final Activity host;
    private final Dialog dialog;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService work=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"DefaultDynamicStudio");t.setDaemon(true);return t;});
    private final int background,foreground,secondary;
    private int accent;
    private final TextView title, artist, status, clock;
    private final LinearLayout controls, tabs;
    private final FrameLayout panel;
    private final StudioGlowView glow;
    private final StudioLyricsView lyricsView;
    private final StudioVisualizerView visualizer;
    private final SeekBar seek;
    private final Button play;
    private StudioData data;
    private Future<?> artworkTask;
    private MediaBrowser browser;
    private MediaController controller;
    private MediaController.Callback callback;
    private MediaMetadata metadata;
    private PlaybackState playback;
    private StudioLyrics lyrics;
    private StudioAnalysis analysis;
    private String track, metaKey;
    private int generation, artworkGeneration, connection, mode;
    private boolean closed, resumed=true, dragging, ring=true, ambience=true, autoFollow=true;
    private boolean autoLoad;
    private String attemptedLyrics, attemptedAnalysis;
    private final Runnable tick=new Runnable(){@Override public void run(){
        if(closed||!resumed||!dialog.isShowing())return;
        refreshPosition();
        main.postDelayed(this,mode==2?33:70);
    }};

    static void open(Activity activity) {
        if(activity.isFinishing()||activity.isDestroyed())return;
        StudioScreen screen=new StudioScreen(activity);
        screen.dialog.show();
        Window window=screen.dialog.getWindow();
        if(window!=null)window.setLayout(-1,-1);
        activity.getApplication().registerActivityLifecycleCallbacks(screen);
        screen.start();
    }

    private StudioScreen(Activity activity) {
        host=activity;
        dialog=new Dialog(activity,android.R.style.Theme_Material_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        autoLoad=host.getSharedPreferences("defaultdynamic_studio",Context.MODE_PRIVATE).getBoolean("auto_load",false);
        background=ThemeRuntime.color("main",0xff0a0a0a)|0xff000000;
        boolean light=Color.luminance(background)>.4f;
        foreground=light?0xff161616:0xfff5f5f5;
        secondary=light?0xff626262:0xffb3b3b3;
        accent=readable(ThemeRuntime.color("button",0xff1ed760));
        LinearLayout root=column();
        root.setBackgroundColor(background);
        root.setPadding(dp(12),dp(10),dp(12),dp(12));
        LinearLayout header=new LinearLayout(host); header.setGravity(Gravity.CENTER_VERTICAL);
        Button back=button("Close",()->dialog.dismiss());header.addView(back,new LinearLayout.LayoutParams(-2,-2));
        TextView heading=text("Now Playing Studio",18,foreground);
        heading.setGravity(Gravity.CENTER);heading.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(header);
        title=text("Waiting for Spotify",22,foreground);
        title.setGravity(Gravity.CENTER);title.setMaxLines(2);
        artist=text("",14,secondary);artist.setGravity(Gravity.CENTER);artist.setMaxLines(2);
        root.addView(title);root.addView(artist);
        tabs=new LinearLayout(host);tabs.setGravity(Gravity.CENTER);
        root.addView(tabs);
        panel=new FrameLayout(host);
        root.addView(panel,new LinearLayout.LayoutParams(-1,0,1));
        glow=new StudioGlowView(host);
        lyricsView=new StudioLyricsView(host,this::seekTo);
        visualizer=new StudioVisualizerView(host);
        status=text("",13,secondary);status.setGravity(Gravity.CENTER);
        status.setMaxLines(4);root.addView(status);
        controls=new LinearLayout(host);controls.setGravity(Gravity.CENTER);
        root.addView(controls);
        seek=new SeekBar(host);seek.setMax(1000);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onStartTrackingTouch(SeekBar s){dragging=true;}
            @Override public void onStopTrackingTouch(SeekBar s){
                long d=duration();dragging=false;
                if(d>0)seekTo(d*s.getProgress()/1000);
            }
            @Override public void onProgressChanged(SeekBar s,int progress,boolean user){}
        });
        root.addView(seek,new LinearLayout.LayoutParams(-1,-2));
        clock=text("0:00 / 0:00",12,secondary);clock.setGravity(Gravity.CENTER);root.addView(clock);
        LinearLayout buttons=new LinearLayout(host);buttons.setGravity(Gravity.CENTER);
        buttons.addView(button("Previous",()->transport(0)));
        play=button("Play",()->transport(1));buttons.addView(play);
        buttons.addView(button("Next",()->transport(2)));root.addView(buttons);
        dialog.setContentView(root);
        dialog.setOnDismissListener(d->close());
        select(0);
    }

    private int dp(int value){return Math.round(value*host.getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private TextView text(String value,int sp,int color){TextView t=new TextView(host);t.setText(value);t.setTextSize(sp);t.setTextColor(color);return t;}
    private Button button(String text,Runnable action){
        Button b=new Button(host);b.setText(text);b.setAllCaps(false);b.setTextColor(foreground);
        b.setTextSize(13); b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(7),dp(8),dp(7),dp(8));
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(Color.luminance(background)>.4f?0xffe6e6e6:0xff262626);
        shape.setCornerRadius(dp(12));
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Color.luminance(background)>.4f?0x22000000:0x33ffffff),
                shape,null));
        b.setOnClickListener(v->action.run());return b;
    }
    private int readable(int c){
        c|=0xff000000;
        double a=Color.luminance(c),b=Color.luminance(background);
        if((Math.max(a,b)+.05)/(Math.min(a,b)+.05)>=3.5)return c;
        return foreground;
    }

    private void control(String label,Runnable action){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
        params.setMargins(dp(2),dp(2),dp(2),dp(2));
        controls.addView(button(label,action),params);
    }
    private void select(int next){
        mode=next;
        tabs.removeAllViews();
        String[] names={"Lyrics","Ambience","Visualizer"};
        for(int i=0;i<names.length;i++){
            final int m=i;Button b=button(names[i],()->select(m));b.setEnabled(i!=mode);
            tabs.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        }
        panel.removeAllViews();controls.removeAllViews();
        if(mode==0){
            panel.addView(lyricsView,new FrameLayout.LayoutParams(-1,-1));
            control("Spotify lyrics",()->request(true));
            control("Import TTML/LRC",this::importLyrics);
            control(autoFollow?"Follow: on":"Follow: off",()->{autoFollow=!autoFollow;lyricsView.follow(autoFollow);select(0);});
            status.setText(lyrics==null?"Load available Spotify lyrics or import your own TTML/LRC.":"Tap a timed line to seek.");
        }else if(mode==1){
            panel.addView(glow,new FrameLayout.LayoutParams(-1,-1));
            control(ambience?"Glow: on":"Glow: off",()->{ambience=!ambience;glow.glow(ambience);select(1);});
            status.setText("Album-art glow • native companion view");
        }else{
            panel.addView(visualizer,new FrameLayout.LayoutParams(-1,-1));
            control("Load analysis",()->request(false));
            control(ring?"Ring":"Pitch bars",()->{ring=!ring;visualizer.ring(ring);select(2);});
            status.setText(analysis==null?"Load this track's available audio analysis. No microphone is used.":"Analysis-driven loudness and 12 pitch classes; not a live FFT.");
        }
        if(mode!=1) control(autoLoad?"Auto: on":"Auto: off",this::toggleAuto);
        lyricsView.colors(foreground,secondary,accent);visualizer.accent(accent);
        refreshPosition();maybeAuto();
    }

    private void toggleAuto(){
        if(autoLoad){
            autoLoad=false;
            host.getSharedPreferences("defaultdynamic_studio",Context.MODE_PRIVATE).edit().putBoolean("auto_load",false).apply();
            select(mode);return;
        }
        new android.app.AlertDialog.Builder(host).setTitle("Load track data automatically?")
                .setMessage("Studio will request lyrics or audio analysis from Spotify only while the matching tab is open. It will not use Spicy Lyrics servers or the microphone. Local imports take priority.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Enable",(d,w)->{
                    if(closed)return;
                    autoLoad=true;attemptedLyrics=null;attemptedAnalysis=null;
                    host.getSharedPreferences("defaultdynamic_studio",Context.MODE_PRIVATE).edit().putBoolean("auto_load",true).apply();
                    select(mode);
                }).show();
    }

    private void maybeAuto(){
        if(closed||!resumed||!autoLoad||data==null||track==null)return;
        if(mode==0&&lyrics==null&&!track.equals(attemptedLyrics)&&!local().contains(track)){
            attemptedLyrics=track;request(true);
        }else if(mode==2&&analysis==null&&!track.equals(attemptedAnalysis)){
            attemptedAnalysis=track;request(false);
        }
    }

    private void start(){
        if(closed)return;
        if(data==null)data=new StudioData(id->{if(!closed)updateTrack();});
        if(browser==null)connect();
        main.removeCallbacks(tick);main.post(tick);
    }

    private void connect(){
        final int serial=++connection;
        try{
            Context context=host.getApplicationContext();
            ComponentName name=new ComponentName(context.getPackageName(),SERVICE);
            if(context.getPackageManager().resolveService(new Intent(MediaBrowserService.SERVICE_INTERFACE).setComponent(name),0)==null){
                status.setText("Spotify media session is not available.");return;
            }
            browser=new MediaBrowser(context,name,new MediaBrowser.ConnectionCallback(){
                @Override public void onConnected(){
                    if(closed||!resumed||serial!=connection||browser==null)return;
                    try{
                        controller=new MediaController(context,browser.getSessionToken());
                        callback=new MediaController.Callback(){
                            @Override public void onMetadataChanged(MediaMetadata m){if(serial==connection)metadata(m);}
                            @Override public void onPlaybackStateChanged(PlaybackState s){if(serial==connection){playback=s;refreshPosition();}}
                            @Override public void onSessionDestroyed(){if(serial==connection)retry();}
                        };
                        controller.registerCallback(callback,main);
                        playback=controller.getPlaybackState();metadata(controller.getMetadata());
                    }catch(RuntimeException e){retry();}
                }
                @Override public void onConnectionFailed(){if(serial==connection)retry();}
                @Override public void onConnectionSuspended(){if(serial==connection)retry();}
            },null);
            browser.connect();
        }catch(RuntimeException e){retry();}
    }

    private void retry(){
        disconnect();int serial=connection;
        status.setText("Spotify media session disconnected.");
        main.postDelayed(()->{if(!closed&&resumed&&serial==connection&&browser==null)connect();},5000);
    }

    private void disconnect(){
        connection++;
        try{if(controller!=null&&callback!=null)controller.unregisterCallback(callback);}catch(RuntimeException ignored){}
        controller=null;callback=null;playback=null;
        try{if(browser!=null)browser.disconnect();}catch(RuntimeException ignored){}
        browser=null;
    }

    private void metadata(MediaMetadata value){
        metadata=value;
        String t=value==null?null:value.getString(MediaMetadata.METADATA_KEY_TITLE);
        String a=value==null?null:value.getString(MediaMetadata.METADATA_KEY_ARTIST);
        String key=value==null?"":String.valueOf(value.getString(MediaMetadata.METADATA_KEY_MEDIA_ID))+"|"+t+"|"+a+"|"+value.getString(MediaMetadata.METADATA_KEY_ALBUM);
        title.setText(t==null?"No track":t);artist.setText(a==null?"":a);
        if(!Objects.equals(metaKey,key)){
            metaKey=key;resetContent();track=null;glow.artwork(null);
        }
        updateTrack();
        final int request=++artworkGeneration;
        final MediaMetadata snapshot=value;
        if(artworkTask!=null)artworkTask.cancel(true);
        artworkTask=work.submit(()->{
            StudioArtwork result=null;
            try{if(snapshot!=null)result=StudioArtwork.load(snapshot);}catch(Exception|OutOfMemoryError ignored){}
            StudioArtwork art=result;
            main.post(()->{
                if(closed||!resumed||request!=artworkGeneration)return;
                glow.artwork(art);
                if(art!=null){accent=readable(art.accent);lyricsView.colors(foreground,secondary,accent);visualizer.accent(accent);}
            });
        });
    }

    private String confirmedTrack(){
        if(metadata==null||data==null)return null;
        String media=StudioData.trackId(metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID));
        String bridge=data.track();
        // Prefer agreement when MediaSession publishes a Spotify track ID.
        return media!=null&&!media.equals(bridge)?null:bridge;
    }
    private void updateTrack(){
        String id=confirmedTrack();
        if(Objects.equals(id,track))return;
        resetContent();track=id;
        if(id!=null){loadLocal(id);maybeAuto();}
    }

    private void resetContent(){
        generation++;attemptedLyrics=null;attemptedAnalysis=null;lyrics=null;analysis=null;lyricsView.lyrics(null);visualizer.update(null,0,false);
        if(mode==0)status.setText("Load available Spotify lyrics or import your own TTML/LRC.");
        if(mode==2)status.setText("Load this track's audio analysis.");
    }

    private long duration(){
        return metadata==null?0:Math.max(0,metadata.getLong(MediaMetadata.METADATA_KEY_DURATION));
    }
    private boolean playing(){return playback!=null&&playback.getState()==PlaybackState.STATE_PLAYING;}
    private long position(){
        if(playback==null)return 0;
        long p=Math.max(0,playback.getPosition());
        if(playing()&&playback.getLastPositionUpdateTime()>0){
            p+=(long)(Math.max(0,SystemClock.elapsedRealtime()-playback.getLastPositionUpdateTime())*playback.getPlaybackSpeed());
        }
        long d=duration();return d>0?Math.min(d,Math.max(0,p)):Math.max(0,p);
    }

    private void refreshPosition(){
        long p=position(),d=duration();
        play.setText(playing()?"Pause":"Play");
        if(!dragging)seek.setProgress(d>0?(int)Math.min(1000,p*1000.0/d):0);
        seek.setEnabled(controller!=null&&d>0&&hasAction(PlaybackState.ACTION_SEEK_TO));
        clock.setText(format(p)+" / "+format(d));
        if(mode==0)lyricsView.position(p);
        if(mode==2)visualizer.update(analysis,p,playing());
    }

    private static String format(long ms){long s=ms/1000;return String.format(java.util.Locale.ROOT,"%d:%02d",s/60,s%60);}
    private boolean hasAction(long action){return playback!=null&&(playback.getActions()&action)!=0;}
    private void seekTo(long ms){
        if(controller==null||!hasAction(PlaybackState.ACTION_SEEK_TO))return;
        try{controller.getTransportControls().seekTo(Math.max(0,Math.min(ms,duration()>0?duration():ms)));}catch(RuntimeException ignored){}
    }
    private void transport(int action){
        if(controller==null)return;
        try{
            MediaController.TransportControls c=controller.getTransportControls();
            if(action==0&&hasAction(PlaybackState.ACTION_SKIP_TO_PREVIOUS))c.skipToPrevious();
            if(action==2&&hasAction(PlaybackState.ACTION_SKIP_TO_NEXT))c.skipToNext();
            if(action==1){
                if(playing()&&(hasAction(PlaybackState.ACTION_PAUSE)||hasAction(PlaybackState.ACTION_PLAY_PAUSE)))c.pause();
                else if(!playing()&&(hasAction(PlaybackState.ACTION_PLAY)||hasAction(PlaybackState.ACTION_PLAY_PAUSE)))c.play();
            }
        }catch(RuntimeException ignored){}
    }

    private void request(boolean wantLyrics){
        final String id=track;final int request=generation;
        if(data==null||id==null){status.setText("Track is not confirmed. Enable Spicetify extensions in Morphe.");return;}
        status.setText(wantLyrics?"Loading available Spotify lyrics…":"Loading track analysis…");
        data.request(id,wantLyrics,new StudioData.Result(){
            @Override public void done(String json){
                if(!current(request,id))return;
                work.execute(()->{
                    try{
                        StudioLyrics l=wantLyrics?StudioLyrics.spotify(json):null;
                        StudioAnalysis a=wantLyrics?null:StudioAnalysis.parse(json);
                        main.post(()->{
                            if(!current(request,id))return;
                            if(wantLyrics){lyrics=l;lyricsView.lyrics(l);status.setText(l.synced?"Spotify line-synced lyrics.":"Spotify unsynced lyrics.");}
                            else{analysis=a;status.setText("Track analysis • loudness and pitch classes");}
                        });
                    }catch(Exception e){main.post(()->{if(current(request,id))status.setText("Unsupported or unavailable Spotify response.");});}
                });
            }
            @Override public void failed(String reason){if(current(request,id))status.setText(reason);}
        });
    }

    private boolean current(int request,String id){return !closed&&resumed&&generation==request&&Objects.equals(id,track);}

    private android.content.SharedPreferences local(){return host.getSharedPreferences("defaultdynamic_studio_lyrics",Context.MODE_PRIVATE);}
    private void loadLocal(String id){
        String saved=local().getString(id,null);
        if(saved==null)return;
        parseLocal(saved,id,false);
    }

    private void importLyrics(){
        if(track==null){status.setText("A confirmed Spotify track is needed for local lyrics.");return;}
        final String id=track;
        EditText input=new EditText(host);input.setGravity(Gravity.TOP);input.setMinLines(6);input.setMaxLines(12);
        input.setHint("Paste TTML, LRC or plain lyrics");
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(StudioLyrics.MAX_TEXT)});
        String saved=local().getString(id,"");input.setText(saved);
        new android.app.AlertDialog.Builder(host)
                .setTitle("Local lyrics for this track")
                .setMessage("Stored only on this device. TTML absolute line/word timings and LRC line timings are supported.")
                .setView(input)
                .setNegativeButton("Cancel",null)
                .setNeutralButton("Remove",(d,w)->{
                    if(!closed&&Objects.equals(track,id)){local().edit().remove(id).apply();lyrics=null;lyricsView.lyrics(null);status.setText("Local lyrics removed.");}
                })
                .setPositiveButton("Save",(d,w)->parseLocal(input.getText().toString(),id,true)).show();
    }

    private void parseLocal(String raw,String id,boolean save){
        final int request=generation;
        work.execute(()->{
            try{
                StudioLyrics value=StudioLyrics.parse(raw);
                main.post(()->{
                    if(!current(request,id))return;
                    if(save)local().edit().putString(id,raw).apply();
                    lyrics=value;lyricsView.lyrics(value);status.setText(value.synced?"Local timed lyrics.":"Local plain lyrics.");
                });
            }catch(Exception e){main.post(()->{if(current(request,id))status.setText("Invalid or unsupported lyric format.");});}
        });
    }

    private void suspend(){
        resumed=false;generation++;artworkGeneration++;main.removeCallbacksAndMessages(null);
        if(artworkTask!=null){artworkTask.cancel(true);artworkTask=null;}
        disconnect();if(data!=null){data.close();data=null;}
    }
    private void close(){
        if(closed)return;closed=true;suspend();work.shutdownNow();
        host.getApplication().unregisterActivityLifecycleCallbacks(this);
    }

    @Override public void onActivityResumed(Activity a){if(a==host&&!closed){resumed=true;start();}}
    @Override public void onActivityPaused(Activity a){if(a==host&&!closed)suspend();}
    @Override public void onActivityDestroyed(Activity a){if(a==host&&!closed){dialog.dismiss();close();}}
    @Override public void onActivityCreated(Activity a,Bundle b){}
    @Override public void onActivityStarted(Activity a){}
    @Override public void onActivityStopped(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
}
