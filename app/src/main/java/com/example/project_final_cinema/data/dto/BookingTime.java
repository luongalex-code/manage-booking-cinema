package com.example.project_final_cinema.data.dto;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Offset timestamps supplied by the booking RPC; never use the device wall clock for TTL. */
public final class BookingTime {
    private BookingTime() { }

    public static Long parse(String value) {
        if (value == null || !value.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,9})?(Z|[+-]\\d{2}:\\d{2})")) return null;
        int dot = value.indexOf('.');
        String normalized = value;
        if (dot >= 0) {
            int end = dot + 1;
            while (end < value.length() && Character.isDigit(value.charAt(end))) end++;
            String fraction = (value.substring(dot + 1, end) + "000").substring(0, 3);
            normalized = value.substring(0, dot) + "." + fraction + value.substring(end);
        }
        SimpleDateFormat parser = new SimpleDateFormat(dot >= 0 ? "yyyy-MM-dd'T'HH:mm:ss.SSSXXX" : "yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US);
        parser.setLenient(false);
        ParsePosition position = new ParsePosition(0);
        Date date = parser.parse(normalized, position);
        return date != null && position.getIndex() == normalized.length() ? date.getTime() : null;
    }
}
