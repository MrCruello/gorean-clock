package io.github.fbboisclair.goreanclock;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The clock: local and universal Gorean time. */
public class MainActivity extends Activity {
    private static final DateTimeFormatter EARTH = DateTimeFormatter.ofPattern("yyyy-MM-dd  HH:mm:ss", Locale.ROOT);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private Clock clock;
    private boolean french;
    private AlertDialog settings;

    @Override
    protected void attachBaseContext(Context base) {
        String language = Clock.get(base).prefs.getString("language", "");
        if (!language.isEmpty()) {
            Configuration c = new Configuration(base.getResources().getConfiguration());
            c.setLocale(Locale.forLanguageTag(language));
            base = base.createConfigurationContext(c);
        }
        super.attachBaseContext(base);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        clock = Clock.get(this);
        french = getResources().getBoolean(R.bool.french);
        setTitle(R.string.app_name);
        setContentView(R.layout.main);
        findViewById(R.id.root).setOnApplyWindowInsetsListener(MainActivity::applyInsets);
        findViewById(R.id.mode).setOnClickListener(v -> toggleSun());
        findViewById(R.id.language).setOnClickListener(v -> {
            clock.prefs.edit().putString("language", french ? "en" : "fr").apply();
            recreate();
        });
        findViewById(R.id.refresh).setOnClickListener(v -> {
            clock.refresh();
            show();
        });
        findViewById(R.id.settings).setOnClickListener(v -> openSettings());
    }

    @SuppressWarnings("deprecation")
    private static WindowInsets applyInsets(View v, WindowInsets in) {
        if (Build.VERSION.SDK_INT >= 30) {
            Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
        } else {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                    in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
        }
        return in;
    }

    @Override
    protected void onResume() {
        super.onResume();
        tick();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (settings != null) settings.dismiss();
        super.onDestroy();
    }

    private void tick() {
        clock.poll();
        show();
        handler.postDelayed(tick, 150);
    }

    private void toggleSun() {
        boolean on = !clock.sunWanted();
        clock.prefs.edit().putBoolean("sun", on).apply();
        if (on && !clock.manual() && !clock.mayLocate() && !clock.prefs.getBoolean("asked", false)) {
            // Asked once. Until it is answered no other lookup starts, because this screen is paused.
            clock.prefs.edit().putBoolean("asked", true).apply();
            handler.removeCallbacks(tick);
            requestPermissions(new String[] {Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
            return;
        }
        clock.poll();
        show();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        clock.placeJob.reset();
        handler.removeCallbacks(tick);
        tick();
    }

    void show() {
        Instant now = clock.now();
        Place place = clock.place();
        boolean sun = clock.sunWanted() && place != null;
        ZoneId zone = clock.zone();
        panel(R.id.local, R.string.local,
                sun ? getString(R.string.sun_at, degrees(place.longitude())) : zone.getId().replace('_', ' '),
                sun ? Gorean.sun(place.longitude()) : Gorean.zone(zone), now);
        panel(R.id.universal, R.string.universal, getString(R.string.utc), Gorean.UNIVERSAL, now);
        text(findViewById(R.id.place), getString(R.string.place, placeStatus(place)));
        text(findViewById(R.id.sync), getString(R.string.clock, clockStatus()));
        text(findViewById(R.id.mode), getString(clock.sunWanted() ? R.string.show_zone : R.string.show_sun));
    }

    private void panel(int id, int title, String source, Gorean.Frame frame, Instant now) {
        View v = findViewById(id);
        Gorean g = new Gorean(now, frame, clock.yearOffset());
        LocalDateTime wall = frame.wall(now);
        text(v.findViewById(R.id.title), getString(title));
        text(v.findViewById(R.id.source), source);
        text(v.findViewById(R.id.ahn), Integer.toString(g.ahn));
        text(v.findViewById(R.id.ehn), String.format(Locale.ROOT, "%02d", g.ehn));
        text(v.findViewById(R.id.ihn), String.format(Locale.ROOT, "%02d", g.ihn));
        text(v.findViewById(R.id.day), g.dayText(french));
        text(v.findViewById(R.id.period), g.periodText(french));
        text(v.findViewById(R.id.year), g.yearText(french));
        text(v.findViewById(R.id.earth), getString(R.string.earth, wall.format(EARTH)));
    }

    /** Sets a text only when it changed, to avoid needless layout. */
    private static void text(TextView v, String s) {
        if (!s.contentEquals(v.getText())) v.setText(s);
    }

    private String number(String format, double v) {
        return String.format(french ? Locale.FRANCE : Locale.ROOT, format, v);
    }

    private String degrees(double longitude) {
        return number("%.2f° ", Math.abs(longitude)) + (longitude >= 0 ? "E" : french ? "O" : "W");
    }

    private String placeStatus(Place p) {
        if (!clock.sunWanted() && !clock.manual()) return getString(R.string.place_unused);
        if (p == null) return getString(clock.placeJob.failed ? R.string.place_failed : R.string.searching);
        String name = p.name().isEmpty() ? degrees(p.longitude()) : p.name();
        return switch (p.source()) {
            case PHONE -> getString(R.string.from_phone, name);
            case IP -> getString(R.string.from_ip, name);
            case MANUAL -> getString(R.string.from_user, name);
        };
    }

    private String clockStatus() {
        Ntp.Sync s = clock.sync;
        if (s == null) return getString(clock.syncJob.failed ? R.string.no_ntp : R.string.syncing);
        String time = s.time().atZone(clock.zone()).format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT));
        String r = getString(s.offsetMillis >= 0 ? R.string.synced_behind : R.string.synced_ahead,
                s.server, time, number("%.2f", Math.abs(s.offsetMillis) / 1000.0));
        return clock.syncJob.failed ? r + getString(R.string.stale) : r;
    }

    private void openSettings() {
        View v = getLayoutInflater().inflate(R.layout.settings, null);
        CheckBox auto = v.findViewById(R.id.auto);
        EditText name = v.findViewById(R.id.name), longitude = v.findViewById(R.id.longitude),
                zone = v.findViewById(R.id.zone), server = v.findViewById(R.id.server), offset = v.findViewById(R.id.offset);
        Place p = clock.place();
        if (p != null) {
            name.setText(p.name());
            longitude.setText(number("%.4f", p.longitude()));
        }
        zone.setText(clock.zone().getId());
        server.setText(clock.prefs.getString("server", ""));
        offset.setText(String.valueOf(clock.yearOffset()));
        auto.setOnCheckedChangeListener((b, on) ->
                v.findViewById(R.id.manual).setVisibility(on ? View.GONE : View.VISIBLE));
        auto.setChecked(!clock.manual());

        settings = new AlertDialog.Builder(this).setTitle(R.string.settings).setView(v)
                .setNegativeButton(android.R.string.cancel, null).setPositiveButton(android.R.string.ok, null).create();
        settings.show();
        // Set here so that an invalid value keeps the dialog open.
        Button ok = settings.getButton(AlertDialog.BUTTON_POSITIVE);
        ok.setOnClickListener(b -> {
            SharedPreferences.Editor e = clock.prefs.edit().putBoolean("manual", !auto.isChecked());
            if (!auto.isChecked()) {
                double lon = Double.NaN;
                try {
                    lon = Double.parseDouble(value(longitude).replace(',', '.'));
                } catch (NumberFormatException x) {
                    // NaN is rejected below.
                }
                if (!Place.valid(lon)) {
                    reject(longitude, R.string.bad_longitude);
                    return;
                }
                String id = value(zone);
                try {
                    if (!id.isEmpty()) ZoneId.of(id);
                } catch (DateTimeException x) {
                    reject(zone, R.string.bad_zone);
                    return;
                }
                e.putString("name", value(name)).putLong("longitude", Double.doubleToLongBits(lon)).putString("zone", id);
            }
            int years = -1;
            try {
                years = Integer.parseInt(value(offset));
            } catch (NumberFormatException x) {
                // -1 is rejected below.
            }
            if (years < 0 || years > 99999) {
                reject(offset, R.string.bad_offset);
                return;
            }
            e.putInt("yearOffset", years).putString("server", value(server)).apply();
            settings.dismiss();
            clock.refresh();
            show();
        });
    }

    private static String value(EditText t) {
        return t.getText().toString().trim();
    }

    private void reject(EditText field, int message) {
        field.setError(getString(message));
        field.requestFocus();
    }
}
