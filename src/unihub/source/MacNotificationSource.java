package unihub.source;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import unihub.exception.SourceUnavailableException;
import unihub.model.ChatNotice;
import unihub.model.Notice;
import unihub.model.StudentProfile;
import unihub.service.UniHubService;
import unihub.storage.AppConfig;
import unihub.util.DateUtil;
import unihub.util.TextUtil;

/**
 * Collects WhatsApp and Telegram group messages from the macOS notification
 * centre, the Mac version of WindowsNotificationSource.
 *
 * macOS keeps every notification in a small SQLite database
 * (~/Library/Group Containers/group.com.apple.usernoted/db2/db). UniHub copies
 * that file, reads the WhatsApp/Telegram rows through JDBC and deletes the copy.
 * Each notification's text is stored as a binary property list, so UniHub
 * asks macOS's own plutil tool to turn it into XML, then reads the title,
 * subtitle and message out of the XML with String methods.
 *
 * Only groups on the student's watchlist are kept (business rule 5). Only
 * notifications from the last 7 days are read, and a notification is never
 * converted twice: each check only reads rows delivered after the newest one
 * already handled, and rows already imported are skipped before plutil runs.
 *
 * Checking the delivery time (not the row number) matters because an app can
 * replace its notification: Telegram reuses the same row for a newer message
 * and gives it a new delivery time, while WhatsApp adds a new row each time.
 *
 * Needs lib/sqlite-jdbc.jar on the class path and Full Disk Access for the
 * program that runs Java (Terminal or the IDE).
 */
public class MacNotificationSource extends NoticeSource {

    private static final String DRIVER = "org.sqlite.JDBC";
    private static final String PLUTIL = "/usr/bin/plutil";

    /** Only notifications this recent are read (the same window as duplicate merging). */
    private static final int DAYS_BACK = 7;

    private static final String NO_ACCESS = "Cannot open the macOS notification database. Give Full Disk Access to "
            + "Terminal or your IDE (System Settings > Privacy & Security > Full Disk Access), then restart it.";

    private final AppConfig config;
    private final StudentProfile profile;
    private final File workDir;
    private final UniHubService service;

    /**
     * Delivery time (Apple seconds) of the newest notification already handled
     * since start-up; later checks only read notifications delivered after it.
     */
    private double lastHandledTime = 0;
    /** How many notifications in the last check could not be read (damaged records). */
    private int unreadableCount = 0;

    /**
     * @param profile holds the watchlist
     * @param workDir folder where the database copy and temporary files are made (data/tmp)
     * @param service used to skip notifications that were imported before
     */
    public MacNotificationSource(AppConfig config, StudentProfile profile, File workDir, UniHubService service) {
        this.config = config;
        this.profile = profile;
        this.workDir = workDir;
        this.service = service;
    }

    @Override
    public String getName() {
        return "WhatsApp / Telegram (macOS notifications)";
    }

    @Override
    public int getIntervalSeconds() {
        return Math.max(10, config.getInt("notification_poll_seconds", 30));
    }

    /** Only on a Mac, and only when it is switched on in config.txt. */
    @Override
    public boolean isReady() {
        return isForThisComputer() && config.getBoolean("capture_mac_notifications", true);
    }

    /** This source only works on macOS; on Windows the screens hide it. */
    @Override
    public boolean isForThisComputer() {
        return System.getProperty("os.name", "").startsWith("Mac");
    }

    /** Adds a note to the status when some notifications could not be read. */
    @Override
    public synchronized void recordRun(LocalDateTime when, String status, int newCount) {
        String note = "";
        if (unreadableCount == 1) {
            note = ". 1 notification could not be read";
        } else if (unreadableCount > 1) {
            note = ". " + unreadableCount + " notifications could not be read";
        }
        super.recordRun(when, status + note, newCount);
    }

    @Override
    public Notice[] fetchNotices() throws SourceUnavailableException {
        unreadableCount = 0;
        if (profile.getWatchCount() == 0) {
            throw new SourceUnavailableException("Add your WhatsApp/Telegram class groups to the watchlist first (Sources page).");
        }
        File live = findDatabase();
        try {
            Class.forName(DRIVER);
        } catch (ClassNotFoundException e) {
            throw new SourceUnavailableException("SQLite driver missing: put sqlite-jdbc.jar in the lib folder (see lib/README.txt).");
        }

        Notice[] found = new Notice[20];
        int count = 0;
        double newestTime = lastHandledTime;
        File copy = copyDatabase(live);
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + copy.getAbsolutePath());
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(buildQuery(LocalDateTime.now()))) {
            while (rows.next()) {
                long recId = rows.getLong(1);
                double delivered = rows.getDouble(2);
                newestTime = Math.max(newestTime, delivered);
                String sourceRef = "MAC-" + recId + "-" + (long) delivered;
                byte[] data = rows.getBytes(4);
                if (data == null || service.isImported(sourceRef)) {
                    continue;                     // skipped before plutil runs
                }
                String xml = readPlist(data);
                if (xml == null) {
                    unreadableCount++;            // one damaged notification: skip it, keep going
                    continue;
                }
                Notice notice = toNotice(sourceRef, delivered, rows.getString(3), xml);
                if (notice != null) {
                    found = append(found, count, notice);
                    count++;
                }
            }
        } catch (SQLException e) {
            throw new SourceUnavailableException("Could not read the macOS notification database: " + e.getMessage());
        } finally {
            deleteCopy(copy);   // the copy holds every notification on this Mac, so never leave it lying around
        }
        lastHandledTime = newestTime;
        return trim(found, count);
    }

    /**
     * Finds the notification database: macOS 15 and later keep it in a group
     * container, older versions in the per-user folder next to TMPDIR.
     */
    private static File findDatabase() throws SourceUnavailableException {
        File current = new File(System.getProperty("user.home"),
                "Library/Group Containers/group.com.apple.usernoted/db2/db");
        if (current.exists() && current.canRead()) {
            return current;
        }
        String tmp = System.getenv("TMPDIR");    // e.g. /var/folders/xx/yyy/T/
        if (tmp != null) {
            File older = new File(new File(tmp).getParentFile(), "0/com.apple.notificationcenter/db2/db");
            if (older.exists() && older.canRead()) {
                return older;
            }
        }
        throw new SourceUnavailableException(NO_ACCESS);
    }

    /**
     * The SQL for WhatsApp/Telegram rows from the last 7 days that were
     * delivered after the newest notification already handled. A row that an
     * app reused for a newer message has a newer delivery time, so it is read again.
     */
    private String buildQuery(LocalDateTime now) {
        double cutOff = DateUtil.toAppleTime(now.minusDays(DAYS_BACK));
        double since = Math.max(cutOff, lastHandledTime);   // a number made here, so safe to join
        return "SELECT r.rec_id, r.delivered_date, a.identifier, r.data "
                + "FROM record r JOIN app a ON r.app_id = a.app_id "
                + "WHERE (lower(a.identifier) LIKE '%whatsapp%' OR lower(a.identifier) LIKE '%telegram%') "
                + "AND r.delivered_date > " + since + " "
                + "ORDER BY r.delivered_date";
    }

    /**
     * Turns one notification into a ChatNotice. Returns null when neither its
     * title nor its subtitle is a watched chat, or when it is only a summary
     * such as "5 new messages" or "Photo".
     */
    private Notice toNotice(String sourceRef, double delivered, String identifier, String xml) {
        String app = identifier.toLowerCase().contains("whatsapp") ? ChatNotice.WHATSAPP : ChatNotice.TELEGRAM;
        String title = cleanText(plistValue(xml, "titl"));
        String subtitle = cleanText(plistValue(xml, "subt"));
        String chat;
        String sender;
        if (!title.isEmpty() && profile.isWatched(app, title)) {
            chat = title;
            sender = subtitle;
        } else if (!subtitle.isEmpty() && profile.isWatched(app, subtitle)) {
            chat = subtitle;
            sender = title;
        } else {
            return null;                 // business rule 5: never store chats that are not watched
        }
        String body = cleanText(plistValue(xml, "body"));
        if (isSummaryNotification(body)) {
            return null;
        }
        if (sender.isEmpty()) {
            int colon = body.indexOf(": ");
            int newline = body.indexOf('\n');
            if (colon > 0 && colon <= 40 && (newline < 0 || colon < newline)) {
                sender = body.substring(0, colon).trim();      // group messages may look like "Ali: message"
                body = body.substring(colon + 2).trim();
            } else {
                sender = chat;
            }
        }
        return new ChatNotice(sourceRef, "", sender, body, DateUtil.fromAppleTime(delivered), app, chat);
    }

    /**
     * Converts one notification's binary property list to XML text with
     * macOS's plutil tool. Returns null when this one notification is damaged.
     * The temporary file is always deleted.
     */
    private String readPlist(byte[] data) throws SourceUnavailableException {
        workDir.mkdirs();
        File temp = null;
        try {
            temp = File.createTempFile("notification", ".plist", workDir);
            Files.write(temp.toPath(), data);
            ProcessBuilder builder = new ProcessBuilder(PLUTIL, "-convert", "xml1", "-o", "-", temp.getPath());
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process process = builder.start();
            StringBuilder xml = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line = reader.readLine();
                while (line != null) {
                    xml.append(line).append('\n');
                    line = reader.readLine();
                }
            }
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroy();
                return null;
            }
            return process.exitValue() == 0 ? xml.toString() : null;
        } catch (IOException e) {
            throw new SourceUnavailableException("Could not read a macOS notification: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SourceUnavailableException("Could not read a macOS notification: the check was stopped.");
        } finally {
            if (temp != null && temp.exists() && !temp.delete()) {
                temp.deleteOnExit();
            }
        }
    }

    /** Copies the live database (and its -wal/-shm journal files, which hold the newest rows). */
    private File copyDatabase(File live) throws SourceUnavailableException {
        workDir.mkdirs();
        File copy = new File(workDir, "mac-notifications-copy.db");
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
            deleteCopy(copy);
            throw new SourceUnavailableException(NO_ACCESS);
        }
        return copy;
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
     * Reads one text value out of plutil's XML, for example key "titl" in
     * &lt;key&gt;titl&lt;/key&gt;&lt;string&gt;FSKTM Y1&lt;/string&gt;.
     * Returns "" when the key is missing or its value is not text.
     * Only indexOf and substring are used.
     */
    public static String plistValue(String xml, String key) {
        String keyTag = "<key>" + key + "</key>";
        int found = xml.indexOf(keyTag);
        if (found < 0) {
            return "";
        }
        int start = found + keyTag.length();
        while (start < xml.length() && Character.isWhitespace(xml.charAt(start))) {
            start++;
        }
        if (!xml.startsWith("<string>", start)) {
            return "";                   // e.g. <string/> (empty) or a number
        }
        int open = start + "<string>".length();
        int close = xml.indexOf("</string>", open);
        if (close < 0) {
            return "";
        }
        return TextUtil.decodeEntities(xml.substring(open, close));
    }

    /**
     * Removes the invisible direction marks (U+200E, U+200F, U+202A to U+202E)
     * that macOS apps put around names and messages, then trims.
     */
    public static String cleanText(String text) {
        StringBuilder sb = new StringBuilder();
        String safe = TextUtil.safe(text);
        for (int i = 0; i < safe.length(); i++) {
            char c = safe.charAt(i);
            boolean mark = c == '‎' || c == '‏' || (c >= '‪' && c <= '‮');
            if (!mark) {
                sb.append(c);
            }
        }
        return sb.toString().trim();
    }

    /**
     * True for notifications with no real message, such as "5 new messages"
     * or "📷 Photo". Leading emoji and symbols are skipped, then the shared
     * isSummaryOnly rule from NoticeSource is used.
     */
    public static boolean isSummaryNotification(String body) {
        String text = cleanText(body);
        int start = 0;
        while (start < text.length() && !Character.isLetterOrDigit(text.charAt(start))) {
            start++;
        }
        return isSummaryOnly(text.substring(start));
    }
}
