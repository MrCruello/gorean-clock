package io.github.fbboisclair.goreanclock;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** A place. The zone is empty when it is not known. */
record Place(String name, double longitude, String zone) {
    /** Lookup services, tried in order. */
    static final List<String> SERVICES = List.of("https://ipwho.is/", "https://free.freeipapi.com/api/v1/json");

    /** Finds the approximate place of this computer's public IP address. */
    static Place fromIp(List<String> services) throws IOException {
        IOException last = new IOException("no service");
        for (String url : services) {
            try {
                return parse(fetch(url));
            } catch (IOException | IllegalArgumentException e) {
                last = new IOException(url, e);
            }
        }
        throw last;
    }

    /** Reads the ipwho.is and freeipapi.com formats. */
    static Place parse(String body) {
        if (!(Json.parse(body) instanceof Map<?, ?> o)) throw new IllegalArgumentException("not an object");
        if (Boolean.FALSE.equals(o.get("success"))) throw new IllegalArgumentException("lookup refused");
        if (!(o.get("latitude") instanceof Double lat) || !(o.get("longitude") instanceof Double lon)
                || !valid(lon) || Math.abs(lat) > 90 || lat == 0 && lon == 0) {
            throw new IllegalArgumentException("no usable coordinates");
        }
        String city = text(o, "city", "cityName"), country = text(o, "country", "countryName");
        String zone = "";
        if (o.get("timezone") instanceof Map<?, ?> z) {
            zone = text(z, "id", "id");
        } else if (o.get("timeZones") instanceof List<?> l && l.size() == 1 && l.get(0) instanceof String z) {
            zone = z; // a longer list covers the whole country and does not help
        }
        return new Place(city.isEmpty() || country.isEmpty() ? city + country : city + ", " + country, lon,
                validZone(zone) ? zone : "");
    }

    private static String text(Map<?, ?> o, String key, String other) {
        Object v = o.containsKey(key) ? o.get(key) : o.get(other);
        return v instanceof String s ? s : "";
    }

    static boolean valid(double longitude) {
        return longitude >= -180 && longitude <= 180; // false for NaN
    }

    static boolean validZone(String zone) {
        try {
            ZoneId.of(zone);
            return true;
        } catch (DateTimeException e) {
            return false;
        }
    }

    private static String fetch(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "GoreanClock");
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            try (var in = c.getInputStream()) {
                return new String(in.readNBytes(65536), StandardCharsets.UTF_8);
            }
        } finally {
            c.disconnect();
        }
    }
}
