package unihub.ai;

import java.time.LocalDateTime;
import unihub.exception.AIServiceException;
import unihub.model.Notice;
import unihub.model.Reminder;
import unihub.util.DateUtil;
import unihub.util.TextUtil;

/**
 * Uses the AI to understand a notice: what it is about, how urgent it is and
 * which date and place matter. The prompt asks for six fixed lines
 * (TITLE, CATEGORY, PRIORITY, DATE, VENUE, SUMMARY) that are easy to read back
 * with String methods.
 *
 * If AIHelper throws AIServiceException, the notice is sorted with simple
 * keyword rules instead, and a clear fallback message is returned, so the
 * rest of UniHub keeps working without AI.
 */
public class NoticeAnalyzer {

    /** Keyword table for the fallback rules: column 0 is the category, the rest are its keywords. */
    private static final String[][] CATEGORY_KEYWORDS = {
        {"EXAM", "exam", "exams", "test", "quiz", "midterm", "mid-term", "final", "finals", "peperiksaan", "ujian", "kuiz"},
        {"ASSIGNMENT", "assignment", "submit", "submission", "deadline", "due", "project", "report", "lab", "tugasan", "hantar"},
        {"CLASS", "class", "lecture", "tutorial", "replacement", "cancelled", "canceled", "postponed", "kelas", "kuliah", "batal", "ganti"},
        {"FINANCE", "fee", "fees", "payment", "scholarship", "ptptn", "yuran", "bayaran", "refund", "biasiswa", "bursary"},
        {"EVENT", "talk", "workshop", "seminar", "webinar", "competition", "event", "programme", "program", "ceramah", "bengkel", "festival", "career"},
        {"ADMIN", "registration", "register", "form", "application", "hostel", "office", "faculty", "briefing", "pendaftaran", "borang", "makluman"}
    };

    /** Words that make a notice urgent. */
    private static final String[] URGENT_WORDS = {
        "urgent", "important", "compulsory", "mandatory", "wajib", "segera", "asap", "today", "tonight", "tomorrow", "esok"
    };

    private final AIHelper ai;

    public NoticeAnalyzer(AIHelper ai) {
        this.ai = ai;
    }

    /**
     * Analyses a notice with the AI. If the AI is unavailable
     * (AIServiceException) or its reply cannot be read, the keyword rules are
     * used and the result's message explains what happened.
     */
    public AnalysisResult analyse(Notice notice, LocalDateTime now) {
        try {
            String reply = ai.ask(buildPrompt(notice, now));
            AnalysisResult result = parseReply(reply);
            if (result != null) {
                checkDate(result, notice, now);
                result.setAnalysedBy(AnalysisResult.BY_AI);
                result.setMessage("Sorted by AI.");
                return result;
            }
            AnalysisResult fallback = analyseWithRules(notice, now);
            fallback.setMessage("The AI reply was not in the expected format, so UniHub's keyword rules sorted this notice.");
            return fallback;
        } catch (AIServiceException e) {
            AnalysisResult fallback = analyseWithRules(notice, now);
            fallback.setMessage("AI unavailable: " + e.getMessage() + " UniHub sorted this notice with keyword rules instead.");
            return fallback;
        }
    }

    /** Builds the prompt that asks the AI to sort one notice. */
    public String buildPrompt(Notice notice, LocalDateTime now) {
        StringBuilder categories = new StringBuilder();
        for (int i = 0; i < Notice.CATEGORIES.length; i++) {
            if (i > 0) {
                categories.append(", ");
            }
            categories.append(Notice.CATEGORIES[i]);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("TASK: SORT NOTICE ").append(notice.getSourceRef()).append('\n');
        sb.append("You help a Universiti Malaya (UM) student organise notices that arrive through Spectrum, WhatsApp and Telegram.\n");
        sb.append("Today is ").append(DateUtil.longText(now)).append(" (Malaysia time).\n");
        sb.append("Read the notice below and reply with exactly these seven lines and nothing else:\n");
        sb.append("TITLE: a short title of at most 8 words\n");
        sb.append("CATEGORY: one of ").append(categories).append('\n');
        sb.append("PRIORITY: HIGH, MEDIUM or LOW (HIGH = the student must act within 3 days, or it is compulsory)\n");
        sb.append("DATE: the main date the student must act or attend, as yyyy-MM-dd, or NONE\n");
        sb.append("TIME: the start time written in the notice for that date, as HH:mm (24-hour), or NONE\n");
        sb.append("VENUE: the place or online platform, or NONE\n");
        sb.append("SUMMARY: one sentence telling the student what to do\n");
        sb.append("Categories: EXAM = tests and quizzes; ASSIGNMENT = coursework deadlines; CLASS = class cancelled, replaced or moved; ");
        sb.append("EVENT = talks and activities; ADMIN = registration, hostel and university procedures; FINANCE = fees and scholarships.\n");
        appendDateRules(sb, posted(notice, now));
        sb.append("The notice may be in English or Malay. Write your reply in English.\n\n");
        sb.append("Channel: ").append(notice.getSourceLabel()).append('\n');
        sb.append("Posted: ").append(DateUtil.longText(notice.getReceivedAt()))
          .append(" (words like \"tomorrow\" are relative to this time)\n");
        sb.append("Sender: ").append(notice.getSender()).append('\n');
        if (notice.getChannel().equals("SPECTRUM")) {
            sb.append("Subject: ").append(notice.getTitle()).append('\n');
        }
        sb.append("Notice:\n\"\"\"\n").append(TextUtil.shorten(notice.getBody(), 2500)).append("\n\"\"\"\n");
        return sb.toString();
    }

    /**
     * Reads the six lines of an AI reply. Markdown such as **CATEGORY:** is
     * tolerated. Unknown categories become OTHER and unknown priorities MEDIUM.
     * Returns null when the reply has none of the expected lines.
     */
    public static AnalysisResult parseReply(String reply) {
        if (TextUtil.isBlank(reply)) {
            return null;
        }
        String title = null;
        String category = null;
        String priority = null;
        String date = null;
        String time = null;
        String venue = null;
        String summary = null;

        String[] lines = reply.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = cleanLine(lines[i]);
            String upper = line.toUpperCase();
            if (upper.startsWith("TITLE:")) {
                title = valueAfterColon(line);
            } else if (upper.startsWith("CATEGORY:")) {
                category = valueAfterColon(line);
            } else if (upper.startsWith("PRIORITY:")) {
                priority = valueAfterColon(line);
            } else if (upper.startsWith("DATE:")) {
                date = valueAfterColon(line);
            } else if (upper.startsWith("TIME:")) {
                time = valueAfterColon(line);
            } else if (upper.startsWith("VENUE:")) {
                venue = valueAfterColon(line);
            } else if (upper.startsWith("SUMMARY:")) {
                summary = valueAfterColon(line);
            }
        }
        if (title == null && category == null && summary == null) {
            return null;
        }

        AnalysisResult result = new AnalysisResult();
        result.setTitle(title == null ? "" : TextUtil.shorten(title, 80));
        result.setCategory(normaliseCategory(category));
        result.setPriority(normalisePriority(priority));
        result.setEventTime(combine(date, time));
        result.setVenue(isNone(venue) ? "" : TextUtil.shorten(venue, 80));
        result.setSummary(summary == null ? "" : TextUtil.shorten(summary, 300));
        return result;
    }

    /**
     * Fallback when the AI is unavailable: picks the category whose keywords
     * appear most often (2D keyword table), finds the first date with
     * DateUtil, and marks the notice HIGH when it contains urgent words.
     */
    public AnalysisResult analyseWithRules(Notice notice, LocalDateTime now) {
        String text = notice.getTitle() + " " + notice.getBody();
        String[] words = TextUtil.words(text);

        String bestCategory = "OTHER";
        int bestScore = 0;
        for (int row = 0; row < CATEGORY_KEYWORDS.length; row++) {
            int score = 0;
            for (int col = 1; col < CATEGORY_KEYWORDS[row].length; col++) {
                score += countWord(words, CATEGORY_KEYWORDS[row][col]);
            }
            if (score > bestScore) {
                bestScore = score;
                bestCategory = CATEGORY_KEYWORDS[row][0];
            }
        }

        boolean deadline = isDeadline(text, bestCategory);
        // "tomorrow" in a message means the day after it was posted, not the day after today
        LocalDateTime posted = posted(notice, now);
        LocalDateTime eventTime = DateUtil.findDateTime(text, posted, deadline ? 23 : 9, deadline ? 59 : 0);

        boolean urgent = false;
        for (int i = 0; i < URGENT_WORDS.length; i++) {
            if (countWord(words, URGENT_WORDS[i]) > 0) {
                urgent = true;
            }
        }
        String priority = urgent ? Notice.HIGH : (eventTime != null ? Notice.MEDIUM : Notice.LOW);

        AnalysisResult result = new AnalysisResult();
        result.setTitle(notice.getChannel().equals("SPECTRUM") ? notice.getTitle() : TextUtil.firstWords(notice.getBody(), 8));
        result.setCategory(bestCategory);
        result.setPriority(priority);
        result.setEventTime(eventTime);
        result.setVenue(findVenue(notice.getBody()));
        result.setSummary(TextUtil.firstSentence(notice.getBody(), 160));
        result.setAnalysedBy(AnalysisResult.BY_RULES);
        return result;
    }

    // ===================== dates =====================

    /** Days of calendar written into each prompt, starting a week before the date it is based on. */
    private static final int CALENDAR_DAYS = 35;

    /**
     * Writes the date rules and a calendar into a prompt. Models are poor at
     * working out weekdays, so they look the day up in the calendar instead.
     */
    private static void appendDateRules(StringBuilder sb, LocalDateTime base) {
        sb.append("Date rules:\n");
        sb.append("- Dates written with numbers are day/month, as in Malaysia: 10/12 means 10 December, not 12 October.\n");
        sb.append("- A weekday such as \"Tuesday\" or \"this Tuesday\" means the first Tuesday on or after the day the notice was posted. ");
        sb.append("Look the date up in the calendar below; do not work it out yourself.\n");
        sb.append("- For a time range such as 7pm - 9pm, give the start time (19:00).\n");
        sb.append("- Only give a time that is written in the notice. If no time is written, write NONE. Never guess a time.\n");
        sb.append("Calendar:\n").append(DateUtil.calendarLines(base.toLocalDate().minusDays(7), CALENDAR_DAYS));
    }

    /** When a notice was posted, or now if that is in the future. "Tomorrow" in the notice is relative to this. */
    private static LocalDateTime posted(Notice notice, LocalDateTime now) {
        return notice.getReceivedAt().isAfter(now) ? now : notice.getReceivedAt();
    }

    /**
     * Joins the DATE and TIME lines of a reply. An older reply that puts the
     * time on the DATE line ("2026-12-03 14:00") is read too.
     */
    private static LocalDateTime combine(String date, String time) {
        LocalDateTime when = DateUtil.parseAiDate(date);
        int[] clock = DateUtil.parseClock(time);
        if (when != null && clock != null && date.trim().length() < 16) {
            when = when.toLocalDate().atTime(clock[0], clock[1]);
        }
        return when;
    }

    /** True when the notice is about a deadline, so a missing time means 23:59 rather than 09:00. */
    public static boolean isDeadline(String text, String category) {
        String[] words = TextUtil.words(text);
        return "ASSIGNMENT".equals(category) || countWord(words, "deadline") > 0 || countWord(words, "due") > 0;
    }

    /**
     * Checks the AI's date against the notice text with Java's own date rules
     * (DateUtil.checkAiDate): wrong weekdays, day/month mix-ups, the end of a
     * time range and invented times are corrected.
     */
    private static void checkDate(AnalysisResult result, Notice notice, LocalDateTime now) {
        String text = notice.getTitle() + " " + notice.getBody();
        boolean deadline = isDeadline(text, result.getCategory());
        result.setEventTime(DateUtil.checkAiDate(result.getEventTime(), text, posted(notice, now),
                deadline ? 23 : 9, deadline ? 59 : 0));
    }

    // ===================== reading a picture =====================

    /** Most notices taken from one picture. */
    public static final int MAX_NOTICES_PER_IMAGE = 20;

    /** Longest notice text kept, the same limit addManualNotice accepts. */
    public static final int MAX_NOTICE_CHARS = 6000;

    /** Line the AI puts between two notices it found in a picture. */
    public static final String BLOCK_SEPARATOR = "===";

    /**
     * Asks the AI to read a screenshot or photo and copy out every notice in
     * it. Nothing is saved: the student checks the result first.
     * There is no keyword fallback here, because Java cannot read text in a
     * picture by itself, so AIServiceException reaches the caller.
     *
     * @param imageDataUrl the picture as "data:image/jpeg;base64,..."
     * @return the notices found, possibly none
     * @throws AIServiceException when the AI is not set up, offline or returns an error
     */
    public ExtractedNotice[] readImage(String imageDataUrl, LocalDateTime now) throws AIServiceException {
        String reply = ai.ask(buildReadImagePrompt(now), imageDataUrl);
        return checkDates(parseExtracted(reply), now);
    }

    /**
     * Checks the date of every notice read from a picture with Java's date
     * rules (as for sorted notices), and notes whether its text writes a time.
     */
    public static ExtractedNotice[] checkDates(ExtractedNotice[] found, LocalDateTime now) {
        ExtractedNotice[] checked = new ExtractedNotice[found.length];
        for (int i = 0; i < found.length; i++) {
            ExtractedNotice n = found[i];
            LocalDateTime base = n.getPosted() == null || n.getPosted().isAfter(now) ? now : n.getPosted();
            boolean deadline = isDeadline(n.getText(), "");
            LocalDateTime when = DateUtil.checkAiDate(n.getEventTime(), n.getText(), base,
                    deadline ? 23 : 9, deadline ? 59 : 0);
            checked[i] = new ExtractedNotice(n.getSender(), n.getChannel(), n.getPosted(), n.getText(),
                    when, when != null && DateUtil.hasWrittenTime(n.getText()));
        }
        return checked;
    }

    /** Builds the prompt that asks the AI to copy the notices out of a picture. */
    public String buildReadImagePrompt(LocalDateTime now) {
        StringBuilder sb = new StringBuilder();
        sb.append("TASK: READ NOTICE IMAGE\n");
        sb.append("You help a Universiti Malaya (UM) student collect university notices.\n");
        sb.append("Today is ").append(DateUtil.longText(now)).append(" (Malaysia time).\n");
        sb.append("The picture is a screenshot or photo, for example of a WhatsApp or Telegram chat, a Spectrum page, an email or a poster.\n");
        sb.append("Find every separate notice in it: an announcement, instruction, deadline, class change, exam, event or similar ");
        sb.append("that the student may need to act on. Treat each chat message or forwarded announcement as its own notice, ");
        sb.append("but join a message the same sender split over several bubbles. Skip greetings, replies such as \"ok\" or \"thanks\", ");
        sb.append("stickers, emoji-only messages, and the app's own buttons and menus.\n");
        sb.append("For a poster or flyer, copy all of its text (title, date, time, venue, fees, contacts and details), not only the headline.\n");
        sb.append("Include everything that could be a notice: if you are not sure, include it, because the student can remove it later. ");
        sb.append("A screenshot often holds several notices, so look at the whole picture from top to bottom and do not stop after the first ones.\n");
        sb.append("For each notice, write these six lines in this order, starting every notice with its SENDER line, ");
        sb.append("and put a line with only ").append(BLOCK_SEPARATOR).append(" between two notices:\n");
        sb.append("SENDER: the name shown for the person or channel that posted it, or NONE\n");
        sb.append("CHANNEL: where the picture comes from: WhatsApp, Telegram, Email, Spectrum or Other\n");
        sb.append("POSTED: when it was posted, as yyyy-MM-dd HH:mm, only if the picture shows the date ");
        sb.append("(a date header such as \"Today\", \"Yesterday\" or \"5 December\" counts), otherwise NONE\n");
        sb.append("DATE: the date of the event or deadline in the notice, as yyyy-MM-dd from the calendar, or NONE\n");
        sb.append("TIME: the start time written in the notice for that date, as HH:mm (24-hour), or NONE\n");
        sb.append("TEXT: the full text of the notice, copied exactly as written. It may continue over several lines. ");
        sb.append("Keep its language, dates and times; do not translate, summarise or add anything.\n");
        sb.append("Write each notice only once. If the picture has no notice at all, reply with only the word NONE.\n");
        appendDateRules(sb, now);
        return sb.toString();
    }

    /**
     * Reads the AI's reply to buildReadImagePrompt: one block per notice with
     * SENDER, CHANNEL, POSTED, DATE, TIME and TEXT lines. Everything after "TEXT:" up to
     * the end of the block is the notice text, so it may span several lines.
     * A block ends at a "===" line or where the next block's SENDER line
     * starts (some models leave out the "==="). Blocks without text and exact
     * repeats are skipped. Returns an empty array for NONE or a reply in
     * another format. Uses an array with a counter, no collections.
     */
    public static ExtractedNotice[] parseExtracted(String reply) {
        ExtractedNotice[] found = new ExtractedNotice[4];
        int count = 0;
        if (TextUtil.isBlank(reply)) {
            return new ExtractedNotice[0];
        }
        String sender = "";
        String channel = "";
        String posted = "";
        String date = "";
        String time = "";
        StringBuilder text = null;   // null until the TEXT line of the current block

        String[] lines = reply.split("\n");
        for (int i = 0; i <= lines.length; i++) {
            boolean separator = i < lines.length && lines[i].trim().equals(BLOCK_SEPARATOR);
            boolean nextBlock = i < lines.length && text != null && hasLabel(lines[i], "SENDER:");
            if (i == lines.length || separator || nextBlock) {
                String body = text == null ? "" : cut(text.toString().trim(), MAX_NOTICE_CHARS);
                if (!body.isEmpty() && count < MAX_NOTICES_PER_IMAGE && !containsText(found, count, body)) {
                    if (count == found.length) {
                        found = grow(found);
                    }
                    found[count] = new ExtractedNotice(noneToEmpty(sender, 80), noneToEmpty(channel, 30),
                            DateUtil.parseAiDate(posted), body, combine(date, time), false);
                    count++;
                }
                sender = "";
                channel = "";
                posted = "";
                date = "";
                time = "";
                text = null;
                if (!nextBlock) {
                    continue;   // a "===" line or the end; a SENDER line is read below
                }
            }
            String line = lines[i];
            if (line.trim().startsWith("```")) {
                continue;   // a code fence around the reply
            }
            if (text != null) {
                text.append('\n').append(stripTrailing(line));   // keep the notice text as written
            } else if (hasLabel(line, "SENDER:")) {
                sender = valueAfterColon(cleanLine(line));
            } else if (hasLabel(line, "CHANNEL:")) {
                channel = valueAfterColon(cleanLine(line));
            } else if (hasLabel(line, "POSTED:")) {
                posted = valueAfterColon(cleanLine(line));
            } else if (hasLabel(line, "DATE:")) {
                date = valueAfterColon(cleanLine(line));
            } else if (hasLabel(line, "TIME:")) {
                time = valueAfterColon(cleanLine(line));
            } else if (hasLabel(line, "TEXT:")) {
                text = new StringBuilder(textAfterLabel(line));
            }
        }

        ExtractedNotice[] result = new ExtractedNotice[count];
        for (int i = 0; i < count; i++) {
            result[i] = found[i];
        }
        return result;
    }

    /** True when the line starts with the label, ignoring case and markdown such as "**SENDER:**". */
    private static boolean hasLabel(String line, String label) {
        return cleanLine(line).toUpperCase().startsWith(label);
    }

    /** True when one of the first count notices already has this text (the AI repeated a notice). */
    private static boolean containsText(ExtractedNotice[] found, int count, String text) {
        for (int i = 0; i < count; i++) {
            if (found[i].getText().equalsIgnoreCase(text)) {
                return true;
            }
        }
        return false;
    }

    /** "" for NONE or an empty value, otherwise the value cut to max characters. */
    private static String noneToEmpty(String value, int max) {
        return isNone(value) ? "" : TextUtil.shorten(value, max);
    }

    /** Business rule 7: a full array is copied into one twice the size. */
    private static ExtractedNotice[] grow(ExtractedNotice[] old) {
        ExtractedNotice[] bigger = new ExtractedNotice[old.length * 2];
        for (int i = 0; i < old.length; i++) {
            bigger[i] = old[i];
        }
        return bigger;
    }

    /**
     * The text after "TEXT:" exactly as written, without the markdown left
     * over from "**TEXT:**", so "*" or "_" inside the notice itself are kept.
     */
    private static String textAfterLabel(String line) {
        String value = valueAfterColon(line);
        int start = 0;
        while (start < value.length() && (value.charAt(start) == '*' || value.charAt(start) == '_'
                || value.charAt(start) == ' ')) {
            start++;
        }
        return stripTrailing(value.substring(start));
    }

    /** Cuts text to at most max characters but, unlike TextUtil.shorten, keeps its line breaks. */
    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max).trim();
    }

    /** Removes spaces and the "\r" of Windows line breaks from the end of a line. */
    private static String stripTrailing(String line) {
        int end = line.length();
        while (end > 0 && Character.isWhitespace(line.charAt(end - 1))) {
            end--;
        }
        return line.substring(0, end);
    }

    /** Builds the prompt for the AI daily digest. */
    public String buildDigestPrompt(String studentName, Notice[] unread, Reminder[] upcoming, LocalDateTime now) {
        StringBuilder sb = new StringBuilder();
        sb.append("TASK: DAILY DIGEST\n");
        sb.append("You are UniHub, an assistant that helps a Universiti Malaya student named ").append(studentName)
          .append(" keep track of university notices.\n");
        sb.append("Today is ").append(DateUtil.longText(now)).append(".\n");
        sb.append("Using only the notices and reminders below, write a short daily digest in plain text ");
        sb.append("(no markdown, no tables, under 170 words) with three parts:\n");
        sb.append("1. Do today - the most urgent actions.\n");
        sb.append("2. This week - upcoming deadlines and events with their dates.\n");
        sb.append("3. Double-check - items that only came from an unofficial WhatsApp/Telegram group (trust UNVERIFIED).\n");
        sb.append("If a part has nothing, write \"Nothing\".\n\n");
        sb.append("Unread notices (priority | category | trust | channel | date | title | summary):\n");
        int limit = Math.min(unread.length, 25);
        for (int i = 0; i < limit; i++) {
            Notice n = unread[i];
            sb.append("- ").append(n.getPriority(now)).append(" | ").append(n.getCategory()).append(" | ")
              .append(n.getTrustLevel()).append(" | ").append(n.getSourceLabel()).append(" | ")
              .append(n.getEventTime() == null ? "no date" : DateUtil.format(n.getEventTime())).append(" | ")
              .append(n.getTitle()).append(" | ").append(TextUtil.shorten(n.getSummary(), 160)).append('\n');
        }
        if (limit == 0) {
            sb.append("- none\n");
        }
        sb.append("\nUpcoming reminders (next 7 days):\n");
        for (int i = 0; i < upcoming.length; i++) {
            sb.append("- ").append(DateUtil.format(upcoming[i].getDue())).append(" | ").append(upcoming[i].getTitle());
            if (!upcoming[i].getVenue().isEmpty()) {
                sb.append(" | ").append(upcoming[i].getVenue());
            }
            sb.append('\n');
        }
        if (upcoming.length == 0) {
            sb.append("- none\n");
        }
        return sb.toString();
    }

    // ===================== helpers =====================

    /** Counts how many times a whole word appears in the word list. */
    private static int countWord(String[] words, String word) {
        int count = 0;
        for (int i = 0; i < words.length; i++) {
            if (words[i].equals(word)) {
                count++;
            }
        }
        return count;
    }

    /** Looks for "venue: ..." or "at <Place>" style text; returns "" if none. */
    private static String findVenue(String body) {
        String lower = body.toLowerCase();
        int index = lower.indexOf("venue:");
        if (index < 0) {
            index = lower.indexOf("tempat:");
        }
        if (index < 0) {
            return "";
        }
        int start = body.indexOf(':', index) + 1;
        int end = body.indexOf('\n', start);
        if (end < 0) {
            end = body.length();
        }
        return TextUtil.shorten(body.substring(start, end).trim(), 60);
    }

    /** Removes markdown decoration such as "**", "- " or "# " from a reply line. */
    private static String cleanLine(String line) {
        String cleaned = line.replace("**", "").replace("__", "").trim();
        while (cleaned.startsWith("-") || cleaned.startsWith("*") || cleaned.startsWith("#")) {
            cleaned = cleaned.substring(1).trim();
        }
        return cleaned;
    }

    /** Returns the text after the first colon. */
    private static String valueAfterColon(String line) {
        int colon = line.indexOf(':');
        return colon < 0 ? "" : line.substring(colon + 1).trim();
    }

    /** Turns the AI's category into one of Notice.CATEGORIES (OTHER if unknown). */
    private static String normaliseCategory(String value) {
        if (value == null) {
            return "OTHER";
        }
        String upper = value.trim().toUpperCase();
        for (int i = 0; i < Notice.CATEGORIES.length; i++) {
            if (upper.startsWith(Notice.CATEGORIES[i])) {
                return Notice.CATEGORIES[i];
            }
        }
        return "OTHER";
    }

    /** Turns the AI's priority into HIGH, MEDIUM or LOW (MEDIUM if unknown). */
    private static String normalisePriority(String value) {
        if (value == null) {
            return Notice.MEDIUM;
        }
        String upper = value.trim().toUpperCase();
        if (upper.startsWith(Notice.HIGH)) {
            return Notice.HIGH;
        }
        if (upper.startsWith(Notice.LOW)) {
            return Notice.LOW;
        }
        return Notice.MEDIUM;
    }

    /** True for an empty value or the word NONE. */
    private static boolean isNone(String value) {
        return TextUtil.isBlank(value) || value.trim().toUpperCase().startsWith("NONE")
                || value.trim().equalsIgnoreCase("N/A");
    }
}
