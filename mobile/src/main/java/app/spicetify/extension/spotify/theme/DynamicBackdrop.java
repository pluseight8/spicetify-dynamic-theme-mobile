package app.spicetify.extension.spotify.theme;

import android.animation.ValueAnimator;
import android.annotation.TargetApi;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;

/** Low-resolution cover warp with crossfades. A native approximation, not a byte-for-byte Kawarp port. */
final class DynamicBackdrop extends Drawable {
    private static final long TRANSITION = 650;
    private static final long FRAME_MS = 33; // Cap at 30 fps; never rebuild resources per frame.
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Runnable frame = this::invalidateSelf;
    private final PowerManager power;
    private final boolean light;
    private final boolean animated;
    private Layer previous, current;
    private long changedAt;
    private boolean running;
    private int opacity = 255;

    DynamicBackdrop(Context context, String kind) {
        power = context.getSystemService(PowerManager.class);
        light = DynamicPalette.light(kind);
        animated = DynamicPalette.animated(kind);
    }

    void update(DynamicArtwork artwork) {
        unscheduleSelf(frame);
        previous = current;
        current = artwork.bitmap == null ? null : new Layer(artwork, light);
        changedAt = SystemClock.uptimeMillis();
        invalidateSelf();
    }

    void start() { running = true; invalidateSelf(); }
    void stop() { running = false; unscheduleSelf(frame); previous = null; }

    @Override public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        long now = SystemClock.uptimeMillis();
        boolean motion = running && animated && ValueAnimator.areAnimatorsEnabled()
                && (power == null || !power.isPowerSaveMode());
        float fraction = motion ? Math.min(1f, (now - changedAt) / (float) TRANSITION) : 1f;
        fraction = fraction * fraction * (3 - 2 * fraction);
        if (fraction >= 1f) previous = null;
        canvas.save();
        canvas.translate(b.left, b.top);
        paint.setShader(null);
        paint.setColorFilter(null);
        paint.setColor(light ? 0xffffffff : 0xff0a0a0a);
        paint.setAlpha(opacity);
        canvas.drawRect(0, 0, b.width(), b.height(), paint);
        float time = motion ? (now % 120000L) / 1000f : 0f;
        if (previous != null) drawLayer(canvas, previous, b.width(), b.height(), time, 1 - fraction);
        if (current != null) drawLayer(canvas, current, b.width(), b.height(), time, fraction);
        paint.setShader(null);
        paint.setColorFilter(null);
        canvas.restore();
        unscheduleSelf(frame);
        if (motion && (current != null || previous != null)) scheduleSelf(frame, now + FRAME_MS);
    }

    private void drawLayer(Canvas canvas, Layer layer, int w, int h, float time, float fraction) {
        if (fraction <= 0) return;
        float scale = Math.max((float) w / layer.bitmap.getWidth(), (float) h / layer.bitmap.getHeight());
        scale *= 1.15f;
        layer.matrix.setScale(scale, scale);
        layer.matrix.postTranslate((w - layer.bitmap.getWidth() * scale) / 2f,
                (h - layer.bitmap.getHeight() * scale) / 2f);
        layer.shader.setLocalMatrix(layer.matrix);
        Shader shader = layer.shader;
        if (Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated() && !layer.failed) {
            try {
                if (layer.warp == null) layer.warp = new Warp(layer.shader);
                shader = layer.warp.shader(w, h, time);
            } catch (RuntimeException error) {
                layer.failed = true;
            }
        }
        if (shader == layer.shader && time != 0) {
            // Animated, inexpensive fallback for Android 11–12 or unsupported GPU drivers.
            layer.matrix.postTranslate((float) Math.sin(time * 0.29) * w * 0.035f,
                    (float) Math.cos(time * 0.23) * h * 0.035f);
            layer.shader.setLocalMatrix(layer.matrix);
        }
        paint.setShader(shader);
        paint.setColorFilter(layer.filter);
        paint.setAlpha(Math.round(layer.alpha * fraction * opacity));
        canvas.drawRect(0, 0, w, h, paint);
    }

    @Override public void setAlpha(int alpha) { opacity = alpha; invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { /* Artwork tint is controlled by the palette. */ }
    @Override public int getOpacity() { return opacity == 255 ? PixelFormat.OPAQUE : PixelFormat.TRANSLUCENT; }

    private static final class Layer {
        final Bitmap bitmap;
        final BitmapShader shader;
        final Matrix matrix = new Matrix();
        final ColorMatrixColorFilter filter;
        final float alpha;
        Warp warp;
        boolean failed;

        Layer(DynamicArtwork artwork, boolean light) {
            bitmap = artwork.bitmap;
            shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            int c = artwork.accent;
            double luma = ArgbColors.luminance(c);
            boolean red = DynamicPalette.redDominant(c);
            alpha = red ? 0.32f : light ? 0.30f : (float) (0.4 - 0.3 * luma);
            float brightness = red ? 0.85f : light ? 0.92f : (float) (0.9 - 0.5 * luma);
            ColorMatrix matrix = new ColorMatrix();
            matrix.setSaturation(red ? 0.85f : light ? 1.15f : 0.9f);
            matrix.postConcat(new ColorMatrix(new float[]{
                    brightness,0,0,0,0, 0,brightness,0,0,0, 0,0,brightness,0,0, 0,0,0,1,0}));
            filter = new ColorMatrixColorFilter(matrix);
        }
    }

    @TargetApi(33)
    private static final class Warp {
        private static final String AGSL =
                "uniform shader cover; uniform float2 extent; uniform float time;\n"
                + "half4 main(float2 p) {\n"
                + "  float2 uv = p / extent;\n"
                + "  float2 d = uv - 0.5;\n"
                + "  float a = 0.23 * sin(time * 0.31 + length(d) * 5.0);\n"
                + "  float2 q = float2(cos(a)*d.x-sin(a)*d.y, sin(a)*d.x+cos(a)*d.y) + 0.5;\n"
                + "  q += 0.075 * float2(sin(uv.y*6.0+time*0.37), cos(uv.x*5.0-time*0.28));\n"
                + "  return cover.eval(clamp(q, float2(0.0), float2(1.0))*extent);\n"
                + "}\n";
        final RuntimeShader runtime = new RuntimeShader(AGSL);

        Warp(BitmapShader cover) { runtime.setInputShader("cover", cover); }

        Shader shader(int width, int height, float time) {
            runtime.setFloatUniform("extent", width, height);
            runtime.setFloatUniform("time", time);
            return runtime;
        }
    }
}
