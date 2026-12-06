package app.spicetify.extension.spotify.theme;

/*
 * Adapted from @kawarp/core frame.ts, Copyright (c) 2026 Better Lyrics (MIT).
 * Upstream revision: f4a4b29464d2d045d73748fe3c94aa7e311bc09d
 * See mobile/licenses/KAWARP-MIT-LICENSE.
 * All computations here operate on sRGB, matching the desktop still-image path.
 */
final class KawarpMath {
    static final int SIZE = 128;
    static final int PASSES = 8;
    private static final double C0 = 0.211324865405187, C1 = 0.366025403784439;
    private static final double C2 = -0.577350269189626, C3 = 0.024390243902439;

    private KawarpMath() {}

    static double luma(int argb) {
        return ((argb >> 16 & 255) * 0.299 + (argb >> 8 & 255) * 0.587 + (argb & 255) * 0.114) / 255.0;
    }

    /** Same 128x128 source, dark-pixel tint and eight half-offset Kawase passes as Kawarp. */
    static float[] prepare(int[] pixels, int width, int height, int accent, boolean light) {
        if (width < 1 || height < 1 || (long) width * height != pixels.length) {
            throw new IllegalArgumentException("Invalid artwork dimensions");
        }
        float[] input = new float[pixels.length * 3];
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i];
            float alpha = (c >>> 24) / 255f;
            float matte = light ? 1f : 0f;
            input[i * 3] = (c >> 16 & 255) / 255f * alpha + matte * (1 - alpha);
            input[i * 3 + 1] = (c >> 8 & 255) / 255f * alpha + matte * (1 - alpha);
            input[i * 3 + 2] = (c & 255) / 255f * alpha + matte * (1 - alpha);
        }
        float[] data = new float[SIZE * SIZE * 3], next = new float[data.length], tap = new float[3];
        double tint = light ? 1 : 0, intensity = light ? 0.3 : 0.55 + 0.45 * luma(accent);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                sample(input, width, height, (x + .5) / SIZE, (y + .5) / SIZE, tap);
                double gray = tap[0] * .299 + tap[1] * .587 + tap[2] * .114;
                double amount = (1 - smooth(gray / .5)) * intensity;
                int index = (y * SIZE + x) * 3;
                for (int c = 0; c < 3; c++) data[index + c] = (float) mix(tap[c], tint, amount);
            }
        }
        for (int pass = 0; pass < PASSES; pass++) {
            double offset = (pass + .5) / SIZE;
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    double u = (x + .5) / SIZE, v = (y + .5) / SIZE;
                    int index = (y * SIZE + x) * 3;
                    next[index] = next[index + 1] = next[index + 2] = 0;
                    for (int dy = -1; dy <= 1; dy += 2) {
                        for (int dx = -1; dx <= 1; dx += 2) {
                            sample(data, SIZE, SIZE, u + dx * offset, v + dy * offset, tap);
                            for (int c = 0; c < 3; c++) next[index + c] += tap[c] * .25f;
                        }
                    }
                }
            }
            float[] swap = data; data = next; next = swap;
        }
        return data;
    }

    static int[] texture(float[] data) {
        int[] pixels = new int[SIZE * SIZE];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = rgb(data[i * 3], data[i * 3 + 1], data[i * 3 + 2]);
        }
        return pixels;
    }

    /** CPU reference/fallback frame, using the same domain warp, saturation, vignette and dither. */
    static int[] frame(float[] texture, int width, int height, double time, int accent, boolean light) {
        if (texture.length != SIZE * SIZE * 3 || width < 1 || height < 1 || width > 512 || height > 512) {
            throw new IllegalArgumentException("Invalid Kawarp frame dimensions");
        }
        int[] out = new int[width * height];
        float[] tap = new float[3];
        double t = time * .05;
        double luma = luma(accent);
        boolean red = DynamicPalette.redDominant(accent);
        double opacity = red ? .32 : light ? .3 : .4 - .3 * luma;
        double brightness = red ? .85 : light ? .92 : .9 - .5 * luma;
        double saturation = red ? .85 : light ? 1.15 : .9;
        double base = light ? 1 : 10 / 255.0;
        for (int y = 0; y < height; y++) {
            double v = (height - 1 - y + .5) / height;
            for (int x = 0; x < width; x++) {
                double u = (x + .5) / width;
                double cx = u - .5, cy = v - .5;
                double weight = 1 - smooth(Math.hypot(cx, cy) / .7);
                double n1 = noise(u * .35 + t, v * .35 + t * .7);
                double n2 = noise(u * .35 - t * .8 + 50, v * .35 + t * .5 + 50);
                double n3 = noise(u * .9 + t * 1.2 + 100, v * .9 - t);
                double n4 = noise(u * .9 - t, v * .9 + t * 1.1 + 100);
                sample(texture, SIZE, SIZE, u + (n1 * .65 + n3 * .35) * weight,
                        v + (n2 * .65 + n4 * .35) * weight, tap);
                double vignette = 1 - (cx * cx + cy * cy) * .3;
                double gray = (tap[0] * .299 + tap[1] * .587 + tap[2] * .114) * vignette;
                double dither = (hash(x, height - 1 - y, Math.floor(time * 60)) - .5) * .008;
                double r = clamp(mix(gray, tap[0] * vignette, 1.2) + dither);
                double g = clamp(mix(gray, tap[1] * vignette, 1.2) + dither);
                double b = clamp(mix(gray, tap[2] * vignette, 1.2) + dither);
                double cssGray = .213 * r + .715 * g + .072 * b;
                out[y * width + x] = rgb(mix(base, clamp(mix(cssGray, r, saturation) * brightness), opacity),
                        mix(base, clamp(mix(cssGray, g, saturation) * brightness), opacity),
                        mix(base, clamp(mix(cssGray, b, saturation) * brightness), opacity));
            }
        }
        return out;
    }

    private static void sample(float[] data, int width, int height, double u, double v, float[] out) {
        double x = Math.max(0, Math.min(width - 1, u * width - .5));
        double y = Math.max(0, Math.min(height - 1, v * height - .5));
        int x0 = (int) x, y0 = (int) y;
        int x1 = Math.min(x0 + 1, width - 1), y1 = Math.min(y0 + 1, height - 1);
        double fx = x - x0, fy = y - y0;
        for (int c = 0; c < 3; c++) {
            double a = data[(y0 * width + x0) * 3 + c], b = data[(y0 * width + x1) * 3 + c];
            double d = data[(y1 * width + x0) * 3 + c], e = data[(y1 * width + x1) * 3 + c];
            out[c] = (float) mix(mix(a, b, fx), mix(d, e, fx), fy);
        }
    }

    private static double noise(double vx, double vy) {
        double s = (vx + vy) * C1, fx = Math.floor(vx + s), fy = Math.floor(vy + s);
        double t = (fx + fy) * C0, x0 = vx - fx + t, y0 = vy - fy + t;
        int i1x = x0 > y0 ? 1 : 0, i1y = 1 - i1x;
        double ix = mod289(fx), iy = mod289(fy);
        return 130 * (corner(x0, y0, permute(permute(iy) + ix))
                + corner(x0 + C0 - i1x, y0 + C0 - i1y, permute(permute(iy + i1y) + ix + i1x))
                + corner(x0 + C2, y0 + C2, permute(permute(iy + 1) + ix + 1)));
    }

    private static double corner(double x, double y, double p) {
        double m = Math.max(.5 - x * x - y * y, 0);
        m *= m; m *= m;
        double gx = 2 * fract(p * C3) - 1, h = Math.abs(gx) - .5, a0 = gx - Math.floor(gx + .5);
        m *= 1.79284291400159 - .85373472095314 * (a0 * a0 + h * h);
        return m * (a0 * x + h * y);
    }

    private static double hash(double x, double y, double z) {
        double px = fract(x * .1031), py = fract(y * .1031), pz = fract(z * .1031);
        double d = px * (pz + 31.32) + py * (py + 31.32) + pz * (px + 31.32);
        return fract((px + d + py + d) * (pz + d));
    }

    private static double fract(double x) { return x - Math.floor(x); }
    private static double mod289(double x) { return x - Math.floor(x / 289) * 289; }
    private static double permute(double x) { return mod289((x * 34 + 1) * x); }
    private static double clamp(double x) { return Math.min(1, Math.max(0, x)); }
    static double smooth(double x) { x = clamp(x); return x * x * (3 - 2 * x); }
    private static double mix(double a, double b, double x) { return a + (b - a) * x; }
    private static int rgb(double r, double g, double b) {
        return 0xff000000 | (int) Math.round(clamp(r) * 255) << 16
                | (int) Math.round(clamp(g) * 255) << 8 | (int) Math.round(clamp(b) * 255);
    }
}
