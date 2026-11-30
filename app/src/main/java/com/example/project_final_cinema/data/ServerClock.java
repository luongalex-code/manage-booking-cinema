package com.example.project_final_cinema.data;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Keeps UI time checks aligned with the latest HTTP Date returned by Supabase. */
public final class ServerClock {
    private static volatile long offsetMillis;

    private ServerClock() {}

    public static long now() { return System.currentTimeMillis() + offsetMillis; }

    public static void update(String httpDate) {
        Long serverMillis = parse(httpDate);
        if (serverMillis != null) offsetMillis = serverMillis - System.currentTimeMillis();
    }

    static Long parse(String httpDate) {
        if (httpDate == null || httpDate.trim().isEmpty()) return null;
        try {
            SimpleDateFormat format = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
            format.setLenient(false);
            format.setTimeZone(TimeZone.getTimeZone("GMT"));
            Date date = format.parse(httpDate.trim());
            return date != null ? date.getTime() : null;
        } catch (Exception ignored) {
            return null;
        }
    }
}
