# UniHub report: fixes to paste in

Each part below names the section of the Google Doc and gives the text to paste.
Every fact was checked against the code on `main` on 10 December 2026.
Text in **[square brackets]** is for you to fill in; don't paste the brackets.

---

## Cover page

Replace these lines:

```
Group name / number: [your group number, e.g. G05]
Java Frontend tool: HTML, CSS and JavaScript (served by the JDK's built-in HttpServer)
Submission date: 10/12/2026
Video link: [your unlisted YouTube or Google Drive link]
```

The file names also need the group number: `G??_T2_UniHub.zip` and `G??_T2_UniHub.pdf`.

---

## Table of contents

Delete the typed table and use **Insert → Table of contents**, then click the refresh
button on it after every other change, so the page numbers are right.

---

## 1.3 Scope and User Roles: replace the first paragraph

> User Role – Student: UniHub is designed around a single primary user role: the Student. A student can view, search and filter notices (by channel, by category, or unread only); paste a notice, or add notices from screenshots, photos and .txt files; correct a notice they added themselves; mark notices as read or unread; delete notices; add and complete reminders; connect their Spectrum account; choose which WhatsApp and Telegram groups UniHub may capture (the watchlist); generate a daily AI digest and a weekly text report; and update their profile.

Add this rule to the end of "Main Business Rules":

> Editing: Only notices the student added (USER_ADDED) can be edited, to fix a mistake after adding them. Notices from Spectrum, WhatsApp and Telegram stay exactly as they arrived. Changing a notice's date moves its reminder.

---

## 2.1 Class diagram: what to change

The diagram must match the code. Change these boxes (left = in the diagram now, right = in the code):

| In the diagram now | Change it to |
|---|---|
| UniHubService `searchNotices() : List<Notice>` | `search(keyword) : Notice[]` |
| UniHubService `getReminders() : List<Reminder>` | `getPendingReminders() : Reminder[]` |
| UniHubService `start()`, `processNotices()` | `listNotices(...) : Notice[]`, `addManualNotice(...) : ActionResult`, `syncAll() : String` |
| Notice `aiPriority : boolean` | `aiPriority : String` |
| Notice `baseWeight() : double` | `baseWeight() : int` *(abstract)* |
| Notice `priorityScore(now) : double` | `priorityScore(now) : int` |
| Notice `getPriority(now) : double` | `getPriority(now) : String` |
| Notice `extraFields() : Object[]` | `extraFields() : String[]` *(abstract)* |
| ConsoleMenu `startMenu()`, `handleInput()` | `run() : boolean`, `handleChoice(int) : void` |
| ApiServer `startServer()`, `handleRequest()` | `start() : void`, `handle(HttpExchange) : void` |
| FileManager `loadAll() : Notice[]` | `loadAll(...) : String[]` (it returns the warnings) |
| NoticeAnalyzer `analyze() : void` | `analyse(notice, now) : AnalysisResult`, `readImage(image, now) : ExtractedNotice[]` |
| AIHelper `askAI(prompt) : String` | `ask(prompt) : String`, `ask(prompt, image) : String` |

Also:

- Add **`MacNotificationSource`** under `NoticeSource`, next to `WindowsNotificationSource`.
- In `NoticeSource`, add `getName() : String` *(abstract)* and `isForThisComputer() : boolean`.
- In `ManualNotice`, add `isEditable() : boolean` (it overrides `Notice.isEditable()`).
- Check every other box against the code too. The diagram is too small to read in full,
  so the list above may not be complete.

**`List<...>` is the important one.** It's a Java Collection, which the brief bans.

---

## 2.2 Class Descriptions: add these 6 rows

| Class Name | Type | Purpose / Responsibility |
|---|---|---|
| MacNotificationSource | Subclass of NoticeSource | Reads the macOS notification database (with macOS's plutil tool) for watched WhatsApp/Telegram groups. |
| ActionResult | Concrete Class | Carries the result of an action (message, notice, reminder, whether the AI was used, saved file) back to the GUI or menu. |
| AnalysisResult | Concrete Class | One analysis of a notice (title, category, priority, date, venue, summary) and whether the AI or the keyword rules made it. |
| ExtractedNotice | Concrete Class | One notice the AI read from a screenshot (sender, channel, posted time, text, date), for the student to check before adding. |
| SharedAi | Utility Class | Holds the address and team pass of the team AI relay, used when config.txt has no AI key of its own. |
| AppConfig | Concrete Class | Reads and saves config.txt (AI key, Spectrum token, poll intervals, port), keeping its lines in a String[] array. |

Also in the existing rows:

- **AIHelper:** "Sends prompts, and screenshots, to an OpenAI-compatible AI API: the student's own key from config.txt, or the team AI relay when there is none."
- **NoticeAnalyzer:** "Sorts notices with the AI (falling back to keyword rules), reads notices from screenshots, and has Java check the AI's dates."

---

## 2.3 Inheritance and Polymorphism: changes

In the Notice paragraph, after the ManualNotice line, add:

> ManualNotice also overrides isEditable() to return true, so only notices the student added can be edited; the other two subclasses keep Notice's default of false.

Replace the NoticeSource paragraph with:

> NoticeSource Hierarchy: NoticeSource defines the abstract methods getName(), fetchNotices(), getIntervalSeconds() and isReady(). Its four subclasses are SpectrumSource, WindowsNotificationSource, MacNotificationSource and DemoSource. SpectrumSource polls every 15 minutes by default (spectrum_poll_minutes in config.txt), both notification sources every 30 seconds (notification_poll_seconds), and DemoSource only when the student imports the demo (interval 0). The two notification sources also override isForThisComputer(), so a Windows computer only uses WindowsNotificationSource and a Mac only uses MacNotificationSource. UniHubService keeps all four in one NoticeSource[] array, and SyncWorker loops over it calling these overridden methods without checking the concrete type.

---

## 2.4 Data Files: corrected example lines

| File | Example line |
|---|---|
| data/notices.txt | `SPECTRUM\|N0004\|2026-12-08 12:47\|DEMO-D05\|Replacement class\|Prof. Lee Wei\|CLASS\|MEDIUM\|false\|1\|\|2026-12-11 10:00\|\|RULES\|The lecture on Thursday is cancelled.\|The lecture on Thursday is cancelled. A replacement class will be held on 11 Dec 2026 at 10:00 am in Bilik Kuliah 3. Attendance will be taken.\|WIA1002 Data Structures\|` |
| data/profile.txt | `NAME=Kenji Chan` and `MATRIC=26066959` (two lines) |
| data/ai_log.txt | format `time \| task \| reply`, e.g. `2026-12-10 01:29 \| TASK: SORT NOTICE DEMO-D01 \| TITLE: Test 2 for WIX1002 scheduled\nCATEGORY: EXAM\nPRIORITY: HIGH\n...` |
| reports/weekly_YYYY-MM-DD.txt | A line of `=` signs, then `UniHub weekly report`, `Student : Kenji Chan (26066959)`, `Created : 2026-12-10 14:00`, another line of `=` signs, then numbered sections starting with `1. Summary` |

When you paste into the Doc, type a plain `|` wherever this file shows `\|`.
The `\n` in the ai_log line stays as typed: it is how the file stores a line break.

---

## 3.1 Use of Arrays: add these rows

| Array | Data type | Function |
|---|---|---|
| reminders (ReminderManager) | Reminder[] | Stores every reminder, with reminderCount. Grows by doubling in grow(), the same way as notices. |
| watchApps, watchNames (StudentProfile) | String[] | The watchlist: which app and which group name may be captured. Grows in growWatchlist(). |
| sources (UniHubService) | NoticeSource[] | The four sources in one array, used polymorphically by the sync code. |
| lines (AppConfig) | String[] | Every line of config.txt, so comments are kept when the file is saved. |
| counts (ReportGenerator.countByChannelAndCategory) | int[][] (2D) | Counts notices by channel (rows) and category (columns) for the weekly report table. |
| CATEGORY_KEYWORDS (NoticeAnalyzer) | String[][] (2D) | Keywords for each category, used by the keyword rules when the AI is unavailable. |

---

## 3.3 Custom Exception Handling: replace these cells

**AIServiceException, "When It Is Thrown":**

> The team AI relay's daily limit is reached or the relay has expired, there is no internet connection, the student's own ai_api_key is wrong (an HTTP error), or the AI's reply is empty. (With no key in config.txt UniHub uses the team AI relay, so a missing key no longer causes it.)

**AIServiceException, "Where It Is Caught":**

> NoticeAnalyzer.analyse() and UniHubService.generateDigest() catch it and fall back to keyword rules and a basic digest. UniHubService.readNoticeImage() catches it and tells the student to type or paste the text instead, because Java cannot read a picture without the AI.

**InvalidInputException, "When It Is Thrown":** add to the end:

> …, a picture that is not PNG/JPG/WebP or is too big, editing a notice the student did not add, or a matric number that is not letters and digits.

**SourceUnavailableException, "When It Is Thrown":** add to the end:

> …, or no Full Disk Access for the Mac notification database.

---

## 3.4 File Input and Output: replace the second paragraph

> For saving, the FileManager class uses methods such as saveNotices() and saveReminders(). Each object turns itself into one line of text with toFileLine(), and writeLines() writes the lines to a .tmp file first and then moves it over the real file in one step, so a crash while saving cannot leave half a file. Every AI reply is also added to the end of data/ai_log.txt with appendLine().

---

## 3.6 AI Feature: replace the whole section

> UniHub uses AI in three places, and every request goes through AIHelper.ask(), which sends an HTTP POST with HttpURLConnection to an OpenAI-compatible chat completions endpoint and reads the JSON reply with JsonUtil (no external libraries). The endpoint is the student's own key from config.txt, or, when there is none, the team AI relay (SharedAi) so the AI works with no setup.
>
> 1. Sorting notices: NoticeAnalyzer asks the AI to read each new notice and reply with seven lines: TITLE, CATEGORY, PRIORITY, DATE, TIME, VENUE and SUMMARY.
> 2. Reading screenshots: in Paste a notice the student can drop in up to 10 screenshots or photos. AIHelper.ask(prompt, image) sends each picture to a vision model (ilmu-vision-v1.3), which copies out every notice in it. Each one becomes a card the student checks before adding.
> 3. Daily digest: UniHubService.generateDigest() asks the AI to summarise unread notices and the next 7 days of reminders.
>
> Java checks the AI's dates. AI models often get dates wrong, so DateUtil.checkAiDate() compares the AI's date with the notice text and fixes a wrong weekday, a day/month mix-up (10/12 means 10 December in Malaysia), the end of a time range given instead of the start, and a time that the notice never wrote.
>
> If the AI fails, AIServiceException is caught: notices are sorted by keyword rules instead, the digest is built by UniHub's own rules, and the GUI shows "AI unavailable" with the reason.
>
> Example (a real reply from data/ai_log.txt for a demo notice):
>
> Input: "Fwd from lecturer: Test 2 for WIX1002 will be held on 12 Dec 2026 at 2:00 pm in DK1 FSKTM. Covers Week 6 to Week 10 (methods, arrays, file I/O, classes). Bring your matric card!"
>
> Output:
> TITLE: Test 2 for WIX1002 scheduled
> CATEGORY: EXAM
> PRIORITY: HIGH
> DATE: 2026-12-12
> TIME: 14:00
> VENUE: DK1 FSKTM
> SUMMARY: Attend the Test 2 for WIX1002 on 12 Dec 2026 at 2:00 pm in DK1 FSKTM, covering Week 6 to Week 10 topics, and bring your matric card.

---

## 3.2 Key Methods and Business Rules: add these rows

| Method | Explanation |
|---|---|
| UniHubService.editNotice() | Rule 6b – Editing: checks the notice is the student's own (isEditable()), checks every field, then saves the changes and moves the notice's reminder to the new date. |
| DateUtil.checkAiDate() | Checks the AI's date against the notice text and fixes a wrong weekday, a day/month mix-up, the end of a time range, or an invented time. |

---

## 6. Challenges Faced: add these rows

| Challenge | How It Was Solved |
|---|---|
| The AI often got dates wrong: wrong weekdays, 10/12 read as 12 October, the end time of a range. | Every prompt includes a calendar and date rules, requests use temperature 0, and DateUtil.checkAiDate() checks and corrects the AI's date in Java. |
| Teammates and the lecturer had no AI key of their own. | Built a small team AI relay with a daily limit and an expiry date; UniHub uses it automatically when config.txt has no key, and the real key never goes into the repository. |
| macOS stores notifications in a different database, with the text as a binary property list. | Built MacNotificationSource, which copies the database and uses macOS's plutil tool to turn each notification into XML that Java can read. |

---

## 9. References: add

> ILMU. (2026). ILMU API: chat completions (ilmu-mini-v3.3, ilmu-vision-v1.3) [API]. https://api.ilmu.ai

Check the publisher's name on ILMU's own site before submitting.

---

## Other

- **Tab 2** looks empty: delete it (right-click the tab → Delete) if nobody uses it.
- **Figure 3** is titled "Pasting a notice sorted by AI". Check the screenshot shows "Sorted by AI", not "keyword rules". The Inbox screenshot (Figure 2) shows "AI was unavailable".
