package app.spicetify.extension.spotify.studio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Data-driven pitch and loudness visualizations. No microphone or random fake spectrum. */
public final class StudioVisualizerView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] values = new float[12], display = new float[12];
    private final RectF rect = new RectF();
    private float amplitude, pulse;
    private int accent = 0xff1ed760;
    private boolean ring = true, available;

    public StudioVisualizerView(Context context) {
        super(context);
        setContentDescription("Track analysis visualizer");
    }
    public void accent(int color) { accent = color; invalidate(); }
    public void ring(boolean value) { ring = value; invalidate(); }
    public void update(StudioAnalysis analysis, long position, boolean playing) {
        available = analysis != null;
        amplitude = available && playing ? analysis.sample(position, values) : 0f;
        if (!available || !playing) java.util.Arrays.fill(values, 0f);
        for (int i=0;i<12;i++) display[i] += (values[i]-display[i])*(values[i]>display[i] ? .65f : .22f);
        pulse += (amplitude-pulse)*(amplitude>pulse ? .60f : .20f);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (!available) return;
        float w=getWidth(), h=getHeight(), cx=w/2, cy=h/2, side=Math.min(w,h);
        if(side<=0)return;
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(accent);
        if (ring) {
            float radius = Math.min(w,h)*(.22f+.055f*pulse);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2f,side*.008f));
            paint.setAlpha(90);
            c.drawCircle(cx,cy,radius+side*.035f*pulse,paint);
            paint.setAlpha(255);
            c.drawCircle(cx,cy,radius,paint);
            for (int i=0;i<12;i++) {
                double a=(i/12.0)*Math.PI*2-Math.PI/2;
                float r0=radius+side*.035f, r1=r0+Math.min(w,h)*.15f*(float)Math.sqrt(display[i]);
                paint.setAlpha(180+Math.round(75*display[i]));
                c.drawLine(cx+(float)Math.cos(a)*r0,cy+(float)Math.sin(a)*r0,
                        cx+(float)Math.cos(a)*r1,cy+(float)Math.sin(a)*r1,paint);
            }
            paint.setStyle(Paint.Style.FILL);
            for (int i=0;i<24;i++) {
                double a=(i/24.0)*Math.PI*2;
                float r=radius+side*.09f+side*.12f*display[i%12];
                paint.setAlpha(Math.round(200*pulse));
                c.drawCircle(cx+(float)Math.cos(a)*r,cy+(float)Math.sin(a)*r,
                        1.5f+side*.004f*display[i%12],paint);
            }
        } else {
            paint.setStyle(Paint.Style.FILL);
            float margin=w*.07f, step=(w-margin*2)/12, bottom=h*.85f;
            for (int i=0;i<12;i++) {
                float bar=Math.max(2,h*.67f*(float)Math.sqrt(display[i]));
                rect.set(margin+i*step+step*.12f,bottom-bar,margin+(i+1)*step-step*.12f,bottom);
                paint.setAlpha(220);
                c.drawRoundRect(rect,step*.15f,step*.15f,paint);
            }
        }
        paint.setAlpha(255); paint.setStyle(Paint.Style.FILL);
    }
}
