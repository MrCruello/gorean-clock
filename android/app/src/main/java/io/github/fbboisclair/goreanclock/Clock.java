package io.github.fbboisclair.goreanclock;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Settings, time and place. Used on the main thread only, and outlives screen rotations. */
final class Clock {
    private static final long SYNC_EVERY = 3_600_000, LOCATE_EVERY = 6 * 3_600_000, RETRY_EVERY = 60_000;
    private static final long FIX_TIMEOUT = 15_000;
    private static Clock instance;

    static Clock get(Context c) {
        if (instance == null) instance = new Clock(c.getApplicationContext());
        return instance;
    }

    /** The context in the language chosen in the app, which may differ from the phone's. */
    static Context localized(Context base) {
        String language = get(base).prefs.getString("language", "");
        if (language.isEmpty()) return base;
        Configuration c = new Configuration(base.getResources().getConfiguration());
        c.setLocale(Locale.forLanguageTag(language));
        return base.createConfigurationContext(c);
    }

    /** A background request that repeats. */
    static final class Job {
        boolean running, failed;
        private Long last;

        boolean due(long every) {
            return !running && (last == null || SystemClock.elapsedRealtime() - last >= (failed ? RETRY_EVERY : every));
        }

        void start() {
            running = true;
            last = SystemClock.elapsedRealtime();
        }

        void done(boolean ok) {
            running = false;
            failed = !ok;
        }

        void reset() {
            last = null;
        }
    }

    final SharedPreferences prefs;
    final Job syncJob = new Job(), placeJob = new Job();
    Ntp.Sync sync; // null until a server has answered
    private Place found; // this run's automatic place
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService network = Executors.newFixedThreadPool(2);

    private Clock(Context c) {
        context = c;
        prefs = c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    boolean sunWanted() {
        return prefs.getBoolean("sun", false);
    }

    boolean manual() {
        return prefs.getBoolean("manual", false);
    }

    int yearOffset() {
        return prefs.getInt("yearOffset", Gorean.DEFAULT_YEAR_OFFSET);
    }

    /** The zone chosen by the user, or the phone's. */
    ZoneId zone() {
        if (manual()) {
            try {
                String id = prefs.getString("zone", "");
                if (!id.isEmpty()) return ZoneId.of(id);
            } catch (DateTimeException e) {
                // The phone no longer knows this zone.
            }
        }
        return ZoneId.systemDefault();
    }

    /** The place in use for sun time, or null. */
    Place place() {
        if (manual()) {
            return new Place(prefs.getString("name", ""), Double.longBitsToDouble(prefs.getLong("longitude", 0)),
                    Place.Source.MANUAL);
        }
        if (found == null && prefs.contains("lastLongitude")) {
            return new Place(prefs.getString("lastName", ""),
                    Double.longBitsToDouble(prefs.getLong("lastLongitude", 0)), Place.Source.LAST_KNOWN);
        }
        return found;
    }

    /** Remembers an automatic place, so that the widget has it when the app is not running. */
    private void setFound(Place p) {
        found = p;
        prefs.edit().putString("lastName", p.name())
                .putLong("lastLongitude", Double.doubleToLongBits(p.longitude())).apply();
        ClockWidget.updateAll(context);
    }

    /** Local time as the user wants it: sun time if chosen and possible, else zone time. */
    Gorean.Frame localFrame() {
        Place p = place();
        return sunWanted() && p != null ? Gorean.sun(p.longitude()) : Gorean.zone(zone());
    }

    Instant now() {
        return sync == null ? Instant.now() : sync.now();
    }

    boolean mayLocate() {
        return context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    void refresh() {
        syncJob.reset();
        placeJob.reset();
        poll();
    }

    /** Starts the background requests that are due. A place is only looked up for sun time. */
    void poll() {
        if (syncJob.due(SYNC_EVERY)) {
            syncJob.start();
            List<String> servers = new ArrayList<>(Ntp.SERVERS);
            String own = prefs.getString("server", "");
            if (!own.isEmpty()) servers.add(0, own);
            network.execute(() -> {
                Ntp.Sync s = null;
                try {
                    s = Ntp.queryAny(servers);
                } catch (Exception e) {
                    // Shown to the user through syncJob.failed.
                }
                Ntp.Sync result = s;
                main.post(() -> {
                    if (result != null) sync = result;
                    syncJob.done(result != null);
                });
            });
        }
        if (sunWanted() && !manual() && placeJob.due(LOCATE_EVERY)) {
            placeJob.start();
            if (!mayLocate() || !locateByPhone()) locateByIp();
        }
    }

    private void locateByIp() {
        network.execute(() -> {
            Place p = null;
            try {
                p = Place.fromIp();
            } catch (Exception e) {
                // Shown to the user through placeJob.failed.
            }
            Place result = p;
            main.post(() -> {
                if (result != null) setFound(result);
                placeJob.done(result != null);
            });
        });
    }

    private void useFix(Location l) {
        setFound(new Place("", l.getLongitude(), Place.Source.PHONE));
        placeJob.done(true);
    }

    /** Returns false if the phone cannot give a location; otherwise finishes placeJob later. */
    @SuppressWarnings("deprecation") // the replacement needs Android 11
    private boolean locateByPhone() {
        LocationManager lm = context.getSystemService(LocationManager.class);
        if (lm == null) return false;
        try {
            List<String> usable = new ArrayList<>();
            for (String p : lm.getProviders(true)) {
                // Approximate permission does not cover GPS before Android 12.
                if (p.equals(LocationManager.GPS_PROVIDER)) continue;
                Location l = lm.getLastKnownLocation(p);
                if (l != null && SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos() < 3_600_000_000_000L) {
                    useFix(l);
                    return true;
                }
                if (!p.equals(LocationManager.PASSIVE_PROVIDER)) usable.add(p);
            }
            if (usable.isEmpty()) return false;
            LocationListener listener = new LocationListener() {
                @Override
                public void onLocationChanged(Location l) {
                    main.removeCallbacksAndMessages(this);
                    lm.removeUpdates(this);
                    useFix(l);
                }

                // These have no default implementation before Android 11.
                @Override
                public void onStatusChanged(String p, int s, Bundle b) {}

                @Override
                public void onProviderEnabled(String p) {}

                @Override
                public void onProviderDisabled(String p) {}
            };
            String best = usable.contains(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : usable.get(0);
            lm.requestSingleUpdate(best, listener, Looper.getMainLooper());
            main.postAtTime(() -> {
                lm.removeUpdates(listener);
                locateByIp();
            }, listener, android.os.SystemClock.uptimeMillis() + FIX_TIMEOUT);
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            return false;
        }
    }
}
