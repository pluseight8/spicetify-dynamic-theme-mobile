package app.spicetify.extension.spotify.theme;

import org.junit.Test;
import static org.junit.Assert.*;

public class DynamicArtworkTest {
    @Test public void onlySpotifyArtworkHttps() {
        assertEquals("https://i.scdn.co/image/0123456789012345678901234567890123456789",
                DynamicArtworkUrl.allowedUrl("spotify:image:0123456789012345678901234567890123456789"));
        assertNotNull(DynamicArtworkUrl.allowedUrl("https://i.scdn.co/image/example"));
        assertNull(DynamicArtworkUrl.allowedUrl("https://i.scdn.co.evil.example/image"));
        assertNull(DynamicArtworkUrl.allowedUrl("https://i.scdn.co@evil.example/image"));
        assertNull(DynamicArtworkUrl.allowedUrl("https://user@i.scdn.co/image"));
        assertNull(DynamicArtworkUrl.allowedUrl("http://i.scdn.co/image"));
        assertNull(DynamicArtworkUrl.allowedUrl("content://private/image"));
        assertNull(DynamicArtworkUrl.allowedUrl("https://i.scdn.co:444/image"));
    }
}
