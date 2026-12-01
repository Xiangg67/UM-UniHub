package unihub.service;

import unihub.model.Notice;
import unihub.model.Reminder;

/**
 * The outcome of an action such as adding a notice or writing the digest,
 * passed back to the GUI or the text menu so they can tell the student what
 * happened (for example "merged with N0003" or "AI unavailable").
 */
public class ActionResult {

    private Notice notice;
    private Reminder reminder;
    private boolean merged;
    private boolean usedAI;
    private String message = "";
    private String text = "";
    private String filePath = "";

    public Notice getNotice() {
        return notice;
    }

    public void setNotice(Notice notice) {
        this.notice = notice;
    }

    /** The reminder created automatically, or null. */
    public Reminder getReminder() {
        return reminder;
    }

    public void setReminder(Reminder reminder) {
        this.reminder = reminder;
    }

    /** True when the notice was merged into an existing one (business rule 2). */
    public boolean isMerged() {
        return merged;
    }

    public void setMerged(boolean merged) {
        this.merged = merged;
    }

    /** True when the AI answered; false when the keyword fallback was used. */
    public boolean isUsedAI() {
        return usedAI;
    }

    public void setUsedAI(boolean usedAI) {
        this.usedAI = usedAI;
    }

    /** A message for the student, e.g. the AI fallback explanation. */
    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message == null ? "" : message;
    }

    /** Text produced by the action, e.g. the digest or report. */
    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text == null ? "" : text;
    }

    /** File the result was saved to, if any. */
    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath == null ? "" : filePath;
    }
}
