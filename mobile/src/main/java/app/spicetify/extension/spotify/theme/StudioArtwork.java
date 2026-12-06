package app.spicetify.extension.spotify.theme;

import android.graphics.Bitmap;
import android.media.MediaMetadata;

/** Reuses the theme's bounded artwork decoder; exposes only local bitmap data to Studio. */
public final class StudioArtwork {
    public final Bitmap cover, glow;
    public final int accent;

    private StudioArtwork(Bitmap cover, Bitmap glow, int accent) {
        this.cover = cover; this.glow = glow; this.accent = accent;
    }

    public static StudioArtwork load(MediaMetadata metadata) throws Exception {
        Bitmap source = DynamicArtwork.embedded(metadata);
        boolean owned = source == null;
        if (owned) source = DynamicArtwork.download(DynamicArtwork.uri(metadata));
        if (source == null || source.isRecycled()) return null;
        Bitmap scaled = null, soft = null, cover = null;
        try {
            float ratio = Math.min(1f, 384f / Math.max(source.getWidth(), source.getHeight()));
            scaled = Bitmap.createScaledBitmap(source, Math.max(1, Math.round(source.getWidth() * ratio)),
                    Math.max(1, Math.round(source.getHeight() * ratio)), true);
            cover = scaled.copy(Bitmap.Config.ARGB_8888, false);
            if (cover == null) return null;
            soft = Bitmap.createScaledBitmap(cover, 128, 128, true);
            int[] pixels = new int[128 * 128];
            soft.getPixels(pixels, 0, 128, 0, 0, 128, 128);
            int accent = DynamicPalette.extract(pixels);
            Bitmap glow = ThemeBackground.blur(soft, 14);
            return new StudioArtwork(cover, glow, accent);
        } finally {
            if (soft != null && soft != source && soft != scaled && soft != cover) soft.recycle();
            if (scaled != null && scaled != source) scaled.recycle();
            if (owned) source.recycle();
        }
    }
}
