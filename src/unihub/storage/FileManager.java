package unihub.storage;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import unihub.exception.DataFileException;
import unihub.exception.InvalidInputException;
import unihub.model.ChatNotice;
import unihub.model.ManualNotice;
import unihub.model.Notice;
import unihub.model.Reminder;
import unihub.model.SpectrumNotice;
import unihub.model.StudentProfile;
import unihub.service.NoticeManager;
import unihub.service.ReminderManager;
import unihub.util.DateUtil;
import unihub.util.TextUtil;

/**
 * Saves all UniHub data to .txt files in the data folder and loads it back
 * when the program starts again. Reports go to the reports folder.
 *
 * Every data file is plain UTF-8 text with one record per line and fields
 * separated by '|'. Lines starting with '#' are comments describing the
 * format (see docs/FILE_FORMATS.md). Files are written to a .tmp file first
 * and then moved into place, so a crash while saving cannot leave half a file.
 */
public class FileManager {

    public static final String NOTICES_FILE = "notices.txt";
    public static final String REMINDERS_FILE = "reminders.txt";
    public static final String PROFILE_FILE = "profile.txt";
    public static final String WATCHLIST_FILE = "watchlist.txt";
    public static final String SEEN_FILE = "seen_ids.txt";
    public static final String AI_LOG_FILE = "ai_log.txt";

    private final File dataDir;
    private final File reportsDir;

    private String[] warnings = new String[10];
    private int warningCount = 0;

    /** @param baseDir the project folder that holds data/ and reports/ */
    public FileManager(File baseDir) {
        dataDir = new File(baseDir, "data");
        reportsDir = new File(baseDir, "reports");
        dataDir.mkdirs();
        reportsDir.mkdirs();
    }

    // ===================== load everything =====================

    /**
     * Loads every data file. A missing file is simply empty; a damaged line is
     * skipped and reported as a warning so the rest still loads.
     */
    public String[] loadAll(NoticeManager notices, ReminderManager reminders, StudentProfile profile) {
        warningCount = 0;
        try {
            loadNotices(notices);
        } catch (IOException e) {
            addWarning("Could not read " + NOTICES_FILE + ": " + e.getMessage());
        }
        try {
            loadReminders(reminders);
        } catch (IOException e) {
            addWarning("Could not read " + REMINDERS_FILE + ": " + e.getMessage());
        }
        try {
            loadProfile(profile);
        } catch (IOException e) {
            addWarning("Could not read " + PROFILE_FILE + " or " + WATCHLIST_FILE + ": " + e.getMessage());
        }
        try {
            loadSeenIds(notices);
        } catch (IOException e) {
            addWarning("Could not read " + SEEN_FILE + ": " + e.getMessage());
        }
        return getWarnings();
    }

    // ===================== notices.txt =====================

    private void loadNotices(NoticeManager manager) throws IOException {
        File file = dataFile(NOTICES_FILE);
        if (!file.exists()) {
            return;
        }
        String[] lines = readLines(file);
        for (int i = 0; i < lines.length; i++) {
            if (isCommentOrBlank(lines[i])) {
                continue;
            }
            try {
                manager.add(parseNotice(lines[i], i + 1));
            } catch (DataFileException e) {
                addWarning(e.getMessage() + " (line skipped)");
            }
        }
    }

    /** Saves every notice, one per line. */
    public void saveNotices(NoticeManager manager) throws IOException {
        String[] lines = new String[manager.getCount() + 2];
        lines[0] = "# UniHub notices - one notice per line, fields separated by | (see docs/FILE_FORMATS.md)";
        lines[1] = "# TYPE|id|receivedAt|sourceRef|title|sender|category|aiPriority|read|confirmations|"
                + "alsoSeenOn|eventTime|venue|analysedBy|summary|body|extra fields";
        for (int i = 0; i < manager.getCount(); i++) {
            lines[i + 2] = manager.get(i).toFileLine();
        }
        writeLines(dataFile(NOTICES_FILE), lines, lines.length);
    }

    /**
     * Rebuilds a notice from one line of notices.txt. The TYPE field decides
     * which subclass is created (SpectrumNotice, ChatNotice or ManualNotice).
     */
    public static Notice parseNotice(String line, int lineNumber) throws DataFileException {
        String[] f = TextUtil.splitFields(line);
        if (f.length < Notice.COMMON_FIELD_COUNT + 1) {
            throw new DataFileException(NOTICES_FILE, lineNumber,
                    "expected at least " + (Notice.COMMON_FIELD_COUNT + 1) + " fields but found " + f.length);
        }
        LocalDateTime received;
        LocalDateTime eventTime;
        try {
            received = DateUtil.parseStored(f[2]);
            eventTime = DateUtil.parseStored(f[11]);
        } catch (DateTimeParseException e) {
            throw new DataFileException(NOTICES_FILE, lineNumber, "bad date \"" + e.getParsedString() + "\"");
        }
        Notice notice;
        switch (f[0]) {
            case "SPECTRUM":
                requireFields(f, Notice.COMMON_FIELD_COUNT + 2, lineNumber);
                notice = new SpectrumNotice(f[3], f[4], f[5], f[15], received, f[16], f[17]);
                break;
            case "CHAT":
                requireFields(f, Notice.COMMON_FIELD_COUNT + 2, lineNumber);
                notice = new ChatNotice(f[3], f[4], f[5], f[15], received, f[16], f[17]);
                break;
            case "MANUAL":
                notice = new ManualNotice(f[3], f[4], f[5], f[15], received, f[16]);
                break;
            default:
                throw new DataFileException(NOTICES_FILE, lineNumber, "unknown notice type \"" + f[0] + "\"");
        }
        if (TextUtil.isBlank(f[1])) {
            throw new DataFileException(NOTICES_FILE, lineNumber, "the notice ID is missing");
        }
        int confirmations;
        try {
            confirmations = Integer.parseInt(f[9].trim());
        } catch (NumberFormatException e) {
            throw new DataFileException(NOTICES_FILE, lineNumber, "confirmations must be a number, not \"" + f[9] + "\"");
        }
        notice.setId(f[1]);
        notice.setCategory(f[6]);
        notice.setAiPriority(f[7]);
        notice.setRead(Boolean.parseBoolean(f[8].trim()));
        notice.setConfirmations(confirmations);
        notice.setAlsoSeenOn(f[10]);
        notice.setEventTime(eventTime);
        notice.setVenue(f[12]);
        notice.setAnalysedBy(f[13]);
        notice.setSummary(f[14]);
        return notice;
    }

    // ===================== reminders.txt =====================

    private void loadReminders(ReminderManager manager) throws IOException {
        File file = dataFile(REMINDERS_FILE);
        if (!file.exists()) {
            return;
        }
        String[] lines = readLines(file);
        for (int i = 0; i < lines.length; i++) {
            if (isCommentOrBlank(lines[i])) {
                continue;
            }
            try {
                manager.add(parseReminder(lines[i], i + 1));
            } catch (DataFileException e) {
                addWarning(e.getMessage() + " (line skipped)");
            }
        }
    }

    /** Saves every reminder, one per line. */
    public void saveReminders(ReminderManager manager) throws IOException {
        String[] lines = new String[manager.getCount() + 2];
        lines[0] = "# UniHub reminders - one reminder per line (see docs/FILE_FORMATS.md)";
        lines[1] = "# id|noticeId|title|due|venue|status";
        for (int i = 0; i < manager.getCount(); i++) {
            lines[i + 2] = manager.get(i).toFileLine();
        }
        writeLines(dataFile(REMINDERS_FILE), lines, lines.length);
    }

    /** Rebuilds a reminder from one line of reminders.txt. */
    public static Reminder parseReminder(String line, int lineNumber) throws DataFileException {
        String[] f = TextUtil.splitFields(line);
        if (f.length != 6) {
            throw new DataFileException(REMINDERS_FILE, lineNumber, "expected 6 fields but found " + f.length);
        }
        LocalDateTime due;
        try {
            due = DateUtil.parseStored(f[3]);
        } catch (DateTimeParseException e) {
            throw new DataFileException(REMINDERS_FILE, lineNumber, "bad date \"" + f[3] + "\"");
        }
        if (due == null) {
            throw new DataFileException(REMINDERS_FILE, lineNumber, "the due date is missing");
        }
        if (!f[5].equals(Reminder.PENDING) && !f[5].equals(Reminder.DONE)) {
            throw new DataFileException(REMINDERS_FILE, lineNumber, "status must be PENDING or DONE");
        }
        return new Reminder(f[0], f[1], f[2], due, f[4], f[5]);
    }

    // ===================== profile.txt and watchlist.txt =====================

    private void loadProfile(StudentProfile profile) throws IOException {
        File file = dataFile(PROFILE_FILE);
        if (file.exists()) {
            String[] lines = readLines(file);
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                int equals = line.indexOf('=');
                if (isCommentOrBlank(line) || equals < 0) {
                    continue;
                }
                String key = line.substring(0, equals).trim();
                String value = line.substring(equals + 1).trim();
                try {
                    if (key.equals("NAME") && !value.isEmpty()) {
                        profile.setName(value);
                    } else if (key.equals("MATRIC")) {
                        profile.setMatricNo(value);
                    }
                } catch (InvalidInputException e) {
                    addWarning(PROFILE_FILE + " line " + (i + 1) + ": " + e.getMessage());
                }
            }
        }
        File watchFile = dataFile(WATCHLIST_FILE);
        if (watchFile.exists()) {
            String[] lines = readLines(watchFile);
            for (int i = 0; i < lines.length; i++) {
                if (isCommentOrBlank(lines[i])) {
                    continue;
                }
                String[] f = TextUtil.splitFields(lines[i]);
                try {
                    if (f.length != 2) {
                        throw new InvalidInputException("expected APP|group name");
                    }
                    profile.addWatch(f[0], f[1]);
                } catch (InvalidInputException e) {
                    addWarning(WATCHLIST_FILE + " line " + (i + 1) + ": " + e.getMessage() + " (line skipped)");
                }
            }
        }
    }

    /** Saves profile.txt and watchlist.txt. */
    public void saveProfile(StudentProfile profile) throws IOException {
        String[] profileLines = {
            "# UniHub student profile (KEY=value)",
            "NAME=" + TextUtil.oneLine(profile.getName()),
            "MATRIC=" + profile.getMatricNo()
        };
        writeLines(dataFile(PROFILE_FILE), profileLines, profileLines.length);

        String[] watchLines = new String[profile.getWatchCount() + 2];
        watchLines[0] = "# WhatsApp/Telegram groups UniHub may capture. Format: APP|group name";
        watchLines[1] = "# APP is WHATSAPP, TELEGRAM or ANY. Chats not listed here are never stored.";
        for (int i = 0; i < profile.getWatchCount(); i++) {
            watchLines[i + 2] = TextUtil.joinFields(new String[] {profile.getWatchApp(i), profile.getWatchName(i)});
        }
        writeLines(dataFile(WATCHLIST_FILE), watchLines, watchLines.length);
    }

    // ===================== seen_ids.txt =====================

    private void loadSeenIds(NoticeManager manager) throws IOException {
        File file = dataFile(SEEN_FILE);
        if (!file.exists()) {
            return;
        }
        String[] lines = readLines(file);
        for (int i = 0; i < lines.length; i++) {
            if (!isCommentOrBlank(lines[i])) {
                manager.markSeen(lines[i].trim());
            }
        }
    }

    /** Saves the source IDs of every message imported so far. */
    public void saveSeenIds(NoticeManager manager) throws IOException {
        String[] lines = new String[manager.getSeenCount() + 1];
        lines[0] = "# Source IDs already imported (one per line), so nothing is imported twice";
        for (int i = 0; i < manager.getSeenCount(); i++) {
            lines[i + 1] = manager.getSeenRef(i);
        }
        writeLines(dataFile(SEEN_FILE), lines, lines.length);
    }

    // ===================== logs and reports =====================

    /** Adds one line to the end of a data file (used for ai_log.txt). */
    public synchronized void appendLine(String fileName, String line) throws IOException {
        File file = dataFile(fileName);
        boolean isNew = !file.exists();
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(file, true), StandardCharsets.UTF_8))) {
            if (isNew && fileName.equals(AI_LOG_FILE)) {
                out.println("# Every AI reply shown to the student. Format: time | task | reply (\\n = line break)");
            }
            out.println(line);
        }
    }

    /** Writes a report into the reports folder and returns the file. */
    public File writeReport(String fileName, String content) throws IOException {
        File file = new File(reportsDir, fileName);
        String[] lines = content.split("\n", -1);
        writeLines(file, lines, lines.length);
        return file;
    }

    /** Returns a file inside the data folder. */
    public File dataFile(String name) {
        return new File(dataDir, name);
    }

    public File getDataDir() {
        return dataDir;
    }

    // ===================== warnings =====================

    /** Records a problem found while loading (shown to the student at start-up). */
    public void addWarning(String warning) {
        if (warningCount == warnings.length) {
            String[] bigger = new String[warnings.length * 2];
            for (int i = 0; i < warningCount; i++) {
                bigger[i] = warnings[i];
            }
            warnings = bigger;
        }
        warnings[warningCount] = warning;
        warningCount++;
    }

    /** Returns a copy of the warnings collected so far. */
    public String[] getWarnings() {
        String[] copy = new String[warningCount];
        for (int i = 0; i < warningCount; i++) {
            copy[i] = warnings[i];
        }
        return copy;
    }

    // ===================== low-level text file helpers =====================

    /** Reads a UTF-8 text file into an array of lines. */
    public static String[] readLines(File file) throws IOException {
        String[] lines = new String[64];
        int count = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            while (line != null) {
                if (count == 0 && line.startsWith("﻿")) {
                    line = line.substring(1);   // remove the byte-order mark some editors add
                }
                if (count == lines.length) {
                    String[] bigger = new String[lines.length * 2];
                    for (int i = 0; i < count; i++) {
                        bigger[i] = lines[i];
                    }
                    lines = bigger;
                }
                lines[count] = line;
                count++;
                line = reader.readLine();
            }
        }
        String[] result = new String[count];
        for (int i = 0; i < count; i++) {
            result[i] = lines[i];
        }
        return result;
    }

    /**
     * Writes the first count lines to a UTF-8 text file. The text goes to a
     * .tmp file first, which then replaces the real file in one step.
     */
    public static void writeLines(File target, String[] lines, int count) throws IOException {
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        File temp = new File(target.getPath() + ".tmp");
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(temp), StandardCharsets.UTF_8))) {
            for (int i = 0; i < count; i++) {
                out.println(lines[i]);
            }
        }
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    /** True for empty lines and '#' comment lines. */
    private static boolean isCommentOrBlank(String line) {
        return line.trim().isEmpty() || line.trim().startsWith("#");
    }

    /** Checks that a line has enough fields for its notice type. */
    private static void requireFields(String[] fields, int needed, int lineNumber) throws DataFileException {
        if (fields.length < needed) {
            throw new DataFileException(NOTICES_FILE, lineNumber,
                    "expected " + needed + " fields but found " + fields.length);
        }
    }
}
