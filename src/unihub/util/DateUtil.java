package unihub.util;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import unihub.exception.InvalidInputException;

/**
 * Date helpers: the storage format used in the .txt files, friendly text for
 * the screens, time conversions for Spectrum and Windows, and a small date
 * finder that reads dates such as "5/12/2026", "12 Dec" or "tomorrow 3pm"
 * out of a notice (used by the keyword rules when the AI is unavailable).
 */
public class DateUtil {

    /** Format used in every data file, e.g. 2026-12-08 14:00. */
    public static final String PATTERN = "yyyy-MM-dd HH:mm";

    private static final DateTimeFormatter STORE = DateTimeFormatter.ofPattern(PATTERN);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter TEXT_DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter LONG_DAY =
            DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy, HH:mm", Locale.ENGLISH);

    /** Milliseconds between 1601-01-01 (start of Windows FILETIME) and 1970-01-01. */
    private static final long FILETIME_OFFSET_MS = 11644473600000L;

    /** Seconds between 1970-01-01 (Unix time) and 2001-01-01 (Apple's reference date). */
    private static final long APPLE_EPOCH_OFFSET_S = 978307200L;

    private static final String[] MONTHS_SHORT = {
        "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"
    };
    private static final String[] MONTHS_ENGLISH = {
        "january", "february", "march", "april", "may", "june", "july", "august",
        "september", "october", "november", "december"
    };
    private static final String[] MONTHS_MALAY = {
        "januari", "februari", "mac", "april", "mei", "jun", "julai", "ogos",
        "september", "oktober", "november", "disember"
    };
    private static final String[] WEEKDAYS = {
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"
    };
    private static final String[] WEEKDAYS_MALAY = {
        "isnin", "selasa", "rabu", "khamis", "jumaat", "sabtu", "ahad"
    };
    /** Short forms of each weekday (row 0 = Monday). Listed exactly, so the Malay word "satu" is not Saturday. */
    private static final String[][] WEEKDAYS_SHORT = {
        {"mon"}, {"tue", "tues"}, {"wed"}, {"thu", "thur", "thurs"}, {"fri"}, {"sat"}, {"sun"}
    };

    private DateUtil() {
        // utility class: only static methods
    }

    /** Formats a date-time for the data files ("" when it is null). */
    public static String format(LocalDateTime time) {
        return time == null ? "" : time.format(STORE);
    }

    /**
     * Reads a date-time written by format(). Returns null for an empty field.
     * Throws DateTimeParseException (unchecked) when the text is damaged.
     */
    public static LocalDateTime parseStored(String text) {
        if (TextUtil.isBlank(text)) {
            return null;
        }
        return LocalDateTime.parse(text.trim(), STORE);
    }

    /**
     * Reads a date typed by the student: "yyyy-MM-dd HH:mm", the browser's
     * "yyyy-MM-ddTHH:mm", or just "yyyy-MM-dd" (which means 23:59 that day).
     */
    public static LocalDateTime parseUserInput(String text) throws InvalidInputException {
        if (TextUtil.isBlank(text)) {
            throw new InvalidInputException("Please enter a date and time, for example 2026-12-08 14:00.");
        }
        String cleaned = text.trim().replace('T', ' ');
        try {
            if (cleaned.length() == 10) {
                return LocalDate.parse(cleaned).atTime(23, 59);
            }
            if (cleaned.length() > 16) {
                cleaned = cleaned.substring(0, 16);   // drop seconds
            }
            return LocalDateTime.parse(cleaned, STORE);
        } catch (DateTimeParseException e) {
            throw new InvalidInputException("\"" + text.trim()
                    + "\" is not a valid date. Use yyyy-MM-dd HH:mm, for example 2026-12-08 14:00.");
        }
    }

    /** Reads the DATE line of an AI reply. Returns null for NONE or anything unreadable. */
    public static LocalDateTime parseAiDate(String text) {
        if (TextUtil.isBlank(text)) {
            return null;
        }
        String cleaned = text.trim().replace('T', ' ');
        String upper = cleaned.toUpperCase();
        if (upper.startsWith("NONE") || upper.startsWith("N/A") || upper.startsWith("NULL")) {
            return null;
        }
        try {
            if (cleaned.length() >= 16) {
                return LocalDateTime.parse(cleaned.substring(0, 16), STORE);
            }
            if (cleaned.length() >= 10) {
                return LocalDate.parse(cleaned.substring(0, 10)).atTime(9, 0);
            }
        } catch (DateTimeParseException e) {
            return null;
        }
        return null;
    }

    /** Friendly text for the screen: "Today, 2:00 PM", "Tomorrow, 9:00 AM", "Wed 3 Dec, 2:00 PM". */
    public static String friendly(LocalDateTime time, LocalDateTime now) {
        if (time == null) {
            return "";
        }
        long days = ChronoUnit.DAYS.between(now.toLocalDate(), time.toLocalDate());
        String clock = time.format(TIME);
        if (days == 0) {
            return "Today, " + clock;
        }
        if (days == 1) {
            return "Tomorrow, " + clock;
        }
        if (days == -1) {
            return "Yesterday, " + clock;
        }
        String day = time.format(SHORT_DAY);
        if (time.getYear() != now.getYear()) {
            day = day + " " + time.getYear();
        }
        return day + ", " + clock;
    }

    /** Long text used inside AI prompts, e.g. "Tuesday, 1 December 2026, 18:05". */
    public static String longText(LocalDateTime time) {
        return time.format(LONG_DAY);
    }

    /** Date text such as "3 Dec 2026" (used by the demo feed). */
    public static String dayText(LocalDate day) {
        return day.format(TEXT_DAY);
    }

    /** Date part used in report file names, e.g. 2026-12-01. */
    public static String fileDate(LocalDateTime time) {
        return time.toLocalDate().toString();
    }

    /** Whole calendar days from now until time (negative when time has passed). */
    public static long daysUntil(LocalDateTime now, LocalDateTime time) {
        return ChronoUnit.DAYS.between(now.toLocalDate(), time.toLocalDate());
    }

    /** Converts a Unix timestamp in seconds (used by Moodle/Spectrum) to local time. */
    public static LocalDateTime fromEpochSeconds(long seconds) {
        return LocalDateTime.ofInstant(Instant.ofEpochSecond(seconds), ZoneId.systemDefault());
    }

    /** Converts local time to a Unix timestamp in seconds. */
    public static long toEpochSeconds(LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).toEpochSecond();
    }

    /** Converts a Windows FILETIME (100 ns steps since 1601) to local time. */
    public static LocalDateTime fromFileTime(long fileTime) {
        long epochMillis = fileTime / 10000L - FILETIME_OFFSET_MS;
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault());
    }

    /**
     * Converts an Apple time (seconds since 2001-01-01, used by the macOS
     * notification database, with a decimal part) to local time.
     */
    public static LocalDateTime fromAppleTime(double seconds) {
        long epochMillis = Math.round((seconds + APPLE_EPOCH_OFFSET_S) * 1000.0);
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault());
    }

    /** Converts local time to Apple time (seconds since 2001-01-01). */
    public static long toAppleTime(LocalDateTime time) {
        return toEpochSeconds(time) - APPLE_EPOCH_OFFSET_S;
    }

    /**
     * Finds the first date (and time) written in a notice, or returns null.
     * Explicit dates ("5/12/2026", "12 Dec", "December 12") win over relative
     * words ("tomorrow", "Friday"). If no time is written, defaultHour and
     * defaultMinute are used.
     */
    public static LocalDateTime findDateTime(String text, LocalDateTime now, int defaultHour, int defaultMinute) {
        if (TextUtil.isBlank(text)) {
            return null;
        }
        String[] tokens = text.toLowerCase().split("[\\s,;()\\[\\]]+");
        LocalDate explicitDate = null;
        LocalDate relativeDate = null;
        int[] time = null;

        for (int i = 0; i < tokens.length; i++) {
            String token = cleanToken(tokens[i]);
            if (token.isEmpty()) {
                continue;
            }
            String next = i + 1 < tokens.length ? cleanToken(tokens[i + 1]) : "";
            String afterNext = i + 2 < tokens.length ? cleanToken(tokens[i + 2]) : "";

            if (explicitDate == null) {
                LocalDate found = parseNumericDate(token, now);
                if (found == null && dayNumber(token) > 0 && monthNumber(next) > 0) {
                    found = buildDate(dayNumber(token), monthNumber(next), afterNext, now);   // 12 Dec 2026
                }
                if (found == null && monthNumber(token) > 0 && dayNumber(next) > 0) {
                    found = buildDate(dayNumber(next), monthNumber(token), afterNext, now);   // Dec 12 2026
                }
                if (found != null) {
                    explicitDate = found;
                    continue;
                }
            }
            if (relativeDate == null) {
                relativeDate = parseRelativeDay(token, now);
                if (relativeDate != null) {
                    continue;
                }
            }
            if (time == null) {
                time = parseTime(token, next);
            }
        }

        LocalDate date = explicitDate != null ? explicitDate : relativeDate;
        if (date == null) {
            return null;
        }
        if (time == null) {
            return date.atTime(defaultHour, defaultMinute);
        }
        return date.atTime(time[0], time[1]);
    }

    /** Removes punctuation at both ends of a word, e.g. "(5/12/2026)." becomes "5/12/2026". */
    private static String cleanToken(String token) {
        int start = 0;
        int end = token.length();
        while (start < end && !Character.isLetterOrDigit(token.charAt(start))) {
            start++;
        }
        while (end > start && !Character.isLetterOrDigit(token.charAt(end - 1))) {
            end--;
        }
        return token.substring(start, end);
    }

    /** Reads 5/12/2026, 5-12-2026, 5.12.2026, 2026-12-05 or 5/12 (day/month, as written in Malaysia). */
    private static LocalDate parseNumericDate(String token, LocalDateTime now) {
        boolean hasSlash = token.indexOf('/') >= 0;
        if (!hasSlash && token.indexOf('-') < 0 && token.indexOf('.') < 0) {
            return null;
        }
        String[] parts = token.split("[/.\\-]");
        for (int i = 0; i < parts.length; i++) {
            if (!isDigits(parts[i])) {
                return null;
            }
        }
        try {
            if (parts.length == 3) {
                int first = Integer.parseInt(parts[0]);
                int second = Integer.parseInt(parts[1]);
                int third = Integer.parseInt(parts[2]);
                if (parts[0].length() == 4) {
                    return LocalDate.of(first, second, third);              // 2026-12-05
                }
                if (parts[2].length() == 2) {
                    return LocalDate.of(2000 + third, second, first);       // 5/12/26
                }
                if (parts[2].length() == 4) {
                    return LocalDate.of(third, second, first);              // 5/12/2026
                }
                return null;
            }
            if (parts.length == 2 && hasSlash) {
                return withSensibleYear(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), now);
            }
        } catch (DateTimeException | NumberFormatException e) {
            return null;   // e.g. 31/02/2026 or a number that is too long
        }
        return null;
    }

    /** Uses this year, or next year when the date would be more than 60 days in the past. */
    private static LocalDate withSensibleYear(int day, int month, LocalDateTime now) {
        LocalDate date = LocalDate.of(now.getYear(), month, day);
        if (date.isBefore(now.toLocalDate().minusDays(60))) {
            date = date.plusYears(1);   // "5 Jan" written in December means next January
        }
        return date;
    }

    /** Builds a date from a day, a month and an optional 4-digit year word. */
    private static LocalDate buildDate(int day, int month, String yearToken, LocalDateTime now) {
        try {
            if (isDigits(yearToken) && yearToken.length() == 4) {
                return LocalDate.of(Integer.parseInt(yearToken), month, day);
            }
            return withSensibleYear(day, month, now);
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** Reads "today", "tomorrow", "tonight", "esok" or a weekday name. */
    private static LocalDate parseRelativeDay(String token, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        if (token.equals("today") || token.equals("tonight")) {
            return today;
        }
        if (token.equals("tomorrow") || token.equals("esok")) {
            return today.plusDays(1);
        }
        int weekday = weekdayIndex(token);
        if (weekday >= 0) {
            DayOfWeek target = DayOfWeek.of(weekday + 1);
            LocalDate day = today;
            for (int i = 0; i < 7; i++) {
                if (day.getDayOfWeek() == target) {
                    return day;
                }
                day = day.plusDays(1);
            }
        }
        return null;
    }

    /** Reads a time such as 2pm, 2.30pm, 2:30 pm, 14:00 or 10:00-12:00. Returns {hour, minute} or null. */
    private static int[] parseTime(String token, String next) {
        String word = token.replace("a.m", "am").replace("p.m", "pm");
        String nextWord = next.replace("a.m", "am").replace("p.m", "pm");
        String suffix = "";
        if (word.endsWith("am") || word.endsWith("pm")) {
            suffix = word.substring(word.length() - 2);
            word = word.substring(0, word.length() - 2);
        } else if (nextWord.equals("am") || nextWord.equals("pm")) {
            suffix = nextWord;
        }
        int dash = word.indexOf('-');
        if (dash > 0) {
            word = word.substring(0, dash);   // a range such as 10:00-12:00 starts at 10:00
        }
        if (word.isEmpty()) {
            return null;
        }
        int hour;
        int minute = 0;
        int separator = word.indexOf(':');
        if (separator < 0 && !suffix.isEmpty()) {
            separator = word.indexOf('.');    // 2.30pm
        }
        try {
            if (separator >= 0) {
                String hourText = word.substring(0, separator);
                String minuteText = word.substring(separator + 1);
                if (!isDigits(hourText) || !isDigits(minuteText) || minuteText.length() != 2) {
                    return null;
                }
                hour = Integer.parseInt(hourText);
                minute = Integer.parseInt(minuteText);
            } else {
                if (suffix.isEmpty() || !isDigits(word)) {
                    return null;   // a plain number like "2" is not a time without am/pm
                }
                hour = Integer.parseInt(word);
            }
        } catch (NumberFormatException e) {
            return null;
        }
        if (suffix.equals("pm") && hour < 12) {
            hour += 12;
        } else if (suffix.equals("am") && hour == 12) {
            hour = 0;
        }
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
            return null;
        }
        return new int[] {hour, minute};
    }

    /** Returns 1-12 for a month name in English or Malay, or -1. */
    public static int monthNumber(String token) {
        for (int i = 0; i < 12; i++) {
            if (token.equals(MONTHS_SHORT[i]) || token.equals(MONTHS_ENGLISH[i]) || token.equals(MONTHS_MALAY[i])) {
                return i + 1;
            }
        }
        if (token.equals("sept")) {
            return 9;
        }
        return -1;
    }

    /** Returns 0 (Monday) to 6 (Sunday) for a weekday name, or -1. */
    private static int weekdayIndex(String token) {
        for (int i = 0; i < 7; i++) {
            if (token.equals(WEEKDAYS[i]) || token.equals(WEEKDAYS_MALAY[i])) {
                return i;
            }
            for (int j = 0; j < WEEKDAYS_SHORT[i].length; j++) {
                if (token.equals(WEEKDAYS_SHORT[i][j])) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** Reads a day of the month such as "12" or "12th"; returns -1 if it is not one. */
    private static int dayNumber(String token) {
        String digits = token;
        if (token.endsWith("st") || token.endsWith("nd") || token.endsWith("rd") || token.endsWith("th")) {
            digits = token.substring(0, token.length() - 2);
        }
        if (!isDigits(digits) || digits.length() > 2) {
            return -1;
        }
        int day = Integer.parseInt(digits);
        return day >= 1 && day <= 31 ? day : -1;
    }

    /** True when the text is not empty and every character is a digit. */
    private static boolean isDigits(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isDigit(text.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
