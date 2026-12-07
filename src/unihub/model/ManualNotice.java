package unihub.model;

import java.time.LocalDateTime;

/**
 * A notice the student pasted into UniHub themselves, for example a message
 * forwarded by a friend or an email. It is marked USER_ADDED until Spectrum
 * carries the same notice.
 */
public class ManualNotice extends Notice {

    private String channel;

    /**
     * @param channel where the student saw it, e.g. "WhatsApp", "Email" or "Other"
     */
    public ManualNotice(String sourceRef, String title, String sender, String body,
                        LocalDateTime receivedAt, String channel) {
        super(sourceRef, title, sender, body, receivedAt);
        this.channel = channel == null ? "" : channel.trim();
    }

    @Override
    public String getType() {
        return "MANUAL";
    }

    @Override
    public String getChannel() {
        return "MANUAL";
    }

    @Override
    public String getSourceLabel() {
        return channel.isEmpty() ? "Added by me" : "Added by me (from " + channel + ")";
    }

    @Override
    public String getTrustLevel() {
        return isConfirmedBySpectrum() ? CONFIRMED : USER_ADDED;
    }

    @Override
    protected int baseWeight() {
        return 1;
    }

    @Override
    protected String[] extraFields() {
        return new String[] {channel};
    }

    public String getPastedFrom() {
        return channel;
    }

    /** Changes where the student saw it, e.g. "Telegram" (when they edit the notice). */
    public void setPastedFrom(String channel) {
        this.channel = channel == null ? "" : channel.trim();
    }

    /** The student added this notice themselves, so they may correct it later. */
    @Override
    public boolean isEditable() {
        return true;
    }
}
