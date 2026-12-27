package io.github.fbboisclair.goreanclock;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** Time, place and the texts shown. Used on one thread only, which `post` runs tasks on. */
final class State {
    private static final long MINUTE = 60_000_000_000L;
    private static final DateTimeFormatter EARTH = DateTimeFormatter.ofPattern("yyyy-MM-dd  HH:mm:ss", Locale.ROOT);
    private static final DateTimeFormatter MINUTES = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    /** A background request that repeats. */
    private static final class Job {
        boolean running, failed, never = true;
        long last;

        boolean due(long every) {
            return !running && (never || System.nanoTime() - last >= (failed ? MINUTE : every));
        }
    }

    record Panel(String title, String source, String ahn, String ehn, String ihn, String day, String period,
            String year, String earth) {}

    record View(Panel local, Panel universal, String place, String clock, boolean canSun, boolean sun) {}

    final Settings settings;
    private final Executor post;
    private final Consumer<IOException> saveFailed;
    private final Job syncJob = new Job(), placeJob = new Job();
    private Ntp.Sync sync; // null until a server has answered
    private Place found; // this run's automatic place, or null
    private long lastWall, lastNanos;

    State(Settings settings, Executor post, Consumer<IOException> saveFailed) {
        this.settings = settings;
        this.post = post;
        this.saveFailed = saveFailed;
        lastWall = System.currentTimeMillis();
        lastNanos = System.nanoTime();
    }

    String text(Texts t) {
        return t.in(settings.french);
    }

    void save() {
        try {
            settings.save();
        } catch (IOException e) {
            saveFailed.accept(e);
        }
    }

    void refresh() {
        syncJob.never = placeJob.never = true;
        poll();
    }

    private <T> void run(Job job, Callable<T> work, Consumer<T> use) {
        job.running = true;
        job.never = false;
        job.last = System.nanoTime();
        Thread t = new Thread(() -> {
            T result = null;
            try {
                result = work.call();
            } catch (Exception e) {
                // Shown to the user through job.failed.
            }
            T r = result;
            post.execute(() -> {
                job.running = false;
                job.failed = r == null;
                if (r != null) use.accept(r);
            });
        }, "network");
        t.setDaemon(true);
        t.start();
    }

    /** Starts the background requests that are due. Call it often. */
    void poll() {
        checkSleep(System.currentTimeMillis(), System.nanoTime());
        if (syncJob.due(60 * MINUTE)) {
            List<String> servers = new ArrayList<>(Ntp.SERVERS);
            if (!settings.server.isEmpty()) servers.add(0, settings.server);
            run(syncJob, () -> Ntp.queryAny(servers), s -> sync = s);
        }
        if (!settings.manual && placeJob.due(360 * MINUTE)) {
            List<String> urls = settings.locationUrl.isEmpty() ? Place.SERVICES : List.of(settings.locationUrl);
            run(placeJob, () -> Place.fromIp(urls), p -> {
                found = p;
                if (!p.equals(settings.cached)) {
                    settings.cached = p;
                    save();
                }
            });
        }
    }

    /**
     * On some systems nanoTime stops while the computer sleeps, which makes the measurement late.
     * The two clocks then disagree, so ask again and use the computer clock until the answer.
     */
    void checkSleep(long wall, long nanos) {
        long drift = wall - lastWall - (nanos - lastNanos) / 1_000_000;
        lastWall = wall;
        lastNanos = nanos;
        if (Math.abs(drift) > 2000) {
            sync = null;
            syncJob.never = true;
        }
    }

    /** Uses a measurement made elsewhere. */
    void setSync(Ntp.Sync s) {
        sync = s;
    }

    boolean synced() {
        return sync != null;
    }

    /** The place in use, or null. */
    Place place() {
        return settings.manual ? settings.own : found != null ? found : settings.cached;
    }

    View view() {
        Instant now = sync == null ? Instant.now() : sync.now();
        Place p = place();
        boolean sun = settings.sun && p != null;
        Gorean.Frame frame = Gorean.zone(ZoneId.systemDefault());
        String source = text(Texts.OWN_ZONE);
        if (sun) {
            frame = Gorean.sun(p.longitude());
            source = String.format(text(Texts.SUN), degrees(p.longitude()));
        } else if (p != null && !p.zone().isEmpty()) {
            frame = Gorean.zone(ZoneId.of(p.zone()));
            source = p.zone().replace('_', ' ');
        }
        return new View(panel(now, Texts.LOCAL, source, frame),
                panel(now, Texts.UNIVERSAL, text(Texts.UTC), Gorean.UNIVERSAL),
                text(Texts.PLACE) + placeStatus(p), text(Texts.CLOCK) + clockStatus(), p != null, sun);
    }

    private Panel panel(Instant now, Texts title, String source, Gorean.Frame frame) {
        Gorean g = new Gorean(now, frame, settings.yearOffset);
        boolean f = settings.french;
        return new Panel(text(title), source, "" + g.ahn, two(g.ehn), two(g.ihn), g.dayText(f), g.periodText(f),
                g.yearText(f), text(Texts.EARTH) + "  " + frame.wall(now).format(EARTH));
    }

    private static String two(int n) {
        return n < 10 ? "0" + n : "" + n;
    }

    private String decimal(double v) {
        String s = String.format(Locale.ROOT, "%.2f", v);
        return settings.french ? s.replace('.', ',') : s;
    }

    private String degrees(double longitude) {
        return decimal(Math.abs(longitude)) + "° " + (longitude >= 0 ? "E" : settings.french ? "O" : "W");
    }

    private String placeStatus(Place p) {
        if (p == null) return text(placeJob.failed ? Texts.NO_PLACE : Texts.SEARCHING);
        Texts t = settings.manual ? Texts.MANUAL : found != null ? Texts.AUTO : Texts.CACHED;
        return String.format(text(t), p.name().isEmpty() ? degrees(p.longitude()) : p.name());
    }

    private String clockStatus() {
        if (sync == null) return text(syncJob.failed ? Texts.NO_NTP : Texts.SYNCING);
        return String.format(text(Texts.SYNCED), sync.server(),
                sync.time().atZone(ZoneId.systemDefault()).format(MINUTES),
                decimal(Math.abs(sync.offset()) / 1000.0), text(sync.offset() < 0 ? Texts.AHEAD : Texts.BEHIND))
                + (syncJob.failed ? text(Texts.STALE) : "");
    }
}
