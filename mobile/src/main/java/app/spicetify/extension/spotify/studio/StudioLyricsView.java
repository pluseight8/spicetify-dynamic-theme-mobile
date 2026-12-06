package app.spicetify.extension.spotify.studio;

import android.content.Context;
import android.graphics.Color;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;

/** Virtualized lyrics list, real word/syllable timings when supplied, tap-to-seek. */
public final class StudioLyricsView extends ListView {
    public interface Seek { void to(long millis); }
    private final Lines adapter = new Lines();
    private StudioLyrics lyrics;
    private int active=-1, foreground=Color.WHITE, muted=0xffa7a7a7, accent=0xff1ed760;
    private long position;
    private boolean follow = true;

    public StudioLyricsView(Context context, Seek seek) {
        super(context);
        setDivider(null); setCacheColorHint(Color.TRANSPARENT); setAdapter(adapter);
        setOnItemClickListener((parent,view,index,id)-> {
            if (lyrics != null && lyrics.synced) seek.to(lyrics.lines.get(index).begin);
        });
    }

    public void colors(int fg,int secondary,int highlight) {
        foreground=fg; muted=secondary; accent=highlight; refreshVisible();
    }

    public void lyrics(StudioLyrics value) {
        lyrics=value; active=-1; position=0; adapter.notifyDataSetChanged(); setSelection(0);
    }

    public void follow(boolean value) { follow=value; }

    public void position(long millis) {
        if(position==millis && active>=0)return;
        position=millis;
        int next=lyrics == null ? -1 : lyrics.active(millis);
        if(next!=active) {
            active=next;
            if(follow && active>=0) {
                int offset=Math.round(getHeight()*.25f);
                if (android.os.Build.VERSION.SDK_INT>=26 && android.animation.ValueAnimator.areAnimatorsEnabled())
                    smoothScrollToPositionFromTop(active,offset,280);
                else setSelectionFromTop(active,offset);
            }
        }
        refreshVisible();
    }

    private void refreshVisible() {
        int first=getFirstVisiblePosition();
        for(int i=0;i<getChildCount();i++) {
            View v=getChildAt(i);
            if(v instanceof TextView && lyrics!=null && first+i<lyrics.lines.size()) bind((TextView)v,first+i);
        }
    }

    private void bind(TextView view,int index) {
        StudioLyrics.Line line=lyrics.lines.get(index);
        boolean selected=index==active;
        int color=selected || !lyrics.synced ? foreground : muted;
        view.setTextColor(color);
        view.setAlpha(selected || !lyrics.synced ? 1f : .77f);
        if(selected && !line.words.isEmpty()) {
            SpannableString span=new SpannableString(line.text);
            for(StudioLyrics.Word word:line.words) {
                if(position<=word.begin) continue;
                float f=(float)Math.min(1.0,(position-word.begin)/(double)Math.max(1,word.end-word.begin));
                int end=word.from+(int)Math.floor((word.to-word.from)*f);
                end=Math.min(end,line.text.length());
                // Never split a surrogate pair in a progressive highlight.
                if(end>word.from && end<line.text.length() && Character.isHighSurrogate(line.text.charAt(end-1))) end--;
                if(end>word.from) span.setSpan(new ForegroundColorSpan(accent),word.from,end,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            // Avoid a layout pass when the highlighted character boundary has not changed.
            int signature=0;
            for(ForegroundColorSpan mark:span.getSpans(0,span.length(),ForegroundColorSpan.class))
                signature=31*signature+span.getSpanEnd(mark);
            String key=index+":"+signature+":"+accent+":"+System.identityHashCode(lyrics);
            if(!key.equals(view.getTag())) { view.setText(span); view.setTag(key); }
        } else {
            String key=index+":"+selected+":"+System.identityHashCode(lyrics);
            if(!key.equals(view.getTag())) {
                view.setText(line.text); view.setTag(key);
            }
            if(selected) view.setTextColor(accent);
        }
    }

    private final class Lines extends BaseAdapter {
        @Override public int getCount(){ return lyrics==null?0:lyrics.lines.size(); }
        @Override public Object getItem(int position){return lyrics.lines.get(position);}
        @Override public long getItemId(int position){return position;}
        @Override public View getView(int index,View old,ViewGroup parent){
            TextView view;
            if(old instanceof TextView) view=(TextView)old;
            else{
                view=new TextView(getContext());
                view.setTextSize(25); view.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
                int pad=Math.round(18*getResources().getDisplayMetrics().density);
                view.setPadding(pad,pad/2,pad,pad/2);
                view.setLineSpacing(3,1.08f);
                view.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1,-2));
            }
            bind(view,index);return view;
        }
    }
}
