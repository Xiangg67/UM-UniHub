package unihub.source;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import unihub.exception.SourceUnavailableException;
import unihub.model.ChatNotice;
import unihub.model.ManualNotice;
import unihub.model.Notice;
import unihub.model.SpectrumNotice;
import unihub.storage.FileManager;
import unihub.util.DateUtil;
import unihub.util.TextUtil;

/**
 * Reads sample notices from data/demo/demo_feed.txt so UniHub can be shown
 * and tested without real Spectrum, WhatsApp or Telegram accounts.
 * It only runs when the student chooses "Import demo notices".
 *
 * Line format: TYPE|minutesAgo|ref|place|sender|title|body
 * {D+n} in the body is replaced by the date n days from today, so the demo
 * always shows upcoming deadlines.
 */
public class DemoSource extends NoticeSource {

    private final File feedFile;

    public DemoSource(File feedFile) {
        this.feedFile = feedFile;
    }

    @Override
    public String getName() {
        return "Demo feed";
    }

    /** 0 = never checked automatically, only when the student asks. */
    @Override
    public int getIntervalSeconds() {
        return 0;
    }

    @Override
    public boolean isReady() {
        return feedFile.exists();
    }

    @Override
    public Notice[] fetchNotices() throws SourceUnavailableException {
        if (!feedFile.exists()) {
            throw new SourceUnavailableException("Demo file not found: " + feedFile.getPath());
        }
        String[] lines;
        try {
            lines = FileManager.readLines(feedFile);
        } catch (IOException e) {
            throw new SourceUnavailableException("Could not read the demo file: " + e.getMessage());
        }
        LocalDateTime now = LocalDateTime.now();
        Notice[] found = new Notice[16];
        int count = 0;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            Notice notice = parseLine(line, now);
            if (notice != null) {
                found = append(found, count, notice);
                count++;
            }
        }
        return trim(found, count);
    }

    /** Builds a notice from one demo line; returns null for a damaged line. */
    private Notice parseLine(String line, LocalDateTime now) {
        String[] f = TextUtil.splitFields(line);
        if (f.length != 7) {
            System.err.println("[UniHub] Demo line skipped (expected 7 fields): " + TextUtil.shorten(line, 60));
            return null;
        }
        int minutesAgo;
        try {
            minutesAgo = Integer.parseInt(f[1].trim());
        } catch (NumberFormatException e) {
            System.err.println("[UniHub] Demo line skipped (minutesAgo is not a number): " + f[1]);
            return null;
        }
        LocalDateTime received = now.minusMinutes(minutesAgo);
        String ref = "DEMO-" + f[2].trim();
        String title = f[5].trim().equals("-") ? "" : f[5];
        String body = fillDates(f[6], now.toLocalDate());
        switch (f[0].trim().toUpperCase()) {
            case "SPECTRUM":
                return new SpectrumNotice(ref, title, f[4], body, received, f[3], "");
            case "WHATSAPP":
                return new ChatNotice(ref, title, f[4], body, received, ChatNotice.WHATSAPP, f[3]);
            case "TELEGRAM":
                return new ChatNotice(ref, title, f[4], body, received, ChatNotice.TELEGRAM, f[3]);
            case "MANUAL":
                return new ManualNotice(ref, title, f[4], body, received, f[3]);
            default:
                System.err.println("[UniHub] Demo line skipped (unknown type): " + f[0]);
                return null;
        }
    }

    /** Replaces every {D+n} with the date n days after today, e.g. {D+2} becomes "3 Dec 2026". */
    public static String fillDates(String text, LocalDate today) {
        StringBuilder sb = new StringBuilder();
        int from = 0;
        while (true) {
            int open = text.indexOf("{D+", from);
            int close = open < 0 ? -1 : text.indexOf('}', open);
            if (open < 0 || close < 0) {
                sb.append(text.substring(from));
                break;
            }
            sb.append(text, from, open);
            try {
                int days = Integer.parseInt(text.substring(open + 3, close).trim());
                sb.append(DateUtil.dayText(today.plusDays(days)));
            } catch (NumberFormatException e) {
                sb.append(text, open, close + 1);   // leave it unchanged
            }
            from = close + 1;
        }
        return sb.toString();
    }
}
