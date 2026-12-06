package app.spicetify.extension.spotify.theme;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class DynamicViewThemeTest {
    @Test public void lightSurfaceRecolorsWhiteTextAndRestoresIt() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = controller.get();
            LinearLayout root = new LinearLayout(activity);
            TextView label = new TextView(activity);
            label.setTextColor(Color.WHITE);
            root.addView(label);
            activity.setContentView(root);
            DynamicViewTheme theme = new DynamicViewTheme(activity, root, true);
            theme.start();
            assertEquals(0xff3d3d3d, label.getCurrentTextColor());
            theme.stop();
            assertEquals(Color.WHITE, label.getCurrentTextColor());
        }
    }

    @Test public void darkArtworkAndStatefulTextArePreserved() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = controller.get();
            LinearLayout root = new LinearLayout(activity);
            LinearLayout artwork = new LinearLayout(activity);
            artwork.setBackgroundColor(Color.BLACK);
            TextView title = new TextView(activity);
            title.setTextColor(Color.WHITE);
            artwork.addView(title);
            root.addView(artwork);
            TextView stateful = new TextView(activity);
            ColorStateList colors = new ColorStateList(new int[][]{
                    new int[]{android.R.attr.state_pressed}, new int[0]}, new int[]{Color.GREEN, Color.WHITE});
            stateful.setTextColor(colors);
            root.addView(stateful);
            activity.setContentView(root);
            DynamicViewTheme theme = new DynamicViewTheme(activity, root, true);
            theme.start();
            assertEquals(Color.WHITE, title.getCurrentTextColor());
            assertEquals(colors, stateful.getTextColors());
            theme.stop();
        }
    }
}
