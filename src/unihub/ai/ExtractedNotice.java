package unihub.ai;

import java.time.LocalDateTime;
import unihub.util.TextUtil;

/**
 * One notice the AI found in a picture (for example one message in a
 * screenshot of a WhatsApp chat): who sent it, where the AI thinks the
 * picture comes from, when it was posted if the picture shows that, and its
 * text copied out word for word, plus the date and start time of the event
 * or deadline it is about (checked by Java's date rules).
 *
 * It is not saved. The student checks it first, and then it is added like a
 * pasted notice.
 */
public class ExtractedNotice {

    private final String sender;
    private final String channel;
    private final LocalDateTime posted;
    private final String text;
    private final LocalDateTime eventTime;
    private final boolean timeStated;

    /**
     * @param sender  who posted it, or "" when the picture does not show it
     * @param channel the AI's guess of where it was seen (e.g. "WhatsApp"), or "" when unsure
     * @param posted  when it was posted, or null when the picture does not show it
     * @param text    the notice text as written in the picture
     * @param eventTime  the date (and time) the notice is about, or null when it has none
     * @param timeStated true when the notice writes the time; false when eventTime only uses a default time
     */
    public ExtractedNotice(String sender, String channel, LocalDateTime posted, String text,
                           LocalDateTime eventTime, boolean timeStated) {
        this.sender = TextUtil.safe(sender).trim();
        this.channel = TextUtil.safe(channel).trim();
        this.posted = posted;
        this.text = TextUtil.safe(text).trim();
        this.eventTime = eventTime;
        this.timeStated = timeStated;
    }

    public String getSender() {
        return sender;
    }

    /** The AI's guess of where it was seen, such as "WhatsApp", or "" when unsure. The student can change it. */
    public String getChannel() {
        return channel;
    }

    /** When it was posted, or null when the picture does not show it. */
    public LocalDateTime getPosted() {
        return posted;
    }

    public String getText() {
        return text;
    }

    /** The date (and time) the notice is about, or null when it has none. */
    public LocalDateTime getEventTime() {
        return eventTime;
    }

    /** True when the notice writes the time; false when the time is only a default the student should check. */
    public boolean isTimeStated() {
        return timeStated;
    }

    @Override
    public String toString() {
        return (sender.isEmpty() ? "?" : sender) + ": " + TextUtil.shorten(text, 60);
    }
}
