package unihub.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import unihub.ai.AIHelper;
import unihub.ai.AnalysisResult;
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
            startupNote = "Created config.txt from config.example.txt. Add your AI key there to switch on the AI features.";
        }
        config = new AppConfig(configFile);
        config.load();
        files = new FileManager(baseDir);
        ai = new AIHelper(config.get("ai_api_url"), config.get("ai_api_key"), config.get("ai_model"), files);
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
     * Adds a notice the student pasted in. The AI sorts it (or the keyword
     * rules when the AI is unavailable), then it is merged or stored and a
     * reminder is created if it has a future date.
     */
    public ActionResult addManualNotice(String text, String channel, String from) throws InvalidInputException {
        if (TextUtil.isBlank(text)) {
            throw new InvalidInputException("The notice text is empty. Paste the message first.");
        }
        if (text.length() > 6000) {
            throw new InvalidInputException("That notice is too long (" + text.length() + " characters, the limit is 6000).");
        }
        String channelName = matchChannel(channel);
        LocalDateTime now = LocalDateTime.now();
        ManualNotice notice = new ManualNotice("MANUAL-" + System.currentTimeMillis(), "",
                TextUtil.isBlank(from) ? "Me" : from.trim(), text, now, channelName);

        AnalysisResult analysis = analyzer.analyse(notice, now);   // slow AI call: outside the lock
        analysis.applyTo(notice);
        ActionResult result = storeNew(notice, now);
        result.setUsedAI(analysis.usedAI());
        result.setMessage(analysis.getMessage());
        return result;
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

    /** Changes the student's name and matric number. */
    public synchronized void updateProfile(String name, String matricNo) throws InvalidInputException {
        profile.setName(name);
        profile.setMatricNo(matricNo);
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
        return "AI is ready.";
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
