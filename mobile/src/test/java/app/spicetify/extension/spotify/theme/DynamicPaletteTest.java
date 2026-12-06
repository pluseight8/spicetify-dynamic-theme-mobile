package app.spicetify.extension.spotify.theme;

import org.junit.Test;
import java.util.Map;
import static org.junit.Assert.*;

public class DynamicPaletteTest {
    @Test public void presetsAndModes() {
        assertTrue(DynamicPalette.enabled(DynamicPalette.LIGHT_STATIC));
        assertTrue(DynamicPalette.light(DynamicPalette.LIGHT_STATIC));
        assertFalse(DynamicPalette.animated(DynamicPalette.LIGHT_STATIC));
        assertFalse(DynamicPalette.enabled("stock"));
        assertTrue(DynamicPalette.animated(DynamicPalette.DARK));
    }

    @Test public void extractsSolidAndIgnoresTransparent() {
        assertEquals(0xff3366aa, DynamicPalette.extract(new int[]{0, 0xff3366aa, 0xff3366aa}));
        assertEquals(DynamicPalette.FALLBACK, DynamicPalette.extract(new int[]{0, 0x00112233}));
    }

    @Test public void originalColorScalingAndLightness() {
        assertEquals(0xff5073a0, DynamicPalette.scale(0xff6490c8, -20));
        assertEquals(0xff808080, DynamicPalette.lightness(0xff222222, 0.5));
    }

    @Test public void contrastAndRoleCoverage() {
        for (String mode : new String[]{DynamicPalette.DARK, DynamicPalette.LIGHT}) {
            for (int cover : new int[]{0xff000000, 0xffffffff, 0xffdd0022, 0xff3366ff}) {
                Map<String, Integer> roles = DynamicPalette.roles(mode, cover);
                assertEquals(15, roles.size());
                assertTrue(ArgbColors.contrast(roles.get("text"), roles.get("main")) >= 4.5);
                assertTrue(ArgbColors.contrast(roles.get("on-button"), roles.get("button")) >= 4.5);
            }
        }
    }

    @Test public void randomizedPaletteContrast() {
        java.util.Random random = new java.util.Random(42);
        for (int i = 0; i < 10_000; i++) {
            int cover = 0xff000000 | random.nextInt(1 << 24);
            for (String mode : new String[]{DynamicPalette.DARK, DynamicPalette.LIGHT}) {
                Map<String, Integer> roles = DynamicPalette.roles(mode, cover);
                assertEquals(15, roles.size());
                assertTrue(ArgbColors.contrast(roles.get("text"), roles.get("main")) >= 4.5);
                assertTrue(ArgbColors.contrast(roles.get("on-button"), roles.get("button")) >= 4.5);
            }
        }
    }

    @Test public void redGuard() {
        assertTrue(DynamicPalette.redDominant(0xffff0000));
        assertFalse(DynamicPalette.redDominant(0xff1122cc));
    }
}
