package unihub.model;

import java.time.LocalDateTime;
import unihub.util.DateUtil;
import unihub.util.TextUtil;

/**
 * A reminder for something the student must do or attend, usually created
 * automatically from the date found in a notice (business rule 4).
 */
public class Reminder {

    public static final String PENDING = "PENDING";
    public static final String DONE = "DONE";

    private final String id;
    private final String noticeId;
    private final String title;
    private final LocalDateTime due;
    private final String venue;
    private String status;

    /**
     * @param noticeId the notice this reminder came from ("" if added by hand)
     * @param status   PENDING or DONE
     */
    public Reminder(String id, String noticeId, String title, LocalDateTime due, String venue, String status) {
        this.id = id;
        this.noticeId = TextUtil.safe(noticeId);
        this.title = TextUtil.safe(title);
        this.due = due;
        this.venue = TextUtil.safe(venue);
        this.status = DONE.equals(status) ? DONE : PENDING;
    }

    /** True while the reminder has not been ticked off. */
    public boolean isPending() {
        return PENDING.equals(status);
    }

    /** True when the reminder is still pending but its time has passed. */
    public boolean isOverdue(LocalDateTime now) {
        return isPending() && due.isBefore(now);
    }

    /** Group used by the Upcoming screen: OVERDUE, TODAY, THIS_WEEK, LATER or DONE. */
    public String getBucket(LocalDateTime now) {
        if (!isPending()) {
            return "DONE";
        }
        if (isOverdue(now)) {
            return "OVERDUE";
        }
        long days = DateUtil.daysUntil(now, due);
        if (days == 0) {
            return "TODAY";
        }
        if (days <= 7) {
            return "THIS_WEEK";
        }
        return "LATER";
    }

    /** Ticks the reminder off. */
    public void markDone() {
        status = DONE;
    }

    /** One line of reminders.txt: id|noticeId|title|due|venue|status */
    public String toFileLine() {
        return TextUtil.joinFields(new String[] {id, noticeId, title, DateUtil.format(due), venue, status});
    }

    public String getId() {
        return id;
    }

    public String getNoticeId() {
        return noticeId;
    }

    public String getTitle() {
        return title;
    }

    public LocalDateTime getDue() {
        return due;
    }

    public String getVenue() {
        return venue;
    }

    public String getStatus() {
        return status;
    }

    @Override
    public String toString() {
        return id + " " + DateUtil.format(due) + " " + title;
    }
}
