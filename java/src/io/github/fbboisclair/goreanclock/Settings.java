package io.github.fbboisclair.goreanclock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

/** The user's settings, in a properties file. */
final class Settings {
    boolean french, sun, manual;
    Place own = new Place("", 0, ""); // used when manual is set
    Place cached; // last automatic result, or null
    String server = ""; // empty uses the default servers
    int yearOffset = Gorean.DEFAULT_YEAR_OFFSET;
    String locationUrl = ""; // replaces the lookup services; it has no control in the window
    private final Path file;

    /** Starts with the defaults. */
    Settings(Path file, boolean french) {
        this.file = file;
        this.french = french;
    }

    static Path defaultFile() {
        String os = System.getProperty("os.name"), home = System.getProperty("user.home");
        String windows = System.getenv("APPDATA"), linux = System.getenv("XDG_CONFIG_HOME");
        Path dir = os.startsWith("Windows") && windows != null ? Path.of(windows)
                : os.startsWith("Mac") ? Path.of(home, "Library", "Application Support")
                : linux != null && !linux.isEmpty() ? Path.of(linux) : Path.of(home, ".config");
        return dir.resolve("GoreanClock").resolve("java.properties");
    }

    /** A missing file keeps the defaults. A damaged one changes nothing and throws. */
    void load() throws IOException {
        if (!Files.exists(file)) return;
        Properties p = new Properties();
        try (var in = Files.newBufferedReader(file)) {
            p.load(in);
            int offset = Integer.parseInt(p.getProperty("yearOffset", "" + yearOffset));
            Place o = place(p, "own"), c = place(p, "cached");
            french = p.getProperty("language", french ? "fr" : "en").equals("fr");
            sun = Boolean.parseBoolean(p.getProperty("sun"));
            manual = o != null && Boolean.parseBoolean(p.getProperty("manual"));
            if (o != null) own = o;
            cached = c;
            server = p.getProperty("server", "");
            locationUrl = p.getProperty("locationUrl", "");
            yearOffset = offset;
        } catch (IllegalArgumentException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    private static Place place(Properties p, String key) {
        String lon = p.getProperty(key + ".longitude");
        if (lon == null) return null;
        double d = Double.parseDouble(lon);
        if (!Place.valid(d)) throw new IllegalArgumentException("longitude " + lon);
        String zone = p.getProperty(key + ".zone", "");
        return new Place(p.getProperty(key + ".name", ""), d, Place.validZone(zone) ? zone : "");
    }

    private static void put(Properties p, String key, Place v) {
        p.setProperty(key + ".name", v.name());
        p.setProperty(key + ".longitude", "" + v.longitude());
        p.setProperty(key + ".zone", v.zone());
    }

    /** Writes a temporary file first, so that an interrupted write damages nothing. */
    void save() throws IOException {
        Properties p = new Properties();
        p.setProperty("language", french ? "fr" : "en");
        p.setProperty("sun", "" + sun);
        p.setProperty("manual", "" + manual);
        put(p, "own", own);
        if (cached != null) put(p, "cached", cached);
        p.setProperty("server", server);
        p.setProperty("yearOffset", "" + yearOffset);
        if (!locationUrl.isEmpty()) p.setProperty("locationUrl", locationUrl);
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling("java.properties.tmp");
        try (var out = Files.newBufferedWriter(tmp)) {
            p.store(out, null);
        }
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
