package app.spicetify.extension.spotify.extensions;

import org.junit.Test;
import static org.junit.Assert.*;

public class StudioDataTest {
    @Test public void acceptsOnlyExactTrackIds() {
        String id="0123456789ABCDEFGHIJKL";
        assertEquals(22,id.length());
        assertEquals(id,StudioData.trackId("spotify:track:"+id));
        assertEquals(id,StudioData.trackId(id));
        assertNull(StudioData.trackId("spotify:episode:"+id));
        assertNull(StudioData.trackId(id+"/?token=secret"));
        assertNull(StudioData.trackId(null));
    }
}
