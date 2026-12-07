package unihub.ui;

import java.time.LocalDateTime;
import java.util.NoSuchElementException;
import java.util.Scanner;
import unihub.exception.InvalidInputException;
import unihub.exception.RecordNotFoundException;
import unihub.exception.SourceUnavailableException;
import unihub.model.Notice;
import unihub.model.Reminder;
import unihub.model.StudentProfile;
import unihub.service.ActionResult;
import unihub.service.UniHubService;
import unihub.source.NoticeSource;
import unihub.util.DateUtil;
import unihub.util.TextUtil;

/**
 * The text-menu version of UniHub, read with Scanner. It offers the same
 * features as the web GUI and calls the same UniHubService, so both always
 * show the same data. Every answer is checked; invalid input is caught
 * (InvalidInputException) and the question is asked again, so the program
 * never crashes on bad input.
 */
public class ConsoleMenu {

    private static final String LINE = "------------------------------------------------------------------------";
    private static final int MAX_ROWS = 40;

    private final UniHubService service;
    private final Scanner input;
    private final String guiUrl;

    /** @param guiUrl address of the web GUI, or "" if it is not running */
    public ConsoleMenu(UniHubService service, Scanner input, String guiUrl) {
        this.service = service;
        this.input = input;
        this.guiUrl = guiUrl;
    }

    /**
     * Shows the menu until the student chooses 0.
     * Returns true when the student chose to exit, false when keyboard input was closed.
     */
    public boolean run() {
        printWelcome();
        try {
            while (true) {
                printMenu();
                int choice = readInt("Choose an option (0-15): ", 0, 15);
                if (choice == 0) {
                    return true;
                }
                handleChoice(choice);
            }
        } catch (NoSuchElementException e) {
            return false;
        }
    }

    // ===================== menu =====================

    private void printWelcome() {
        System.out.println();
        System.out.println(LINE);
        System.out.println("  UniHub - one inbox for every UM notice (Spectrum, WhatsApp, Telegram)");
        if (!guiUrl.isEmpty()) {
            System.out.println("  The GUI is open at " + guiUrl + " - this text menu works at the same time.");
        }
        System.out.println(LINE);
    }

    private void printMenu() {
        System.out.println();
        System.out.printf(" Inbox: %d notices, %d unread | %d overdue reminder(s) | AI: %s%n",
                service.getTotalCount(), service.getUnreadCount(), service.getOverdueCount(), service.getAiState());
        System.out.println("  1. View inbox                  9. Sync sources now");
        System.out.println("  2. Open a notice              10. AI daily digest");
        System.out.println("  3. Search notices             11. Weekly report (saved to file)");
        System.out.println("  4. Add a notice (paste)       12. Import demo notices");
        System.out.println("  5. Delete a notice            13. WhatsApp/Telegram watchlist");
        System.out.println("  6. Upcoming reminders         14. Connect Spectrum");
        System.out.println("  7. Add a reminder             15. Profile and status");
        System.out.println("  8. Mark a reminder done        0. Save and exit");
    }

    /** Runs one menu option. Each custom exception is caught here and explained. */
    private void handleChoice(int choice) {
        try {
            switch (choice) {
                case 1:
                    showInbox();
                    break;
                case 2:
                    openNotice();
                    break;
                case 3:
                    searchNotices();
                    break;
                case 4:
                    addNotice();
                    break;
                case 5:
                    deleteNotice();
                    break;
                case 6:
                    showUpcoming();
                    break;
                case 7:
                    addReminder();
                    break;
                case 8:
                    markReminderDone();
                    break;
                case 9:
                    syncNow();
                    break;
                case 10:
                    dailyDigest();
                    break;
                case 11:
                    weeklyReport();
                    break;
                case 12:
                    System.out.println("  " + service.importDemo());
                    break;
                case 13:
                    manageWatchlist();
                    break;
                case 14:
                    connectSpectrum();
                    break;
                case 15:
                    showProfileAndStatus();
                    break;
                default:
                    break;
            }
        } catch (InvalidInputException e) {
            System.out.println("  ! Invalid input: " + e.getMessage());
        } catch (RecordNotFoundException e) {
            System.out.println("  ! Not found: " + e.getMessage());
        } catch (SourceUnavailableException e) {
            System.out.println("  ! Source problem: " + e.getMessage());
        }
    }

    // ===================== notices =====================

    private void showInbox() {
        System.out.println("  Show: 1 All  2 Unread only  3 Spectrum  4 WhatsApp  5 Telegram  6 Added by me");
        int filter = readInt("  Choose (1-6): ", 1, 6);
        String channel = "";
        boolean unreadOnly = false;
        switch (filter) {
            case 2:
                unreadOnly = true;
                break;
            case 3:
                channel = "SPECTRUM";
                break;
            case 4:
                channel = "WHATSAPP";
                break;
            case 5:
                channel = "TELEGRAM";
                break;
            case 6:
                channel = "MANUAL";
                break;
            default:
                break;
        }
        printNotices(service.listNotices(channel, "", unreadOnly, ""));
    }

    private void openNotice() throws RecordNotFoundException {
        String id = readLine("  Notice ID (e.g. N0001): ");
        Notice notice = service.openNotice(id);
        LocalDateTime now = LocalDateTime.now();
        System.out.println(LINE);
        System.out.println("  " + notice.getId() + "  " + notice.getTitle());
        System.out.println(LINE);
        System.out.println("  From      : " + notice.getSourceLabel() + " (" + notice.getSender() + ")");
        System.out.println("  Received  : " + DateUtil.friendly(notice.getReceivedAt(), now));
        System.out.println("  Trust     : " + notice.getTrustLevel() + trustNote(notice));
        System.out.println("  Category  : " + notice.getCategory() + "    Priority: " + notice.getPriority(now));
        if (notice.getEventTime() != null) {
            System.out.println("  When      : " + DateUtil.friendly(notice.getEventTime(), now));
        }
        if (!notice.getVenue().isEmpty()) {
            System.out.println("  Where     : " + notice.getVenue());
        }
        if (!notice.getSummary().isEmpty()) {
            String by = notice.getAnalysedBy().equals("AI") ? "AI summary" : "Summary";
            System.out.println("  " + by + (by.length() < 10 ? "   " : "") + ": " + notice.getSummary());
        }
        if (!notice.getLink().isEmpty()) {
            System.out.println("  Link      : " + notice.getLink());
        }
        System.out.println();
        System.out.println(notice.getBody());
        System.out.println(LINE);
    }

    private void searchNotices() throws InvalidInputException {
        String keyword = readLine("  Keyword: ");
        if (TextUtil.isBlank(keyword)) {
            throw new InvalidInputException("Type a word to search for.");
        }
        System.out.println("  Categories: EXAM, ASSIGNMENT, CLASS, EVENT, ADMIN, FINANCE, OTHER");
        String category = readLine("  Category (Enter for any): ").trim().toUpperCase();
        if (!category.isEmpty() && !Notice.isValidCategory(category)) {
            throw new InvalidInputException("\"" + category + "\" is not a category.");
        }
        Notice[] results = category.isEmpty() ? service.search(keyword) : service.listNotices("", category, false, keyword);
        System.out.println("  " + results.length + " notice(s) found.");
        printNotices(results);
    }

    private void addNotice() throws InvalidInputException {
        System.out.println("  Where did you see it?  1 WhatsApp  2 Telegram  3 Email  4 Spectrum  5 Other");
        int channel = readInt("  Choose (1-5): ", 1, 5);
        String from = readLine("  Who sent it? (Enter to skip): ");
        System.out.println("  Paste or type the notice. Type END on its own line when you are done.");
        StringBuilder text = new StringBuilder();
        String line = input.nextLine();
        while (!line.trim().equalsIgnoreCase("END")) {
            text.append(line).append('\n');
            line = input.nextLine();
        }
        System.out.println("  Sorting the notice (asking the AI)...");
        ActionResult result = service.addManualNotice(text.toString(), UniHubService.PASTE_CHANNELS[channel - 1], from);
        printAddResult(result);
    }

    private void deleteNotice() throws RecordNotFoundException {
        String id = readLine("  Notice ID to delete: ");
        Notice notice = service.getNotice(id);
        System.out.println("  " + notice.getId() + ": " + notice.getTitle());
        if (!readYesNo("  Delete this notice and its pending reminders? (y/n): ")) {
            System.out.println("  Cancelled.");
            return;
        }
        int removed = service.deleteNotice(notice.getId());
        System.out.println("  Deleted. " + removed + " pending reminder(s) were removed too.");
    }

    // ===================== reminders =====================

    private void showUpcoming() {
        Reminder[] list = service.getPendingReminders();
        if (list.length == 0) {
            System.out.println("  No pending reminders.");
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        String lastBucket = "";
        for (int i = 0; i < list.length; i++) {
            Reminder r = list[i];
            String bucket = r.getBucket(now);
            if (!bucket.equals(lastBucket)) {
                System.out.println();
                System.out.println("  " + bucketTitle(bucket));
                lastBucket = bucket;
            }
            System.out.printf("    %-6s %-24s %s%s%n", r.getId(), DateUtil.friendly(r.getDue(), now), r.getTitle(),
                    r.getVenue().isEmpty() ? "" : "  @ " + r.getVenue());
        }
    }

    private void addReminder() throws InvalidInputException, RecordNotFoundException {
        String noticeId = readLine("  Notice ID (Enter if it is not about a notice): ");
        String title = readLine("  Title (Enter to use the notice title): ");
        String due = readLine("  Date and time (yyyy-MM-dd HH:mm): ");
        String venue = readLine("  Venue (Enter to skip): ");
        Reminder reminder = service.addReminder(noticeId, title, due, venue);
        System.out.println("  Reminder " + reminder.getId() + " set for "
                + DateUtil.friendly(reminder.getDue(), LocalDateTime.now()) + ": " + reminder.getTitle());
    }

    private void markReminderDone() throws RecordNotFoundException {
        String id = readLine("  Reminder ID (e.g. R0001): ");
        Reminder reminder = service.completeReminder(id);
        System.out.println("  Done: " + reminder.getTitle());
    }

    // ===================== sources, AI and reports =====================

    private void syncNow() {
        System.out.println("  Checking Spectrum and WhatsApp/Telegram (new notices are sorted by the AI)...");
        String[] lines = service.syncAll().split("\n");
        for (int i = 0; i < lines.length; i++) {
            System.out.println("  - " + lines[i]);
        }
    }

    private void dailyDigest() {
        System.out.println("  Writing your daily digest (asking the AI)...");
        ActionResult result = service.generateDigest();
        if (result.isUsedAI()) {
            System.out.println("  " + result.getMessage());
        } else {
            System.out.println("  [AI fallback] " + result.getMessage());
        }
        System.out.println(LINE);
        System.out.println(result.getText());
        System.out.println(LINE);
        if (!result.getFilePath().isEmpty()) {
            System.out.println("  Saved to " + result.getFilePath());
        }
    }

    private void weeklyReport() {
        ActionResult result = service.generateWeeklyReport();
        System.out.println(result.getText());
        System.out.println("  " + result.getMessage());
    }

    private void manageWatchlist() {
        while (true) {
            StudentProfile profile = service.getProfile();
            System.out.println();
            System.out.println("  Watched groups (UniHub only captures these chats):");
            if (profile.getWatchCount() == 0) {
                System.out.println("    (none yet)");
            }
            for (int i = 0; i < profile.getWatchCount(); i++) {
                System.out.printf("    %d. %-9s %s%n", i + 1, profile.getWatchApp(i), profile.getWatchName(i));
            }
            System.out.println("  1 Add a group   2 Remove a group   0 Back");
            int choice = readInt("  Choose (0-2): ", 0, 2);
            if (choice == 0) {
                return;
            }
            try {
                if (choice == 1) {
                    System.out.println("  App: 1 WhatsApp  2 Telegram  3 Both");
                    int app = readInt("  Choose (1-3): ", 1, 3);
                    String appName = app == 1 ? "WHATSAPP" : (app == 2 ? "TELEGRAM" : StudentProfile.ANY);
                    String name = readLine("  Group name (as it appears in the notification): ");
                    service.addWatch(appName, name);
                    System.out.println("  Added.");
                } else {
                    int number = readInt("  Number to remove: ", 1, Math.max(1, profile.getWatchCount()));
                    service.removeWatch(number - 1);
                    System.out.println("  Removed.");
                }
            } catch (InvalidInputException e) {
                System.out.println("  ! Invalid input: " + e.getMessage());
            }
        }
    }

    private void connectSpectrum() throws InvalidInputException, SourceUnavailableException {
        if (service.isSpectrumConnected()) {
            System.out.println("  Spectrum is connected. Last check: " + service.getSpectrumSource().getLastStatus());
            System.out.println("  1 Reconnect   2 Disconnect   0 Back");
            int choice = readInt("  Choose (0-2): ", 0, 2);
            if (choice == 0) {
                return;
            }
            if (choice == 2) {
                try {
                    service.disconnectSpectrum();
                    System.out.println("  Disconnected. The token was removed from config.txt.");
                } catch (java.io.IOException e) {
                    System.out.println("  ! Could not update config.txt: " + e.getMessage());
                }
                return;
            }
        }
        System.out.println("  1. In your browser, sign in to Spectrum, press F12 and open the Console tab.");
        System.out.println("  2. In the same tab, open this address:");
        System.out.println("     " + service.getSpectrumLaunchUrl());
        System.out.println("  3. The Console then shows: Failed to launch 'moodlemobile://token=...'");
        System.out.println("     Copy the whole moodlemobile://token=... part and paste it below.");
        String link = readLine("  Link (Enter to cancel): ");
        if (TextUtil.isBlank(link)) {
            System.out.println("  Cancelled.");
            return;
        }
        String user = service.connectSpectrum(link);
        System.out.println("  Connected as " + user + ". Spectrum will be checked every few minutes.");
    }

    private void showProfileAndStatus() throws InvalidInputException {
        StudentProfile profile = service.getProfile();
        LocalDateTime now = LocalDateTime.now();
        System.out.println("  Student : " + profile.getName()
                + (profile.getMatricNo().isEmpty() ? "" : " (" + profile.getMatricNo() + ")"));
        System.out.println("  AI      : " + service.getAiState() + " - " + service.getAiMessage());
        NoticeSource[] sources = service.getSources();
        for (int i = 0; i < sources.length; i++) {
            NoticeSource s = sources[i];
            if (!s.isForThisComputer()) {
                continue;               // e.g. the Windows source on a Mac
            }
            String last = s.getLastRun() == null ? "never" : DateUtil.friendly(s.getLastRun(), now);
            System.out.println("  " + s.getName() + (s.isReady() ? " [on]" : " [off]"));
            System.out.println("      last check: " + last + " - " + s.getLastStatus());
        }
        if (readYesNo("  Edit your name and matric number? (y/n): ")) {
            String name = readLine("  Name: ");
            String matric = readLine("  Matric number: ");
            service.updateProfile(name, matric);
            System.out.println("  Profile saved.");
        }
    }

    // ===================== printing helpers =====================

    private void printNotices(Notice[] list) {
        if (list.length == 0) {
            System.out.println("  No notices here. Try 12 to import demo notices, or 4 to paste one.");
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        System.out.println();
        System.out.printf("  %-6s %-1s %-6s %-10s %-10s %-26s %s%n", "ID", "", "PRIO", "CATEGORY", "TRUST", "FROM", "TITLE");
        for (int i = 0; i < list.length && i < MAX_ROWS; i++) {
            Notice n = list[i];
            String trust = n.getTrustLevel().equals(Notice.USER_ADDED) ? "MINE" : n.getTrustLevel();
            System.out.printf("  %-6s %-1s %-6s %-10s %-10s %-26s %s%n", n.getId(), n.isRead() ? " " : "*",
                    n.getPriority(now), n.getCategory(), trust, TextUtil.shorten(n.getSourceLabel(), 26),
                    TextUtil.shorten(n.getTitle(), 44));
        }
        if (list.length > MAX_ROWS) {
            System.out.println("  ... and " + (list.length - MAX_ROWS) + " more. Use Search (3) to narrow the list.");
        }
        System.out.println("  * = unread. Choose 2 to open a notice.");
    }

    private void printAddResult(ActionResult result) {
        Notice notice = result.getNotice();
        LocalDateTime now = LocalDateTime.now();
        if (!result.isUsedAI()) {
            System.out.println("  [AI fallback] " + result.getMessage());
        }
        if (result.isMerged()) {
            System.out.println("  This notice was already in your inbox, so it was merged into " + notice.getId()
                    + " (now seen on " + notice.getConfirmations() + " channels).");
        } else {
            System.out.println("  Added as " + notice.getId() + ": " + notice.getTitle());
        }
        System.out.println("  Category: " + notice.getCategory() + "   Priority: " + notice.getPriority(now)
                + "   Trust: " + notice.getTrustLevel());
        if (notice.getEventTime() != null) {
            System.out.println("  Date: " + DateUtil.friendly(notice.getEventTime(), now)
                    + (notice.getVenue().isEmpty() ? "" : "   Venue: " + notice.getVenue()));
        }
        if (result.getReminder() != null) {
            System.out.println("  Reminder " + result.getReminder().getId() + " was created automatically.");
        }
    }

    private static String trustNote(Notice notice) {
        switch (notice.getTrustLevel()) {
            case Notice.OFFICIAL:
                return " (from Spectrum, the official channel)";
            case Notice.CONFIRMED:
                return " (also posted on Spectrum)";
            case Notice.UNVERIFIED:
                return " (only seen on " + notice.getSourceLabel() + " - check Spectrum)";
            default:
                return " (added by you)";
        }
    }

    private static String bucketTitle(String bucket) {
        switch (bucket) {
            case "OVERDUE":
                return "OVERDUE";
            case "TODAY":
                return "TODAY";
            case "THIS_WEEK":
                return "NEXT 7 DAYS";
            default:
                return "LATER";
        }
    }

    // ===================== input helpers =====================

    private String readLine(String prompt) {
        System.out.print(prompt);
        return input.nextLine();
    }

    /** Asks until the student types a whole number between min and max. */
    private int readInt(String prompt, int min, int max) {
        while (true) {
            String line = readLine(prompt);
            try {
                return parseNumber(line, min, max);
            } catch (InvalidInputException e) {
                System.out.println("  ! Invalid input: " + e.getMessage());
            }
        }
    }

    /** Asks until the student types y or n. */
    private boolean readYesNo(String prompt) {
        while (true) {
            String answer = readLine(prompt).trim().toLowerCase();
            if (answer.equals("y") || answer.equals("yes")) {
                return true;
            }
            if (answer.equals("n") || answer.equals("no")) {
                return false;
            }
            System.out.println("  ! Invalid input: please type y or n.");
        }
    }

    /**
     * Turns typed text into a number between min and max.
     * Throws InvalidInputException for text such as "abc" or "99".
     */
    public static int parseNumber(String text, int min, int max) throws InvalidInputException {
        String clean = text == null ? "" : text.trim();
        int value;
        try {
            value = Integer.parseInt(clean);
        } catch (NumberFormatException e) {
            throw new InvalidInputException("\"" + clean + "\" is not a number. Enter a number from " + min + " to " + max + ".");
        }
        if (value < min || value > max) {
            throw new InvalidInputException(value + " is out of range. Enter a number from " + min + " to " + max + ".");
        }
        return value;
    }
}
