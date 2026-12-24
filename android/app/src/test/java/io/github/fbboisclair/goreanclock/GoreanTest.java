package io.github.fbboisclair.goreanclock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.Test;

public class GoreanTest {
    private static Gorean.Frame frame(String name) {
        if (name.equals("utc")) return Gorean.UNIVERSAL;
        String arg = name.substring(name.indexOf(':') + 1);
        return name.startsWith("sun:") ? Gorean.sun(Double.parseDouble(arg)) : Gorean.zone(ZoneId.of(arg));
    }

    /** The Windows program wrote this file, so both must agree to the Ihn. */
    @Test
    public void matchesWindowsProgram() throws Exception {
        List<String> lines = Files.readAllLines(Path.of(System.getProperty("golden")));
        assertTrue(lines.size() > 900);
        for (String line : lines.subList(1, lines.size())) {
            String[] f = line.split("\t");
            Gorean g = new Gorean(Instant.ofEpochMilli(Long.parseLong(f[0])), frame(f[1]), Gorean.DEFAULT_YEAR_OFFSET);
            assertEquals(line, f[2], g.clock());
            assertEquals(line, f[3], g.dateText(false));
            assertEquals(line, f[4], g.dateText(true));
        }
    }

    @Test
    public void referenceExample() {
        Gorean g = new Gorean(Instant.parse("2026-12-24T17:44:00Z"), Gorean.UNIVERSAL, 8150);
        assertEquals("14 Ahn  31 Ehn  08 Ihn", g.clock());
        assertEquals("Fifth Day of the Second Hand of Se'Var, 10,176 Contasta Ar", g.dateText(false));
    }
}
