# UniHub — one inbox for every UM notice

WIX1002 Fundamentals of Programming · Track 2: Campus Life & Student Services

**Project page:** [xiangg67.github.io/UM-UniHub](https://xiangg67.github.io/UM-UniHub/) — screenshots, a download link and how to run it.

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
5. Paste a notice or a screenshot (**Paste a notice**). **The AI works straight away with no setup**: with no key in `config.txt`, UniHub uses the team AI relay (section 2), which allows limited daily use. If the relay is unavailable, every feature still works: UniHub shows a clear "AI unavailable" message and uses its own keyword rules.

> If NetBeans shows "Resolve project problems" for `lib/sqlite-jdbc.jar`, you can ignore it. That jar is only needed to read live WhatsApp/Telegram notifications (section 4).

## 2. AI set-up

### For the lecturer and anyone trying UniHub: nothing to do

Download, run `run.bat` (or `./run.sh`), and the AI works through the **team AI relay** with limited daily use. The GUI's status page says "Using the team AI relay".

```
UniHub (any device) ──team pass──▶ team AI relay (Vercel, Singapore) ──team's key──▶ ILMU
```

- The relay ([unihub-ai-relay](https://github.com/Xiangg67/unihub-ai-relay)) keeps the team's ILMU key in its own server settings, so the key is **not** in this repo. UniHub only holds the relay address and a team pass, in `unihub.ai.SharedAi`.
- The relay only allows UniHub's two models, limits reply length, allows about 300 requests a day for everyone and 60 per network, and stops working after the grading period.
- When the daily limit is reached or the relay has expired, UniHub says so in plain words and sorts notices with keyword rules instead (screenshots then need the text typed or pasted).

### Using your own key (optional)

Put your own key in `config.txt` (UniHub creates it from `config.example.txt` on its first run) and restart. A real key always wins over the relay:

```
ai_api_url=https://api.ilmu.ai/v1/chat/completions
ai_api_key=<your secret key>
ai_model=ilmu-mini-v3.3
ai_vision_model=ilmu-vision-v1.3
```

Any **OpenAI-compatible chat completions** endpoint works (ILMU, OpenAI or another provider). Leaving `ai_api_key` empty or as `PASTE_YOUR_API_KEY_HERE` means "use the team relay".

- Your own key lives only in `config.txt`, which is listed in `.gitignore`, so it never reaches GitHub or the source code.
- Every AI request goes through `unihub.ai.AIHelper.ask(String prompt)`, using `java.net.HttpURLConnection`. JSON is built and read with String methods only (`JsonUtil`).
- Every AI reply shown to the student is saved in `data/ai_log.txt`.
- **Dates are checked by Java.** AI models often get weekdays and dates wrong, so every prompt includes a calendar and the rules "10/12 = 10 December", "give the start of a time range" and "never guess a time". Then `DateUtil.checkAiDate` compares the AI's date with the notice text and fixes a wrong weekday, a day/month mix-up, the end of a time range, or a time that is not written in the notice. Requests use temperature 0, so the same notice gets the same answer.
- **Relay limit reached, no internet, or a wrong key?** `AIHelper` throws `AIServiceException`. UniHub catches it, shows "AI unavailable: …" and sorts notices with keyword rules instead, so the rest of the program keeps working.

### Adding a notice from a screenshot

In **Paste a notice** you can also drop in screenshots, photos or `.txt` files, several at once (or press Ctrl+V, or choose files). The AI reads each picture in turn (one request per picture, up to 10 at a time) and copies out every notice in it, for example each message in a WhatsApp chat screenshot. Each notice gets its own card: you check the text, set where you saw it and who sent it, remove what you don't need or add one the AI missed, and each one is then added like a pasted notice ("Added by me", sorted, merged with duplicates, reminder set). Each `.txt` file becomes a notice card straight away, without the AI.

- This needs a model that can read images. Set `ai_vision_model` (with ILMU: `ilmu-vision-v1.3`, made for reading documents and posters); pictures then use it while normal sorting keeps `ai_model`. Left empty, `ai_model` is used for pictures too. No training is needed: the picture is sent in the same chat completions request (`AIHelper.ask(prompt, image)`).
- Each card also shows the **date and start time** the notice is about, with the weekday written out, so you can check and change it before adding. If the notice writes no time, none is guessed: the card says so and the reminder uses 9:00 AM (11:59 PM for a deadline).
- Java cannot read text in a picture by itself, so without the AI there is no fallback for pictures: UniHub says so and you can still type or paste the text.
- The browser shrinks the picture before sending it. It is sent to the AI provider to be read and is never saved by UniHub.

## 3. Connecting Spectrum (UM's Moodle)

Spectrum signs students in with Microsoft 365, so UniHub never asks for a password. Instead it uses the read-only Moodle mobile service, the same one the official Moodle app uses:

1. In UniHub open **Sources** and click **the Spectrum sign-in link**. Sign in with your UM account if asked.
2. When the page stops loading, press **F12** and open the **Console** tab. It shows
   `Failed to launch 'moodlemobile://token=...'`
3. Copy the whole `moodlemobile://token=...` part, paste it into UniHub and click **Connect**.

The token is saved in `config.txt` only. UniHub then checks Spectrum every 15 minutes (`spectrum_poll_minutes`). It reads course announcements, plus upcoming assignment and quiz deadlines from the Spectrum calendar.

## 4. WhatsApp and Telegram (Windows or macOS notifications)

Windows stores every pop-up notification in `%LOCALAPPDATA%\Microsoft\Windows\Notifications\wpndatabase.db`. Every 30 seconds UniHub copies that file to `data/tmp/`, reads the WhatsApp and Telegram pop-ups from the copy, and then deletes the copy.

1. The SQLite driver is already included as `lib/sqlite-jdbc.jar` (version 3.54.1.0). If it is missing, download it from Maven Central and put it there (see `lib/README.txt`).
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

`test.bat` (Windows) or `./test.sh` (macOS), or in NetBeans right-click `test/unihub/test/SelfTest.java` → Run File, runs 150 checks covering JSON, the file formats, the arrays, duplicate merging, polymorphism, date finding, reminders, reading notices from a screenshot, checking the AI's dates, editing notices, the AI fallback, invalid input and the notification readers.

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

### Classes (36 Java classes in src, plus the SelfTest class)

| Package | Classes |
|---|---|
| `unihub` | `Main` |
| `unihub.model` | `Notice` (abstract), `SpectrumNotice`, `ChatNotice`, `ManualNotice`, `Reminder`, `StudentProfile` |
| `unihub.source` | `NoticeSource` (abstract), `SpectrumSource`, `WindowsNotificationSource`, `MacNotificationSource`, `DemoSource` |
| `unihub.service` | `UniHubService`, `NoticeManager`, `ReminderManager`, `ReportGenerator`, `SyncWorker`, `ActionResult` |
| `unihub.ai` | `AIHelper`, `NoticeAnalyzer`, `AnalysisResult`, `ExtractedNotice`, `SharedAi` |
| `unihub.storage` | `FileManager`, `AppConfig` |
| `unihub.web` | `ApiServer` |
| `unihub.ui` | `ConsoleMenu` |
| `unihub.util` | `TextUtil`, `DateUtil`, `JsonUtil`, `JsonBuilder` |
| `unihub.exception` | `AIServiceException`, `InvalidInputException`, `RecordNotFoundException`, `SourceUnavailableException`, `DataFileException` |
| `test` | `SelfTest` |

### Inheritance and polymorphism

- **`Notice`** (abstract) → `SpectrumNotice`, `ChatNotice`, `ManualNotice`. Each overrides `getChannel()`, `getSourceLabel()`, `getTrustLevel()`, `baseWeight()` and `extraFields()`, `SpectrumNotice` also overrides `getLink()`, and `ManualNotice` overrides `isEditable()` (only notices the student added can be edited). The same text therefore gets a different trust level and priority depending on where it came from, and each subclass saves its own extra fields.
- **`NoticeSource`** (abstract) → `SpectrumSource`, `WindowsNotificationSource`, `MacNotificationSource`, `DemoSource`. Each overrides `fetchNotices()`, `getIntervalSeconds()` and `isReady()`. The two notification sources also override `isForThisComputer()`, so each computer only shows its own one, and share the parent's `isSummaryOnly()` rule. The sync code loops over one `NoticeSource[]` array.

### Business rules

1. **Trust:** Spectrum = OFFICIAL. A WhatsApp/Telegram notice is UNVERIFIED until Spectrum carries the same notice, then it is CONFIRMED. A pasted notice is USER_ADDED.
2. **One notice, many channels:** a new notice that shares at least 70% of the keywords of a notice from the last 7 days is merged into it ("seen on 2 channels") instead of being added again.
3. **Priority:** points from the channel, category, how close the date is (within 3 days +3), the AI's opinion and the number of channels. 6+ = HIGH, 3+ = MEDIUM, otherwise LOW. It is recalculated, so it rises as a date gets closer.
4. **Reminders:** a notice with a future date gets a reminder automatically; never two for the same notice and time; never in the past.
5. **Privacy:** only watched WhatsApp/Telegram groups are captured.
6. **Deleting** a notice also deletes its pending reminders.
6b. **Editing:** only notices the student added (USER_ADDED) can be edited, to fix a mistake after adding. Notices from Spectrum, WhatsApp and Telegram stay exactly as they arrived. Changing the date moves the notice's reminder.
7. **Arrays** grow by copying into an array twice the size. No collections are used to store objects.

### Course topics (Week 1 – Week 10)

| Topic | Where to see it |
|---|---|
| Variables, operators, casting | `Notice.priorityScore`, `TextUtil.similarity` (`(double) common / smaller`) |
| Scanner input and `printf` output | `ConsoleMenu` |
| Selection (`if`, `switch`) | `ConsoleMenu.handleChoice`, `FileManager.parseNotice`, `Notice.categoryWeight` |
| Loops (`for`, `while`, nested) | `NoticeManager.sortByPriority` (selection sort), `ReminderManager` (insertion sort), `TextUtil.similarity` |
| Methods and overloading | `NoticeManager.search(String)` / `search(String, String)`, `JsonUtil.getString`, `AIHelper.ask(prompt)` / `ask(prompt, image)` |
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
| `InvalidInputException` | bad menu choice, bad date, empty notice, duplicate watch group, a picture that is not PNG/JPG/WebP or too big, editing a notice that is not the student's | `ConsoleMenu`, `ApiServer` (shown as a message) |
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
| AI shows "not set up" | You have your own `ai_api_key` but no `ai_api_url` or `ai_model`. Fill them in, or clear `ai_api_key` to use the team relay, then restart. |
| "The team AI relay has reached today's limit" | Everyone's daily share is used up; it resets at midnight (Malaysia time). Keyword rules sort notices meanwhile, or put your own `ai_api_key` in `config.txt`. |
| "The team AI relay has expired" | The relay was only for the grading period. Put your own `ai_api_key` in `config.txt`. |
| AI shows "offline" | Check the internet connection and the key. Hover over the AI badge to see the exact error. |
| WhatsApp/Telegram: "SQLite driver missing" | Put `sqlite-jdbc.jar` in `lib/` (section 4). |
| WhatsApp/Telegram on a Mac: "Cannot open the macOS notification database" | Give Full Disk Access to Terminal or your IDE (section 4), then restart it. |
| WhatsApp/Telegram: nothing arrives | Check the group name on the watchlist matches the notification title, and that message previews are on. |
| Spectrum: "token is invalid or expired" | Connect Spectrum again (section 3). |
