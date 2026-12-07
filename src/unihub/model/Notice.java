package unihub.model;

import java.time.LocalDateTime;
import unihub.util.DateUtil;
import unihub.util.TextUtil;

/**
 * Abstract parent class of every notice in the UniHub inbox.
 *
 * A notice can come from Spectrum (official), from a WhatsApp or Telegram
 * group (captured from Windows notifications) or be pasted in by the student.
 * The fields they share live here. Each subclass overrides the abstract
 * methods to describe its own channel, how far it can be trusted and how much
 * weight it adds to the priority (polymorphism).
 */
public abstract class Notice {

    /** Allowed categories. The AI and the keyword rules must pick one of these. */
    public static final String[] CATEGORIES = {"EXAM", "ASSIGNMENT", "CLASS", "EVENT", "ADMIN", "FINANCE", "OTHER"};

    public static final String HIGH = "HIGH";
    public static final String MEDIUM = "MEDIUM";
    public static final String LOW = "LOW";

    /** Trust levels (business rule 1). */
    public static final String OFFICIAL = "OFFICIAL";
    public static final String CONFIRMED = "CONFIRMED";
    public static final String UNVERIFIED = "UNVERIFIED";
    public static final String USER_ADDED = "USER_ADDED";

    /** Number of fields every notice writes before its subclass-specific fields. */
    public static final int COMMON_FIELD_COUNT = 16;

    private String id = "";
    private String sourceRef;
    private String title;
    private String sender;
    private String body;
    private LocalDateTime receivedAt;
    private String category = "OTHER";
    private String aiPriority = LOW;
    private boolean read = false;
    private int confirmations = 1;
    private String alsoSeenOn = "";
    private LocalDateTime eventTime = null;
    private String venue = "";
    private String analysedBy = "";
    private String summary = "";

    /**
     * @param sourceRef  ID of the message in its source (prevents importing it twice)
     * @param title      short title; the first words of the body are used if empty
     * @param sender     who posted it
     * @param body       the full text
     * @param receivedAt when it arrived (now if null)
     */
    protected Notice(String sourceRef, String title, String sender, String body, LocalDateTime receivedAt) {
        this.sourceRef = TextUtil.safe(sourceRef);
        this.sender = TextUtil.safe(sender).trim();
        this.body = TextUtil.safe(body).trim();
        this.title = TextUtil.safe(title).trim();
        if (this.title.isEmpty()) {
            this.title = TextUtil.firstWords(this.body, 8);
        }
        this.receivedAt = receivedAt == null ? LocalDateTime.now() : receivedAt;
    }

    // ===================== methods each subclass overrides =====================

    /** Type tag written as the first field in notices.txt (SPECTRUM, CHAT or MANUAL). */
    public abstract String getType();

    /** Channel used by the inbox filters: SPECTRUM, WHATSAPP, TELEGRAM or MANUAL. */
    public abstract String getChannel();

    /** Where the notice came from, shown to the student, e.g. "WhatsApp / FSKTM Y1". */
    public abstract String getSourceLabel();

    /** OFFICIAL, CONFIRMED, UNVERIFIED or USER_ADDED (business rule 1). */
    public abstract String getTrustLevel();

    /** Starting priority points for this kind of notice (official sources start higher). */
    protected abstract int baseWeight();

    /** Extra fields this subclass saves after the common fields in notices.txt. */
    protected abstract String[] extraFields();

    /** Link to the original notice. Only Spectrum notices have one, so the default is empty. */
    public String getLink() {
        return "";
    }

    /**
     * True when the student may change this notice after adding it. Notices
     * from Spectrum, WhatsApp and Telegram stay exactly as they arrived, so
     * the default is false; ManualNotice overrides it.
     */
    public boolean isEditable() {
        return false;
    }

    // ===================== business rule 3: priority =====================

    /** Returns HIGH, MEDIUM or LOW. It is worked out again each time, so it rises as a date gets closer. */
    public String getPriority(LocalDateTime now) {
        int score = priorityScore(now);
        if (score >= 6) {
            return HIGH;
        }
        if (score >= 3) {
            return MEDIUM;
        }
        return LOW;
    }

    /**
     * Adds up priority points: the channel's base weight (polymorphic), the
     * category, how soon the date is, the AI's opinion and whether the notice
     * was seen on more than one channel.
     */
    public int priorityScore(LocalDateTime now) {
        int score = baseWeight();
        score += categoryWeight(category);
        if (eventTime != null) {
            long days = DateUtil.daysUntil(now, eventTime);
            if (eventTime.isBefore(now)) {
                score -= 3;          // already over
            } else if (days <= 3) {
                score += 3;          // within 3 days
            } else if (days <= 7) {
                score += 1;          // within a week
            }
        }
        if (HIGH.equals(aiPriority)) {
            score += 2;
        } else if (MEDIUM.equals(aiPriority)) {
            score += 1;
        }
        if (confirmations > 1) {
            score += 1;
        }
        return score;
    }

    /** 3 for HIGH, 2 for MEDIUM, 1 for LOW (used for sorting). */
    public int getPriorityRank(LocalDateTime now) {
        String priority = getPriority(now);
        if (priority.equals(HIGH)) {
            return 3;
        }
        if (priority.equals(MEDIUM)) {
            return 2;
        }
        return 1;
    }

    /** Extra priority points for categories that usually need action. */
    private static int categoryWeight(String category) {
        switch (category) {
            case "EXAM":
            case "ASSIGNMENT":
                return 2;
            case "CLASS":
            case "FINANCE":
            case "ADMIN":
                return 1;
            default:
                return 0;
        }
    }

    // ===================== business rule 2: same notice on several channels =====================

    /** Records that the same notice also arrived on another channel. */
    public void addConfirmation(String channelLabel) {
        confirmations++;
        if (!TextUtil.containsIgnoreCase(alsoSeenOn, channelLabel)) {
            alsoSeenOn = alsoSeenOn.isEmpty() ? channelLabel : alsoSeenOn + ", " + channelLabel;
        }
    }

    /** True when Spectrum (the official channel) also carried this notice. */
    public boolean isConfirmedBySpectrum() {
        return TextUtil.containsIgnoreCase(alsoSeenOn, "Spectrum");
    }

    // ===================== AI / rules results =====================

    /** Stores what the AI (or the keyword rules) worked out about this notice. */
    public void applyAnalysis(String newTitle, String newCategory, String newPriority,
                              LocalDateTime newEventTime, String newVenue, String newSummary, String by) {
        if (!TextUtil.isBlank(newTitle)) {
            title = newTitle.trim();
        }
        setCategory(newCategory);
        setAiPriority(newPriority);
        eventTime = newEventTime;
        venue = TextUtil.safe(newVenue).trim();
        summary = TextUtil.safe(newSummary).trim();
        analysedBy = TextUtil.safe(by);
    }

    /** True when the keyword appears in the title, text, sender, summary, source or category. */
    public boolean matchesKeyword(String keyword) {
        if (TextUtil.isBlank(keyword)) {
            return true;
        }
        String k = keyword.trim();
        return TextUtil.containsIgnoreCase(title, k) || TextUtil.containsIgnoreCase(body, k)
                || TextUtil.containsIgnoreCase(sender, k) || TextUtil.containsIgnoreCase(summary, k)
                || TextUtil.containsIgnoreCase(getSourceLabel(), k) || category.equalsIgnoreCase(k);
    }

    /** True when the category is one of CATEGORIES. */
    public static boolean isValidCategory(String category) {
        for (int i = 0; i < CATEGORIES.length; i++) {
            if (CATEGORIES[i].equals(category)) {
                return true;
            }
        }
        return false;
    }

    // ===================== file format =====================

    /**
     * Turns the notice into one line of notices.txt:
     * TYPE|id|receivedAt|sourceRef|title|sender|category|aiPriority|read|confirmations|
     * alsoSeenOn|eventTime|venue|analysedBy|summary|body|subclass fields...
     */
    public String toFileLine() {
        String[] common = {
            getType(), id, DateUtil.format(receivedAt), sourceRef, title, sender, category, aiPriority,
            String.valueOf(read), String.valueOf(confirmations), alsoSeenOn, DateUtil.format(eventTime),
            venue, analysedBy, summary, body
        };
        String[] extra = extraFields();
        String[] all = new String[common.length + extra.length];
        for (int i = 0; i < common.length; i++) {
            all[i] = common[i];
        }
        for (int i = 0; i < extra.length; i++) {
            all[common.length + i] = extra[i];
        }
        return TextUtil.joinFields(all);
    }

    // ===================== getters and setters =====================

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = TextUtil.safe(id).trim();
    }

    public String getSourceRef() {
        return sourceRef;
    }

    public String getTitle() {
        return title;
    }

    /** Changes the title (used when the student edits a notice they added). */
    public void setTitle(String title) {
        this.title = TextUtil.safe(title).trim();
    }

    public String getSender() {
        return sender;
    }

    /** Changes who sent it (used when the student edits a notice they added). */
    public void setSender(String sender) {
        this.sender = TextUtil.safe(sender).trim();
    }

    public String getBody() {
        return body;
    }

    /** Changes the full text (used when the student edits a notice they added). */
    public void setBody(String body) {
        this.body = TextUtil.safe(body).trim();
    }

    public LocalDateTime getReceivedAt() {
        return receivedAt;
    }

    public String getCategory() {
        return category;
    }

    /** Sets the category, or OTHER when the value is not an allowed category. */
    public void setCategory(String category) {
        String upper = TextUtil.safe(category).trim().toUpperCase();
        this.category = isValidCategory(upper) ? upper : "OTHER";
    }

    public String getAiPriority() {
        return aiPriority;
    }

    /** Sets the AI's priority, or LOW when the value is not HIGH/MEDIUM/LOW. */
    public void setAiPriority(String priority) {
        String upper = TextUtil.safe(priority).trim().toUpperCase();
        if (upper.equals(HIGH) || upper.equals(MEDIUM)) {
            this.aiPriority = upper;
        } else {
            this.aiPriority = LOW;
        }
    }

    public boolean isRead() {
        return read;
    }

    public void setRead(boolean read) {
        this.read = read;
    }

    public int getConfirmations() {
        return confirmations;
    }

    public void setConfirmations(int confirmations) {
        this.confirmations = Math.max(1, confirmations);
    }

    public String getAlsoSeenOn() {
        return alsoSeenOn;
    }

    public void setAlsoSeenOn(String alsoSeenOn) {
        this.alsoSeenOn = TextUtil.safe(alsoSeenOn);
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
        this.venue = TextUtil.safe(venue);
    }

    public String getAnalysedBy() {
        return analysedBy;
    }

    public void setAnalysedBy(String analysedBy) {
        this.analysedBy = TextUtil.safe(analysedBy);
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = TextUtil.safe(summary);
    }

    @Override
    public String toString() {
        return id + " [" + getSourceLabel() + "] " + title;
    }
}
