package org.codehaus.mojo.build;

/**
 * The MIT License
 *
 * Copyright (c) 2015 Learning Commons, University of Calgary
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and
 * associated documentation files (the "Software"), to deal in the Software without restriction,
 * including without limitation the rights to use, copy, modify, merge, publish, distribute,
 * sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or
 * substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT
 * NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
 * DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
import java.text.SimpleDateFormat;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;

public final class Utils {
    private Utils() {}

    public static String createTimestamp(String timestampFormat, String timeZoneId) {
        return createTimestamp(timestampFormat, timeZoneId, null);
    }

    public static String createTimestamp(String timestampFormat, String timeZoneId, Date now) {
        if (null == now) {
            now = Calendar.getInstance().getTime();
        }

        if (isBlank(timestampFormat)) {
            return String.valueOf(now.getTime());
        } else {
            SimpleDateFormat dateFormat = new SimpleDateFormat(timestampFormat);
            dateFormat.setTimeZone(getTimeZone(timeZoneId));
            return dateFormat.format(now);
        }
    }

    public static String createTimestamp(String timestampFormat, OffsetDateTime dateTime) {
        if (isBlank(timestampFormat)) {
            // unlike OffsetDateTime.toString(), keeps the seconds when they are zero
            return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(dateTime);
        } else {
            // the offset of the date may depend on the time zone of the machine, as with "svn info"
            return DateTimeFormatter.ofPattern(timestampFormat).format(dateTime.atZoneSameInstant(ZoneOffset.UTC));
        }
    }

    private static TimeZone getTimeZone(String timeZoneId) {
        TimeZone timeZone = TimeZone.getDefault();
        if (!isBlank(timeZoneId)) {
            timeZone = TimeZone.getTimeZone(timeZoneId);
        }
        return timeZone;
    }

    /**
     * Tells whether a string is {@code null}, empty or only white space.
     */
    static boolean isBlank(String value) {
        if (value == null) {
            return true;
        }
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isWhitespace(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
