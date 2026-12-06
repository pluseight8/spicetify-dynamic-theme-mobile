package app.spicetify.extension.spotify.theme;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Refreshes already-created native TextViews and known neutral surfaces. This is intentionally
 * conservative: never recolor cover images, stateful buttons, custom Canvas text or web content.
 * Only actual resource entry names determine whether a native subtree is a lyrics surface.
 */
final class DynamicViewTheme implements ViewTreeObserver.OnGlobalLayoutListener {
    private final Activity activity;
    private final View root;
    private final boolean light;
    private final Map<TextView, TextColor> texts = new WeakHashMap<>();
    private final Map<View, BackgroundColor> backgrounds = new WeakHashMap<>();
    private boolean listening;
    private int savedBars;
    private long lastLayout;

    DynamicViewTheme(Activity activity, View root, boolean light) {
        this.activity = activity; this.root = root; this.light = light;
    }

    void start() {
        if (listening) return;
        listening = true;
        root.getViewTreeObserver().addOnGlobalLayoutListener(this);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = activity.getWindow().getInsetsController();
            if (c != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS |
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                savedBars = c.getSystemBarsAppearance() & mask;
                c.setSystemBarsAppearance(light ? mask : 0, mask);
            }
        }
        refresh();
    }

    @Override public void onGlobalLayout() {
        long now = SystemClock.uptimeMillis();
        if (now - lastLayout >= 100) {
            lastLayout = now;
            refresh();
        }
    }

    void refresh() {
        if (!listening) return;
        ArrayDeque<Node> pending = new ArrayDeque<>();
        pending.push(new Node(root, false, light ? Color.WHITE : 0xff0a0a0a));
        int visited = 0;
        while (!pending.isEmpty() && visited++ < 4096) {
            Node n = pending.pop();
            View view = n.view;
            String name = resourceName(view);
            boolean lyrics = n.lyrics || name.contains("lyric");
            int surface = n.surface;
            if (view != root) {
                updateBackground(view, name, lyrics);
                Drawable bg = view.getBackground();
                if (bg instanceof ColorDrawable && Color.alpha(((ColorDrawable) bg).getColor()) >= 240) {
                    surface = ((ColorDrawable) bg).getColor();
                }
            }
            if (view instanceof TextView && !(view instanceof Button)) updateText((TextView) view, surface, lyrics);
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = group.getChildCount() - 1; i >= 0; i--) {
                    pending.push(new Node(group.getChildAt(i), lyrics, surface));
                }
            }
        }
        root.invalidate();
    }

    private void updateText(TextView view, int background, boolean lyrics) {
        ColorStateList current = view.getTextColors();
        if (current == null || current.isStateful()) return;
        TextColor tracked = texts.get(view);
        int color = current.getDefaultColor();
        if (tracked != null && color != tracked.applied) { texts.remove(view); tracked = null; }
        ColorStateList stock = tracked == null ? current : tracked.original;
        int original = stock.getDefaultColor();
        int rgb = original & 0x00ffffff;
        boolean green = rgb == 0x1db954 || rgb == 0x1ed760;
        boolean white = rgb == 0xffffff || rgb == 0xeaeaea;
        boolean muted = rgb == 0xb3b3b3 || rgb == 0xa7a7a7 || rgb == 0xb2b2b2;
        if ((!green && !white && !muted) || Color.alpha(original) == 0) return;
        int next;
        if (green || (lyrics && white)) {
            next = ThemeRuntime.color("text", original);
        } else if (lyrics || muted) {
            next = ThemeRuntime.color("subtext", original);
        } else {
            // Keep white on actual dark artwork/header surfaces even in light mode.
            next = ArgbColors.luminance(background) > .4 ? 0xff3d3d3d : Color.WHITE;
        }
        // Never introduce less readable colors on a different native surface.
        if (ArgbColors.contrast(next, background) < 4.5) {
            next = ArgbColors.contrast(Color.BLACK, background) > ArgbColors.contrast(Color.WHITE, background)
                    ? Color.BLACK : Color.WHITE;
        }
        next = (next & 0x00ffffff) | (original & 0xff000000);
        if (color == next) return;
        view.setTextColor(next);
        texts.put(view, new TextColor(stock, next));
    }

    private void updateBackground(View view, String name, boolean lyrics) {
        Drawable current = view.getBackground();
        BackgroundColor tracked = backgrounds.get(view);
        if (tracked != null && current != tracked.applied) { backgrounds.remove(view); tracked = null; }
        Drawable original = tracked == null ? current : tracked.original;
        if (!(original instanceof ColorDrawable)) return;
        int c = ((ColorDrawable) original).getColor();
        if (Color.alpha(c) != 255) return;
        // No guessed obfuscated IDs and no arbitrary replacement of album art surfaces.
        boolean chrome = name.contains("bottom_bar") || name.contains("navigation_bar") ||
                name.contains("toolbar") || name.contains("dialog") || name.contains("panel") ||
                name.contains("sheet") || name.contains("scrim") || name.contains("container");
        if (!(lyrics || chrome)) return;
        int next;
        if (c == 0xff121212 || (lyrics && c == 0xff000000)) {
            next = lyrics ? ThemeRuntime.color("main", c) : ThemeRuntime.color("card", c);
        } else if (c == 0xff282828 || c == 0xff181818) {
            next = ThemeRuntime.color("main-elevated", c);
        } else return;
        if (current instanceof ColorDrawable && ((ColorDrawable) current).getColor() == next) return;
        ColorDrawable replacement = new ColorDrawable(next);
        view.setBackground(replacement);
        backgrounds.put(view, new BackgroundColor(original, replacement));
    }

    void stop() {
        if (!listening) return;
        listening = false;
        ViewTreeObserver observer = root.getViewTreeObserver();
        if (observer.isAlive()) observer.removeOnGlobalLayoutListener(this);
        for (Map.Entry<TextView, TextColor> e : texts.entrySet()) {
            TextView view = e.getKey();
            if (view != null && !view.getTextColors().isStateful() && view.getCurrentTextColor() == e.getValue().applied) {
                view.setTextColor(e.getValue().original);
            }
        }
        texts.clear();
        for (Map.Entry<View, BackgroundColor> e : backgrounds.entrySet()) {
            View view = e.getKey();
            if (view != null && view.getBackground() == e.getValue().applied) view.setBackground(e.getValue().original);
        }
        backgrounds.clear();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = activity.getWindow().getInsetsController();
            if (c != null) c.setSystemBarsAppearance(savedBars, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS |
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        }
    }

    private static String resourceName(View view) {
        if (view.getId() == View.NO_ID) return "";
        try {
            return view.getResources().getResourceEntryName(view.getId()).toLowerCase(Locale.ROOT);
        } catch (RuntimeException ignored) { return ""; }
    }

    private static final class Node {
        final View view; final boolean lyrics; final int surface;
        Node(View view, boolean lyrics, int surface) { this.view = view; this.lyrics = lyrics; this.surface = surface; }
    }
    private static final class TextColor {
        final ColorStateList original; final int applied;
        TextColor(ColorStateList original, int applied) { this.original = original; this.applied = applied; }
    }
    private static final class BackgroundColor {
        final Drawable original, applied;
        BackgroundColor(Drawable original, Drawable applied) { this.original = original; this.applied = applied; }
    }
}
