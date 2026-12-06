package app.spicetify.extension.spotify.studio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import app.spicetify.extension.spotify.theme.StudioArtwork;

/** Album-art glow: two blurred artwork layers with saturation/contrast, inspired by npvAmbience. */
public final class StudioGlowView extends View {
    private final Paint image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mask = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF halo = new RectF(), cover = new RectF();
    private final Path clip = new Path();
    private final ColorMatrixColorFilter saturation, contrast;
    private StudioArtwork artwork;
    private boolean glow = true;
    private long changed;

    public StudioGlowView(Context context) {
        super(context);
        ColorMatrix s = new ColorMatrix(); s.setSaturation(2f);
        saturation = new ColorMatrixColorFilter(s);
        contrast = new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                2,0,0,0,-127.5f, 0,2,0,0,-127.5f, 0,0,2,0,-127.5f, 0,0,0,1,0
        }));
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        setContentDescription("Current album artwork");
    }

    public void artwork(StudioArtwork next) {
        artwork = next; changed = SystemClock.uptimeMillis(); invalidate();
    }

    public void glow(boolean value) { glow = value; invalidate(); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        StudioArtwork art = artwork;
        if (art == null || getWidth() <= 0 || getHeight() <= 0) return;
        float size = Math.min(getWidth(), getHeight()) * .70f;
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        cover.set(cx-size/2, cy-size/2, cx+size/2, cy+size/2);
        if (glow) {
            float radius = Math.min(getWidth(), getHeight()) * .49f;
            halo.set(cx-radius, cy-radius, cx+radius, cy+radius);
            boolean motion = android.os.Build.VERSION.SDK_INT >= 26 && android.animation.ValueAnimator.areAnimatorsEnabled();
            float t = motion ? Math.min(1f, (SystemClock.uptimeMillis()-changed)/500f) : 1f;
            int layer = canvas.saveLayer(halo, null);
            image.setColorFilter(saturation); image.setAlpha(Math.round(180*t));
            canvas.drawBitmap(art.glow, null, halo, image);
            image.setColorFilter(contrast); image.setAlpha(Math.round(105*t));
            canvas.drawBitmap(art.glow, null, halo, image);
            mask.setShader(new RadialGradient(cx, cy, Math.max(1f,radius),
                    new int[]{0xffffffff,0xcfffffff,0x00ffffff}, new float[]{0f,.65f,1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(halo, mask);
            canvas.restoreToCount(layer);
            if (t < 1f && isShown()) postInvalidateOnAnimation();
        }
        image.setAlpha(255); image.setColorFilter(null);
        int state = canvas.save();
        clip.reset();
        float round = 9 * getResources().getDisplayMetrics().density;
        clip.addRoundRect(cover, round, round, Path.Direction.CW);
        canvas.clipPath(clip);
        // Keep the original aspect ratio and crop within the square.
        float scale = Math.max(size/art.cover.getWidth(), size/art.cover.getHeight());
        float w=art.cover.getWidth()*scale, h=art.cover.getHeight()*scale;
        halo.set(cx-w/2, cy-h/2, cx+w/2, cy+h/2);
        canvas.drawBitmap(art.cover, null, halo, image);
        canvas.restoreToCount(state);
    }
}
