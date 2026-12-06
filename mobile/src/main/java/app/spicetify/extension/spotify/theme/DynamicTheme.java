package app.spicetify.extension.spotify.theme;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.service.media.MediaBrowserService;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Foreground-only playback observer and dynamic theme coordinator. All state lives on the main thread. */
final class DynamicTheme {
    private static final String TAG = "DefaultDynamic";
    private static final String SERVICE = "com.spotify.mediabrowserservice.mediabrowserservice.SpotifyMediaBrowserService";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "DynamicArtwork");
        thread.setDaemon(true);
        return thread;
    });
    private static WeakReference<Activity> foreground = new WeakReference<>(null);
    private static WeakReference<View> target = new WeakReference<>(null);
    private static Drawable originalBackground;
    private static DynamicBackdrop backdrop;
    private static DynamicViewTheme viewTheme;
    private static MediaBrowser browser;
    private static MediaController controller;
    private static MediaController.Callback callback;
    private static Future<?> pending;
    private static int generation, connection;
    private static String kind, lastKey;
    private static boolean lastEmbedded;
    private static DynamicArtwork art = DynamicArtwork.empty();

    private DynamicTheme() {}

    static void resume(Activity activity) {
        foreground = new WeakReference<>(activity);
        rebind();
    }

    static void pause(Activity activity) {
        if (foreground.get() != activity) return;
        foreground.clear();
        stop();
        detach();
    }

    static void selectionChanged() {
        rebind();
    }

    private static void rebind() {
        Activity activity = foreground.get();
        if (activity == null) return;
        try {
            String next = ThemeState.load(activity).kind;
            if (!DynamicPalette.enabled(next)) {
                stop();
                detach();
                kind = null;
                art = DynamicArtwork.empty();
                return;
            }
            boolean changed = !next.equals(kind);
            if (changed) {
                stop();
                detach();
                kind = next;
            }
            attach(activity);
            if (changed) {
                ThemeRuntime.refreshDynamic(activity, kind, art.accent);
                if (viewTheme != null) viewTheme.refresh();
            }
            if (browser == null) connect(activity.getApplicationContext());
        } catch (RuntimeException error) {
            Log.w(TAG, "Dynamic theme unavailable", error);
            stop();
            detach();
        }
    }

    private static void attach(Activity activity) {
        int id = activity.getResources().getIdentifier("main_content", "id", activity.getPackageName());
        View view = id == 0 ? null : activity.findViewById(id);
        if (target.get() == view && backdrop != null) return;
        detach();
        if (view == null) return;
        originalBackground = view.getBackground();
        backdrop = new DynamicBackdrop(activity, kind);
        target = new WeakReference<>(view);
        view.setBackground(backdrop);
        backdrop.update(art);
        backdrop.start();
        viewTheme = new DynamicViewTheme(activity, view, DynamicPalette.light(kind));
        viewTheme.start();
    }

    private static void detach() {
        if (viewTheme != null) { viewTheme.stop(); viewTheme = null; }
        View view = target.get();
        if (backdrop != null) backdrop.stop();
        if (view != null && view.getBackground() == backdrop) view.setBackground(originalBackground);
        target.clear();
        originalBackground = null;
        backdrop = null;
    }

    private static void connect(Context context) {
        final int serial = ++connection;
        try {
            ComponentName service = new ComponentName(context.getPackageName(), SERVICE);
            if (context.getPackageManager().resolveService(
                    new Intent(MediaBrowserService.SERVICE_INTERFACE).setComponent(service), 0) == null) {
                Log.w(TAG, "Spotify media browser service is unavailable");
                return;
            }
            browser = new MediaBrowser(context, service,
                    new MediaBrowser.ConnectionCallback() {
                        @Override public void onConnected() {
                            if (serial != connection || browser == null) return;
                            try {
                                controller = new MediaController(context, browser.getSessionToken());
                                callback = new MediaController.Callback() {
                                    @Override public void onMetadataChanged(MediaMetadata metadata) {
                                        if (serial == connection) publish(metadata);
                                    }
                                    @Override public void onSessionDestroyed() { retry(serial); }
                                };
                                controller.registerCallback(callback, MAIN);
                                publish(controller.getMetadata());
                            } catch (RuntimeException error) { retry(serial); }
                        }
                        @Override public void onConnectionFailed() { retry(serial); }
                        @Override public void onConnectionSuspended() { retry(serial); }
                    }, null);
            browser.connect();
        } catch (RuntimeException error) {
            Log.w(TAG, "Media session unavailable", error);
            retry(serial);
        }
    }

    private static void retry(int serial) {
        if (serial != connection) return;
        stop();
        final int attempt = connection;
        MAIN.postDelayed(() -> {
            Activity activity = foreground.get();
            if (attempt == connection && activity != null && DynamicPalette.enabled(kind) && browser == null) {
                connect(activity.getApplicationContext());
            }
        }, 5000);
    }

    private static void stop() {
        ++connection;
        ++generation;
        if (pending != null) pending.cancel(true);
        pending = null;
        lastKey = null;
        lastEmbedded = false;
        try {
            if (controller != null && callback != null) controller.unregisterCallback(callback);
        } catch (RuntimeException ignored) {}
        controller = null;
        callback = null;
        try {
            if (browser != null) browser.disconnect();
        } catch (RuntimeException ignored) {}
        browser = null;
    }

    private static void publish(MediaMetadata metadata) {
        Activity activity = foreground.get();
        if (activity == null || !DynamicPalette.enabled(kind)) return;
        final String key, uri;
        final Bitmap embedded;
        try {
            key = DynamicArtwork.key(metadata);
            embedded = DynamicArtwork.embedded(metadata);
            uri = DynamicArtwork.uri(metadata);
        } catch (RuntimeException | OutOfMemoryError error) {
            Log.w(TAG, "Could not read playback metadata", error);
            return;
        }
        if (key.equals(lastKey) && (embedded == null || lastEmbedded)) return;
        lastKey = key;
        lastEmbedded = embedded != null;
        final int request = ++generation;
        if (pending != null) pending.cancel(true);
        final String mode = kind;
        pending = WORK.submit(() -> {
            DynamicArtwork result;
            try {
                result = DynamicArtwork.load(embedded, uri);
            } catch (Exception | OutOfMemoryError error) {
                Log.w(TAG, "Cover could not be decoded", error);
                result = DynamicArtwork.empty();
            }
            final DynamicArtwork loaded = result;
            MAIN.post(() -> {
                Activity current = foreground.get();
                if (request != generation || current == null || !mode.equals(kind)
                        || !mode.equals(ThemeState.load(current).kind)) return;
                try {
                    art = loaded;
                    if (backdrop != null) backdrop.update(loaded);
                    ThemeRuntime.refreshDynamic(current, mode, loaded.accent);
                    if (viewTheme != null) viewTheme.refresh();
                } catch (RuntimeException | OutOfMemoryError error) {
                    Log.w(TAG, "Could not update dynamic artwork", error);
                }
            });
        });
    }
}
