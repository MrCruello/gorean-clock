package io.github.fbboisclair.goreanclock;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Tests without a library. Any failure ends the run with an error. */
final class Tests {
    interface Code {
        void run() throws Exception;
    }

    static void equal(Object want, Object got) {
        if (!want.equals(got)) throw new AssertionError("wanted <" + want + "> but got <" + got + ">");
    }

    static void fails(Class<? extends Exception> type, Code c) {
        try {
            c.run();
        } catch (Exception e) {
            if (type.isInstance(e)) return;
            throw new AssertionError(e);
        }
        throw new AssertionError("no " + type.getSimpleName());
    }

    public static void main(String[] args) throws Exception {
        golden(Path.of(args[0]));
        ntp();
        places();
        settings();
        state();
        System.out.println("all Java tests passed");
    }

    static Gorean.Frame frame(String name) {
        if (name.equals("utc")) return Gorean.UNIVERSAL;
        String arg = name.substring(name.indexOf(':') + 1);
        return name.startsWith("sun:") ? Gorean.sun(Double.parseDouble(arg)) : Gorean.zone(ZoneId.of(arg));
    }

    static void golden(Path file) throws Exception {
        List<String> lines = Files.readAllLines(file);
        equal(996, lines.size());
        for (String line : lines.subList(1, lines.size())) {
            String[] f = line.split("\t");
            Gorean g = new Gorean(Instant.ofEpochMilli(Long.parseLong(f[0])), frame(f[1]), 8150);
            equal(f[2] + f[3] + f[4], g.clock() + g.dateText(false) + g.dateText(true));
        }
    }

    /** Answers one request with a time that is ahead by the given milliseconds. */
    static String fakeServer(long ahead, Consumer<ByteBuffer> change) throws IOException {
        DatagramSocket socket = new DatagramSocket(0, InetAddress.getLoopbackAddress());
        Thread t = new Thread(() -> {
            try (socket) {
                DatagramPacket p = new DatagramPacket(new byte[48], 48);
                socket.receive(p);
                ByteBuffer req = ByteBuffer.wrap(p.getData().clone());
                ByteBuffer r = ByteBuffer.allocate(48);
                r.put(0, (byte) (4 << 3 | 4)).put(1, (byte) 2).putLong(24, req.getLong(40));
                long ms = System.currentTimeMillis() + ahead;
                long stamp = (ms / 1000 + 2208988800L) << 32 | (ms % 1000 << 32) / 1000;
                r.putLong(32, stamp).putLong(40, stamp);
                change.accept(r);
                socket.send(new DatagramPacket(r.array(), 48, p.getSocketAddress()));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        t.setDaemon(true);
        t.start();
        return "127.0.0.1:" + socket.getLocalPort();
    }

    static void near(long want, long got) {
        if (Math.abs(want - got) > 100) throw new AssertionError("wanted about " + want + " but got " + got);
    }

    static void ntp() throws Exception {
        Ntp.timeoutMillis = 500;
        Ntp.Sync s = Ntp.query(fakeServer(90_000, r -> {}));
        near(90_000, s.offset());
        near(System.currentTimeMillis() + 90_000, s.now().toEpochMilli());
        fails(IOException.class, () -> Ntp.query(fakeServer(0, r -> r.putLong(24, 1))));
        fails(IOException.class, () -> Ntp.query(fakeServer(0, r -> r.put(0, (byte) (0xc0 | 4 << 3 | 4)))));
        fails(IOException.class, () -> Ntp.query(fakeServer(0, r -> r.put(1, (byte) 0))));
        // A name with a wrong port, then a server that works.
        near(-5000, Ntp.queryAny(List.of("127.0.0.1:x", "127.0.0.1:1", fakeServer(-5000, r -> {}))).offset());
    }

    static final String WHOIS = "{\"success\":true,\"city\":\"Qu\\u00e9bec\",\"country\":\"Canada\",\"latitude\":46.8,"
            + "\"longitude\":-71.21,\"timezone\":{\"id\":\"America\\/Toronto\"}}";

    static void places() {
        equal(new Place("Québec, Canada", -71.21, "America/Toronto"), Place.parse(WHOIS));
        equal(new Place("Paris, France", 2.35, "Europe/Paris"), Place.parse(
                "{\"cityName\":\"Paris\",\"countryName\":\"France\",\"latitude\":48.85,\"longitude\":2.35,\"timeZones\":[\"Europe/Paris\"]}"));
        equal(new Place("Canada", -71.0, ""), Place.parse(
                "{\"cityName\":\"\",\"countryName\":\"Canada\",\"latitude\":46,\"longitude\":-71,\"timeZones\":[\"a\",\"b\"]}"));
        equal("", Place.parse("{\"latitude\":1,\"longitude\":1,\"timezone\":{\"id\":\"Not/AZone\"}}").zone());
        for (String bad : List.of("", "[]", "{", "{\"success\":false,\"latitude\":1,\"longitude\":1}",
                "{\"latitude\":0,\"longitude\":0}", "{\"latitude\":1,\"longitude\":181}", "{\"latitude\":\"1\",\"longitude\":1}",
                "{\"latitude\":1}", "{\"a\":\"\\u12\"}", "[".repeat(100_000), "{} x")) {
            fails(IllegalArgumentException.class, () -> Place.parse(bad));
        }
    }

    static void settings() throws Exception {
        Path file = Files.createTempDirectory("gorean").resolve("new").resolve("java.properties");
        Settings a = new Settings(file, false);
        a.load(); // missing: defaults
        equal(8150, a.yearOffset);
        a.french = a.sun = a.manual = true;
        a.own = new Place("Île d'Orléans", -70.9, "America/Toronto");
        a.cached = new Place("Paris", 2.35, "");
        a.server = "ntp.example";
        a.yearOffset = 8151;
        a.save();
        a.save();
        Settings b = new Settings(file, false);
        b.load();
        equal(List.of(true, true, true, a.own, a.cached, "ntp.example", 8151),
                List.of(b.french, b.sun, b.manual, b.own, b.cached, b.server, b.yearOffset));
        for (String bad : List.of("yearOffset=x", "own.longitude=500", "a=\\u12")) {
            Files.writeString(file, bad);
            Settings c = new Settings(file, false);
            fails(IOException.class, c::load);
            equal(8150, c.yearOffset);
        }
    }

    static void state() throws Exception {
        HttpServer web = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        web.createContext("/", x -> {
            byte[] b = WHOIS.getBytes("UTF-8");
            x.sendResponseHeaders(200, b.length);
            x.getResponseBody().write(b);
            x.close();
        });
        web.start();
        Settings s = new Settings(Files.createTempDirectory("gorean").resolve("java.properties"), false);
        s.locationUrl = "http://127.0.0.1:" + web.getAddress().getPort() + "/";
        s.server = fakeServer(3000, r -> {});
        var tasks = new LinkedBlockingQueue<Runnable>();
        State st = new State(s, tasks::add, e -> {
            throw new AssertionError(e);
        });
        equal("Location: searching...", st.view().place());
        equal(false, st.view().canSun());
        st.poll();
        for (int i = 0; i < 2; i++) tasks.poll(5, TimeUnit.SECONDS).run();
        State.View v = st.view();
        equal("Location: Québec, Canada (from IP address)", v.place());
        equal("America/Toronto", v.local().source());
        if (!v.clock().matches("Clock: 127.0.0.1:\\d+ at \\d\\d:\\d\\d, computer clock is (3.00|2.9\\d|3.0\\d) s behind")) {
            throw new AssertionError(v.clock());
        }
        s.sun = s.french = true;
        equal("Heure solaire vraie à 71,21° O", st.view().local().source());

        // A computer that slept for an hour while nanoTime stood still.
        st.checkSleep(System.currentTimeMillis(), System.nanoTime());
        equal(true, st.synced());
        st.checkSleep(System.currentTimeMillis() + 3_600_000, System.nanoTime());
        equal(false, st.synced());
        web.stop(0);

        // The saved place is used at the next start, before any answer.
        Settings again = new Settings(Path.of("unused"), false);
        again.cached = s.cached;
        equal("Location: Québec, Canada (last known)", new State(again, tasks::add, e -> {}).view().place());
    }
}
