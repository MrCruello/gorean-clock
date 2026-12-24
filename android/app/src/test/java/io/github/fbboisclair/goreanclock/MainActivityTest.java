package io.github.fbboisclair.goreanclock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.location.Location;
import android.location.LocationManager;
import android.os.SystemClock;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLocationManager;
import org.robolectric.shadows.ShadowLooper;

/** Drives the screen; no test here reaches the network. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MainActivityTest {
    private Clock clock;

    @Before
    public void fixedTime() throws Exception {
        java.lang.reflect.Field f = Clock.class.getDeclaredField("instance");
        f.setAccessible(true);
        f.set(null, null);
        clock = Clock.get(RuntimeEnvironment.getApplication());
        clock.sync = new Ntp.Sync("test", 1798134240000L, 1798134239500L, SystemClock.elapsedRealtime());
        clock.syncJob.start();
        clock.placeJob.start();
    }

    private void manual(String zone, double longitude) {
        clock.prefs.edit().putBoolean("manual", true).putString("name", "Tokyo").putString("zone", zone)
                .putLong("longitude", Double.doubleToLongBits(longitude)).apply();
    }

    private static String text(View v, int panel, int id) {
        return ((TextView) v.findViewById(panel).findViewById(id)).getText().toString();
    }

    private static void screenshot(View v, String name) throws Exception {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir = new File(System.getProperty("screenshots"));
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    @Test
    public void showsBothTimesAndSwitches() throws Exception {
        manual("Asia/Tokyo", 139.69);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        View v = c.get().getWindow().getDecorView();
        assertEquals("14", text(v, R.id.universal, R.id.ahn));
        assertEquals("31", text(v, R.id.universal, R.id.ehn));
        assertEquals("Fifth Day of the Second Hand", text(v, R.id.universal, R.id.day));
        assertEquals("Earth  2026-12-25  02:44:00", text(v, R.id.local, R.id.earth));
        screenshot(v, "zone-en");
        v.findViewById(R.id.mode).performClick();
        assertEquals("True sun time at 139.69° E", text(v, R.id.local, R.id.source));

        clock.prefs.edit().putString("language", "fr").apply();
        v = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        assertEquals("Heure solaire vraie à 139,69° E", text(v, R.id.local, R.id.source));
        assertEquals("Cinquième jour de la Deuxième Main", text(v, R.id.universal, R.id.day));
        screenshot(v, "sun-fr");
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    public void landscape() throws Exception {
        manual("Asia/Tokyo", 139.69);
        View v = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        assertEquals("14", text(v, R.id.universal, R.id.ahn));
        screenshot(v, "landscape");
    }

    @Test
    public void validatesSettings() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.findViewById(R.id.settings).performClick();
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        ((CheckBox) d.findViewById(R.id.auto)).setChecked(false);
        EditText longitude = d.findViewById(R.id.longitude), zone = d.findViewById(R.id.zone);
        View ok = d.getButton(AlertDialog.BUTTON_POSITIVE);
        for (String bad : new String[] {"", "-999", "NaN", "x"}) {
            longitude.setText(bad);
            ok.performClick();
            assertNotNull(bad, longitude.getError());
        }
        longitude.setText("139,69");
        zone.setText("Asia/Tokio");
        ok.performClick();
        assertNotNull(zone.getError());
        assertFalse(clock.manual());
        ShadowLooper.idleMainLooper();
        screenshot(d.getWindow().getDecorView(), "settings");
        zone.setText("Asia/Tokyo");
        ok.performClick();
        assertFalse(d.isShowing());
        assertTrue(clock.manual());
        assertEquals(139.69, clock.place().longitude(), 1e-9);
        assertEquals("Asia/Tokyo", clock.zone().getId());
    }

    private ShadowLocationManager phoneLocation(boolean allowed) {
        clock.placeJob.done(true);
        clock.placeJob.reset();
        clock.prefs.edit().putBoolean("sun", true).putBoolean("asked", true).apply();
        ShadowApplication app = shadowOf(RuntimeEnvironment.getApplication());
        if (allowed) app.grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION);
        ShadowLocationManager lm = shadowOf(RuntimeEnvironment.getApplication().getSystemService(LocationManager.class));
        lm.setProviderEnabled(LocationManager.NETWORK_PROVIDER, true);
        return lm;
    }

    private static Location fix(double longitude) {
        Location l = new Location(LocationManager.NETWORK_PROVIDER);
        l.setLatitude(45.5);
        l.setLongitude(longitude);
        l.setTime(System.currentTimeMillis());
        l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        return l;
    }

    @Test
    public void usesRecentPhoneLocation() {
        phoneLocation(true).setLastKnownLocation(LocationManager.NETWORK_PROVIDER, fix(-73.56));
        clock.poll();
        assertEquals(new Place("", -73.56, Place.Source.PHONE), clock.place());
    }

    @Test
    public void waitsForNewPhoneLocation() {
        ShadowLocationManager lm = phoneLocation(true);
        clock.poll();
        assertNull(clock.place());
        lm.simulateLocation(fix(2.35));
        ShadowLooper.idleMainLooper();
        assertEquals(new Place("", 2.35, Place.Source.PHONE), clock.place());
        assertFalse(clock.placeJob.running || clock.placeJob.failed);
    }

    @Test
    public void withoutPermissionReportsFailedLookup() throws Exception {
        Place.services = new String[] {"http://127.0.0.1:1/"};
        phoneLocation(false).setLastKnownLocation(LocationManager.NETWORK_PROVIDER, fix(-73.56));
        clock.poll();
        for (int i = 0; i < 100 && clock.placeJob.running; i++) {
            Thread.sleep(20);
            ShadowLooper.idleMainLooper();
        }
        assertTrue(clock.placeJob.failed);
        assertNull(clock.place());
    }

    @Test
    public void asksForLocationOnlyForSunTime() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertNull(shadowOf(a).getLastRequestedPermission());
        a.findViewById(R.id.mode).performClick();
        assertEquals(Manifest.permission.ACCESS_COARSE_LOCATION,
                shadowOf(a).getLastRequestedPermission().requestedPermissions[0]);
    }
}
