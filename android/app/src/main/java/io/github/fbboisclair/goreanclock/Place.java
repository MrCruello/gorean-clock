package io.github.fbboisclair.goreanclock;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONException;
import org.json.JSONObject;

/** A longitude for sun time, and where it came from. */
record Place(String name, double longitude, Source source) {
    enum Source { PHONE, IP, MANUAL, LAST_KNOWN }

    /** Services tried in order when the phone gives no location. */
    static String[] services = {"https://ipwho.is/", "https://free.freeipapi.com/api/v1/json"};

    /** Finds the approximate place of this phone's public IP address. */
    static Place fromIp() throws IOException {
        IOException last = null;
        for (String url : services) {
            try {
                return parse(fetch(url));
            } catch (IOException | JSONException e) {
                last = new IOException(url, e);
            }
        }
        throw last;
    }

    /** Reads the ipwho.is and freeipapi.com formats. */
    static Place parse(String body) throws JSONException {
        JSONObject o = new JSONObject(body);
        if (!o.optBoolean("success", true)) throw new JSONException("lookup refused");
        double lat = o.getDouble("latitude"), lon = o.getDouble("longitude");
        if (!valid(lon) || lat == 0 && lon == 0) throw new JSONException("no usable coordinates");
        String city = o.optString("city", o.optString("cityName"));
        String country = o.optString("country", o.optString("countryName"));
        return new Place(city.isEmpty() || country.isEmpty() ? city + country : city + ", " + country, lon, Source.IP);
    }

    static boolean valid(double longitude) {
        return longitude >= -180 && longitude <= 180; // false for NaN
    }

    private static String fetch(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "GoreanClock");
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0 && out.size() < 65536; ) out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }
}
