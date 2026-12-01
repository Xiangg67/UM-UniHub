package unihub.model;

import java.time.LocalDateTime;

/**
 * A notice from Spectrum, UM's official Moodle site: a course announcement
 * or a deadline from the Spectrum calendar. Spectrum is the official channel,
 * so these notices are always OFFICIAL and start with a higher priority weight.
 */
public class SpectrumNotice extends Notice {

    private final String courseName;
    private final String url;

    /**
     * @param courseName the Spectrum course, e.g. "WIX1002 Fundamentals of Programming"
     * @param url        link to the post on Spectrum
     */
    public SpectrumNotice(String sourceRef, String title, String sender, String body,
                          LocalDateTime receivedAt, String courseName, String url) {
        super(sourceRef, title, sender, body, receivedAt);
        this.courseName = courseName == null ? "" : courseName.trim();
        this.url = url == null ? "" : url.trim();
    }

    @Override
    public String getType() {
        return "SPECTRUM";
    }

    @Override
    public String getChannel() {
        return "SPECTRUM";
    }

    @Override
    public String getSourceLabel() {
        return courseName.isEmpty() ? "Spectrum" : "Spectrum / " + courseName;
    }

    /** Spectrum is UM's official channel. */
    @Override
    public String getTrustLevel() {
        return OFFICIAL;
    }

    /** Official notices start with 2 priority points instead of 1. */
    @Override
    protected int baseWeight() {
        return 2;
    }

    @Override
    protected String[] extraFields() {
        return new String[] {courseName, url};
    }

    @Override
    public String getLink() {
        return url;
    }

    public String getCourseName() {
        return courseName;
    }
}
