package io.github.fbboisclair.goreanclock;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;

/** A minimal SNTP client (RFC 4330) that only reads the time. */
final class Ntp {
    static final List<String> SERVERS = List.of("pool.ntp.org", "time.windows.com", "time.cloudflare.com");
    private static final long UNIX_TO_NTP = 2208988800L;
    static int timeoutMillis = 4000;

    /**
     * A successful measurement.
     *
     * @param time   true time of the measurement
     * @param offset true time minus computer clock, in milliseconds
     * @param nanos  System.nanoTime() of the measurement
     */
    record Sync(String server, Instant time, long offset, long nanos) {
        /** Not affected by later changes to the computer's clock. */
        Instant now() {
            return time.plusNanos(System.nanoTime() - nanos);
        }
    }

    private Ntp() {}

    static Sync queryAny(List<String> servers) throws IOException {
        IOException last = new IOException("no server");
        for (String s : servers) {
            try {
                return query(s);
            } catch (IOException | IllegalArgumentException e) {
                last = new IOException(s, e);
            }
        }
        throw last;
    }

    /** Asks one server, given as host or host:port. */
    static Sync query(String server) throws IOException {
        String host = server;
        int port = 123;
        int colon = server.lastIndexOf(':');
        if (colon > 0 && colon == server.indexOf(':')) {
            host = server.substring(0, colon);
            port = Integer.parseInt(server.substring(colon + 1));
        }
        ByteBuffer req = ByteBuffer.allocate(48);
        req.put(0, (byte) (4 << 3 | 3)); // version 4, client
        req.putLong(40, new SecureRandom().nextLong()); // identifies our reply
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(timeoutMillis);
            socket.connect(InetAddress.getByName(host), port);
            long sent = System.nanoTime();
            socket.send(new DatagramPacket(req.array(), 48));
            DatagramPacket packet = new DatagramPacket(new byte[512], 512);
            socket.receive(packet);
            long received = System.nanoTime();
            long computer = System.currentTimeMillis();
            ByteBuffer r = ByteBuffer.wrap(packet.getData(), 0, packet.getLength());
            validate(req, r);
            long t2 = millis(r, 32), t3 = millis(r, 40);
            // The reply left at t3 and travelled for half of the time not spent in the server.
            long delay = Math.max(0, (received - sent) / 1_000_000 - (t3 - t2));
            long time = t3 + delay / 2;
            return new Sync(server, Instant.ofEpochMilli(time), time - computer, received);
        }
    }

    private static void validate(ByteBuffer req, ByteBuffer r) throws IOException {
        if (r.limit() < 48
                || (r.get(0) & 7) != 4 // not a server reply
                || r.getLong(24) != req.getLong(40) // not a reply to our request
                || (r.get(0) & 0xc0) == 0xc0 // server clock not synchronized
                || r.get(1) < 1 || r.get(1) > 15 // stratum
                || r.getLong(32) == 0 || r.getLong(40) == 0) {
            throw new IOException("invalid NTP reply");
        }
    }

    private static long millis(ByteBuffer b, int at) {
        long sec = b.getInt(at) & 0xffffffffL;
        if (sec < 1L << 31) sec += 1L << 32; // era 1, from 2036
        long frac = b.getInt(at + 4) & 0xffffffffL;
        return (sec - UNIX_TO_NTP) * 1000 + (frac * 1000 >> 32);
    }
}
