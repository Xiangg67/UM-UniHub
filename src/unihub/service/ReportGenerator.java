package unihub.service;

import java.time.LocalDateTime;
import unihub.model.Notice;
import unihub.model.Reminder;
import unihub.model.StudentProfile;
import unihub.util.DateUtil;
import unihub.util.TextUtil;

/**
 * Builds the text reports UniHub saves in the reports folder:
 * the weekly report, and the basic daily digest used when the AI is
 * unavailable. The weekly report counts notices in a 2D array
 * (channel x category).
 */
public class ReportGenerator {

    /** Rows of the 2D count table. */
    public static final String[] CHANNELS = {"SPECTRUM", "WHATSAPP", "TELEGRAM", "MANUAL"};

    private static final String RULE = "============================================================";

    /** Counts notices per channel (rows) and category (columns) in a 2D array. */
    public int[][] countByChannelAndCategory(NoticeManager notices) {
        int[][] counts = new int[CHANNELS.length][Notice.CATEGORIES.length];
        for (int i = 0; i < notices.getCount(); i++) {
            Notice notice = notices.get(i);
            int row = TextUtil.indexOf(CHANNELS, CHANNELS.length, notice.getChannel());
            int column = TextUtil.indexOf(Notice.CATEGORIES, Notice.CATEGORIES.length, notice.getCategory());
            if (row >= 0 && column >= 0) {
                counts[row][column]++;
            }
        }
        return counts;
    }

    /** Builds the weekly report text. */
    public String buildWeeklyReport(StudentProfile profile, NoticeManager notices, ReminderManager reminders,
                                    LocalDateTime now) {
        StringBuilder sb = new StringBuilder();
        sb.append(RULE).append('\n');
        sb.append("UniHub weekly report\n");
        sb.append("Student : ").append(profile.getName());
        if (!profile.getMatricNo().isEmpty()) {
            sb.append(" (").append(profile.getMatricNo()).append(')');
        }
        sb.append('\n');
        sb.append("Created : ").append(DateUtil.format(now)).append('\n');
        sb.append(RULE).append("\n\n");

        // ---- 1. summary ----
        int high = 0;
        int merged = 0;
        int unverified = 0;
        for (int i = 0; i < notices.getCount(); i++) {
            Notice n = notices.get(i);
            if (n.getPriority(now).equals(Notice.HIGH)) {
                high++;
            }
            if (n.getConfirmations() > 1) {
                merged++;
            }
            if (n.getTrustLevel().equals(Notice.UNVERIFIED)) {
                unverified++;
            }
        }
        sb.append("1. Summary\n");
        sb.append(String.format("   Notices in inbox          : %d%n", notices.getCount()));
        sb.append(String.format("   Unread                    : %d%n", notices.countUnread()));
        sb.append(String.format("   High priority             : %d%n", high));
        sb.append(String.format("   Seen on 2+ channels       : %d%n", merged));
        sb.append(String.format("   Unverified (chat only)    : %d%n", unverified));
        sb.append(String.format("   Overdue reminders         : %d%n%n", reminders.countOverdue(now)));

        // ---- 2. 2D table ----
        int[][] counts = countByChannelAndCategory(notices);
        sb.append("2. Notices by channel and category\n");
        sb.append(String.format("   %-9s", "CHANNEL"));
        for (int c = 0; c < Notice.CATEGORIES.length; c++) {
            sb.append(String.format("%7s", shortName(Notice.CATEGORIES[c])));
        }
        sb.append(String.format("%7s%n", "TOTAL"));
        int[] columnTotals = new int[Notice.CATEGORIES.length];
        for (int r = 0; r < CHANNELS.length; r++) {
            sb.append(String.format("   %-9s", CHANNELS[r]));
            int rowTotal = 0;
            for (int c = 0; c < Notice.CATEGORIES.length; c++) {
                sb.append(String.format("%7d", counts[r][c]));
                rowTotal += counts[r][c];
                columnTotals[c] += counts[r][c];
            }
            sb.append(String.format("%7d%n", rowTotal));
        }
        sb.append(String.format("   %-9s", "TOTAL"));
        int grandTotal = 0;
        for (int c = 0; c < columnTotals.length; c++) {
            sb.append(String.format("%7d", columnTotals[c]));
            grandTotal += columnTotals[c];
        }
        sb.append(String.format("%7d%n%n", grandTotal));

        // ---- 3. high priority, unread ----
        sb.append("3. High-priority notices you have not read\n");
        Notice[] unread = notices.filter("", "", true, "", now);
        int shown = 0;
        for (int i = 0; i < unread.length; i++) {
            if (unread[i].getPriority(now).equals(Notice.HIGH)) {
                sb.append("   - [").append(unread[i].getId()).append("] ").append(unread[i].getTitle())
                  .append("  (").append(unread[i].getSourceLabel()).append(")\n");
                shown++;
            }
        }
        if (shown == 0) {
            sb.append("   Nothing - well done!\n");
        }
        sb.append('\n');

        // ---- 4. reminders ----
        sb.append("4. Reminders for the next 7 days\n");
        Reminder[] upcoming = reminders.upcoming(now, 7);
        if (upcoming.length == 0) {
            sb.append("   No reminders.\n");
        }
        for (int i = 0; i < upcoming.length; i++) {
            Reminder r = upcoming[i];
            sb.append("   - ").append(DateUtil.format(r.getDue())).append("  ").append(r.getTitle());
            if (!r.getVenue().isEmpty()) {
                sb.append(" @ ").append(r.getVenue());
            }
            if (r.isOverdue(now)) {
                sb.append("  [OVERDUE]");
            }
            sb.append('\n');
        }
        sb.append('\n');

        // ---- 5. double-check ----
        sb.append("5. Only seen on WhatsApp/Telegram - double-check on Spectrum\n");
        shown = 0;
        for (int i = 0; i < notices.getCount(); i++) {
            Notice n = notices.get(i);
            if (n.getTrustLevel().equals(Notice.UNVERIFIED) && n.getEventTime() != null && n.getEventTime().isAfter(now)) {
                sb.append("   - [").append(n.getId()).append("] ").append(n.getTitle())
                  .append(" on ").append(DateUtil.format(n.getEventTime())).append('\n');
                shown++;
            }
        }
        if (shown == 0) {
            sb.append("   Nothing to double-check.\n");
        }
        return sb.toString();
    }

    /**
     * Basic daily digest built from UniHub's own rules. It is shown when the
     * AI is unavailable (AIServiceException), so the feature still works.
     */
    public String buildRulesDigest(String studentName, Notice[] unread, Reminder[] upcoming, LocalDateTime now) {
        StringBuilder sb = new StringBuilder();
        sb.append("Hi ").append(studentName).append(", here is your basic digest for ")
          .append(DateUtil.longText(now)).append(".\n\n");

        sb.append("Do today:\n");
        int count = 0;
        for (int i = 0; i < upcoming.length; i++) {
            if (DateUtil.daysUntil(now, upcoming[i].getDue()) <= 0) {
                sb.append("- ").append(upcoming[i].getTitle()).append(" (").append(DateUtil.friendly(upcoming[i].getDue(), now)).append(")\n");
                count++;
            }
        }
        for (int i = 0; i < unread.length && count < 5; i++) {
            if (unread[i].getPriority(now).equals(Notice.HIGH)) {
                sb.append("- Read: ").append(unread[i].getTitle()).append('\n');
                count++;
            }
        }
        if (count == 0) {
            sb.append("Nothing\n");
        }

        sb.append("\nThis week:\n");
        count = 0;
        for (int i = 0; i < upcoming.length; i++) {
            if (DateUtil.daysUntil(now, upcoming[i].getDue()) > 0) {
                sb.append("- ").append(DateUtil.friendly(upcoming[i].getDue(), now)).append(": ").append(upcoming[i].getTitle()).append('\n');
                count++;
            }
        }
        if (count == 0) {
            sb.append("Nothing\n");
        }

        sb.append("\nDouble-check:\n");
        count = 0;
        for (int i = 0; i < unread.length; i++) {
            if (unread[i].getTrustLevel().equals(Notice.UNVERIFIED)) {
                sb.append("- ").append(unread[i].getTitle()).append(" (only on ").append(unread[i].getSourceLabel()).append(")\n");
                count++;
            }
        }
        if (count == 0) {
            sb.append("Nothing\n");
        }
        return sb.toString();
    }

    /** Short column headings for the 2D table. */
    private static String shortName(String category) {
        if (category.equals("ASSIGNMENT")) {
            return "ASSIGN";
        }
        if (category.equals("FINANCE")) {
            return "FINANC";
        }
        return category;
    }
}
