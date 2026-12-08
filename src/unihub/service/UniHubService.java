package unihub.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import unihub.ai.AIHelper;
import unihub.ai.AnalysisResult;
import unihub.ai.ExtractedNotice;
import unihub.ai.NoticeAnalyzer;
import unihub.exception.AIServiceException;
import unihub.exception.InvalidInputException;
import unihub.exception.RecordNotFoundException;
import unihub.exception.SourceUnavailableException;
import unihub.model.ManualNotice;
import unihub.model.Notice;
import unihub.model.Reminder;
import unihub.model.StudentProfile;
import unihub.source.DemoSource;
import unihub.source.MacNotificationSource;
import unihub.source.NoticeSource;
import unihub.source.SpectrumSource;
import unihub.source.WindowsNotificationSource;
import unihub.storage.AppConfig;
import unihub.storage.FileManager;
import unihub.util.DateUtil;
import unihub.util.TextUtil;

/**
 * The single entry point to UniHub's business logic.
 *
 * The web GUI (ApiServer), the Scanner text menu (ConsoleMenu) and the
 * background SyncWorker all call this class, so every rule lives in one place
 * and both interfaces behave the same way.
 *
 * Three threads use it at the same time, so every method that touches the
 * arrays is synchronized. Slow work (AI requests, downloads from Spectrum) is
 * done outside that lock so the GUI stays responsive during a sync.
 */
public class UniHubService {

    /** Where a pasted notice can say it came from. */
    public static final String[] PASTE_CHANNELS = {"WhatsApp", "Telegram", "Email", "Spectrum", "Other"};

    private final AppConfig config;
    private final FileManager files;
    private final NoticeManager notices = new NoticeManager();
    private final ReminderManager reminders = new ReminderManager();
    private final StudentProfile profile = new StudentProfile();
    private final ReportGenerator reports = new ReportGenerator();
    private final AIHelper ai;
    private final NoticeAnalyzer analyzer;

    private final SpectrumSource spectrum;
    private final WindowsNotificationSource windows;
    private final MacNotificationSource mac;
    private final DemoSource demo;
    /** Every source in one array, used polymorphically by the sync code. */
    private final NoticeSource[] sources;

    /** Only one sync runs at a time (background thread or "Sync now"). */
    private final Object syncLock = new Object();
    private String startupNote = "";

    /** @param baseDir the project folder holding config.txt, data/ and reports/ */
    public UniHubService(File baseDir) throws IOException {
        File configFile = new File(baseDir, "config.txt");
        File example = new File(baseDir, "config.example.txt");
        if (!configFile.exists() && example.exists()) {
            Files.copy(example.toPath(), configFile.toPath());
            startupNote = "Created config.txt from config.example.txt. The AI works through the team AI relay; "
                    + "put your own ai_api_key there to use your own key instead.";
        }
        config = new AppConfig(configFile);
        config.load();
        files = new FileManager(baseDir);
        ai = AIHelper.fromConfig(config, files);   // no key of your own: the team AI relay (SharedAi)
        analyzer = new NoticeAnalyzer(ai);
        spectrum = new SpectrumSource(config);
        File tmpDir = new File(files.getDataDir(), "tmp");
        windows = new WindowsNotificationSource(config, profile, tmpDir);
        mac = new MacNotificationSource(config, profile, tmpDir, this);
        demo = new DemoSource(new File(files.getDataDir(), "demo" + File.separator + "demo_feed.txt"));
        sources = new NoticeSource[] {spectrum, windows, mac, demo};
    }

    // ===================== start-up and saving =====================

    /** Loads every data file. Returns notes and warnings to show the student. */
    public synchronized String[] load() {
        String[] warnings = files.loadAll(notices, reminders, profile);
        if (startupNote.isEmpty()) {
            return warnings;
        }
        String[] all = new String[warnings.length + 1];
        all[0] = startupNote;
        for (int i = 0; i < warnings.length; i++) {
            all[i + 1] = warnings[i];
        }
        return all;
    }

    /** Saves notices, reminders, seen IDs and the profile. */
    public synchronized void saveAll() {
        saveData();
        saveProfile();
    }

    /** Saves notices, reminders and seen IDs; problems are printed, not thrown. */
    private void saveData() {
        try {
            files.saveNotices(notices);
            files.saveReminders(reminders);
            files.saveSeenIds(notices);
        } catch (IOException e) {
            System.err.println("[UniHub] Could not save data: " + e.getMessage());
        }
    }

    private void saveProfile() {
        try {
            files.saveProfile(profile);
        } catch (IOException e) {
            System.err.println("[UniHub] Could not save the profile: " + e.getMessage());
        }
    }

    // ===================== notices =====================

    /** Inbox list with filters (empty text = any), highest priority first. */
    public synchronized Notice[] listNotices(String channel, String category, boolean unreadOnly, String keyword) {
        return notices.filter(channel, category, unreadOnly, keyword, LocalDateTime.now());
    }

    /** Overloaded keyword search across all notices. */
    public synchronized Notice[] search(String keyword) {
        return notices.search(keyword);
    }

    /** Finds a notice without changing it. */
    public synchronized Notice getNotice(String id) throws RecordNotFoundException {
        return notices.findById(id);
    }

    /** Opens a notice: returns it and marks it as read. */
    public synchronized Notice openNotice(String id) throws RecordNotFoundException {
        Notice notice = notices.findById(id);
        if (!notice.isRead()) {
            notice.setRead(true);
            saveData();
        }
        return notice;
    }

    /** Marks a notice as unread again. */
    public synchronized void markUnread(String id) throws RecordNotFoundException {
        notices.findById(id).setRead(false);
        saveData();
    }

    /** Business rule 6: deletes a notice and its pending reminders. Returns how many reminders went. */
    public synchronized int deleteNotice(String id) throws RecordNotFoundException {
        Notice removed = notices.remove(id);
        int removedReminders = reminders.removePendingForNotice(removed.getId());
        saveData();
        return removedReminders;
    }

    /**
     * Lets the student correct a notice they added (for example a date the AI
     * misread). Only notices whose isEditable() is true can be changed:
     * notices from Spectrum, WhatsApp and Telegram stay as they arrived.
     * Every field is checked before anything changes. If the date, title or
     * venue changes, the notice's automatic reminder is moved to match.
     *
     * @param id        the notice ID, e.g. N0005
     * @param title     short title (required)
     * @param text      the full notice text (required)
     * @param channel   where the student saw it (WhatsApp, Telegram, Email, Spectrum, Other)
     * @param from      who sent it ("" means "Me")
     * @param category  one of Notice.CATEGORIES
     * @param priority  HIGH, MEDIUM or LOW (the student's own opinion replaces the AI's)
     * @param eventDate yyyy-MM-dd, or "" for no date
     * @param eventTime HH:mm, or "" for none (09:00, or 23:59 for a deadline)
     * @param venue     place, or ""
     * @param summary   one-sentence summary, or ""
     * @return the edited notice and its new reminder (if any)
     */
    public synchronized ActionResult editNotice(String id, String title, String text, String channel, String from,
                                                String category, String priority, String eventDate, String eventTime,
                                                String venue, String summary)
            throws InvalidInputException, RecordNotFoundException {
        Notice notice = notices.findById(id);
        if (!notice.isEditable()) {
            throw new InvalidInputException("Only notices you added yourself can be edited. "
                    + "Notices from Spectrum, WhatsApp and Telegram stay exactly as they arrived.");
        }
        if (TextUtil.isBlank(title)) {
            throw new InvalidInputException("Give the notice a title.");
        }
        if (TextUtil.isBlank(text)) {
            throw new InvalidInputException("The notice text is empty. Type the message, or delete the notice instead.");
        }
        if (text.length() > 6000) {
            throw new InvalidInputException("That notice is too long (" + text.length() + " characters, the limit is 6000).");
        }
        String channelName = matchChannel(channel);
        String categoryName = TextUtil.safe(category).trim().toUpperCase();
        if (!Notice.isValidCategory(categoryName)) {
            throw new InvalidInputException("\"" + category + "\" is not a category. Choose EXAM, ASSIGNMENT, CLASS, EVENT, ADMIN, FINANCE or OTHER.");
        }
        String priorityName = TextUtil.safe(priority).trim().toUpperCase();
        if (!priorityName.equals(Notice.HIGH) && !priorityName.equals(Notice.MEDIUM) && !priorityName.equals(Notice.LOW)) {
            throw new InvalidInputException("\"" + priority + "\" is not a priority. Choose HIGH, MEDIUM or LOW.");
        }
        LocalDate chosenDate = parseChosenDate(eventDate);
        LocalTime chosenTime = parseChosenTime(eventTime);

        // everything is valid: change the notice
        LocalDateTime oldTime = notice.getEventTime();
        notice.setTitle(TextUtil.shorten(title, 120));
        notice.setBody(text);
        notice.setSender(TextUtil.isBlank(from) ? "Me" : TextUtil.shorten(from, 80));
        if (notice instanceof ManualNotice) {
            ((ManualNotice) notice).setPastedFrom(channelName);
        }
        notice.setCategory(categoryName);
        notice.setAiPriority(priorityName);
        notice.setVenue(TextUtil.shorten(TextUtil.safe(venue), 80));
        notice.setSummary(TextUtil.shorten(TextUtil.safe(summary), 300));
        notice.setEventTime(chosenWhen(chosenDate, chosenTime, notice));
        notice.setAnalysedBy(AnalysisResult.BY_STUDENT);

        // move the automatic reminder: remove the one at the old time, create one for the new time (rule 4)
        LocalDateTime now = LocalDateTime.now();
        reminders.removePendingAt(notice.getId(), oldTime);
        ActionResult result = new ActionResult();
        result.setNotice(notice);
        result.setReminder(reminders.createFromNotice(notice, now));
        result.setMessage("Saved your changes to " + notice.getId() + ".");
        saveData();
        return result;
    }

    /**
     * Adds a notice the student pasted in. The AI sorts it (or the keyword
     * rules when the AI is unavailable), then it is merged or stored and a
     * reminder is created if it has a future date.
     */
    public ActionResult addManualNotice(String text, String channel, String from) throws InvalidInputException {
        return addManualNotice(text, channel, from, null);
    }

    /**
     * Adds a pasted notice that says when it was posted, for example a
     * message read from a screenshot. Words such as "tomorrow" are then read
     * relative to that time instead of now. A missing or future time means now.
     *
     * @param posted when it was posted, or null when unknown
     */
    public ActionResult addManualNotice(String text, String channel, String from, LocalDateTime posted)
            throws InvalidInputException {
        return addManualNotice(text, channel, from, posted, null, null);
    }

    /**
     * Adds a pasted notice whose date the student has already checked, for
     * example on a card read from a screenshot. The AI still sorts it (title,
     * category, priority, summary), but the student's date and time are kept.
     *
     * @param eventDate the date as yyyy-MM-dd, "" for "this notice has no date",
     *                  or null to let the AI find the date
     * @param eventTime the start time as HH:mm, or empty when none is written
     *                  (then 09:00 is used, or 23:59 for a deadline)
     */
    public ActionResult addManualNotice(String text, String channel, String from, LocalDateTime posted,
                                        String eventDate, String eventTime) throws InvalidInputException {
        if (TextUtil.isBlank(text)) {
            throw new InvalidInputException("The notice text is empty. Paste the message first.");
        }
        if (text.length() > 6000) {
            throw new InvalidInputException("That notice is too long (" + text.length() + " characters, the limit is 6000).");
        }
        String channelName = matchChannel(channel);
        LocalDate chosenDate = parseChosenDate(eventDate);    // checked before the slow AI call
        LocalTime chosenTime = parseChosenTime(eventTime);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime receivedAt = posted == null || posted.isAfter(now) ? now : posted;
        ManualNotice notice = new ManualNotice("MANUAL-" + System.currentTimeMillis(), "",
                TextUtil.isBlank(from) ? "Me" : from.trim(), text, receivedAt, channelName);

        AnalysisResult analysis = analyzer.analyse(notice, now);   // slow AI call: outside the lock
        analysis.applyTo(notice);
        if (eventDate != null) {
            notice.setEventTime(chosenWhen(chosenDate, chosenTime, notice));   // the student's date wins
        }
        ActionResult result = storeNew(notice, now);
        result.setUsedAI(analysis.usedAI());
        result.setMessage(analysis.getMessage());
        return result;
    }

    /** Reads the date the student chose (yyyy-MM-dd); null when it is empty. */
    private static LocalDate parseChosenDate(String eventDate) throws InvalidInputException {
        if (TextUtil.isBlank(eventDate)) {
            return null;
        }
        try {
            return LocalDate.parse(eventDate.trim());
        } catch (DateTimeParseException e) {
            throw new InvalidInputException("\"" + eventDate.trim() + "\" is not a valid date. Pick the date again.");
        }
    }

    /** Reads the start time the student chose (HH:mm); null when it is empty. */
    private static LocalTime parseChosenTime(String eventTime) throws InvalidInputException {
        if (TextUtil.isBlank(eventTime)) {
            return null;
        }
        try {
            return LocalTime.parse(eventTime.trim());
        } catch (DateTimeParseException e) {
            throw new InvalidInputException("\"" + eventTime.trim() + "\" is not a valid time. Pick the time again.");
        }
    }

    /** The student's date and time; without a time 09:00 is used, or 23:59 for a deadline. Null when there is no date. */
    private static LocalDateTime chosenWhen(LocalDate date, LocalTime time, Notice notice) {
        if (date == null) {
            return null;
        }
        if (time != null) {
            return date.atTime(time);
        }
        boolean deadline = NoticeAnalyzer.isDeadline(notice.getTitle() + " " + notice.getBody(), notice.getCategory());
        return deadline ? date.atTime(23, 59) : date.atTime(9, 0);
    }

    /** Picture types the AI can read. */
    private static final String[] IMAGE_TYPES = {"data:image/png;base64,", "data:image/jpeg;base64,", "data:image/webp;base64,"};

    /** Largest picture accepted, as base64 text (about 6 MB of image). The GUI shrinks pictures well below this. */
    public static final int MAX_IMAGE_CHARS = 8000000;

    /**
     * Reads a screenshot or photo with the AI and returns the notices in it,
     * copied out word for word. Nothing is saved: the student checks them and
     * then adds the ones they want with addManualNotice.
     *
     * @param imageDataUrl the picture as "data:image/png;base64,..." (PNG, JPEG or WebP)
     * @throws InvalidInputException when the picture is missing, too big or not
     *         an image, or when the AI cannot read it (no key, offline, model without image support)
     */
    public ExtractedNotice[] readNoticeImage(String imageDataUrl) throws InvalidInputException {
        checkImage(imageDataUrl);
        try {
            return analyzer.readImage(imageDataUrl, LocalDateTime.now());   // slow AI call: outside the lock
        } catch (AIServiceException e) {
            throw new InvalidInputException("Reading a picture needs the AI. " + e.getMessage()
                    + " You can still type or paste the text of the notice.");
        }
    }

    /** Checks that the upload is a PNG, JPEG or WebP picture of an acceptable size. */
    public static void checkImage(String imageDataUrl) throws InvalidInputException {
        if (TextUtil.isBlank(imageDataUrl)) {
            throw new InvalidInputException("No picture was received. Choose a screenshot or photo first.");
        }
        if (imageDataUrl.length() > MAX_IMAGE_CHARS) {
            throw new InvalidInputException("That picture is too big. Use a screenshot or a smaller photo (up to about 6 MB).");
        }
        for (int i = 0; i < IMAGE_TYPES.length; i++) {
            if (imageDataUrl.startsWith(IMAGE_TYPES[i]) && imageDataUrl.length() > IMAGE_TYPES[i].length()) {
                return;
            }
        }
        throw new InvalidInputException("That file is not a picture UniHub can read. Use a PNG, JPG or WebP image.");
    }

    /** Checks the channel a pasted notice came from; empty means "Other". */
    private static String matchChannel(String channel) throws InvalidInputException {
        if (TextUtil.isBlank(channel)) {
            return "Other";
        }
        for (int i = 0; i < PASTE_CHANNELS.length; i++) {
            if (PASTE_CHANNELS[i].equalsIgnoreCase(channel.trim())) {
                return PASTE_CHANNELS[i];
            }
        }
        throw new InvalidInputException("Unknown channel \"" + channel + "\". Choose WhatsApp, Telegram, Email, Spectrum or Other.");
    }

    /**
     * Stores a new, already analysed notice: merges it with an existing copy
     * (business rule 2) or adds it, then creates its reminder (rule 4).
     */
    private synchronized ActionResult storeNew(Notice incoming, LocalDateTime now) {
        notices.markSeen(incoming.getSourceRef());
        Notice stored = notices.addOrMerge(incoming);
        ActionResult result = new ActionResult();
        result.setNotice(stored);
        result.setMerged(stored != incoming);
        if (stored != incoming && stored.getEventTime() == null && incoming.getEventTime() != null) {
            stored.setEventTime(incoming.getEventTime());   // the new copy told us the date
            stored.setVenue(incoming.getVenue());
        }
        result.setReminder(reminders.createFromNotice(stored, now));
        saveData();
        return result;
    }

    private synchronized boolean isSeen(String sourceRef) {
        return notices.isSeen(sourceRef);
    }

    /** True when a message with this source ID was imported before (used by the macOS source). */
    public boolean isImported(String sourceRef) {
        return isSeen(sourceRef);
    }

    // ===================== syncing sources =====================

    /** Called by SyncWorker: checks every source whose interval has passed. Returns the number of new notices. */
    public int syncDueSources() {
        LocalDateTime now = LocalDateTime.now();
        int added = 0;
        for (int i = 0; i < sources.length; i++) {
            if (sources[i].isDue(now)) {
                syncSource(sources[i]);
                added += sources[i].getLastNewCount();
            }
        }
        return added;
    }

    /** "Sync now": checks Spectrum and WhatsApp/Telegram straight away. Returns one line per source. */
    public String syncAll() {
        StringBuilder summary = new StringBuilder();
        for (int i = 0; i < sources.length; i++) {
            if (sources[i] == demo || !sources[i].isForThisComputer()) {
                continue;               // the demo and the other operating system's source are skipped
            }
            if (summary.length() > 0) {
                summary.append('\n');
            }
            if (!sources[i].isReady()) {
                summary.append(sources[i].getName()).append(": not set up yet (see the Sources page).");
            } else {
                summary.append(syncSource(sources[i]));
            }
        }
        return summary.toString();
    }

    /** Imports the sample notices in data/demo/demo_feed.txt. */
    public String importDemo() {
        return syncSource(demo);
    }

    /**
     * Collects notices from one source, skips the ones imported before,
     * analyses the new ones with the AI and stores them. A source problem
     * (SourceUnavailableException) is recorded and does not stop UniHub.
     */
    private String syncSource(NoticeSource source) {
        synchronized (syncLock) {
            LocalDateTime now = LocalDateTime.now();
            Notice[] fetched;
            try {
                fetched = source.fetchNotices();
            } catch (SourceUnavailableException e) {
                source.recordRun(now, e.getMessage(), 0);
                return source.getName() + ": " + e.getMessage();
            }
            int added = 0;
            int merged = 0;
            String aiNote = "";
            for (int i = 0; i < fetched.length; i++) {
                Notice incoming = fetched[i];
                if (isSeen(incoming.getSourceRef())) {
                    continue;
                }
                if (TextUtil.isBlank(incoming.getAnalysedBy())) {
                    AnalysisResult analysis = analyzer.analyse(incoming, now);
                    analysis.applyTo(incoming);
                    if (!analysis.usedAI()) {
                        aiNote = analysis.getMessage();
                    }
                }
                ActionResult result = storeNew(incoming, now);
                if (result.isMerged()) {
                    merged++;
                } else {
                    added++;
                }
            }
            String status = added + " new, " + merged + " merged with notices already in the inbox";
            if (!aiNote.isEmpty()) {
                status = status + ". " + aiNote;
            }
            source.recordRun(now, status, added);
            return source.getName() + ": " + status;
        }
    }

    // ===================== reminders =====================

    /** Pending reminders, earliest first. */
    public synchronized Reminder[] getPendingReminders() {
        return reminders.pending();
    }

    /** Pending reminders due in the next days (overdue included). */
    public synchronized Reminder[] getUpcomingReminders(int days) {
        return reminders.upcoming(LocalDateTime.now(), days);
    }

    /** Reminders that belong to one notice. */
    public synchronized Reminder[] getRemindersForNotice(String noticeId) {
        return reminders.forNotice(noticeId);
    }

    /**
     * Adds a reminder typed by the student. noticeId may be empty; when it is
     * given, the notice's title and venue are used for any blank field.
     */
    public synchronized Reminder addReminder(String noticeId, String title, String dueText, String venue)
            throws InvalidInputException, RecordNotFoundException {
        LocalDateTime due = DateUtil.parseUserInput(dueText);
        String finalTitle = TextUtil.safe(title).trim();
        String finalVenue = TextUtil.safe(venue).trim();
        String cleanId = TextUtil.safe(noticeId).trim();
        if (!cleanId.isEmpty()) {
            Notice notice = notices.findById(cleanId);
            cleanId = notice.getId();
            if (finalTitle.isEmpty()) {
                finalTitle = notice.getTitle();
            }
            if (finalVenue.isEmpty()) {
                finalVenue = notice.getVenue();
            }
        }
        Reminder reminder = reminders.addReminder(cleanId, finalTitle, due, finalVenue, LocalDateTime.now());
        saveData();
        return reminder;
    }

    /** Ticks a reminder off. */
    public synchronized Reminder completeReminder(String id) throws RecordNotFoundException {
        Reminder reminder = reminders.markDone(id);
        saveData();
        return reminder;
    }

    // ===================== AI digest and reports =====================

    /**
     * Writes today's digest with the AI and saves it in reports/. If the AI is
     * unavailable (AIServiceException), a basic digest made by UniHub's own
     * rules is shown instead, with a clear message.
     */
    public ActionResult generateDigest() {
        LocalDateTime now = LocalDateTime.now();
        String prompt;
        String fallback;
        boolean nothingToSay;
        synchronized (this) {
            Notice[] unread = notices.filter("", "", true, "", now);
            Reminder[] upcoming = reminders.upcoming(now, 7);
            nothingToSay = unread.length == 0 && upcoming.length == 0;
            prompt = analyzer.buildDigestPrompt(profile.getName(), unread, upcoming, now);
            fallback = reports.buildRulesDigest(profile.getName(), unread, upcoming, now);
        }
        ActionResult result = new ActionResult();
        if (nothingToSay) {
            result.setText("You're all caught up: no unread notices and no reminders in the next 7 days.");
            result.setMessage("Nothing to summarise, so the AI was not asked.");
        } else {
            try {
                result.setText(ai.ask(prompt));          // slow: outside the lock
                result.setUsedAI(true);
                result.setMessage("Written by AI. The reply is also saved in data/ai_log.txt.");
            } catch (AIServiceException e) {
                result.setText(fallback);
                result.setMessage("AI unavailable: " + e.getMessage() + " Showing a basic digest made by UniHub's own rules instead.");
            }
        }
        String header = "UniHub daily digest - " + DateUtil.format(now)
                + (result.isUsedAI() ? " (written by AI)" : " (basic digest, made without AI)");
        try {
            File file = files.writeReport("digest_" + DateUtil.fileDate(now) + ".txt", header + "\n\n" + result.getText());
            result.setFilePath(file.getPath());
        } catch (IOException e) {
            result.setMessage(result.getMessage() + " (Could not save the digest file: " + e.getMessage() + ")");
        }
        return result;
    }

    /** Builds the weekly report and saves it in reports/. */
    public synchronized ActionResult generateWeeklyReport() {
        LocalDateTime now = LocalDateTime.now();
        ActionResult result = new ActionResult();
        result.setText(reports.buildWeeklyReport(profile, notices, reminders, now));
        try {
            File file = files.writeReport("weekly_" + DateUtil.fileDate(now) + ".txt", result.getText());
            result.setFilePath(file.getPath());
            result.setMessage("Report saved to " + file.getPath());
        } catch (IOException e) {
            result.setMessage("Could not save the report: " + e.getMessage());
        }
        return result;
    }

    // ===================== profile, watchlist and Spectrum =====================

    /** Changes the student's name and matric number; if either is invalid, neither changes. */
    public synchronized void updateProfile(String name, String matricNo) throws InvalidInputException {
        profile.update(name, matricNo);
        saveProfile();
    }

    /** Adds a WhatsApp/Telegram group to the watchlist. */
    public synchronized void addWatch(String app, String groupName) throws InvalidInputException {
        profile.addWatch(app, groupName);
        saveProfile();
    }

    /** Removes watchlist entry number index (0-based). */
    public synchronized void removeWatch(int index) throws InvalidInputException {
        profile.removeWatch(index);
        saveProfile();
    }

    /**
     * Connects Spectrum with the link (or token) the student pasted, checks it
     * works, and saves the token in config.txt. Returns the student's name on Spectrum.
     */
    public String connectSpectrum(String pasted) throws InvalidInputException, SourceUnavailableException {
        String token = SpectrumSource.extractToken(pasted);
        String user;
        synchronized (syncLock) {
            String oldToken = config.get("spectrum_token", "");
            config.set("spectrum_token", token);
            spectrum.resetUser();
            try {
                user = spectrum.testConnection();
            } catch (SourceUnavailableException e) {
                config.set("spectrum_token", oldToken);   // keep the old token if the new one fails
                spectrum.resetUser();
                throw e;
            }
        }
        try {
            config.save();
        } catch (IOException e) {
            throw new SourceUnavailableException("Connected, but config.txt could not be saved: " + e.getMessage());
        }
        return user;
    }

    /** Removes the Spectrum token from config.txt. */
    public void disconnectSpectrum() throws IOException {
        synchronized (syncLock) {
            config.set("spectrum_token", "");
            spectrum.resetUser();
            spectrum.recordRun(LocalDateTime.now(), "Disconnected", 0);
            config.save();
        }
    }

    // ===================== status for the screens =====================

    public synchronized StudentProfile getProfile() {
        return profile;
    }

    public synchronized int getTotalCount() {
        return notices.getCount();
    }

    public synchronized int getUnreadCount() {
        return notices.countUnread();
    }

    public synchronized int getOverdueCount() {
        return reminders.countOverdue(LocalDateTime.now());
    }

    /** READY, OFFLINE or NOT_SET_UP. */
    public String getAiState() {
        return ai.getState();
    }

    /** The last AI problem, or a short explanation of the AI state. */
    public String getAiMessage() {
        String state = ai.getState();
        if (state.equals(AIHelper.NOT_SET_UP)) {
            return "Add ai_api_key, ai_api_url and ai_model to config.txt, then restart UniHub.";
        }
        if (state.equals(AIHelper.OFFLINE)) {
            return ai.getLastError();
        }
        if (ai.isUsingTeamRelay()) {
            return "Using the team AI relay (shared by everyone, with a daily limit). "
                    + "Put your own ai_api_key in config.txt to use your own key.";
        }
        return "Using your own AI key from config.txt.";
    }

    /** A copy of the sources array for the Sources page. */
    public NoticeSource[] getSources() {
        NoticeSource[] copy = new NoticeSource[sources.length];
        for (int i = 0; i < sources.length; i++) {
            copy[i] = sources[i];
        }
        return copy;
    }

    public boolean isSpectrumConnected() {
        return spectrum.isReady();
    }

    public String getSpectrumLaunchUrl() {
        return spectrum.getLaunchUrl();
    }

    public NoticeSource getSpectrumSource() {
        return spectrum;
    }

    /** Port for the web GUI (config.txt "port", default 8080). */
    public int getPort() {
        return config.getInt("port", 8080);
    }
}
