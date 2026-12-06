package app.spicetify.extension.spotify.theme;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class DynamicArtworkTest {
    @Test public void onlySpotifyArtworkHttps() {
        assertEquals("https://i.scdn.co/image/0123456789012345678901234567890123456789",
                DynamicArtwork.allowedUrl("spotify:image:0123456789012345678901234567890123456789"));
        assertNotNull(DynamicArtwork.allowedUrl("https://i.scdn.co/image/example"));
        assertNull(DynamicArtwork.allowedUrl("https://i.scdn.co.evil.example/image"));
        assertNull(DynamicArtwork.allowedUrl("https://i.scdn.co@evil.example/image"));
        assertNull(DynamicArtwork.allowedUrl("https://user@i.scdn.co/image"));
        assertNull(DynamicArtwork.allowedUrl("http://i.scdn.co/image"));
        assertNull(DynamicArtwork.allowedUrl("content://private/image"));
        assertNull(DynamicArtwork.allowedUrl("https://i.scdn.co:444/image"));
    }
}
