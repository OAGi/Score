package org.oagi.score.gateway.http.common.util;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** How long something is valid and until when, in words, for the mails and the messages that hold a link. */
public final class ValidityText {

    private static final DateTimeFormatter UNTIL_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a z", Locale.ENGLISH);

    private ValidityText() {
    }

    /** A time in the unit that fits it: {@code 10 minutes}, {@code 1 hour}, {@code 2 days}. */
    public static String describe(Duration duration) {
        long minutes = Math.max(1, duration.toMinutes());
        if (minutes % (24 * 60) == 0) {
            return plural(minutes / (24 * 60), "day");
        }
        if (minutes % 60 == 0) {
            return plural(minutes / 60, "hour");
        }
        return plural(minutes, "minute");
    }

    /**
     * The time at which something that is valid for the time given from now is not valid any more: the date, the time and the
     * time zone, as {@code Dec 4, 2026, 12:10 PM EST}.
     */
    public static String until(Instant now, Duration validFor, ZoneId zone) {
        return UNTIL_FORMAT.format(now.plus(validFor).atZone(zone));
    }

    private static String plural(long count, String unit) {
        return count + " " + unit + (count == 1 ? "" : "s");
    }
}
