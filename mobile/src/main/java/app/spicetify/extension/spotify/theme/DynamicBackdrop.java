package app.spicetify.extension.spotify.theme;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Kawarp-backed backdrop. API 33+ uses AGSL, older/software canvases use a bounded CPU renderer. */
final class DynamicBackdrop extends Drawable {
    private static final long TRANSITION = 2000, GPU_FRAME_MS = 33, CPU_FRAME_MS = 100;
    private static final int CPU_SIZE = 80;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService CPU = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DefaultDynamicKawarp"); t.setDaemon(true); return t;
    });
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Runnable frame = this::invalidateSelf;
    private final PowerManager power;
    private final boolean light, animated;
    private Layer previous, current;
    private long changedAt, startedAt;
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
        current = artwork.texture(light) == null ? null : new Layer(artwork);
        changedAt = SystemClock.uptimeMillis();
        invalidateSelf();
    }

    void start() { running = true; startedAt = SystemClock.uptimeMillis(); invalidateSelf(); }
    void stop() { running = false; unscheduleSelf(frame); previous = null; }

    @Override public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        long now = SystemClock.uptimeMillis();
        boolean motion = running && animated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && ValueAnimator.areAnimatorsEnabled()
                && (power == null || !power.isPowerSaveMode());
        double progress = Math.max(0, Math.min(1, (now - changedAt) / (double) TRANSITION));
        float fraction = motion ? (float) (0.5 - 0.5 * Math.cos(Math.PI * progress)) : 1f;
        float time = motion ? (now - startedAt) / 1000f : 0f;
        boolean gpu = Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated();
        if (fraction >= 1f) previous = null;
        canvas.save();
        canvas.translate(b.left, b.top);
        paint.setShader(null);
        paint.setColor(light ? 0xffffffff : 0xff0a0a0a);
        paint.setAlpha(opacity);
        canvas.drawRect(0, 0, b.width(), b.height(), paint);
        if (previous != null) drawLayer(canvas, previous, b.width(), b.height(), time, 1f, gpu, motion);
        if (current != null) drawLayer(canvas, current, b.width(), b.height(), time, fraction, gpu, motion);
        else if (previous != null) {
            paint.setShader(null);
            paint.setColor(light ? 0xffffffff : 0xff0a0a0a);
            paint.setAlpha(Math.round(opacity * fraction));
            canvas.drawRect(0, 0, b.width(), b.height(), paint);
        }
        paint.setShader(null);
        canvas.restore();
        unscheduleSelf(frame);
        boolean fallback = !gpu || (current != null && current.failed) || (previous != null && previous.failed);
        if (motion && (current != null || previous != null)) {
            scheduleSelf(frame, now + (fallback ? CPU_FRAME_MS : GPU_FRAME_MS));
        }
    }

    private void drawLayer(Canvas canvas, Layer layer, int w, int h, float time, float fraction, boolean gpu, boolean motion) {
        if (fraction <= 0) return;
        paint.setAlpha(Math.round(opacity * fraction));
        if (gpu && !layer.failed) {
            try {
                if (layer.warp == null) layer.warp = new KawarpShader(layer.shader, layer.artwork.accent, light);
                Shader shader = layer.warp.update(w, h, time);
                paint.setShader(shader);
                canvas.drawRect(0, 0, w, h, paint);
                return;
            } catch (RuntimeException error) {
                layer.failed = true;
            }
        }
        paint.setShader(null);
        requestCpu(layer, time, motion);
        if (layer.cpuFrame != null) {
            canvas.drawBitmap(layer.cpuFrame, null, new Rect(0, 0, w, h), paint);
        }
    }

    private void requestCpu(Layer layer, float time, boolean motion) {
        if (!running || layer.pending || (!motion && layer.cpuFrame != null && layer.lastTime == 0f)) return;
        if (motion && layer.cpuFrame != null && Math.abs(time - layer.lastTime) < .09f) return;
        layer.pending = true;
        CPU.execute(() -> {
            Bitmap result = null;
            try {
                int[] pixels = KawarpMath.frame(layer.artwork.data(light), CPU_SIZE, CPU_SIZE, time, layer.artwork.accent, light);
                result = Bitmap.createBitmap(pixels, CPU_SIZE, CPU_SIZE, Bitmap.Config.ARGB_8888);
            } catch (RuntimeException | OutOfMemoryError ignored) {}
            Bitmap next = result;
            MAIN.post(() -> {
                layer.pending = false;
                if (layer != current && layer != previous || !running) return;
                if (next != null) {
                    layer.cpuFrame = next;
                    layer.lastTime = time;
                    invalidateSelf();
                }
            });
        });
    }

    @Override public void setAlpha(int alpha) { opacity = alpha; invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { /* Artwork tint is controlled by the palette. */ }
    @Override public int getOpacity() { return opacity == 255 ? PixelFormat.OPAQUE : PixelFormat.TRANSLUCENT; }

    private final class Layer {
        final DynamicArtwork artwork;
        final BitmapShader shader;
        KawarpShader warp;
        boolean failed, pending;
        Bitmap cpuFrame;
        float lastTime = -1f;

        Layer(DynamicArtwork artwork) {
            this.artwork = artwork;
            shader = new BitmapShader(artwork.texture(light), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            if (Build.VERSION.SDK_INT >= 33) shader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
        }
    }
}
