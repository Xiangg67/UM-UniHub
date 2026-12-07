package unihub.source;

import java.time.LocalDateTime;
import unihub.exception.SourceUnavailableException;
import unihub.model.Notice;

/**
 * Abstract parent of every place UniHub collects notices from.
 *
 * Each subclass overrides fetchNotices() to collect notices in its own way
 * (Moodle web service, Windows notification database, demo text file) and
 * getIntervalSeconds() to say how often it should be checked. The sync code
 * keeps them in one NoticeSource[] array and treats them the same way
 * (polymorphism).
 */
public abstract class NoticeSource {

    private LocalDateTime lastRun = null;
    private String lastStatus = "Not checked yet";
    private int lastNewCount = 0;

    /** Name shown on the Sources page. */
    public abstract String getName();

    /** How often the background sync checks this source; 0 means "only when asked". */
    public abstract int getIntervalSeconds();

    /** True when the source is set up and can be checked. */
    public abstract boolean isReady();

    /**
     * Collects the notices currently available from this source. It may return
     * notices that were imported before; UniHub skips those by their source ID.
     */
    public abstract Notice[] fetchNotices() throws SourceUnavailableException;

    /**
     * False for a source that only works on another operating system, such as
     * the Windows notification source on a Mac. The screens hide those sources.
     * Most sources work everywhere, so the default is true.
     */
    public boolean isForThisComputer() {
        return true;
    }

    /** True when the source is ready and its interval has passed since the last check. */
    public synchronized boolean isDue(LocalDateTime now) {
        if (getIntervalSeconds() <= 0 || !isReady()) {
            return false;
        }
        return lastRun == null || !now.isBefore(lastRun.plusSeconds(getIntervalSeconds()));
    }

    /** Remembers the result of the last check for the Sources page. */
    public synchronized void recordRun(LocalDateTime when, String status, int newCount) {
        lastRun = when;
        lastStatus = status;
        lastNewCount = newCount;
    }

    public synchronized LocalDateTime getLastRun() {
        return lastRun;
    }

    public synchronized String getLastStatus() {
        return lastStatus;
    }

    public synchronized int getLastNewCount() {
        return lastNewCount;
    }

    /** Helper for subclasses: adds a notice to an array, doubling it when full. */
    protected static Notice[] append(Notice[] list, int count, Notice notice) {
        Notice[] target = list;
        if (count == list.length) {
            target = new Notice[list.length * 2];
            for (int i = 0; i < count; i++) {
                target[i] = list[i];
            }
        }
        target[count] = notice;
        return target;
    }

    /** Helper for subclasses: returns an array holding exactly the first count notices. */
    protected static Notice[] trim(Notice[] list, int count) {
        Notice[] result = new Notice[count];
        for (int i = 0; i < count; i++) {
            result[i] = list[i];
        }
        return result;
    }

    /**
     * Helper for the notification sources: true for pop-ups that only say how
     * many messages arrived ("5 new messages") or that hold no text ("Photo").
     */
    protected static boolean isSummaryOnly(String body) {
        String lower = body.toLowerCase().trim();
        return lower.endsWith("new messages") || lower.endsWith("new message") || lower.equals("photo")
                || lower.equals("sticker") || lower.isEmpty();
    }
}
