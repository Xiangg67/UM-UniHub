package unihub.source;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import unihub.exception.SourceUnavailableException;
import unihub.model.ChatNotice;
import unihub.model.Notice;
import unihub.model.StudentProfile;
import unihub.storage.AppConfig;
import unihub.util.DateUtil;
import unihub.util.TextUtil;

/**
 * Collects WhatsApp and Telegram group messages from the Windows notification
 * centre. Windows keeps every pop-up notification in a small SQLite database
 * (%LOCALAPPDATA%\Microsoft\Windows\Notifications\wpndatabase.db). UniHub
 * copies that file, reads the WhatsApp/Telegram pop-ups through JDBC and
 * reads the message text out of each pop-up's XML with String methods.
 *
 * Only groups on the student's watchlist are kept (business rule 5).
 * Windows deletes a pop-up once it is dismissed, so this source is checked
 * every 30 seconds.
 *
 * Needs lib/sqlite-jdbc.jar on the class path (see lib/README.txt).
 */
public class WindowsNotificationSource extends NoticeSource {

    private static final String DRIVER = "org.sqlite.JDBC";

    private static final String QUERY =
            "SELECT n.Id, n.ArrivalTime, h.PrimaryId, n.Payload "
            + "FROM Notification n JOIN NotificationHandler h ON n.HandlerId = h.RecordId "
            + "WHERE n.Type = 'toast' AND (h.PrimaryId LIKE '%WhatsApp%' OR h.PrimaryId LIKE '%Telegram%') "
            + "ORDER BY n.ArrivalTime";

    private final AppConfig config;
    private final StudentProfile profile;
    private final File workDir;

    /**
     * @param profile holds the watchlist
     * @param workDir folder where the database copy is made (data/tmp)
     */
    public WindowsNotificationSource(AppConfig config, StudentProfile profile, File workDir) {
        this.config = config;
        this.profile = profile;
        this.workDir = workDir;
    }

    @Override
    public String getName() {
        return "WhatsApp / Telegram (Windows notifications)";
    }

    @Override
    public int getIntervalSeconds() {
        return Math.max(10, config.getInt("notification_poll_seconds", 30));
    }

    /** Only on Windows, and only when it is switched on in config.txt. */
    @Override
    public boolean isReady() {
        return System.getProperty("os.name", "").startsWith("Windows")
                && config.getBoolean("capture_windows_notifications", true);
    }

    @Override
    public Notice[] fetchNotices() throws SourceUnavailableException {
        if (profile.getWatchCount() == 0) {
            throw new SourceUnavailableException("Add your WhatsApp/Telegram class groups to the watchlist first (Sources page).");
        }
        File live = new File(System.getenv("LOCALAPPDATA"), "Microsoft\\Windows\\Notifications\\wpndatabase.db");
        if (!live.exists()) {
            throw new SourceUnavailableException("The Windows notification database was not found (Windows 10/11 only).");
        }
        try {
            Class.forName(DRIVER);
        } catch (ClassNotFoundException e) {
            throw new SourceUnavailableException("SQLite driver missing: put sqlite-jdbc.jar in the lib folder (see lib/README.txt).");
        }

        Notice[] found = new Notice[20];
        int count = 0;
        File copy = copyDatabase(live);
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + copy.getAbsolutePath());
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(QUERY)) {
            while (rows.next()) {
                byte[] payload = rows.getBytes(4);
                if (payload == null) {
                    continue;
                }
                Notice notice = toNotice(rows.getLong(1), rows.getLong(2), rows.getString(3),
                        new String(payload, StandardCharsets.UTF_8));
                if (notice != null) {
                    found = append(found, count, notice);
                    count++;
                }
            }
        } catch (SQLException e) {
            throw new SourceUnavailableException("Could not read the Windows notification database: " + e.getMessage());
        } finally {
            deleteCopy(copy);   // the copy holds every pop-up on this PC, so never leave it lying around
        }
        return trim(found, count);
    }

    /** Deletes the database copy and its journal files. */
    private static void deleteCopy(File copy) {
        String[] suffixes = {"", "-wal", "-shm"};
        for (int i = 0; i < suffixes.length; i++) {
            File file = new File(copy.getPath() + suffixes[i]);
            if (file.exists() && !file.delete()) {
                file.deleteOnExit();
            }
        }
    }

    /**
     * Turns one pop-up into a ChatNotice. Returns null when the chat is not on
     * the watchlist or the pop-up is only a summary such as "5 new messages".
     */
    private Notice toNotice(long id, long arrivalTime, String appId, String xml) {
        String app = appId.toLowerCase().contains("whatsapp") ? ChatNotice.WHATSAPP : ChatNotice.TELEGRAM;
        String[] texts = parseToastTexts(xml);
        if (texts.length < 2) {
            return null;
        }
        String chat = texts[0];
        if (!profile.isWatched(app, chat)) {
            return null;                 // business rule 5: never store chats that are not watched
        }
        StringBuilder message = new StringBuilder();
        for (int i = 1; i < texts.length; i++) {
            if (message.length() > 0) {
                message.append('\n');
            }
            message.append(texts[i]);
        }
        String body = message.toString().trim();
        if (isSummaryOnly(body)) {
            return null;
        }
        String sender = chat;
        int colon = body.indexOf(": ");
        int newline = body.indexOf('\n');
        if (colon > 0 && colon <= 40 && (newline < 0 || colon < newline)) {
            sender = body.substring(0, colon).trim();      // group pop-ups look like "Ali: message"
            body = body.substring(colon + 2).trim();
        }
        return new ChatNotice("WIN-" + id + "-" + arrivalTime, "", sender, body,
                DateUtil.fromFileTime(arrivalTime), app, chat);
    }

    /** Copies the live database (and its -wal/-shm journal files) so Windows is never blocked. */
    private File copyDatabase(File live) throws SourceUnavailableException {
        workDir.mkdirs();
        File copy = new File(workDir, "notifications-copy.db");
        String[] suffixes = {"", "-wal", "-shm"};
        try {
            for (int i = 0; i < suffixes.length; i++) {
                File from = new File(live.getPath() + suffixes[i]);
                File to = new File(copy.getPath() + suffixes[i]);
                if (from.exists()) {
                    Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } else if (to.exists()) {
                    to.delete();
                }
            }
        } catch (IOException e) {
            throw new SourceUnavailableException("Could not copy the Windows notification database: " + e.getMessage());
        }
        return copy;
    }

    /**
     * Reads the text lines of a Windows pop-up. Its XML looks like
     * &lt;toast&gt;&lt;visual&gt;&lt;binding&gt;&lt;text&gt;Group&lt;/text&gt;&lt;text&gt;Ali: hi&lt;/text&gt;...
     * Only indexOf and substring are used.
     */
    public static String[] parseToastTexts(String xml) {
        String[] texts = new String[4];
        int count = 0;
        int from = 0;
        while (true) {
            int open = xml.indexOf("<text", from);
            if (open < 0) {
                break;
            }
            int tagEnd = xml.indexOf('>', open);
            if (tagEnd < 0) {
                break;
            }
            char after = xml.charAt(open + 5);
            if (after != '>' && after != ' ' && after != '/') {
                from = tagEnd + 1;          // another tag that starts with "text", e.g. <textBox>
                continue;
            }
            if (xml.charAt(tagEnd - 1) == '/') {
                from = tagEnd + 1;          // empty <text/>
                continue;
            }
            int close = xml.indexOf("</text>", tagEnd);
            if (close < 0) {
                break;
            }
            String value = TextUtil.decodeEntities(xml.substring(tagEnd + 1, close)).trim();
            if (!value.isEmpty()) {
                if (count == texts.length) {
                    String[] bigger = new String[texts.length * 2];
                    for (int i = 0; i < count; i++) {
                        bigger[i] = texts[i];
                    }
                    texts = bigger;
                }
                texts[count] = value;
                count++;
            }
            from = close + 7;
        }
        String[] result = new String[count];
        for (int i = 0; i < count; i++) {
            result[i] = texts[i];
        }
        return result;
    }

    /** True for pop-ups that only say how many messages arrived, e.g. "5 new messages". */
    private static boolean isSummaryOnly(String body) {
        String lower = body.toLowerCase().trim();
        return lower.endsWith("new messages") || lower.endsWith("new message") || lower.equals("photo")
                || lower.equals("sticker") || lower.isEmpty();
    }
}
