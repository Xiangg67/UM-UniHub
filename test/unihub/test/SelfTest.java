package unihub.test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import unihub.ai.AIHelper;
import unihub.ai.AnalysisResult;
import unihub.ai.NoticeAnalyzer;
import unihub.exception.AIServiceException;
import unihub.exception.DataFileException;
import unihub.exception.InvalidInputException;
import unihub.exception.RecordNotFoundException;
import unihub.model.ChatNotice;
import unihub.model.ManualNotice;
import unihub.model.Notice;
import unihub.model.Reminder;
import unihub.model.SpectrumNotice;
import unihub.model.StudentProfile;
import unihub.service.NoticeManager;
import unihub.service.ReminderManager;
import unihub.service.ReportGenerator;
import unihub.source.DemoSource;
import unihub.source.MacNotificationSource;
import unihub.source.SpectrumSource;
import unihub.source.WindowsNotificationSource;
import unihub.storage.AppConfig;
import unihub.storage.FileManager;
import unihub.ui.ConsoleMenu;
import unihub.util.DateUtil;
import unihub.util.JsonUtil;
import unihub.util.TextUtil;

/**
 * Self-tests for UniHub's logic, written without JUnit so they run anywhere:
 * run test.bat, or in NetBeans right-click this file and choose Run File.
 * Each check prints PASS or FAIL; the program exits with code 1 if any fail.
 */
public class SelfTest {

    /** A fixed "now" so results never depend on today's date: Tuesday 1 Dec 2026, 10:00. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        System.out.println("UniHub self-tests");
        testJson();
        testFieldEscaping();
        testNoticeFileRoundTrip();
        testNoticeManager();
        testDuplicateMerge();
        testPriorityPolymorphism();
        testAiReplyParsing();
        testRulesFallback();
        testDateFinder();
        testReminders();
        testSpectrumToken();
        testToastParsing();
        testMacNotifications();
        testAiFallback();
        testInputValidation();
        testFileManager();
        testReport();
        testDemoFeed();
        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  PASS  " + name);
        } else {
            failed++;
            System.out.println("  FAIL  " + name);
        }
    }

    private static void section(String name) {
        System.out.println();
        System.out.println(name);
    }

    // ---------------------------------------------------------------

    private static void testJson() {
        section("JSON built and read with String methods");
        String tricky = "He said \"hi\"\nPath C:\\temp\ttab \u00e9";
        check("escape/unescape round trip", JsonUtil.unescape(JsonUtil.escape(tricky)).equals(tricky));

        String response = "{\"id\":\"x\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\","
                + "\"content\":\"TITLE: Test 2\\nCATEGORY: EXAM\"},\"finish_reason\":\"stop\"}]}";
        check("AI reply taken from a chat completions response", "TITLE: Test 2\nCATEGORY: EXAM".equals(AIHelper.extractReply(response)));
        check("request JSON escapes quotes in the prompt", AIHelper.buildRequestJson("m", "a \"b\"").contains("a \\\"b\\\""));

        String moodle = "[{\"id\":5,\"shortname\":\"WIX1002\",\"fullname\":\"Fundamentals, \\\"FOP\\\"\"},{\"id\":7,\"shortname\":\"WIA1002\"}]";
        String[] items = JsonUtil.splitArray(moodle);
        check("array split into 2 objects", items.length == 2);
        check("number read", items.length == 2 && JsonUtil.getLong(items[1], "id", -1) == 7);
        check("string with escaped quotes and a comma read", items.length == 2 && "Fundamentals, \"FOP\"".equals(JsonUtil.getString(items[0], "fullname")));
        String nested = "{\"discussions\":[{\"subject\":\"A\"},{\"subject\":\"B\"}],\"warnings\":[]}";
        check("nested array read with getRaw", JsonUtil.splitArray(JsonUtil.getRaw(nested, "discussions")).length == 2);
        check("a value equal to a key name is not mistaken for the key",
                "real".equals(JsonUtil.getString("{\"role\":\"content\",\"content\":\"real\"}", "content")));
    }

    private static void testFieldEscaping() {
        section("Text file fields");
        String value = "a|b\\c\nnew line";
        check("field escape round trip", TextUtil.unescapeField(TextUtil.escapeField(value)).equals(value));
        String[] fields = TextUtil.splitFields(TextUtil.joinFields(new String[] {"x|y", "", "z\n"}));
        check("join/split keeps empty and special fields", fields.length == 3 && fields[0].equals("x|y")
                && fields[1].isEmpty() && fields[2].equals("z\n"));
    }

    private static void testNoticeFileRoundTrip() {
        section("Notice subclasses saved and rebuilt from notices.txt");
        Notice[] originals = {
            new SpectrumNotice("SPECTRUM-D1", "Test 2 | venue", "Dr. Lim", "Line one\nLine two", NOW, "WIX1002", "https://x/d=1"),
            new ChatNotice("WIN-1-2", "", "Ali", "Quiz moved to Friday", NOW, ChatNotice.TELEGRAM, "FSKTM Y1"),
            new ManualNotice("MANUAL-1", "Fee reminder", "Me", "Pay fees by 12/12/2026", NOW, "Email")
        };
        for (int i = 0; i < originals.length; i++) {
            originals[i].setId("N000" + (i + 1));
            originals[i].applyAnalysis(null, "EXAM", "HIGH", NOW.plusDays(2), "DK1", "Sit the test.", "AI");
        }
        originals[1].addConfirmation("Spectrum / WIX1002");
        for (int i = 0; i < originals.length; i++) {
            Notice original = originals[i];
            try {
                Notice copy = FileManager.parseNotice(original.toFileLine(), i + 1);
                boolean same = copy.getClass() == original.getClass() && copy.getId().equals(original.getId())
                        && copy.getTitle().equals(original.getTitle()) && copy.getBody().equals(original.getBody())
                        && copy.getSourceLabel().equals(original.getSourceLabel())
                        && copy.getTrustLevel().equals(original.getTrustLevel())
                        && copy.getEventTime().equals(original.getEventTime())
                        && copy.getConfirmations() == original.getConfirmations()
                        && copy.getLink().equals(original.getLink());
                check(original.getClass().getSimpleName() + " survives save and load", same);
            } catch (DataFileException e) {
                check(original.getClass().getSimpleName() + " survives save and load (" + e.getMessage() + ")", false);
            }
        }
        String[] bad = {"CHAT", "N0009", "not-a-date", "r", "t", "s", "OTHER", "LOW", "false", "1", "", "", "", "", "", "body", "WHATSAPP", "G"};
        try {
            FileManager.parseNotice(TextUtil.joinFields(bad), 7);
            check("bad date throws DataFileException", false);
        } catch (DataFileException e) {
            check("bad date throws DataFileException naming the line", e.getMessage().contains("line 7"));
        }
        bad[0] = "PIGEON";
        bad[2] = "2026-12-01 10:00";
        try {
            FileManager.parseNotice(TextUtil.joinFields(bad), 8);
            check("unknown type throws DataFileException", false);
        } catch (DataFileException e) {
            check("unknown type throws DataFileException", e.getMessage().contains("PIGEON"));
        }
    }

    private static void testNoticeManager() throws Exception {
        section("Notice[] array with a counter");
        NoticeManager m = new NoticeManager();
        for (int i = 0; i < 45; i++) {
            m.add(new ManualNotice("M" + i, "Notice " + i, "Me", "Body text number " + i, NOW.minusDays(20 + i), ""));
        }
        check("array grows past its first size (45 notices)", m.getCount() == 45);
        check("IDs are numbered N0001..N0045", m.get(44).getId().equals("N0045"));
        m.remove("N0010");
        check("remove shifts later notices left", m.getCount() == 44 && m.get(9).getId().equals("N0011"));
        try {
            m.findById("N0010");
            check("removed notice is gone", false);
        } catch (RecordNotFoundException e) {
            check("RecordNotFoundException for a removed ID", true);
        }
        check("keyword search", m.search("number 7").length == 1);
        m.add(new ManualNotice("X", "Quiz", "Me", "The quiz is on Friday", NOW, ""));
        check("overloaded search with a category", m.search("quiz", "EXAM").length == 0 && m.search("quiz", "OTHER").length == 1);
        check("new IDs continue after the highest one", m.get(m.getCount() - 1).getId().equals("N0046"));
        m.markSeen("WIN-1");
        check("seen source IDs remembered", m.isSeen("WIN-1") && !m.isSeen("WIN-2"));
    }

    private static void testDuplicateMerge() {
        section("Business rule 2: one notice on several channels");
        NoticeManager m = new NoticeManager();
        ChatNotice chat = new ChatNotice("C1", "", "Hafiz",
                "Fwd: Test 2 for WIX1002 will be held on 3 Dec 2026 at 2:00 pm in DK1 FSKTM. Covers Week 6 to Week 10. Bring matric card!",
                NOW.minusHours(2), ChatNotice.WHATSAPP, "FSKTM Y1");
        SpectrumNotice official = new SpectrumNotice("S1", "Test 2 arrangement", "Dr. Aminah",
                "Dear students, Test 2 for WIX1002 will be held on 3 Dec 2026 at 2:00 pm in DK1, FSKTM. "
                + "The test covers Week 6 to Week 10. Please bring your matric card.", NOW, "WIX1002", "");
        m.addOrMerge(chat);
        check("chat notice starts UNVERIFIED", chat.getTrustLevel().equals(Notice.UNVERIFIED));
        Notice stored = m.addOrMerge(official);
        check("Spectrum copy is merged, not added twice", stored == chat && m.getCount() == 1);
        check("merged chat notice becomes CONFIRMED on 2 channels",
                chat.getTrustLevel().equals(Notice.CONFIRMED) && chat.getConfirmations() == 2);
        ChatNotice other = new ChatNotice("C2", "", "Aisyah", "Anyone selling a used scientific calculator? PM me please",
                NOW, ChatNotice.WHATSAPP, "FSKTM Y1");
        check("an unrelated notice is not merged", m.addOrMerge(other) == other && m.getCount() == 2);
    }

    private static void testPriorityPolymorphism() {
        section("Polymorphism: same text, different subclass, different behaviour");
        SpectrumNotice spectrum = new SpectrumNotice("S", "Club meeting", "x", "Club meeting notes", NOW, "Club", "");
        ChatNotice chat = new ChatNotice("C", "Club meeting", "x", "Club meeting notes", NOW, ChatNotice.WHATSAPP, "Club");
        spectrum.applyAnalysis("", "EVENT", "MEDIUM", null, "", "", "AI");
        chat.applyAnalysis("", "EVENT", "MEDIUM", null, "", "", "AI");
        Notice[] both = {spectrum, chat};
        check("baseWeight(): Spectrum MEDIUM, chat LOW",
                both[0].getPriority(NOW).equals(Notice.MEDIUM) && both[1].getPriority(NOW).equals(Notice.LOW));
        check("getTrustLevel(): OFFICIAL vs UNVERIFIED",
                both[0].getTrustLevel().equals(Notice.OFFICIAL) && both[1].getTrustLevel().equals(Notice.UNVERIFIED));
        check("getSourceLabel() differs", both[0].getSourceLabel().equals("Spectrum / Club")
                && both[1].getSourceLabel().equals("WhatsApp / Club"));
        chat.applyAnalysis("", "EXAM", "HIGH", NOW.plusDays(2), "", "", "AI");
        check("an exam in 2 days is HIGH", chat.getPriority(NOW).equals(Notice.HIGH));
        check("the same exam after it has passed drops", !chat.getPriority(NOW.plusDays(3)).equals(Notice.HIGH));
    }

    private static void testAiReplyParsing() {
        section("Reading the AI's reply");
        String reply = "**TITLE:** Test 2 in DK1\nCATEGORY: exam\nPRIORITY: High\nDATE: 2026-12-03 14:00\n"
                + "VENUE: DK1, FSKTM\nSUMMARY: Sit Test 2 on Thursday at 2pm.";
        AnalysisResult r = NoticeAnalyzer.parseReply(reply);
        check("six lines read (markdown tolerated)", r != null && r.getTitle().equals("Test 2 in DK1")
                && r.getCategory().equals("EXAM") && r.getPriority().equals("HIGH") && r.getVenue().equals("DK1, FSKTM"));
        check("date read", r != null && LocalDateTime.of(2026, 12, 3, 14, 0).equals(r.getEventTime()));
        AnalysisResult odd = NoticeAnalyzer.parseReply("TITLE: Something\nCATEGORY: PARTY\nPRIORITY: whenever\n"
                + "DATE: next week\nVENUE: NONE\nSUMMARY: ok");
        check("unknown values made safe (OTHER, MEDIUM, no date, no venue)", odd != null && odd.getCategory().equals("OTHER")
                && odd.getPriority().equals("MEDIUM") && odd.getEventTime() == null && odd.getVenue().isEmpty());
        check("a reply without the six lines is rejected", NoticeAnalyzer.parseReply("Sorry, I cannot help with that.") == null);
    }

    private static void testRulesFallback() {
        section("Keyword rules used when the AI is unavailable");
        NoticeAnalyzer analyzer = new NoticeAnalyzer(new AIHelper("", "", "", null));
        ChatNotice quiz = new ChatNotice("Q", "", "Rep", "Quiz 2 for WIA1002 is on 5/12/2026 at 2pm.\nVenue: Makmal 3",
                NOW, ChatNotice.TELEGRAM, "WIA1002");
        AnalysisResult r = analyzer.analyseWithRules(quiz, NOW);
        check("quiz -> EXAM", r.getCategory().equals("EXAM"));
        check("date 5/12/2026 2pm found", LocalDateTime.of(2026, 12, 5, 14, 0).equals(r.getEventTime()));
        check("venue found", r.getVenue().equals("Makmal 3"));
        check("has a date -> MEDIUM", r.getPriority().equals(Notice.MEDIUM));
        ChatNotice fee = new ChatNotice("F", "", "Bursary", "URGENT: pay your yuran (fees) before 12 Dec", NOW, ChatNotice.WHATSAPP, "UM");
        AnalysisResult f = analyzer.analyseWithRules(fee, NOW);
        check("fees -> FINANCE, urgent -> HIGH", f.getCategory().equals("FINANCE") && f.getPriority().equals(Notice.HIGH)
                && f.getEventTime() != null && f.getEventTime().toLocalDate().equals(LocalDate.of(2026, 12, 12)));
        ChatNotice old = new ChatNotice("O", "", "Rep", "Lab submission due tomorrow", NOW.minusDays(2), ChatNotice.WHATSAPP, "G");
        AnalysisResult o = analyzer.analyseWithRules(old, NOW);
        check("'tomorrow' counts from when the message was posted",
                o.getEventTime() != null && o.getEventTime().equals(LocalDateTime.of(2026, 11, 30, 23, 59)));
    }

    private static void testDateFinder() {
        section("Finding dates in notice text");
        check("12 Dec 2026, 10.30am", LocalDateTime.of(2026, 12, 12, 10, 30).equals(
                DateUtil.findDateTime("Talk on 12 Dec 2026, 10.30am at DTC", NOW, 9, 0)));
        check("tomorrow 3pm", LocalDateTime.of(2026, 12, 2, 15, 0).equals(
                DateUtil.findDateTime("Meet tomorrow 3pm at the library", NOW, 9, 0)));
        check("ISO date with the default time", LocalDateTime.of(2026, 12, 8, 23, 59).equals(
                DateUtil.findDateTime("Submit by 2026-12-08", NOW, 23, 59)));
        check("an explicit date wins over a weekday", LocalDateTime.of(2026, 12, 4, 10, 0).equals(
                DateUtil.findDateTime("Thursday class cancelled, replacement on 4 Dec at 10:00 am", NOW, 9, 0)));
        check("5 Jan written in December means next year", LocalDateTime.of(2027, 1, 5, 9, 0).equals(
                DateUtil.findDateTime("Semester starts 5 Jan", NOW, 9, 0)));
        check("this Friday 9am", LocalDateTime.of(2026, 12, 4, 9, 0).equals(
                DateUtil.findDateTime("Quiz this Friday 9am", NOW, 9, 0)));
        LocalDateTime malay = DateUtil.findDateTime("Ujian pada 10 Disember 2026, salah satu bilik", NOW, 9, 0);
        check("Malay month name (and 'satu' is not Saturday)", malay != null && malay.equals(LocalDateTime.of(2026, 12, 10, 9, 0)));
        check("no date -> none", DateUtil.findDateTime("Anyone has a spare charger?", NOW, 9, 0) == null);
    }

    private static void testReminders() throws Exception {
        section("Reminder[] array and reminder rules");
        ReminderManager rm = new ReminderManager();
        ChatNotice notice = new ChatNotice("R", "Test 2", "x", "Test 2", NOW, ChatNotice.WHATSAPP, "G");
        notice.setId("N0001");
        notice.setEventTime(NOW.plusDays(2));
        Reminder first = rm.createFromNotice(notice, NOW);
        check("reminder created from the notice's date", first != null && first.getDue().equals(NOW.plusDays(2)));
        check("no second reminder for the same notice and time", rm.createFromNotice(notice, NOW) == null && rm.getCount() == 1);
        try {
            rm.addReminder("", "Past thing", NOW.minusHours(1), "", NOW);
            check("a reminder in the past is rejected", false);
        } catch (InvalidInputException e) {
            check("a reminder in the past is rejected", true);
        }
        try {
            rm.addReminder("", "  ", NOW.plusHours(1), "", NOW);
            check("a reminder without a title is rejected", false);
        } catch (InvalidInputException e) {
            check("a reminder without a title is rejected", true);
        }
        rm.addReminder("", "Return library book", NOW.plusHours(3), "", NOW);
        Reminder[] upcoming = rm.upcoming(NOW, 7);
        check("upcoming sorted earliest first", upcoming.length == 2 && upcoming[0].getTitle().equals("Return library book"));
        check("buckets TODAY and THIS_WEEK", upcoming[0].getBucket(NOW).equals("TODAY") && first.getBucket(NOW).equals("THIS_WEEK"));
        check("overdue detected", first.isOverdue(NOW.plusDays(3)));
        rm.markDone(first.getId());
        check("deleting a notice leaves done reminders alone", rm.removePendingForNotice("N0001") == 0 && rm.getCount() == 2);
        try {
            rm.markDone("R0099");
            check("unknown reminder ID throws RecordNotFoundException", false);
        } catch (RecordNotFoundException e) {
            check("unknown reminder ID throws RecordNotFoundException", true);
        }
    }

    private static void testSpectrumToken() {
        section("Spectrum token from the moodlemobile:// link");
        String token = "0123456789abcdef0123456789abcdef";
        String encoded = Base64.getEncoder().encodeToString(
                ("d41d8cd98f00b204e9800998ecf8427e:::" + token + ":::privatetok").getBytes(StandardCharsets.UTF_8));
        try {
            check("token read from the link", SpectrumSource.extractToken("moodlemobile://token=" + encoded).equals(token));
            check("a bare token is accepted", SpectrumSource.extractToken(token.toUpperCase()).equals(token));
        } catch (InvalidInputException e) {
            check("token read from the link (" + e.getMessage() + ")", false);
        }
        try {
            SpectrumSource.extractToken("hello");
            check("random text is rejected", false);
        } catch (InvalidInputException e) {
            check("random text is rejected", true);
        }
    }

    private static void testToastParsing() {
        section("Windows notification XML");
        String xml = "<toast launch=\"x\"><visual><binding template=\"ToastGeneric\"><text hint-maxLines=\"1\">FSKTM Y1 2026</text>"
                + "<text>Ali: Quiz moved to DK2 &amp; starts 2pm</text><image src=\"a.png\"/></binding></visual></toast>";
        String[] texts = WindowsNotificationSource.parseToastTexts(xml);
        check("two text lines read and decoded", texts.length == 2 && texts[0].equals("FSKTM Y1 2026")
                && texts[1].equals("Ali: Quiz moved to DK2 & starts 2pm"));
    }

    private static void testMacNotifications() {
        section("macOS notifications (made-up sample, no Mac needed)");
        String xml = "<?xml version=\"1.0\"?>\n<plist version=\"1.0\">\n<dict>\n\t<key>app</key>\n\t<string>ru.keepcoder.telegram</string>\n"
                + "\t<key>req</key>\n\t<dict>\n\t\t<key>body</key>\n\t\t<string>Quiz moved to DK2 &amp; starts 2pm</string>\n"
                + "\t\t<key>subt</key>\n\t\t<string>Ali</string>\n\t\t<key>titl</key>\n\t\t<string>\u200EFSKTM Y1 2026</string>\n"
                + "\t\t<key>thre</key>\n\t\t<string/>\n\t</dict>\n</dict>\n</plist>\n";
        check("title read from the plist XML", MacNotificationSource.cleanText(MacNotificationSource.plistValue(xml, "titl"))
                .equals("FSKTM Y1 2026"));
        check("subtitle read", MacNotificationSource.plistValue(xml, "subt").equals("Ali"));
        check("message read and &amp; decoded", MacNotificationSource.plistValue(xml, "body")
                .equals("Quiz moved to DK2 & starts 2pm"));
        check("missing or empty key gives empty text", MacNotificationSource.plistValue(xml, "atta").isEmpty()
                && MacNotificationSource.plistValue(xml, "thre").isEmpty());
        check("invisible direction marks removed", MacNotificationSource.cleanText("\u200E Ali \u200F").equals("Ali"));

        LocalDateTime start = LocalDateTime.ofInstant(LocalDateTime.of(2001, 1, 1, 0, 0).toInstant(ZoneOffset.UTC),
                java.time.ZoneId.systemDefault());
        check("Apple time 0 is 1 Jan 2001 (UTC)", DateUtil.fromAppleTime(0).equals(start));
        check("Apple time round trip", DateUtil.fromAppleTime(DateUtil.toAppleTime(NOW)).equals(NOW));

        check("shared rule: \"5 new messages\" is only a summary", MacNotificationSource.isSummaryNotification("5 new messages"));
        check("shared rule: \"Photo\" with an emoji is only a summary", MacNotificationSource.isSummaryNotification("\u200E\uD83D\uDCF7 Photo"));
        check("shared rule: a real message is kept", !MacNotificationSource.isSummaryNotification("Quiz 3 moved to 9 Dec"));

        File dir = new File("data/tmp");
        AppConfig config = new AppConfig(new File(dir, "no-such-config.txt"));
        WindowsNotificationSource windows = new WindowsNotificationSource(config, new StudentProfile(), dir);
        MacNotificationSource mac = new MacNotificationSource(config, new StudentProfile(), dir, null);
        check("exactly one notification source is for this computer", windows.isForThisComputer() != mac.isForThisComputer());
    }

    private static void testAiFallback() {
        section("AIServiceException fallback");
        AIHelper noKey = new AIHelper("https://api.example.invalid/v1/chat/completions", "PASTE_YOUR_API_KEY_HERE",
                "PASTE_MODEL_NAME_HERE", null);
        try {
            noKey.ask("hello");
            check("a missing key throws AIServiceException", false);
        } catch (AIServiceException e) {
            check("a missing key throws AIServiceException", e.getMessage().contains("config.txt"));
        }
        check("state is NOT_SET_UP", noKey.getState().equals(AIHelper.NOT_SET_UP));

        AIHelper offline = new AIHelper("http://127.0.0.1:9/v1/chat/completions", "test-key", "test-model", null);
        try {
            offline.ask("hello");
            check("no connection throws AIServiceException", false);
        } catch (AIServiceException e) {
            check("no connection throws AIServiceException", e.getMessage().startsWith("Cannot reach"));
        }
        check("state is OFFLINE after a failure", offline.getState().equals(AIHelper.OFFLINE));

        AnalysisResult r = new NoticeAnalyzer(noKey).analyse(
                new ManualNotice("m", "", "Me", "Assignment 3 due 9/12/2026", NOW, ""), NOW);
        check("analyse() falls back to the rules with a clear message", !r.usedAI()
                && r.getMessage().startsWith("AI unavailable") && r.getCategory().equals("ASSIGNMENT"));
    }

    private static void testInputValidation() throws Exception {
        section("Invalid input is rejected, not crashed on");
        try {
            ConsoleMenu.parseNumber("abc", 0, 15);
            check("letters rejected", false);
        } catch (InvalidInputException e) {
            check("letters rejected", true);
        }
        try {
            ConsoleMenu.parseNumber("99", 0, 15);
            check("out-of-range number rejected", false);
        } catch (InvalidInputException e) {
            check("out-of-range number rejected", true);
        }
        check("valid choice accepted", ConsoleMenu.parseNumber(" 7 ", 0, 15) == 7);
        try {
            DateUtil.parseUserInput("8/12/2026");
            check("wrong date format rejected", false);
        } catch (InvalidInputException e) {
            check("wrong date format rejected", true);
        }
        check("browser date-time accepted", DateUtil.parseUserInput("2026-12-08T14:00").equals(LocalDateTime.of(2026, 12, 8, 14, 0)));
        StudentProfile profile = new StudentProfile();
        profile.addWatch("WHATSAPP", "FSKTM Y1 2026");
        try {
            profile.addWatch("whatsapp", "fsktm y1 2026");
            check("duplicate watchlist entry rejected", false);
        } catch (InvalidInputException e) {
            check("duplicate watchlist entry rejected", true);
        }
        try {
            profile.addWatch("SIGNAL", "Some group");
            check("unknown app rejected", false);
        } catch (InvalidInputException e) {
            check("unknown app rejected", true);
        }
        check("watchlist matches part of the chat title only for that app",
                profile.isWatched("WHATSAPP", "FSKTM Y1 2026 Official") && !profile.isWatched("TELEGRAM", "FSKTM Y1 2026")
                && !profile.isWatched("WHATSAPP", "Family chat"));
    }

    private static void testFileManager() throws Exception {
        section("Saving to .txt files and loading after a restart");
        File base = new File("build" + File.separator + "selftest-" + System.currentTimeMillis());
        FileManager files = new FileManager(base);
        NoticeManager notices = new NoticeManager();
        ReminderManager reminders = new ReminderManager();
        StudentProfile profile = new StudentProfile();
        profile.setName("Test Student");
        profile.setMatricNo("u2100123");
        profile.addWatch("TELEGRAM", "UM Career Centre");
        SpectrumNotice notice = new SpectrumNotice("SPECTRUM-D9", "Fee | deadline", "Bursary", "Pay by 12 Dec.\nThanks", NOW, "UM", "https://spectrum/x");
        notice.applyAnalysis("", "FINANCE", "HIGH", NOW.plusDays(11), "", "Pay fees.", "AI");
        notices.add(notice);
        notices.markSeen("SPECTRUM-D9");
        reminders.createFromNotice(notice, NOW);
        files.saveNotices(notices);
        files.saveReminders(reminders);
        files.saveProfile(profile);
        files.saveSeenIds(notices);

        NoticeManager notices2 = new NoticeManager();
        ReminderManager reminders2 = new ReminderManager();
        StudentProfile profile2 = new StudentProfile();
        String[] warnings = files.loadAll(notices2, reminders2, profile2);
        check("reload without warnings", warnings.length == 0);
        check("notice restored as a SpectrumNotice", notices2.getCount() == 1 && notices2.get(0) instanceof SpectrumNotice
                && notices2.get(0).getTitle().equals("Fee | deadline") && notices2.get(0).getBody().equals("Pay by 12 Dec.\nThanks"));
        check("reminder restored", reminders2.getCount() == 1 && reminders2.get(0).getNoticeId().equals("N0001"));
        check("profile and watchlist restored", profile2.getName().equals("Test Student")
                && profile2.getMatricNo().equals("U2100123") && profile2.getWatchCount() == 1);
        check("seen IDs restored", notices2.isSeen("SPECTRUM-D9"));

        files.appendLine(FileManager.NOTICES_FILE, "CHAT|broken line");
        NoticeManager notices3 = new NoticeManager();
        String[] warnings3 = files.loadAll(notices3, new ReminderManager(), new StudentProfile());
        check("a damaged line is skipped with a warning", notices3.getCount() == 1 && warnings3.length == 1);
        deleteRecursively(base);
    }

    private static void testReport() {
        section("Weekly report with a 2D array");
        NoticeManager m = new NoticeManager();
        Notice exam = new SpectrumNotice("a", "Final exam", "x", "Final exam timetable", NOW, "UM", "");
        exam.setCategory("EXAM");
        Notice lab1 = new ChatNotice("b", "Lab 1", "x", "Lab 1 due", NOW, ChatNotice.WHATSAPP, "G");
        lab1.setCategory("ASSIGNMENT");
        Notice lab2 = new ChatNotice("c", "Lab 2", "x", "Lab 2 due", NOW, ChatNotice.WHATSAPP, "G");
        lab2.setCategory("ASSIGNMENT");
        Notice talk = new ChatNotice("d", "Talk", "x", "Career talk", NOW, ChatNotice.TELEGRAM, "G");
        talk.setCategory("EVENT");
        m.add(exam);
        m.add(lab1);
        m.add(lab2);
        m.add(talk);
        ReportGenerator generator = new ReportGenerator();
        int[][] counts = generator.countByChannelAndCategory(m);
        check("counts[channel][category]", counts[0][0] == 1 && counts[1][1] == 2 && counts[2][3] == 1 && counts[3][6] == 0);
        String text = generator.buildWeeklyReport(new StudentProfile(), m, new ReminderManager(), NOW);
        check("report contains the table", text.contains("Notices by channel and category") && text.contains("WHATSAPP"));
    }

    private static void testDemoFeed() throws Exception {
        section("Demo feed");
        check("{D+2} becomes a real date", DemoSource.fillDates("Test on {D+2} at 2pm", NOW.toLocalDate()).equals("Test on 3 Dec 2026 at 2pm"));
        File feed = new File("data" + File.separator + "demo" + File.separator + "demo_feed.txt");
        if (feed.exists()) {
            Notice[] demo = new DemoSource(feed).fetchNotices();
            check("demo_feed.txt gives 10 notices", demo.length == 10);
        } else {
            System.out.println("  SKIP  demo_feed.txt not found (run from the project folder)");
        }
    }

    private static void deleteRecursively(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (int i = 0; i < children.length; i++) {
                deleteRecursively(children[i]);
            }
        }
        file.delete();
    }
}
