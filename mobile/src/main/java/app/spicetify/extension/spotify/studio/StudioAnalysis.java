package app.spicetify.extension.spotify.studio;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Actual track-analysis segments, not a microphone FFT or synthesized fake beat detection. */
public final class StudioAnalysis {
    private static final int MAX_SEGMENTS = 12000;
    private final Segment[] segments;

    private static final class Segment {
        final double start, duration, peakTime, startDb, peakDb, endDb;
        final float[] pitches;
        Segment(JSONObject obj) throws Exception {
            start = finite(obj.getDouble("start"));
            duration = finite(obj.getDouble("duration"));
            if (start < 0 || duration <= 0 || start + duration > 86400) throw new IllegalArgumentException("Invalid segment time");
            peakTime = Math.max(0, Math.min(duration, finite(obj.getDouble("loudness_max_time"))));
            startDb = finite(obj.getDouble("loudness_start"));
            peakDb = finite(obj.getDouble("loudness_max"));
            endDb = finite(obj.optDouble("loudness_end", startDb));
            JSONArray p = obj.getJSONArray("pitches");
            if (p.length() != 12) throw new IllegalArgumentException("Expected 12 pitch classes");
            pitches = new float[12];
            for (int i = 0; i < 12; i++) pitches[i] = (float) Math.max(0, Math.min(1, finite(p.getDouble(i))));
        }
    }
    private StudioAnalysis(List<Segment> values) { segments = values.toArray(new Segment[0]); }

    public static StudioAnalysis parse(String json) throws Exception {
        if (json == null || json.length() > 8 * 1024 * 1024) throw new IllegalArgumentException("Analysis response too large");
        JSONArray rows = new JSONObject(json).getJSONArray("segments");
        if (rows.length() < 1 || rows.length() > MAX_SEGMENTS) throw new IllegalArgumentException("No usable analysis");
        List<Segment> values = new ArrayList<>(rows.length());
        for (int i = 0; i < rows.length(); i++) values.add(new Segment(rows.getJSONObject(i)));
        values.sort(Comparator.comparingDouble(s -> s.start));
        return new StudioAnalysis(values);
    }

    private static double finite(double n) {
        if (Double.isNaN(n) || Double.isInfinite(n)) throw new IllegalArgumentException("Nonfinite analysis value");
        return n;
    }

    private static double mix(double a, double b, double x) { return a + (b - a) * x; }
    private static double clamp(double x) { return Math.max(0, Math.min(1, x)); }
    static double amplitude(double db) { return Math.pow(10, Math.max(-100, Math.min(0, db)) / 20); }

    /** Fill actual normalized pitch-class amplitudes at a playback time, return loudness amplitude. */
    public float sample(long millis, float[] out) {
        if (out.length < 12) throw new IllegalArgumentException("12 bins required");
        java.util.Arrays.fill(out, 0);
        double time = Math.max(0, millis) / 1000.0;
        int lo = 0, hi = segments.length;
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (segments[m].start <= time) lo = m + 1; else hi = m;
        }
        if (lo == 0) return 0;
        Segment s = segments[lo - 1];
        double local = time - s.start;
        if (local >= s.duration) return 0;
        double a = local <= s.peakTime && s.peakTime > 0
                ? mix(amplitude(s.startDb), amplitude(s.peakDb), clamp(local / s.peakTime))
                : mix(amplitude(s.peakDb), amplitude(s.endDb),
                    clamp((local - s.peakTime) / Math.max(0.001, s.duration - s.peakTime)));
        for (int i = 0; i < 12; i++) out[i] = (float) (a * s.pitches[i]);
        return (float) a;
    }
}
