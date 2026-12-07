package unihub.model;

import java.time.LocalDateTime;

/**
 * A notice captured from a WhatsApp or Telegram group through the Windows or
 * macOS notification centre. Chat groups are not an official channel, so a chat
 * notice stays UNVERIFIED until the same notice also arrives on Spectrum.
 */
public class ChatNotice extends Notice {

    public static final String WHATSAPP = "WHATSAPP";
    public static final String TELEGRAM = "TELEGRAM";

    private final String app;
    private final String groupName;

    /**
     * @param app       WHATSAPP or TELEGRAM
     * @param groupName the group or channel the message was posted in
     */
    public ChatNotice(String sourceRef, String title, String sender, String body,
                      LocalDateTime receivedAt, String app, String groupName) {
        super(sourceRef, title, sender, body, receivedAt);
        this.app = TELEGRAM.equalsIgnoreCase(app) ? TELEGRAM : WHATSAPP;
        this.groupName = groupName == null ? "" : groupName.trim();
    }

    @Override
    public String getType() {
        return "CHAT";
    }

    @Override
    public String getChannel() {
        return app;
    }

    @Override
    public String getSourceLabel() {
        String appName = app.equals(TELEGRAM) ? "Telegram" : "WhatsApp";
        return groupName.isEmpty() ? appName : appName + " / " + groupName;
    }

    /** A chat message is only CONFIRMED once Spectrum carried the same notice. */
    @Override
    public String getTrustLevel() {
        return isConfirmedBySpectrum() ? CONFIRMED : UNVERIFIED;
    }

    @Override
    protected int baseWeight() {
        return 1;
    }

    @Override
    protected String[] extraFields() {
        return new String[] {app, groupName};
    }

    public String getApp() {
        return app;
    }

    public String getGroupName() {
        return groupName;
    }
}
