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
        sb.append("Read the notice below and reply with exactly these six lines and nothing else:\n");
        sb.append("TITLE: a short title of at most 8 words\n");
        sb.append("CATEGORY: one of ").append(categories).append('\n');
        sb.append("PRIORITY: HIGH, MEDIUM or LOW (HIGH = the student must act within 3 days, or it is compulsory)\n");
        sb.append("DATE: the main date and time the student must act or attend, as yyyy-MM-dd HH:mm, or NONE\n");
        sb.append("VENUE: the place or online platform, or NONE\n");
        sb.append("SUMMARY: one sentence telling the student what to do\n");
        sb.append("Categories: EXAM = tests and quizzes; ASSIGNMENT = coursework deadlines; CLASS = class cancelled, replaced or moved; ");
        sb.append("EVENT = talks and activities; ADMIN = registration, hostel and university procedures; FINANCE = fees and scholarships.\n");
        sb.append("If a deadline has no time, use 23:59. If an event has no time, use 09:00.\n");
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
        result.setEventTime(DateUtil.parseAiDate(date));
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

        boolean deadline = bestCategory.equals("ASSIGNMENT") || countWord(words, "deadline") > 0 || countWord(words, "due") > 0;
        // "tomorrow" in a message means the day after it was posted, not the day after today
        LocalDateTime posted = notice.getReceivedAt().isAfter(now) ? now : notice.getReceivedAt();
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
