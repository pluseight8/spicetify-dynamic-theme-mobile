package app.spicetify.extension.spotify.theme;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;

public class KawarpMathTest {
    @Test public void tintAndEightPassesPreserveSolidWhite() {
        float[] texture = KawarpMath.prepare(new int[]{0xffffffff}, 1, 1, 0xffffffff, false);
        assertEquals(128 * 128 * 3, texture.length);
        for (float v : texture) assertEquals(1f, v, 0.00001f);
    }
    @Test public void tintDarkPixelUsesThemeMode() {
        float[] dark = KawarpMath.prepare(new int[]{0xff000000}, 1, 1, 0xff000000, false);
        float[] light = KawarpMath.prepare(new int[]{0xff000000}, 1, 1, 0xff000000, true);
        assertEquals(0f, dark[0], .00001f);
        assertEquals(.3f, light[0], .00001f);
    }
    @Test public void framesAreDeterministicAndMoveWithTime() {
        float[] texture = KawarpMath.prepare(new int[]{0xffff0000,0xff00ff00,0xff0000ff,0xffffffff}, 2, 2, 0xff773399, false);
        int[] a = KawarpMath.frame(texture, 32, 24, 0, 0xff773399, false);
        assertArrayEquals(a, KawarpMath.frame(texture, 32, 24, 0, 0xff773399, false));
        assertFalse(Arrays.equals(a, KawarpMath.frame(texture, 32, 24, 30, 0xff773399, false)));
        for (int pixel : a) assertEquals(255, pixel >>> 24);
    }
    @Test(expected = IllegalArgumentException.class) public void rejectsWrongDimensions() {
        KawarpMath.prepare(new int[]{0}, 2, 2, 0, false);
    }
}
