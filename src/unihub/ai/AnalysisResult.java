package unihub.ai;

import java.time.LocalDateTime;
import unihub.model.Notice;

/**
 * What UniHub worked out about one notice: a short title, its category and
 * priority, the date and place it is about, and a one-sentence summary.
 * It comes from the AI, or from the keyword rules when the AI is unavailable.
 */
public class AnalysisResult {

    public static final String BY_AI = "AI";
    public static final String BY_RULES = "RULES";
    /** analysedBy of a notice the student has edited: they checked every field themselves. */
    public static final String BY_STUDENT = "EDITED";

    private String title = "";
    private String category = "OTHER";
    private String priority = Notice.LOW;
    private LocalDateTime eventTime = null;
    private String venue = "";
    private String summary = "";
    private String analysedBy = BY_RULES;
    private String message = "";

    /** Copies the result into the notice. */
    public void applyTo(Notice notice) {
        notice.applyAnalysis(title, category, priority, eventTime, venue, summary, analysedBy);
    }

    /** True when the AI produced this result. */
    public boolean usedAI() {
        return BY_AI.equals(analysedBy);
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title == null ? "" : title;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public LocalDateTime getEventTime() {
        return eventTime;
    }

    public void setEventTime(LocalDateTime eventTime) {
        this.eventTime = eventTime;
    }

    public String getVenue() {
        return venue;
    }

    public void setVenue(String venue) {
        this.venue = venue == null ? "" : venue;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary == null ? "" : summary;
    }

    public String getAnalysedBy() {
        return analysedBy;
    }

    public void setAnalysedBy(String analysedBy) {
        this.analysedBy = analysedBy;
    }

    /** Explanation shown to the student, e.g. why the fallback rules were used. */
    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message == null ? "" : message;
    }
}
