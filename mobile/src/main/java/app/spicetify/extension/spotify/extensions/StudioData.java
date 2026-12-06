package app.spicetify.extension.spotify.extensions;

import android.os.Handler;
import android.os.Looper;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/** Read-only, foreground requests through the installed Spotify bridge; never obtains or exports tokens. */
public final class StudioData implements AutoCloseable {
    private static final String BASE = "https://spclient.wg.spotify.com/";
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    public interface Listener { void track(String id); }
    public interface Result { void done(String json); void failed(String reason); }
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicBoolean closed = new AtomicBoolean();
    private final PlayerBridge.StateListener listener;
    private volatile String track;
    private volatile boolean busy;
    private long nextRequest;

    public StudioData(Listener callback) {
        listener = state -> {
            String id = state == null || state.advertisement || state.episode ? null : trackId(state.trackUri);
            track = id;
            main.post(() -> { if (!closed.get()) callback.track(id); });
        };
        PlayerBridge.post(() -> {
            if (closed.get()) return;
            PlayerBridge.addStateListener(listener);
            Esperanto.PlayerState state = PlayerBridge.lastState();
            if (state != null) listener.onState(state);
        });
    }

    public static String trackId(String uri) {
        if (uri == null) return null;
        String id = uri.startsWith("spotify:track:") ? uri.substring(14) : uri;
        return id.matches("[A-Za-z0-9]{22}") ? id : null;
    }
    public String track() { return track; }

    /** Only explicit UI actions call this. No scraping, polling, retries or alternate service. */
    public void request(String id, boolean lyrics, Result result) {
        if (closed.get() || id == null || !id.equals(track) || !id.equals(trackId(id))) {
            result.failed("Current Spotify track is not confirmed by the player bridge."); return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if (busy || now < nextRequest) {
            result.failed("Another request is pending. Try again later."); return;
        }
        busy = true;
        nextRequest = now + 2000;
        String url = lyrics ? BASE + "color-lyrics/v2/track/" + id + "?format=json&vocalRemoval=false&market=from_token"
                : BASE + "audio-attributes/v1/audio-analysis/" + id + "?format=json";
        AtomicBoolean answered = new AtomicBoolean();
        Runnable timeout = () -> {
            if (!answered.compareAndSet(false, true)) return;
            busy = false;
            if (!closed.get()) result.failed("Spotify did not return data in time.");
        };
        main.postDelayed(timeout, 15000);
        PlayerBridge.post(() -> {
            if (closed.get()) return;
            if (!id.equals(track)) { main.post(timeout); return; }
            PlayerBridge.get(url, new PlayerBridge.Result() {
                @Override public void done(byte[] body) {
                    if (!answered.compareAndSet(false, true)) return;
                    main.removeCallbacks(timeout);
                    String json = body != null && body.length > 0 && body.length <= MAX_BYTES
                            ? new String(body, StandardCharsets.UTF_8) : null;
                    main.post(() -> {
                        busy = false;
                        if (closed.get() || !id.equals(track)) return;
                        if (json == null) result.failed("Spotify returned no usable data.");
                        else result.done(json);
                    });
                }
                @Override public void failed(String reason) {
                    if (!answered.compareAndSet(false, true)) return;
                    main.removeCallbacks(timeout);
                    main.post(() -> {
                        busy = false;
                        if (closed.get() || !id.equals(track)) return;
                        // Never retry on refusal or rate limits; do not expose raw transport errors.
                        if (reason != null && reason.contains("429")) nextRequest = android.os.SystemClock.elapsedRealtime() + 60000;
                        result.failed("Spotify did not make this data available. Check the installed Spicetify extensions patch.");
                    });
                }
            });
        });
    }

    @Override public void close() {
        if (!closed.compareAndSet(false, true)) return;
        main.removeCallbacksAndMessages(null);
        PlayerBridge.post(() -> PlayerBridge.removeStateListener(listener));
    }
}
