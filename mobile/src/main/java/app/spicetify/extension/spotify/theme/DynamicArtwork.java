package app.spicetify.extension.spotify.theme;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Local cover decoding, with a bounded anonymous HTTPS fallback to Spotify's artwork CDN. */
final class DynamicArtwork {
    private static final int SIZE = 256;
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    final float[] dark, light;
    final Bitmap darkTexture, lightTexture;
    final int accent;

    private DynamicArtwork(float[] dark, float[] light, int accent) {
        this.dark = dark;
        this.light = light;
        this.accent = accent;
        this.darkTexture = bitmap(dark);
        this.lightTexture = bitmap(light);
    }

    private static Bitmap bitmap(float[] data) {
        return data == null ? null : Bitmap.createBitmap(KawarpMath.texture(data),
                KawarpMath.SIZE, KawarpMath.SIZE, Bitmap.Config.ARGB_8888);
    }

    Bitmap texture(boolean lightMode) { return lightMode ? lightTexture : darkTexture; }
    float[] data(boolean lightMode) { return lightMode ? light : dark; }

    static DynamicArtwork empty() { return new DynamicArtwork(null, null, DynamicPalette.FALLBACK); }

    static String uri(MediaMetadata metadata) {
        if (metadata == null) return null;
        for (String key : new String[]{MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
                MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_ALBUM_ART_URI}) {
            String value = metadata.getString(key);
            if (value != null && !value.isEmpty()) return value;
        }
        return null;
    }

    static Bitmap embedded(MediaMetadata metadata) {
        if (metadata == null) return null;
        for (String key : new String[]{MediaMetadata.METADATA_KEY_DISPLAY_ICON,
                MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_ALBUM_ART}) {
            Bitmap image = metadata.getBitmap(key);
            if (image != null && !image.isRecycled()) return image;
        }
        return null;
    }

    static String key(MediaMetadata metadata) {
        if (metadata == null) return "";
        return String.valueOf(metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)) + "|"
                + metadata.getString(MediaMetadata.METADATA_KEY_TITLE) + "|"
                + metadata.getString(MediaMetadata.METADATA_KEY_ARTIST) + "|"
                + metadata.getString(MediaMetadata.METADATA_KEY_ALBUM) + "|" + uri(metadata);
    }

    static DynamicArtwork load(Bitmap embedded, String uri) throws IOException {
        Bitmap source = embedded;
        boolean owned = false;
        if (source == null) {
            source = download(uri);
            owned = source != null;
        }
        if (source == null || source.isRecycled()) return empty();
        Bitmap small = null, software = null;
        try {
            float ratio = Math.min(1f, (float) SIZE / Math.max(source.getWidth(), source.getHeight()));
            small = Bitmap.createScaledBitmap(source, Math.max(1, Math.round(source.getWidth() * ratio)),
                    Math.max(1, Math.round(source.getHeight() * ratio)), true);
            software = small.copy(Bitmap.Config.ARGB_8888, false);
            if (software == null) return empty();
            int[] pixels = new int[software.getWidth() * software.getHeight()];
            software.getPixels(pixels, 0, software.getWidth(), 0, 0, software.getWidth(), software.getHeight());
            int accent = DynamicPalette.extract(pixels);
            float[] dark = KawarpMath.prepare(pixels, software.getWidth(), software.getHeight(), accent, false);
            float[] light = KawarpMath.prepare(pixels, software.getWidth(), software.getHeight(), accent, true);
            return new DynamicArtwork(dark, light, accent);
        } finally {
            if (software != null && software != small && software != source) software.recycle();
            if (small != null && small != source) small.recycle();
            if (owned) source.recycle();
        }
    }

    static String allowedUrl(String value) {
        if (value == null) return null;
        if (value.startsWith("spotify:image:")) {
            String id = value.substring("spotify:image:".length());
            return id.matches("[a-fA-F0-9]{40}") ? "https://i.scdn.co/image/" + id : null;
        }
        try {
            URI uri = new URI(value);
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || uri.getUserInfo() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)) return null;
            host = host.toLowerCase(Locale.ROOT);
            if (!host.equals("i.scdn.co") && !host.equals("mosaic.scdn.co")) return null;
            return uri.toASCIIString();
        } catch (URISyntaxException invalid) {
            return null;
        }
    }

    private static Bitmap download(String uri) throws IOException {
        String url = allowedUrl(uri);
        if (url == null) return null;
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(3500);
        connection.setReadTimeout(3500);
        connection.setUseCaches(false);
        try {
            if (connection.getResponseCode() != 200 || connection.getContentLength() > MAX_BYTES) return null;
            byte[] data;
            try (InputStream input = connection.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                for (int n; (n = input.read(buffer)) != -1;) {
                    if (Thread.currentThread().isInterrupted() || out.size() + n > MAX_BYTES) return null;
                    out.write(buffer, 0, n);
                }
                data = out.toByteArray();
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, options);
            if (options.outWidth < 1 || options.outHeight < 1) return null;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > SIZE * 2) {
                options.inSampleSize *= 2;
            }
            options.inJustDecodeBounds = false;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeByteArray(data, 0, data.length, options);
        } finally {
            connection.disconnect();
        }
    }
}
