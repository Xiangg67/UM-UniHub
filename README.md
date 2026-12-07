# UniHub — one inbox for every UM notice

WIX1002 Fundamentals of Programming · Track 2: Campus Life & Student Services

UM sends important information through too many channels — Spectrum, WhatsApp groups and Telegram channels — and no single one is the official place to look. **UniHub** collects notices from all three, uses AI to understand each one (what it is, how urgent it is, which date and place matter), merges copies of the same notice that arrive on different channels, and turns dates into reminders. The student sees **one organised inbox** and **a list of upcoming events**.

- **Backend:** Java only (JDK 17 or newer). No external libraries, except the optional SQLite JDBC driver used to read Windows and macOS notifications.
- **Frontend:** HTML/CSS/JavaScript served by the JDK's built-in HTTP server, plus a Scanner text menu. Both use the same Java backend.
- **User role:** Student (one role).

---

## 1. Quick start for the evaluator (about 2 minutes)

1. Install JDK 17 or newer (Apache NetBeans works).
2. **NetBeans:** File → Open Project → choose this folder → Run Project (F6).
   **Or without an IDE:** double-click `run.bat` (Windows), or run `./run.sh` in Terminal (macOS).
3. The browser opens at **http://localhost:8080** and the text menu appears in the Output window or console. Both work at the same time.
4. Go to **Sources → Import demo notices** to load 10 sample notices from Spectrum, WhatsApp and Telegram.
5. *(Optional)* Add an AI key (section 2) and restart. Without a key, every feature still works: UniHub shows a clear "AI unavailable" message and uses its own keyword rules.

> If NetBeans shows "Resolve project problems" for `lib/sqlite-jdbc.jar`, you can ignore it. That jar is only needed to read live WhatsApp/Telegram notifications (section 4).

## 2. AI set-up (config.txt)

On its first run, UniHub copies `config.example.txt` to `config.txt`. Open `config.txt` and fill in:

```
ai_api_url=<your provider's chat completions URL>
ai_api_key=<your secret key>
ai_model=<model name>
```

Any **OpenAI-compatible chat completions** endpoint works, for example ILMU (if your account provides an OpenAI-compatible URL), OpenAI, or another provider. Restart UniHub after editing.

- The real key lives only in `config.txt`, which is listed in `.gitignore`, so it never reaches GitHub or the source code.
- Every AI request goes through `unihub.ai.AIHelper.ask(String prompt)`, using `java.net.HttpURLConnection`. JSON is built and read with String methods only (`JsonUtil`).
- Every AI reply shown to the student is saved in `data/ai_log.txt`.
- **No key or no internet?** `AIHelper` throws `AIServiceException`. UniHub catches it, shows "AI unavailable: …" and sorts notices with keyword rules instead, so the rest of the program keeps working.

## 3. Connecting Spectrum (UM's Moodle)

Spectrum signs students in with Microsoft 365, so UniHub never asks for a password. Instead it uses the read-only Moodle mobile service, the same one the official Moodle app uses:

1. In UniHub open **Sources** and click **the Spectrum sign-in link**. Sign in with your UM account if asked.
2. When the page stops loading, press **F12** and open the **Console** tab. It shows
   `Failed to launch 'moodlemobile://token=...'`
3. Copy the whole `moodlemobile://token=...` part, paste it into UniHub and click **Connect**.

The token is saved in `config.txt` only. UniHub then checks Spectrum every 15 minutes (`spectrum_poll_minutes`). It reads course announcements, plus upcoming assignment and quiz deadlines from the Spectrum calendar.

## 4. WhatsApp and Telegram (Windows or macOS notifications)

Windows stores every pop-up notification in `%LOCALAPPDATA%\Microsoft\Windows\Notifications\wpndatabase.db`. Every 30 seconds UniHub copies that file to `data/tmp/`, reads the WhatsApp and Telegram pop-ups from the copy, and then deletes the copy.

1. Download `sqlite-jdbc-3.54.1.0.jar` from Maven Central, put it in `lib/` and rename it to `sqlite-jdbc.jar` (see `lib/README.txt`).
2. Install **WhatsApp Desktop** and **Telegram Desktop**, and turn on notifications with message previews.
   In Telegram: Settings → Notifications → use Windows (native) notifications.
3. In UniHub, **Sources → WhatsApp & Telegram**, add your class groups to the watchlist (for example `FSKTM Y1 2026`).

**On a Mac** (macOS 15 Sequoia tested; older versions keep the database elsewhere, which UniHub also tries):

macOS keeps notifications in `~/Library/Group Containers/group.com.apple.usernoted/db2/db`. Every 30 seconds UniHub copies it (with its `-wal`/`-shm` journal files) to `data/tmp/`, reads the WhatsApp and Telegram rows, and deletes the copy.

1. The SQLite driver is the same `lib/sqlite-jdbc.jar` (it works on Intel and Apple Silicon Macs).
2. Install **WhatsApp** and **Telegram** for Mac. In System Settings → Notifications, allow both with **Show previews: Always**.
3. Give **Full Disk Access** (System Settings → Privacy & Security) to the program you run Java from (Terminal, NetBeans, IntelliJ or VS Code), then restart it.
4. Start UniHub with `./run.sh` and add your class groups on **Sources → WhatsApp & Telegram**.

Each notification's text is stored as a binary property list. UniHub runs macOS's built-in `plutil` tool (through Java's `ProcessBuilder`) to turn it into XML, and every other step (query, watchlist check, reading the text, building the notice) is in Java.

**Privacy:** only chats on the watchlist are captured. Every other chat is ignored and never saved.
**Limits:** Windows deletes a pop-up once it is dismissed, apps may group messages into "5 new messages", and notifications only arrive while the computer is on. On a Mac, UniHub only reads notifications from the last 7 days, and a chat that is open in the app shows no notification. Telegram replaces its notification when a newer message arrives (UniHub notices this by the newer delivery time), and removes it when you read the chat elsewhere, so a message read within 30 seconds may be missed. If you see something these miss, use **Paste a notice**.

## 5. Running the self-tests

`test.bat` (Windows) or `./test.sh` (macOS), or in NetBeans right-click `test/unihub/test/SelfTest.java` → Run File, runs 97 checks covering JSON, the file formats, the arrays, duplicate merging, polymorphism, date finding, reminders, the AI fallback, invalid input and the notification readers.

## 6. How the program is built

```
Browser GUI (web/*.html, app.js) --HTTP/JSON--> ApiServer --+
Scanner ConsoleMenu --------------------------------------+--> UniHubService (synchronized facade)
SyncWorker thread (every 10 s) ---------------------------+        |
     NoticeManager (Notice[] + count)    ReminderManager (Reminder[] + count)
     NoticeAnalyzer -> AIHelper -> AI API       ReportGenerator -> reports/*.txt
     FileManager -> data/*.txt
     NoticeSource[] = { SpectrumSource, WindowsNotificationSource, MacNotificationSource, DemoSource }
```

**How the frontend connects to the backend:** `Main` starts `ApiServer`, which listens on `127.0.0.1:8080`. The page calls `fetch('/api/notices')` and similar addresses. `ApiServer` passes each request to `UniHubService` and returns JSON built by hand. The JavaScript only displays the results; every rule runs in Java. See [docs/API.md](docs/API.md).

**Look and fonts:** the GUI uses a dark "noir neo-brutalist" style (navy-black surfaces, one yellow accent, 2px black borders, hard shadows). Its three fonts (Cabinet Grotesk, Satoshi, Space Grotesk) are bundled in `web/fonts/`, so it looks the same without internet. Sources and licences are listed in [web/fonts/README.txt](web/fonts/README.txt).

### Classes (34 Java classes in src, plus the SelfTest class)

| Package | Classes |
|---|---|
| `unihub` | `Main` |
| `unihub.model` | `Notice` (abstract), `SpectrumNotice`, `ChatNotice`, `ManualNotice`, `Reminder`, `StudentProfile` |
| `unihub.source` | `NoticeSource` (abstract), `SpectrumSource`, `WindowsNotificationSource`, `MacNotificationSource`, `DemoSource` |
| `unihub.service` | `UniHubService`, `NoticeManager`, `ReminderManager`, `ReportGenerator`, `SyncWorker`, `ActionResult` |
| `unihub.ai` | `AIHelper`, `NoticeAnalyzer`, `AnalysisResult` |
| `unihub.storage` | `FileManager`, `AppConfig` |
| `unihub.web` | `ApiServer` |
| `unihub.ui` | `ConsoleMenu` |
| `unihub.util` | `TextUtil`, `DateUtil`, `JsonUtil`, `JsonBuilder` |
| `unihub.exception` | `AIServiceException`, `InvalidInputException`, `RecordNotFoundException`, `SourceUnavailableException`, `DataFileException` |
| `test` | `SelfTest` |

### Inheritance and polymorphism

- **`Notice`** (abstract) → `SpectrumNotice`, `ChatNotice`, `ManualNotice`. Each overrides `getChannel()`, `getSourceLabel()`, `getTrustLevel()`, `baseWeight()` and `extraFields()`, and `SpectrumNotice` also overrides `getLink()`. The same text therefore gets a different trust level and priority depending on where it came from, and each subclass saves its own extra fields.
- **`NoticeSource`** (abstract) → `SpectrumSource`, `WindowsNotificationSource`, `MacNotificationSource`, `DemoSource`. Each overrides `fetchNotices()`, `getIntervalSeconds()` and `isReady()`. The two notification sources also override `isForThisComputer()`, so each computer only shows its own one, and share the parent's `isSummaryOnly()` rule. The sync code loops over one `NoticeSource[]` array.

### Business rules

1. **Trust:** Spectrum = OFFICIAL. A WhatsApp/Telegram notice is UNVERIFIED until Spectrum carries the same notice, then it is CONFIRMED. A pasted notice is USER_ADDED.
2. **One notice, many channels:** a new notice that shares at least 70% of the keywords of a notice from the last 7 days is merged into it ("seen on 2 channels") instead of being added again.
3. **Priority:** points from the channel, category, how close the date is (within 3 days +3), the AI's opinion and the number of channels. 6+ = HIGH, 3+ = MEDIUM, otherwise LOW. It is recalculated, so it rises as a date gets closer.
4. **Reminders:** a notice with a future date gets a reminder automatically; never two for the same notice and time; never in the past.
5. **Privacy:** only watched WhatsApp/Telegram groups are captured.
6. **Deleting** a notice also deletes its pending reminders.
7. **Arrays** grow by copying into an array twice the size. No collections are used to store objects.

### Course topics (Week 1 – Week 10)

| Topic | Where to see it |
|---|---|
| Variables, operators, casting | `Notice.priorityScore`, `TextUtil.similarity` (`(double) common / smaller`) |
| Scanner input and `printf` output | `ConsoleMenu` |
| Selection (`if`, `switch`) | `ConsoleMenu.handleChoice`, `FileManager.parseNotice`, `Notice.categoryWeight` |
| Loops (`for`, `while`, nested) | `NoticeManager.sortByPriority` (selection sort), `ReminderManager` (insertion sort), `TextUtil.similarity` |
| Methods and overloading | `NoticeManager.search(String)` / `search(String, String)`, `JsonUtil.getString` |
| 1D arrays with counters | `NoticeManager`, `ReminderManager`, `StudentProfile`, `AppConfig` |
| 2D arrays | `ReportGenerator.countByChannelAndCategory` (`int[][]`), `NoticeAnalyzer.CATEGORY_KEYWORDS` (`String[][]`) |
| Strings and characters | `JsonUtil`, `TextUtil`, `DateUtil.findDateTime`, `WindowsNotificationSource.parseToastTexts`, `MacNotificationSource.plistValue` |
| Text file I/O | `FileManager` (`PrintWriter`, `BufferedReader`), `AppConfig` |
| Classes and objects | every class (constructors, encapsulation, `static`, `toString`) |
| Inheritance, polymorphism, exceptions | `Notice`/`NoticeSource` hierarchies; 5 custom exceptions |

### Custom exceptions

| Exception | Thrown when | Caught in |
|---|---|---|
| `AIServiceException` | no API key, no internet, AI error | `NoticeAnalyzer.analyse`, `UniHubService.generateDigest` (fallback) |
| `InvalidInputException` | bad menu choice, bad date, empty notice, duplicate watch group | `ConsoleMenu`, `ApiServer` (shown as a message) |
| `RecordNotFoundException` | unknown notice or reminder ID | `ConsoleMenu`, `ApiServer` (404) |
| `SourceUnavailableException` | Spectrum not connected or token expired, no SQLite driver, no Full Disk Access on a Mac | `UniHubService.syncSource` (shown on the Sources page) |
| `DataFileException` | a damaged line in a data file | `FileManager.loadAll` (line skipped, warning shown) |

## 7. Files

| Path | What it is |
|---|---|
| `config.txt` | your settings and secrets (created from `config.example.txt`, git-ignored) |
| `data/notices.txt`, `data/reminders.txt`, `data/profile.txt`, `data/watchlist.txt`, `data/seen_ids.txt` | all saved data (format: [docs/FILE_FORMATS.md](docs/FILE_FORMATS.md)) |
| `data/ai_log.txt` | every AI reply shown to the student |
| `data/demo/demo_feed.txt` | sample notices for the demo |
| `reports/weekly_YYYY-MM-DD.txt`, `reports/digest_YYYY-MM-DD.txt` | generated reports |

## 8. Troubleshooting

| Problem | Fix |
|---|---|
| "Could not start the GUI on port 8080" | Another program uses that port. Change `port=` in `config.txt`. |
| AI shows "not set up" | Fill in `ai_api_url`, `ai_api_key` and `ai_model` in `config.txt`, then restart. |
| AI shows "offline" | Check the internet connection and the key. Hover over the AI badge to see the exact error. |
| WhatsApp/Telegram: "SQLite driver missing" | Put `sqlite-jdbc.jar` in `lib/` (section 4). |
| WhatsApp/Telegram on a Mac: "Cannot open the macOS notification database" | Give Full Disk Access to Terminal or your IDE (section 4), then restart it. |
| WhatsApp/Telegram: nothing arrives | Check the group name on the watchlist matches the notification title, and that message previews are on. |
| Spectrum: "token is invalid or expired" | Connect Spectrum again (section 3). |
