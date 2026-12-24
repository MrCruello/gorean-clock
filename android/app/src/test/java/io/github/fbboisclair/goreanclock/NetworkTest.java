package io.github.fbboisclair.goreanclock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.function.Consumer;
import org.json.JSONException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class NetworkTest {
    private DatagramSocket server;

    @Before
    public void shortTimeout() {
        Ntp.timeoutMillis = 300;
    }

    @After
    public void close() {
        if (server != null) server.close();
    }

    /** Starts a server that reports the given time; alter edits the reply, and null means no reply. */
    private String serve(long millis, Consumer<ByteBuffer> alter) throws IOException {
        DatagramSocket s = server = new DatagramSocket(0, InetAddress.getLoopbackAddress());
        new Thread(() -> {
            try {
                while (true) {
                    DatagramPacket p = new DatagramPacket(new byte[48], 48);
                    s.receive(p);
                    if (alter == null) continue;
                    ByteBuffer r = ByteBuffer.allocate(48);
                    r.put(0, (byte) (4 << 3 | 4)).put(1, (byte) 2).putLong(24, ByteBuffer.wrap(p.getData()).getLong(40));
                    for (int at : new int[] {32, 40}) {
                        r.putInt(at, (int) (millis / 1000 + 2208988800L));
                        r.putInt(at + 4, (int) (((millis % 1000) << 32) / 1000 + 1));
                    }
                    alter.accept(r);
                    s.send(new DatagramPacket(r.array(), 48, p.getSocketAddress()));
                }
            } catch (IOException e) {
                // The test closed the socket.
            }
        }).start();
        return "127.0.0.1:" + s.getLocalPort();
    }

    @Test
    public void readsTime() throws Exception {
        for (long t : new long[] {1798134240123L, 2100000000500L}) { // the second is after the 2036 rollover
            assertEquals(t, Ntp.query(serve(t, r -> {})).time().toEpochMilli(), 1);
            server.close();
        }
    }

    @Test
    public void rejectsBadReplies() throws Exception {
        for (Consumer<ByteBuffer> bad : List.<Consumer<ByteBuffer>>of(
                r -> r.put(0, (byte) 0xe4), r -> r.put(1, (byte) 0), r -> r.put(24, (byte) ~r.get(24)),
                r -> r.put(0, (byte) 0x23), r -> r.putLong(40, 0))) {
            String s = serve(1798134240123L, bad);
            assertThrows(IOException.class, () -> Ntp.query(s));
            server.close();
        }
    }

    @Test
    public void fallsBack() throws Exception {
        String silent = serve(0, null);
        DatagramSocket first = server;
        String good = serve(1798134240123L, r -> {});
        assertEquals(good, Ntp.queryAny(List.of("127.0.0.1:notaport", "127.0.0.1:99999", silent, good)).server);
        first.close();
    }

    @Test
    public void parsesBothLocationServices() throws Exception {
        assertEquals(new Place("Montréal, Canada", -73.56, Place.Source.IP), Place.parse(
                "{\"success\":true,\"city\":\"Montréal\",\"country\":\"Canada\",\"latitude\":45.5,\"longitude\":-73.56}"));
        assertEquals(new Place("Paris, France", 2.3, Place.Source.IP), Place.parse(
                "{\"cityName\":\"Paris\",\"countryName\":\"France\",\"latitude\":48.8,\"longitude\":2.3,\"timeZones\":[]}"));
        for (String bad : new String[] {"<html>", "{}", "{\"success\":false,\"latitude\":1,\"longitude\":1}",
                "{\"latitude\":1,\"longitude\":999}", "{\"latitude\":0,\"longitude\":0}"}) {
            assertThrows(bad, JSONException.class, () -> Place.parse(bad));
        }
    }
}
