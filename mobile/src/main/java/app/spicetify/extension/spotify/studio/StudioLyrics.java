package app.spicetify.extension.spotify.studio;

import android.util.Xml;
import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Native lyric timeline. Independent implementation; no Spicy Lyrics backend access. */
public final class StudioLyrics {
    public static final int MAX_TEXT = 256 * 1024;
    private static final long LIMIT = 24 * 60 * 60 * 1000L;
    private static final int MAX_LINES = 2000;
    private static final Pattern LRC = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern OFFSET = Pattern.compile("(?im)^\\[offset:([+-]?\\d{1,8})\\]\\s*$");
    private static final Pattern CLOCK = Pattern.compile("(?:(\\d{1,2}):)?(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?");
    public final List<Line> lines;
    public final boolean synced;

    public static final class Word {
        public final int from, to;
        public final long begin, end;
        Word(int from, int to, long begin, long end) {
            this.from = from; this.to = to; this.begin = begin; this.end = end;
        }
    }

    public static final class Line {
        public final String text;
        public final long begin, end;
        public final List<Word> words;
        Line(String text, long begin, long end, List<Word> words) {
            this.text = text; this.begin = begin; this.end = end;
            this.words = Collections.unmodifiableList(new ArrayList<>(words));
        }
    }

    private StudioLyrics(List<Line> input, boolean synced) {
        this.synced = synced;
        List<Line> copy = new ArrayList<>(input);
        if (synced) {
            copy.sort(Comparator.comparingLong(x -> x.begin));
            for (int i = 0; i < copy.size(); i++) {
                Line line = copy.get(i);
                long end = line.end > line.begin ? line.end
                        : i + 1 < copy.size() ? Math.max(line.begin + 1, copy.get(i + 1).begin) : LIMIT;
                copy.set(i, new Line(line.text, line.begin, end, line.words));
            }
        }
        lines = Collections.unmodifiableList(copy);
    }

    public int active(long millis) {
        if (!synced || lines.isEmpty()) return -1;
        int lo = 0, hi = lines.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).begin <= millis) lo = mid + 1; else hi = mid;
        }
        return lo == 0 || millis >= lines.get(lo - 1).end ? -1 : lo - 1;
    }

    public static StudioLyrics parse(String raw) throws Exception {
        check(raw);
        String trimmed = raw.trim();
        if (trimmed.startsWith("<") || trimmed.startsWith("\ufeff<")) return ttml(trimmed);
        return lrc(raw);
    }

    private static void check(String raw) {
        if (raw == null || raw.trim().isEmpty() || raw.length() > MAX_TEXT)
            throw new IllegalArgumentException("Lyrics are empty or too large");
    }

    private static long millis(String minutes, String seconds, String fraction) {
        int f = fraction == null ? 0 : Integer.parseInt((fraction + "000").substring(0, 3));
        int sec = Integer.parseInt(seconds);
        if (sec >= 60) throw new IllegalArgumentException("Invalid seconds");
        return bounded(Long.parseLong(minutes) * 60000L + sec * 1000L + f);
    }

    private static long bounded(long ms) {
        if (ms < 0 || ms > LIMIT) throw new IllegalArgumentException("Timestamp out of range");
        return ms;
    }

    static long time(String value) {
        if (value == null || value.trim().isEmpty()) return -1;
        value = value.trim();
        Matcher clock = CLOCK.matcher(value);
        if (clock.matches()) {
            return bounded((clock.group(1) == null ? 0 : Long.parseLong(clock.group(1)) * 3600000L)
                    + millis(clock.group(2), clock.group(3), clock.group(4)));
        }
        // TTML clock time and absolute s/ms offsets only. Frame/tick and relative timings are not guessed.
        if (value.matches("\\d+(?:\\.\\d+)?(?:ms|s)")) {
            boolean ms = value.endsWith("ms");
            double number = Double.parseDouble(value.substring(0, value.length() - (ms ? 2 : 1)));
            return bounded(Math.round(number * (ms ? 1 : 1000)));
        }
        throw new IllegalArgumentException("Unsupported TTML time: " + value);
    }

    private static StudioLyrics lrc(String raw) {
        List<Line> timed = new ArrayList<>(), plain = new ArrayList<>();
        Matcher off = OFFSET.matcher(raw);
        long offset = off.find() ? Long.parseLong(off.group(1)) : 0;
        for (String source : raw.split("\\r?\\n")) {
            String s = source.trim();
            if (s.isEmpty()) continue;
            Matcher stamp = LRC.matcher(s);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (stamp.find() && stamp.start() == end) {
                times.add(Math.max(0, bounded(millis(stamp.group(1), stamp.group(2), stamp.group(3)) + Math.max(0, offset))
                        + Math.min(0, offset)));
                end = stamp.end();
            }
            String text = s.substring(end).trim();
            if (!times.isEmpty()) {
                for (long start : times) if (!text.isEmpty()) add(timed, new Line(text, start, -1, Collections.emptyList()));
            } else if (!s.matches("\\[[A-Za-z]+:.*\\]")) {
                add(plain, new Line(s, -1, -1, Collections.emptyList()));
            }
        }
        return finish(timed.isEmpty() ? plain : timed, !timed.isEmpty());
    }

    private static void add(List<Line> lines, Line line) {
        if (lines.size() >= MAX_LINES) throw new IllegalArgumentException("Too many lyric lines");
        lines.add(line);
    }

    private static StudioLyrics finish(List<Line> lines, boolean synced) {
        if (lines.isEmpty()) throw new IllegalArgumentException("No renderable lyrics");
        return new StudioLyrics(lines, synced);
    }

    private static String attr(XmlPullParser p, String key) {
        for (int i = 0; i < p.getAttributeCount(); i++)
            if (key.equals(p.getAttributeName(i))) return p.getAttributeValue(i);
        return null;
    }

    private static StudioLyrics ttml(String raw) throws Exception {
        // Disable declarations entirely, including external entities and expansion attacks.
        String upper = raw.toUpperCase(Locale.ROOT);
        if (upper.contains("<!DOCTYPE") || upper.contains("<!ENTITY"))
            throw new IllegalArgumentException("TTML declarations are not supported");
        XmlPullParser parser = Xml.newPullParser();
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
        parser.setInput(new StringReader(raw));
        List<Line> lines = new ArrayList<>();
        StringBuilder text = null;
        List<Word> words = null;
        long begin = -1, end = -1, spanBegin = -1, spanEnd = -1;
        int depth = -1, spanDepth = -1, spanFrom = 0;
        boolean anyTimed = false, anyPlain = false, inBody = false;
        int skipDepth = -1;
        for (int e = parser.getEventType(); e != XmlPullParser.END_DOCUMENT; e = parser.next()) {
            if (parser.getDepth() > 64) throw new IllegalArgumentException("TTML nesting too deep");
            if (e == XmlPullParser.START_TAG) {
                String name = parser.getName();
                if ("body".equals(name)) inBody = true;
                if (!inBody) continue;
                if (skipDepth >= 0) continue;
                String role = attr(parser, "role");
                if ("x-bg".equals(role) || "x-translation".equals(role) || "x-roman".equals(role)) {
                    skipDepth = parser.getDepth(); continue;
                }
                if ("p".equals(name)) {
                    if (text != null) throw new IllegalArgumentException("Nested TTML paragraphs");
                    text = new StringBuilder(); words = new ArrayList<>(); depth = parser.getDepth();
                    begin = time(attr(parser, "begin")); end = time(attr(parser, "end"));
                } else if (text != null && "span".equals(name) && spanDepth < 0) {
                    spanBegin = time(attr(parser, "begin")); spanEnd = time(attr(parser, "end"));
                    if (spanBegin >= 0 && spanEnd > spanBegin) { spanDepth = parser.getDepth(); spanFrom = text.length(); }
                } else if (text != null && "br".equals(name)) {
                    text.append('\n');
                }
            } else if ((e == XmlPullParser.TEXT || e == XmlPullParser.CDSECT) && text != null && skipDepth < 0) {
                text.append(parser.getText());
            } else if (e == XmlPullParser.END_TAG) {
                if (skipDepth >= 0) {
                    if (parser.getDepth() == skipDepth) skipDepth = -1;
                    continue;
                }
                if (spanDepth == parser.getDepth() && "span".equals(parser.getName())) {
                    if (text != null && text.length() > spanFrom)
                        words.add(new Word(spanFrom, text.length(), spanBegin, spanEnd));
                    spanDepth = -1;
                }
                if (text != null && depth == parser.getDepth() && "p".equals(parser.getName())) {
                    String value = text.toString();
                    if (!value.trim().isEmpty()) {
                        if (begin < 0 && !words.isEmpty()) begin = words.get(0).begin;
                        if (end < 0 && !words.isEmpty()) end = words.get(words.size() - 1).end;
                        anyTimed |= begin >= 0; anyPlain |= begin < 0;
                        add(lines, new Line(value, begin, end, words));
                    }
                    text = null; words = null; spanDepth = -1;
                }
                if ("body".equals(parser.getName())) inBody = false;
            }
        }
        if (anyTimed && anyPlain) throw new IllegalArgumentException("Mixed untimed and timed TTML not supported");
        return finish(lines, anyTimed);
    }

    /** Spotify's own available line/unsynced lyrics. Do not invent word timestamps. */
    public static StudioLyrics spotify(String json) throws Exception {
        if (json == null || json.length() > 4 * MAX_TEXT) throw new IllegalArgumentException("Invalid response size");
        JSONObject lyrics = new JSONObject(json).getJSONObject("lyrics");
        boolean synced = "LINE_SYNCED".equals(lyrics.optString("syncType"));
        JSONArray rows = lyrics.getJSONArray("lines");
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject line = rows.getJSONObject(i);
            String words = line.optString("words", "");
            if (words.trim().isEmpty()) continue;
            long begin = synced ? bounded(Long.parseLong(line.getString("startTimeMs"))) : -1;
            long end = synced ? line.optLong("endTimeMs", -1) : -1;
            if (end > LIMIT) end = -1;
            add(lines, new Line(words, begin, end, Collections.emptyList()));
        }
        return finish(lines, synced);
    }
}
