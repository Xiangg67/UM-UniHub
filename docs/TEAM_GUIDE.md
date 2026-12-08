# UniHub team guide: video and report

**Deadline: Thursday 10 December 2026, 11:00 pm.** Aim to submit by 6:00 pm that day.

The code is finished. What's left is the **video**, the **report** and the **submission zip**.
Everything here comes from `FOP_Project_Report_Template.pdf` (the course brief) and this repo.

---

## 1. What we submit (only 3 things)

| # | Item | Notes |
|---|---|---|
| 1 | **Source code** as one `.zip` | Java backend and frontend, all source files, the data `.txt` files, and short run instructions (the README covers these) |
| 2 | **Report** as `.docx` or `.pdf` | The template, filled in (section 6 of this guide) |
| 3 | **Video**, 5 to 7 minutes | Explains the code and shows it working (section 5 of this guide) |

File names: `GroupNo_TrackNo_ProjectName`, for example **`G??_T2_UniHub.zip`**, `G??_T2_UniHub.pdf`.
We still need our group number.

The brief does **not** ask for slides or a live presentation. The video *is* the presentation.
Slides are optional, but a few help inside the video (intro, architecture, contributions).

---

## 2. Set up UniHub on your laptop (10 minutes)

1. Install **JDK 17 or newer** (Apache NetBeans is fine).
2. `git pull` (or clone `https://github.com/Xiangg67/UM-UniHub`).
3. Double-click **`run.bat`** (or NetBeans: Open Project → Run, F6). The browser opens at http://localhost:8080 and the text menu runs in the console.
4. In the GUI go to **Sources → Import demo notices**. You now have 10 sample notices to work with.
5. **AI works with no setup**: with no key in `config.txt`, UniHub uses the team AI relay (README section 2). It is shared by all of us and the lecturer, about 300 requests a day in total and 60 per network, so don't spam test requests. If you have your own ILMU key, put it in `config.txt` and it is used instead. **Never commit `config.txt` or paste a key in the group chat.**

---

## 3. Who does what

Fill in the names. Each member **owns** a part of the code: they read it, can explain it, and present it in the video.
The brief requires every member to present their own part, and the report has an Individual Contribution table.

| Member | Main job | Code you own and present |
|---|---|---|
| **Member 1:** ________ (code owner) | Fix bugs found in testing, build the final zip, drive the live demo | Architecture overview, business rules (`NoticeManager.addOrMerge`, `TextUtil.similarity`, `ReminderManager.addReminder`), sources (`SpectrumSource`, `WindowsNotificationSource`, `SyncWorker`), the GUI |
| **Member A:** ________ | **Report** text and the **UML class diagram** | `Notice` and `NoticeSource` hierarchies (inheritance and polymorphism), the 5 custom exceptions |
| **Member B:** ________ | **Testing and screenshots** (the shot list in section 4) | `NoticeManager` / `ReminderManager` (arrays and counters), `FileManager` (file I/O) |
| **Member C:** ________ | **Video**: script, recording, editing, upload | `AIHelper` / `NoticeAnalyzer` (AI feature), `ApiServer` (how the GUI talks to Java) |

**Make one small commit in your own area** (a clearer comment, a test, a small fix) so your contribution shows in git. Tell Member 1 before changing behaviour.

---

## 4. Ground rules (read these)

- **No real chats on screen or in the zip.** Our real `data/` folder has classmates' WhatsApp/Telegram messages. Record the video and take screenshots on a **fresh copy with demo data only**.
- **No secrets on screen.** Never show `config.txt` while it contains the AI key or the Spectrum token.
- **Turn off notifications while recording** (Windows: Settings → System → Notifications → Do not disturb; Mac: Control Centre → Focus → Do Not Disturb) and close WhatsApp/Telegram, so no private pop-ups get recorded.
- **The video and the report need the same shots.** Member B takes the screenshots and Member C records the clips in the **same session**, using the shot list below.

---

## 5. Shot list (used by both the video and the report)

Start from a fresh copy with demo data. Take one screenshot and record one clip of each.

### Screens and features
1. Home page (hero with live counts, "How it works", latest signals, footer)
2. Inbox: channel filters, search, an open notice showing trust label, AI summary, priority and reminders
3. Paste a notice: the AI sorts it (category, priority, summary), and a date in it creates a reminder
3b. Paste a notice from a **made-up** screenshot (never a real class chat): the AI finds each notice in the picture, you review them, and they are added together
4. Paste the **same** text again, choosing a different "Where did you see it?": it gets **merged** ("Already in your inbox, so it was merged into …"), not added twice
5. Upcoming: reminders grouped as Overdue / Today / Next 7 days; add a reminder; mark one done
6. Daily digest (AI)
7. Sources page (Spectrum, WhatsApp & Telegram watchlist, demo notices, profile)
8. Reports: generate the weekly report
9. The Scanner text menu in the console (it has the same features as the GUI)

### Output files and restart
10. Open `reports/weekly_YYYY-MM-DD.txt` and `data/notices.txt` to show the files being created
11. **Restart:** add a notice → close UniHub (console option **0. Save and exit**) → run again → the notice is still there

### Custom exceptions (show the error message each time)
| Exception | How to trigger it | What you see |
|---|---|---|
| `InvalidInputException` | GUI: **Paste a notice**, leave the box empty, click **Add notice**. Also: add a reminder with a time in the past, or type `abc` in the console menu. | "The notice text is empty. Paste the message first." / "That time has already passed…" / "… is not a number" |
| `RecordNotFoundException` | Console option **2. Open a notice**, type `N9999` | "There is no notice with ID "N9999"." |
| `AIServiceException` | Copy `config.txt` as a backup, set `ai_api_key=wrong-key-for-demo` (a fake key, so the team relay is not used), restart, then paste a notice. Restore the backup afterwards. | "AI offline" status, an "AI unavailable: … HTTP 401" banner, and the notice is still sorted by keyword rules |
| `SourceUnavailableException` | Rename `data/demo/demo_feed.txt` to `demo_feed.bak`, then **Sources → Import demo notices**. Rename it back afterwards. | "Demo feed: Demo file not found: …" |
| `DataFileException` | Close UniHub. Copy `data/notices.txt` as a backup, add a line of nonsense such as `broken line` to it, then run again. | The console prints `! … (line skipped)` and everything else still loads |

---

## 6. Video guide (Member C leads)

### Requirements from the brief
- **Length: 5 to 7 minutes.** Over 7 minutes risks losing marks.
- Format: not fixed yet. Use an **unlisted YouTube** video or a **Google Drive** link set to "Anyone with the link". Test it in an incognito window, then paste it on the report's cover page.
- It must cover all 7 of these:
  1. **Introduction:** members, Track 2, the project and its purpose
  2. **Code explanation:** main backend classes, the inheritance hierarchy, arrays and counters instead of ArrayList, custom exceptions, file I/O
  3. **Implementation:** key methods, business rules, the AI feature, how the frontend connects to Java
  4. **Live demo:** the GUI and every main feature working
  5. **Results:** output files created, data reloaded after a restart
  6. **Error handling:** invalid input on purpose, each custom exception caught
  7. **Contribution:** every member presents their own part

### Suggested running order (about 6:45)
| Time | Who | What to show |
|---|---|---|
| 0:00–0:30 | Member 1 | Intro over the Home page: members, Track 2, the problem (notices spread over Spectrum, WhatsApp and Telegram) |
| 0:30–1:00 | Member 1 | Architecture: browser → `ApiServer` → `UniHubService` → managers → `FileManager` → `.txt` files (diagram in README §6) |
| 1:00–1:50 | Member A | Abstract `Notice` with `getChannel()`, `getTrustLevel()` and `baseWeight()` ([Notice.java:74](../src/unihub/model/Notice.java#L74)). The same method returns OFFICIAL in `SpectrumNotice` and UNVERIFIED/CONFIRMED in `ChatNotice`. `priorityScore()` ([Notice.java:121](../src/unihub/model/Notice.java#L121)) calls `baseWeight()`, which is the polymorphism. Mention `NoticeSource.fetchNotices()` overridden by 4 sources. |
| 1:50–2:40 | Member B | Arrays and counters: `NoticeManager.add()` ([line 34](../src/unihub/service/NoticeManager.java#L34)), `grow()` doubling the array ([line 246](../src/unihub/service/NoticeManager.java#L246)), `remove()` shifting left ([line 83](../src/unihub/service/NoticeManager.java#L83)). File I/O: `FileManager.saveNotices()` / `loadAll()`, and open `data/notices.txt`. |
| 2:40–3:30 | Member C | AI: `AIHelper.ask()` ([line 134](../src/unihub/ai/AIHelper.java#L134)) sends the HTTP request; `NoticeAnalyzer.analyse()` falls back to keyword rules. Connection: `ApiServer.handle()` ([line 94](../src/unihub/web/ApiServer.java#L94)), where the page calls `fetch('/api/notices')` and Java returns JSON. |
| 3:30–5:30 | Member 1 (or each owner demos their part) | Live demo, shots 1–11 |
| 5:30–6:20 | Member A | Error handling: the 5 exceptions from the table above |
| 6:20–6:45 | Member 1 | Wrap-up: what UniHub achieves, plus a contributions slide |

### Recording tips
- Free tools: **OBS Studio**, or **Win + Alt + R** (Xbox Game Bar) to record, and **Clipchamp** (built into Windows 11) to edit.
- Record each segment separately, then join them. Re-doing one part is easy that way.
- Record at 1080p, and enlarge the code font (NetBeans: Tools → Options → Fonts & Colors) so code is readable.
- Show 5–15 lines of code at a time and highlight the line you're talking about. Don't scroll through whole files.
- Check your microphone first, and record somewhere quiet.

---

## 7. Report guide (Member A leads, with Member B's screenshots)

Get the **Word (.docx) version of the template** from the lecturer or Spectrum. The repo only has the PDF.
Code snippets go in as text in a monospace font (e.g. Consolas), not as screenshots.

The **Draft answer** column is a starting point written from the code and README. Copy it into the template, then
fill the blanks (`____`), adjust the wording to your own voice, and check every fact against the running program.

| Section | What it asks for | Where to get it | Owner | Draft answer |
|---|---|---|---|---|
| Cover page | Title, track, group number, lecturer, frontend tool (HTML-CSS-JS), submission date, video link, members table | Fill in; the video link goes in last | A | **Title:** UniHub: One Inbox for Every UM Notice<br>**Track:** Track 2, Campus Life & Student Services<br>**Group:** G____ · **Lecturer:** ____<br>**Frontend tool:** HTML, CSS and JavaScript (served by Java's built-in HTTP server), plus a Scanner text menu<br>**Submission date:** 10 December 2026<br>**Video link:** ____<br>**Members:** name / matric / role for Member 1, A, B, C |
| 1.1 Overview | One paragraph: what it is, who uses it | Opening paragraph of `README.md` | A | UM students receive important notices through several channels at once: Spectrum (UM's Moodle), class WhatsApp groups and Telegram channels. None of them is the single official place to look, so students check all of them and still miss dates or act on rumours. UniHub is a Java application that collects notices from all three channels into one inbox. It uses AI to read each notice (what it is about, how urgent it is, and which date and place matter), merges copies of the same notice that arrive on different channels, labels how trustworthy each one is, and turns dates into reminders. It is used by UM students through a web GUI or a text menu. |
| 1.2 Objectives | 3–5 bullet points | Write new: one inbox, AI sorting, trust labels, duplicate merging, reminders and digest | A | 1. Collect notices from Spectrum, WhatsApp and Telegram into one inbox sorted by priority.<br>2. Use AI to categorise and summarise each notice, with keyword rules as a fallback when the AI is unavailable.<br>3. Show how trustworthy each notice is (Official, Confirmed, Unverified) and merge duplicates posted on several channels.<br>4. Turn dates in notices into reminders automatically, so students do not miss exams or deadlines.<br>5. Give a daily AI digest and a weekly report saved as text files. |
| 1.3 Scope & user roles | User types, what each can do, the business rules | One role (Student); the 7 business rules in README §6 | A | **User role:** one role, Student. A student can view, search and filter notices; paste a notice by hand; mark notices read or unread; delete notices; add and complete reminders; connect Spectrum; choose which WhatsApp/Telegram groups to watch; generate the daily digest and weekly report; and edit their profile.<br>**Out of scope:** admin or lecturer accounts, posting notices, and syncing between devices.<br>**Business rules:**<br>1. Spectrum = OFFICIAL; a chat notice is UNVERIFIED until Spectrum carries it, then CONFIRMED; a pasted notice is USER_ADDED.<br>2. A notice sharing ≥70% of the keywords of one from the last 7 days is merged, not added again.<br>3. Priority = points from channel, category, how close the date is, the AI's opinion and number of channels (6+ HIGH, 3+ MEDIUM, else LOW), recalculated over time.<br>4. A notice with a future date gets a reminder automatically; never two for the same notice and time; never in the past.<br>5. Only watched WhatsApp/Telegram groups are captured.<br>6. Deleting a notice deletes its pending reminders.<br>7. Arrays grow by copying into an array twice the size; no collections store objects. |
| 2.1 Class diagram | A UML image: classes, fields, methods, inheritance arrows | **Must be drawn** (draw.io / diagrams.net is free). Show both hierarchies, the managers, `UniHubService`, `FileManager`, `AIHelper`, `ApiServer` and the 5 exceptions. Not all 36 classes. | A | *(Image to draw.)* Boxes to include:<br>• **`Notice`** *(abstract)*: `id, title, body, category, aiPriority, eventTime, venue, confirmations, read`; `getChannel()`, `getTrustLevel()`, `baseWeight()`, `extraFields()` *(abstract)*, `priorityScore(now)`, `getPriority(now)`. Arrows from `SpectrumNotice`, `ChatNotice`, `ManualNotice`.<br>• **`NoticeSource`** *(abstract)*: `fetchNotices()`, `getIntervalSeconds()`, `isReady()`, `isForThisComputer()`, `isSummaryOnly()` *(protected static)*. Arrows from `SpectrumSource`, `WindowsNotificationSource`, `MacNotificationSource`, `DemoSource`.<br>• **`NoticeManager`**: `Notice[] notices, int noticeCount`; `add()`, `addOrMerge()`, `remove()`, `search()`, `sortByPriority()`. **`ReminderManager`**: `Reminder[] reminders, int reminderCount`; `addReminder()`.<br>• **`UniHubService`** uses both managers, `FileManager`, `NoticeAnalyzer` → `AIHelper`, and `NoticeSource[]`. `ApiServer` and `ConsoleMenu` both use `UniHubService`.<br>• The 5 exceptions extend `Exception`. |
| 2.2 Class descriptions | Table: class, type, purpose | README classes table, one line per class | A | `Main` (class): starts the GUI server, sync thread and text menu.<br>`Notice` (abstract): shared fields and priority rules for every notice. `SpectrumNotice` / `ChatNotice` / `ManualNotice` (subclasses): a notice from Spectrum / WhatsApp or Telegram / pasted by the student.<br>`Reminder`, `StudentProfile` (classes): a reminder; the student's name, matric number and watchlist.<br>`NoticeSource` (abstract): a place notices come from. `SpectrumSource` / `WindowsNotificationSource` / `MacNotificationSource` / `DemoSource` (subclasses): Moodle API / Windows pop-up database / macOS notification database / sample file.<br>`UniHubService`: one entry point for the GUI and the menu. `NoticeManager` / `ReminderManager`: arrays of notices / reminders. `ReportGenerator`: weekly report. `SyncWorker` (thread): checks sources in the background. `ActionResult`: result of an action.<br>`AIHelper`: sends prompts to the AI API. `SharedAi`: the team AI relay used when there is no key. `NoticeAnalyzer`: AI or keyword sorting. `AnalysisResult`: the analysis.<br>`FileManager`: saves and loads `data/*.txt`. `AppConfig`: reads `config.txt`.<br>`ApiServer`: HTTP/JSON for the web GUI. `ConsoleMenu`: Scanner menu.<br>`TextUtil`, `DateUtil`, `JsonUtil`, `JsonBuilder` (utility): text, dates, JSON.<br>5 exception classes: see 3.3. |
| 2.3 Inheritance & polymorphism | Overridden methods and how each subclass behaves | README §6 "Inheritance and polymorphism" | A | **`Notice` hierarchy.** Each subclass overrides `getChannel()`, `getSourceLabel()`, `getTrustLevel()`, `baseWeight()` and `extraFields()`:<br>• `SpectrumNotice`: trust OFFICIAL, base weight 2; also overrides `getLink()` to give the Spectrum URL.<br>• `ChatNotice`: UNVERIFIED, or CONFIRMED once Spectrum carries the same notice; base weight 1.<br>• `ManualNotice`: USER_ADDED (CONFIRMED if Spectrum carries it); base weight 1.<br>`priorityScore()` in `Notice` calls `baseWeight()`, so the same text gets a different priority depending on its subclass. `FileManager` saves each subclass's own extra fields through `extraFields()`.<br>**`NoticeSource` hierarchy.** Each source overrides `fetchNotices()`, `getIntervalSeconds()` and `isReady()`: Spectrum every 15 minutes, Windows and macOS notifications every 30 seconds, the demo feed only when asked (0). The Windows and macOS sources also override `isForThisComputer()`, so each computer shows only its own source, and both use the parent's shared `isSummaryOnly()` rule to skip pop-ups such as "5 new messages". The sync code loops over one `NoticeSource[]` array and calls the same methods on each. |
| 2.4 Data files | Each `.txt` file: format and one example line | `docs/FILE_FORMATS.md` | A | Plain UTF-8 text in `data/`, one record per line, fields separated by `\|`.<br>• `notices.txt`: `TYPE\|id\|receivedAt\|sourceRef\|title\|sender\|category\|aiPriority\|read\|confirmations\|alsoSeenOn\|eventTime\|venue\|analysedBy\|summary\|body\|extra…` (copy an example line from `docs/FILE_FORMATS.md`)<br>• `reminders.txt`: `id\|noticeId\|title\|due\|venue\|status`, e.g. `R0001\|N0001\|Test 2 on Thursday in DK1\|2026-12-03 14:00\|DK1\|PENDING`<br>• `profile.txt`: `NAME=…`, `MATRIC=…`<br>• `watchlist.txt`: `APP\|group name`, e.g. `WHATSAPP\|FSKTM Y1 2026`<br>• `seen_ids.txt`: one imported source ID per line, e.g. `DEMO-D01`<br>• `ai_log.txt`: time, task and AI reply per line<br>• `reports/weekly_YYYY-MM-DD.txt`, `reports/digest_YYYY-MM-DD.txt`: generated reports. |
| 3.1 Arrays | Explanation plus a snippet of adding and removing | `NoticeManager.add()`, `grow()`, `remove()` | B | Notices are stored in a `Notice[]` array with a separate `int noticeCount` (reminders work the same way in `ReminderManager`). No `ArrayList` is used.<br>• **Add:** put the notice at index `noticeCount`, then `noticeCount++`.<br>• **Grow:** when the array is full, `grow()` creates an array twice the size and copies every element across with a loop.<br>• **Remove:** find the index with a linear search, shift every later element one place left, set the last slot to `null`, then `noticeCount--`.<br>*Snippets to paste:* `add()`, `grow()` and `remove()` from `NoticeManager.java`. |
| 3.2 Key methods | Table of methods and rules, with snippets | `addOrMerge()`, `priorityScore()`, `addReminder()`, `sortByPriority()` | Member 1 | • `NoticeManager.addOrMerge()`, rule 2: calls `findDuplicateIndex()`, which compares the new notice with every notice from the last 7 days using `TextUtil.similarity()`. At ≥70% it adds a confirmation to the existing notice instead of adding a copy.<br>• `Notice.priorityScore()`, rule 3: base weight + category + date (+3 within 3 days, +1 within a week, −3 if passed) + AI opinion (+2 HIGH, +1 MEDIUM) + 1 if seen on more than one channel.<br>• `ReminderManager.addReminder()`, rule 4: throws `InvalidInputException` for an empty title, a missing date, a time in the past, or a duplicate reminder for the same notice and time.<br>• `NoticeManager.sortByPriority()`: selection sort, highest priority first. |
| 3.3 Exceptions | Table: exception, when thrown, where caught | README "Custom exceptions" table (already in this format) | A | • `AIServiceException`: no API key, no internet or AI error. Caught in `NoticeAnalyzer.analyse` and `UniHubService.generateDigest`, which fall back to keyword rules.<br>• `InvalidInputException`: bad menu choice, bad date, empty notice, duplicate watch group. Caught in `ConsoleMenu` and `ApiServer`, shown as a message.<br>• `RecordNotFoundException`: unknown notice or reminder ID. Caught in `ConsoleMenu` and `ApiServer` (HTTP 404).<br>• `SourceUnavailableException`: Spectrum not connected or token expired, demo file missing, no SQLite driver, no Full Disk Access on a Mac. Caught in `UniHubService.syncSource`, shown on the Sources page.<br>• `DataFileException`: a damaged line in a data file. Caught in `FileManager.loadAll`; the line is skipped with a warning. |
| 3.4 File I/O | How data is saved, loaded and restored on restart | `FileManager` | B | `FileManager` writes each data file with a `PrintWriter`. It writes to a `.tmp` file first and then moves it over the real file with `Files.move`, so a crash during saving cannot leave half a file. Special characters (`\|`, `\`, line breaks) are escaped so each record stays on one line. On start-up, `loadAll()` reads each file with a `BufferedReader`, splits every line on `\|`, and uses the first field (`SPECTRUM`, `CHAT`, `MANUAL`) to create the right `Notice` subclass. A damaged line throws `DataFileException`, which is caught so that line is skipped and the rest still loads. Data is saved after every change and on **0. Save and exit**, so notices and reminders are back after a restart (Figure ____). |
| 3.5 Frontend | Tool, main screens, navigation, connection to Java | README "How the frontend connects", plus the Home page and top nav | C | **Tool:** HTML, CSS and JavaScript, served by the JDK's built-in `HttpServer` at http://localhost:8080, in a dark "noir neo-brutalist" style with bundled fonts.<br>**Screens:** Home (live counts, how it works, latest notices, system status), Inbox (filters, search, notice detail), Upcoming (reminder timeline), Daily digest, Sources (Spectrum, WhatsApp & Telegram watchlist, demo notices, profile) and Reports, plus a Paste a notice dialog.<br>**Navigation:** a fixed top bar with links to every screen, unread and overdue badges, an AI status light, and Paste / Sync now buttons.<br>**Connection to Java:** the page calls `fetch('/api/...')`. `ApiServer` passes each request to `UniHubService` and returns JSON built with `JsonBuilder`. The JavaScript only displays results; every rule runs in Java. The Scanner menu (`ConsoleMenu`) uses the same `UniHubService`. |
| 3.6 AI feature | What it does, plus **one real example input and output** | A pasted notice and its AI result (category, priority, summary) | C | **What it does:** `NoticeAnalyzer` asks the AI to read each new notice and return a category, priority, date, venue and one-sentence summary. `UniHubService.generateDigest` asks it for a daily digest of unread notices and upcoming reminders. Requests go through `AIHelper.ask()` with `HttpURLConnection` to an OpenAI-compatible endpoint: the student's own key from `config.txt`, or the team AI relay (`SharedAi`) when there is none. If the AI fails, `AIServiceException` is caught and keyword rules take over.<br>**Example (from the demo feed; replace with your own run):**<br>Input: *"Fwd from lecturer: Test 2 for WIX1002 will be held on [date] at 2:00 pm in DK1…"*<br>Output: `CATEGORY: EXAM`, `PRIORITY: HIGH`, `DATE: ____ 14:00`, `VENUE: DK1`, `SUMMARY: Sit Test 2 in DK1 on Thursday at 2 pm.` |
| 4. Screenshots | One per feature with a caption ("Figure 1: …"): main screen, every feature, exception errors, output files, reload after restart | Member B's shot list (section 5) | B | Figure 1: Home page. Figure 2: Inbox with a notice open. Figure 3: Pasting a notice sorted by AI. Figure 4: Duplicate merged. Figure 5: Upcoming reminders. Figure 6: Daily digest. Figure 7: Sources page. Figure 8: Weekly report. Figure 9: Scanner text menu. Figure 10: Output files. Figure 11: Notice still there after restart. Figures 12–16: the 5 exception messages. |
| 5. Requirements checklist | 8 rows: Yes/No plus evidence (figure or section number) | Fill in last; every row is Yes | A | *Match these to the template's exact 8 rows:*<br>• Inheritance & polymorphism: Yes, §2.3, Figure ____<br>• Arrays (no collections): Yes, §3.1<br>• Custom exceptions: Yes, §3.3, Figures 12–16<br>• File I/O: Yes, §3.4, Figures 10–11<br>• GUI frontend: Yes, §3.5, Figures 1–8<br>• AI feature: Yes, §3.6, Figures 3 and 6<br>• Business rules: Yes, §1.3 and §3.2, Figure 4<br>• Scanner menu: Yes, Figure 9 |
| 6. Challenges | Table: problem and solution | See the list below | Everyone | The 6 problems listed below, one row each (problem → solution). |
| 7. Conclusion | What it achieves, what we learned, future improvements | Write new | A | **Achieved:** UniHub gives UM students one inbox for notices from Spectrum, WhatsApp and Telegram, shows which ones are official, merges duplicates, and turns dates into reminders, with AI sorting and a fallback that keeps it working offline.<br>**Learned:** designing class hierarchies so one loop works with many types, managing arrays by hand, handling errors with custom exceptions, saving data safely to files, and connecting a web frontend to a Java backend.<br>**Future improvements:** a mobile app with push notifications, more sources (UM email, faculty websites), calendar export, and syncing between devices. |
| 8. Individual contribution | Each member's tasks and classes | Section 3 of this guide | Everyone | **Member 1 (____):** architecture, business rules, sources, GUI, final zip. Classes: `NoticeManager.addOrMerge`, `TextUtil`, `ReminderManager.addReminder`, `SpectrumSource`, `WindowsNotificationSource`, `SyncWorker`, `web/*`.<br>**Member A (____):** report and UML. Classes: `Notice` and `NoticeSource` hierarchies, 5 exceptions.<br>**Member B (____):** testing and screenshots. Classes: `NoticeManager`, `ReminderManager`, `FileManager`.<br>**Member C (____):** video. Classes: `AIHelper`, `NoticeAnalyzer`, `ApiServer`. |
| 9. References | Every source, in APA style | See the list below | A | Indian Type Foundry. (n.d.). *Cabinet Grotesk* [Typeface]. Fontshare. https://www.fontshare.com/fonts/cabinet-grotesk<br>Indian Type Foundry. (n.d.). *Satoshi* [Typeface]. Fontshare. https://www.fontshare.com/fonts/satoshi<br>Karsten, F. (n.d.). *Space Grotesk* [Typeface]. Google Fonts. https://fonts.google.com/specimen/Space+Grotesk<br>Moodle. (n.d.). *Web service API functions*. Moodle Developer Resources. https://moodledev.io/docs/apis/subsystems/external/functions<br>Apple. (n.d.). *plutil(1)* [macOS manual page]. Run `man plutil` in Terminal.<br>Oracle. (2021). *Java SE 17 API specification* (HttpServer, HttpURLConnection, ProcessBuilder). https://docs.oracle.com/en/java/javase/17/docs/api/<br>Xerial. (n.d.). *sqlite-jdbc* [Computer software]. GitHub. https://github.com/xerial/sqlite-jdbc<br>____ (AI provider). (n.d.). *API documentation*. ____ |

**Challenges we actually faced (for section 6):**
- Spectrum signs in with Microsoft 365, so a password login can't work. UniHub uses the Moodle mobile-app token instead.
- WhatsApp and Telegram have no student API. UniHub reads the Windows or macOS notification database for watched groups only.
- On a Mac, each notification's text is stored in a binary format (a property list). UniHub runs macOS's built-in `plutil` tool through `ProcessBuilder` to turn it into XML, then reads it with String methods, the same way as the Windows XML.
- Java Collections weren't allowed. Arrays grow by copying into an array twice the size.
- The AI can be offline or have no key. `AIServiceException` is caught and keyword rules take over.
- No JSON library. JSON is built and read with String methods (`JsonUtil`, `JsonBuilder`).

**References to include (format them in APA):** Oracle Java SE documentation (`HttpServer`, `HttpURLConnection`, `ProcessBuilder`), Apple's `plutil` manual page, the Moodle Web Services API documentation, the AI provider's API documentation, Xerial sqlite-jdbc (GitHub), and the font sources in `web/fonts/README.txt`.

---

## 8. Timeline

| Date | Goal |
|---|---|
| Thu 3 – Sat 5 Dec | B: testing and screenshots. A: report draft and UML. C: video script. Everyone: read and understand your own code. |
| **Sun 6 Dec** | Member 1 fixes the bugs B found. **Code freeze**: no more feature changes. |
| Mon 7 – Tue 8 Dec | Record and edit the video. Each member records their own segment. |
| Wed 9 Dec | Report finished with screenshots and video link; Member 1 builds the zip; everyone checks all 3 files. |
| **Thu 10 Dec** | Submit by 6:00 pm (hard deadline 11:00 pm). |

---

## 9. Ask the lecturer (Member 1, this week)

- Is the video the only presentation, or is there also a live "hackathon evaluation" demo? Are slides needed?
- Which video format or platform should we use?
- Should the report keep the "Part A: Project Submission Guidelines" pages?
- Is the one external jar (`lib/sqlite-jdbc.jar`, used only to read WhatsApp/Telegram notifications) allowed?
- What is our group number? Can we have the `.docx` template?

---

## 10. Final submission checklist (Member 1, Wed 9 Dec)

**Build the zip from a fresh clone, never from your own working folder.**
1. `git clone https://github.com/Xiangg67/UM-UniHub G??_T2_UniHub`
2. In that folder run `run.bat` once, then **Sources → Import demo notices**, add one reminder, and **0. Save and exit**. The `data/*.txt` files now hold demo data only.
3. Check that `config.txt` has **no** AI key and **no** Spectrum token (it should match `config.example.txt`), or delete it.
4. Delete `out/`, `reports/` and `docs/TEAM_GUIDE.md` (this file). They aren't needed.
5. Zip the folder as `G??_T2_UniHub.zip`.
6. Unzip it somewhere else, run `run.bat`, and check that it starts and shows the demo notices.

**Before submitting:**
- [ ] Zip runs from a clean unzip; contains source, data `.txt` files and README; no secrets, no real chats
- [ ] Report: every template section filled in, all screenshots captioned, checklist all "Yes", table of contents updated (right-click → Update Field), exported to PDF
- [ ] Video: 5–7 minutes, covers all 7 required points, every member speaks, link opens in an incognito window, link pasted on the report cover
- [ ] All 3 files named `G??_T2_UniHub…`
