package app.spicetify.extension.spotify.studio;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, manifest=Config.NONE)
public class StudioAnalysisTest {
    private static String segment(String start,String duration) {
        return "{\"start\":"+start+",\"duration\":"+duration+",\"loudness_start\":-20,\"loudness_max\":0,\"loudness_max_time\":0.5,\"loudness_end\":-20,\"pitches\":[1,0.5,0,0,0,0,0,0,0,0,0,0]}";
    }
    @Test public void sampleUsesRealPeakAndPitchClasses() throws Exception {
        StudioAnalysis a=StudioAnalysis.parse("{\"segments\":["+segment("1","1")+"]}");
        float[] out=new float[12];
        assertEquals(0f,a.sample(999,out),0f);
        assertEquals(.1f,a.sample(1000,out),.0001f);
        assertEquals(1f,a.sample(1500,out),.0001f);
        assertEquals(.5f,out[1],.0001f);assertEquals(0f,out[2],0f);
        assertEquals(.1f,a.sample(1999,out),.003f);
        assertEquals(0f,a.sample(2000,out),0f);
        assertEquals(0f,out[0],0f);
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsNegativeDuration() throws Exception {
        StudioAnalysis.parse("{\"segments\":["+segment("1","-1")+"]}");
    }
}
