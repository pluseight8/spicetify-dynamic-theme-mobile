package app.spicetify.extension.spotify.studio;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, manifest=Config.NONE)
public class StudioLyricsTest {
    @Test public void lrcRepeatedStampsAndOffset() throws Exception {
        StudioLyrics l=StudioLyrics.parse("[offset:250]\n[00:02.00][00:04.50]First\n[00:06.0]Second");
        assertTrue(l.synced);assertEquals(3,l.lines.size());
        assertEquals(-1,l.active(2249));assertEquals(0,l.active(2250));
        assertEquals(1,l.active(4750));assertEquals(2,l.active(6250));
    }
    @Test public void ttmlPreservesRealWordTimingAndGaps() throws Exception {
        StudioLyrics l=StudioLyrics.parse("<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div>"
                +"<p begin=\"1s\" end=\"3s\"><span begin=\"1s\" end=\"1.5s\">Hel</span><span begin=\"1.5s\" end=\"2s\">lo</span></p>"
                +"<p begin=\"4s\" end=\"5s\">World</p></div></body></tt>");
        assertEquals("Hello",l.lines.get(0).text);
        assertEquals(2,l.lines.get(0).words.size());
        assertEquals(1500,l.lines.get(0).words.get(1).begin);
        assertEquals(3,l.lines.get(0).words.get(1).from);
        assertEquals(0,l.active(2999));assertEquals(-1,l.active(3500));assertEquals(1,l.active(4000));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsEntityExpansion() throws Exception {
        StudioLyrics.parse("<!DOCTYPE tt [<!ENTITY x SYSTEM 'file:///data/local/tmp/private'>]><tt><body><p>&x;</p></body></tt>");
    }
    @Test public void plainAndSpotifyLineTimingDoNotInventWordTimestamps() throws Exception {
        StudioLyrics plain=StudioLyrics.parse("First\nSecond");assertFalse(plain.synced);
        assertEquals(-1,plain.active(12345));
        StudioLyrics l=StudioLyrics.spotify("{\"lyrics\":{\"syncType\":\"LINE_SYNCED\",\"lines\":[{\"words\":\"First\",\"startTimeMs\":\"1000\"},{\"words\":\"Second\",\"startTimeMs\":\"2000\"}]}}");
        assertTrue(l.synced);assertEquals(1,l.active(2500));assertTrue(l.lines.get(0).words.isEmpty());
    }
    @Test public void clockFormats() {
        assertEquals(62345,StudioLyrics.time("01:02.345"));
        assertEquals(3723004,StudioLyrics.time("01:02:03.004"));
        assertEquals(1200,StudioLyrics.time("1200ms"));
    }
}
