package app.spicetify.extension.spotify.theme;

import java.util.LinkedHashMap;
import java.util.Map;

/** Mobile adaptation of DefaultDynamic's HSL and channel scaling rules (Julien, MIT). */
public final class DynamicPalette {
    static final int FALLBACK = 0xff1db954;
    static final String DARK = "default_dynamic_dark";
    static final String LIGHT = "default_dynamic_light";
    static final String DARK_STATIC = "default_dynamic_dark_static";
    static final String LIGHT_STATIC = "default_dynamic_light_static";

    private DynamicPalette() {}

    static boolean enabled(String kind) {
        return DARK.equals(kind) || LIGHT.equals(kind)
                || DARK_STATIC.equals(kind) || LIGHT_STATIC.equals(kind);
    }

    static boolean light(String kind) {
        return LIGHT.equals(kind) || LIGHT_STATIC.equals(kind);
    }

    static boolean animated(String kind) {
        return DARK.equals(kind) || LIGHT.equals(kind);
    }

    /** Bounded 5-bit RGB histogram; prefer populated, moderately bright saturated swatches. */
    static int extract(int[] pixels) {
        int[] counts = new int[32768];
        int[] red = new int[32768], green = new int[32768], blue = new int[32768];
        for (int c : pixels) {
            if ((c >>> 24) < 128) continue;
            int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            int index = (r >> 3) << 10 | (g >> 3) << 5 | b >> 3;
            counts[index]++;
            red[index] += r;
            green[index] += g;
            blue[index] += b;
        }
        int best = FALLBACK;
        double score = -1;
        for (int i = 0; i < counts.length; i++) {
            int n = counts[i];
            if (n == 0) continue;
            int c = rgb(red[i] / n, green[i] / n, blue[i] / n);
            double[] hsl = hsl(c);
            double candidate = Math.sqrt(n) * (0.25 + 2.0 * hsl[1])
                    * (0.2 + 0.8 * (1 - Math.abs(hsl[2] - 0.5) * 2));
            if (candidate > score) {
                best = c;
                score = candidate;
            }
        }
        return best;
    }

    static Map<String, Integer> roles(String kind, int cover) {
        boolean light = light(kind);
        int main = light ? 0xffffffff : 0xff0a0a0a;
        int subtext = light ? 0xff3d3d3d : 0xffeaeaea;
        int elevated = light ? 0xffededed : 0xff303030;
        int accent = light ? scale(cover, -15) : lightness(cover, 0.45);
        int button = scale(accent, light ? 30 : -40);
        int pressed = scale(accent, light ? 12 : -20);
        int tab = lightness(accent, light ? 0.9 : 0.14);
        Map<String, Integer> colors = new LinkedHashMap<>();
        colors.put("main", main);
        colors.put("card", light ? 0xfff5f5f5 : 0xff040404);
        colors.put("main-elevated", elevated);
        colors.put("highlight-elevated", elevated);
        colors.put("notification", elevated);
        colors.put("shadow", main);
        colors.put("subtext", subtext);
        colors.put("selected-row", subtext);
        // Desktop uses the accent as text. Correct low-contrast swatches for phone readability.
        colors.put("text", readable(accent, main, light ? 0xff000000 : 0xffffffff));
        colors.put("button", button);
        colors.put("button-active", pressed);
        colors.put("on-button", ArgbColors.contrast(button, 0xff000000)
                >= ArgbColors.contrast(button, 0xffffffff) ? 0xff000000 : 0xffffffff);
        colors.put("tab-active", tab);
        colors.put("button-disabled", tab);
        colors.put("highlight", lightness(accent, light ? 0.9 : 0.1));
        return colors;
    }

    static boolean redDominant(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        double[] hsl = hsl(c);
        return (r > 1.4 * g && r > 1.4 * b)
                || (hsl[1] > 0.5 && (hsl[0] >= 350.0 / 360 || hsl[0] <= 20.0 / 360));
    }

    private static int readable(int c, int bg, int toward) {
        for (int i = 0; i <= 20; i++) {
            int candidate = ArgbColors.mix(c, toward, i / 20.0);
            if (ArgbColors.contrast(candidate, bg) >= 4.5) return candidate;
        }
        return toward;
    }

    static int scale(int c, int percent) {
        return rgb((c >> 16 & 255) * (100 + percent) / 100,
                (c >> 8 & 255) * (100 + percent) / 100, (c & 255) * (100 + percent) / 100);
    }

    static double[] hsl(int c) {
        double r = (c >> 16 & 255) / 255.0, g = (c >> 8 & 255) / 255.0, b = (c & 255) / 255.0;
        double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        double l = (max + min) / 2, d = max - min;
        if (d == 0) return new double[]{0, 0, l};
        double s = d / (1 - Math.abs(2 * l - 1));
        double h = max == r ? (g - b) / d + (g < b ? 6 : 0)
                : max == g ? (b - r) / d + 2 : (r - g) / d + 4;
        return new double[]{h / 6, s, l};
    }

    static int lightness(int c, double l) {
        double[] hs = hsl(c);
        double h = hs[0], s = hs[1];
        if (s == 0) {
            int v = (int) Math.round(l * 255);
            return rgb(v, v, v);
        }
        double q = l < 0.5 ? l * (1 + s) : l + s - l * s, p = 2 * l - q;
        return rgb((int) Math.round(255 * hue(p, q, h + 1.0 / 3)),
                (int) Math.round(255 * hue(p, q, h)), (int) Math.round(255 * hue(p, q, h - 1.0 / 3)));
    }

    private static double hue(double p, double q, double t) {
        if (t < 0) t++;
        if (t > 1) t--;
        if (t < 1.0 / 6) return p + (q - p) * 6 * t;
        if (t < 0.5) return q;
        if (t < 2.0 / 3) return p + (q - p) * (2.0 / 3 - t) * 6;
        return p;
    }

    private static int rgb(int r, int g, int b) {
        return 0xff000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    private static int clamp(int x) { return Math.max(0, Math.min(255, x)); }
}
