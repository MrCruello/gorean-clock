package io.github.fbboisclair.goreanclock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlarmManager;
import android.app.Application;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.time.Instant;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlarmManager;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ClockWidgetTest {
    private Application app;
    private Clock clock;
    private AppWidgetManager manager;
    private AlarmManager alarms;

    @Before
    public void fixedTime() throws Exception {
        java.lang.reflect.Field f = Clock.class.getDeclaredField("instance");
        f.setAccessible(true);
        f.set(null, null);
        app = RuntimeEnvironment.getApplication();
        clock = Clock.get(app);
        clock.sync = new Ntp.Sync("test", 1798134240000L, 1798134240000L, SystemClock.elapsedRealtime());
        clock.prefs.edit().putBoolean("manual", true).putString("zone", "Asia/Tokyo")
                .putLong("longitude", Double.doubleToLongBits(139.69)).apply();
        manager = AppWidgetManager.getInstance(app);
        alarms = app.getSystemService(AlarmManager.class);
        ShadowAlarmManager.setCanScheduleExactAlarms(true);
    }

    private int create(int width) {
        int id = shadowOf(manager).createWidget(ClockWidget.class, R.layout.widget);
        resize(id, width);
        return id;
    }

    private void resize(int id, int width) {
        Bundle b = new Bundle();
        b.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width);
        manager.updateAppWidgetOptions(id, b);
        ClockWidget.updateAll(app);
    }

    private ViewGroup view(int id) {
        return (ViewGroup) shadowOf(manager).getViewFor(id).findViewById(R.id.widget);
    }

    private static String text(View panel, int id) {
        return ((TextView) panel.findViewById(id)).getText().toString();
    }

    private void screenshot(View v, int widthDp, int heightDp, String name) throws Exception {
        float d = app.getResources().getDisplayMetrics().density;
        int w = (int) (widthDp * d), h = (int) (heightDp * d);
        for (int i = 0; i < 2; i++) { // text sizes settle on the second pass
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            v.layout(0, 0, w, h);
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        assertTextFits((ViewGroup) v);
        File dir = new File(System.getProperty("screenshots"));
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    @Test
    public void showsBothTimesWhenWide() throws Exception {
        ViewGroup v = view(create(320));
        assertEquals(2, v.getChildCount());
        assertEquals("2", text(v.getChildAt(0), R.id.ahn));
        assertEquals("11", text(v.getChildAt(0), R.id.ehn));
        assertEquals("First Day of the Third Hand of Se'Var, 10,176 Contasta Ar", text(v.getChildAt(0), R.id.day));
        assertEquals("14", text(v.getChildAt(1), R.id.ahn));
        assertEquals("31", text(v.getChildAt(1), R.id.ehn));
        screenshot(v, 320, 110, "widget-wide");
        assertTrue(v.performClick());
        assertEquals(MainActivity.class.getName(), shadowOf(app).getNextStartedActivity().getComponent().getClassName());
    }

    @Test
    public void showsLocalTimeWhenNarrow() throws Exception {
        clock.prefs.edit().putString("language", "fr").putBoolean("sun", true).apply();
        int id = create(150);
        ViewGroup v = view(id);
        assertEquals(1, v.getChildCount());
        assertEquals("21", text(v.getChildAt(0), R.id.ehn)); // sun time
        assertEquals("Premier jour de la Troisième Main de Se'Var, 10\u00a0176 Contasta Ar", text(v.getChildAt(0), R.id.day));
        screenshot(v, 130, 110, "widget-narrow");
        resize(id, 260);
        assertEquals(2, view(id).getChildCount());
        screenshot(view(id), 260, 110, "widget-french");
    }

    @Test
    public void redrawsAtTheNextEhn() {
        create(320);
        ShadowAlarmManager.ScheduledAlarm a = shadowOf(alarms).peekNextScheduledAlarm();
        assertEquals(AlarmManager.RTC, a.getType()); // does not wake the phone
        // 17:44:00 is 12 s into its Ehn in UTC, and 9 whole hours are 300 Ehn.
        assertEquals(System.currentTimeMillis() + 96_000, a.getTriggerAtMs(), 1000);

        shadowOf(alarms).getScheduledAlarms().clear();
        new ClockWidget().onReceive(app, new Intent(ClockWidget.TICK));
        assertEquals(1, shadowOf(alarms).getScheduledAlarms().size());
        new ClockWidget().onDisabled(app);
        assertTrue(shadowOf(alarms).getScheduledAlarms().isEmpty());
    }

    @Test
    public void waitEndsInTheNextEhn() {
        for (Gorean.Frame f : new Gorean.Frame[] {Gorean.UNIVERSAL, Gorean.sun(-73.56)}) {
            for (long t = 1798134240000L; t < 1798134240000L + 86_400_000; t += 7_777_777) {
                Instant now = Instant.ofEpochMilli(t);
                long wait = ClockWidget.untilNextEhn(f, now);
                int ehn = new Gorean(now, f, 0).ehn;
                assertEquals(ehn, new Gorean(now.plusMillis(wait - 200), f, 0).ehn);
                assertEquals((ehn + 1) % 40, new Gorean(now.plusMillis(wait), f, 0).ehn);
            }
        }
    }

    @Test
    public void showsNoSampleTimeBeforeTheFirstUpdate() {
        ViewGroup v = (ViewGroup) android.view.LayoutInflater.from(app).inflate(R.layout.widget, null);
        assertEquals(0, v.getChildCount());
    }

    /** The whole date and time must fit in the panel. */
    private static void assertTextFits(ViewGroup widget) {
        for (int i = 0; i < widget.getChildCount(); i++) {
            TextView day = widget.getChildAt(i).findViewById(R.id.day);
            assertTrue(day.getLayout().getHeight() <= day.getHeight());
            ViewGroup time = (ViewGroup) widget.getChildAt(i).findViewById(R.id.ahn).getParent();
            for (int j = 0; j < time.getChildCount(); j++) {
                TextView t = (TextView) time.getChildAt(j);
                assertTrue(t.getPaint().measureText(t.getText().toString()) <= t.getWidth());
            }
        }
    }

    @Test
    public void nothingHappensWithoutWidgets() {
        ClockWidget.updateAll(app);
        assertNull(shadowOf(alarms).peekNextScheduledAlarm());
    }

    @Test
    public void remembersTheLastPlace() {
        clock.prefs.edit().putBoolean("manual", false).putBoolean("sun", true).putString("lastName", "Paris")
                .putLong("lastLongitude", Double.doubleToLongBits(2.35)).apply();
        assertEquals(new Place("Paris", 2.35, Place.Source.LAST_KNOWN), clock.place());
    }
}
