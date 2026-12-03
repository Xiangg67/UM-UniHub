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
5. AI is optional. Without a key everything still works; notices are sorted by keyword rules and the GUI says "AI unavailable". To see the real AI, ask Member 1 for the `config.txt` settings privately. **Never commit `config.txt` or paste the key in the group chat.**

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
- **Turn off Windows notifications while recording** (Settings → System → Notifications → Do not disturb) and close WhatsApp/Telegram, so no private pop-ups get recorded.
- **The video and the report need the same shots.** Member B takes the screenshots and Member C records the clips in the **same session**, using the shot list below.

---

## 5. Shot list (used by both the video and the report)

Start from a fresh copy with demo data. Take one screenshot and record one clip of each.

### Screens and features
1. Home page (hero with live counts, "How it works", latest signals, footer)
2. Inbox: channel filters, search, an open notice showing trust label, AI summary, priority and reminders
3. Paste a notice: the AI sorts it (category, priority, summary), and a date in it creates a reminder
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
| `AIServiceException` | Copy `config.txt` as a backup, blank the `ai_api_key=` line, restart, then paste a notice. Restore the backup afterwards. | "AI not set up" status, an "AI unavailable" banner, and the notice is still sorted by keyword rules |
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
| 1:00–1:50 | Member A | Abstract `Notice` with `getChannel()`, `getTrustLevel()` and `baseWeight()` ([Notice.java:74](../src/unihub/model/Notice.java#L74)). The same method returns OFFICIAL in `SpectrumNotice` and UNVERIFIED/CONFIRMED in `ChatNotice`. `priorityScore()` ([Notice.java:112](../src/unihub/model/Notice.java#L112)) calls `baseWeight()`, which is the polymorphism. Mention `NoticeSource.fetchNotices()` overridden by 3 sources. |
| 1:50–2:40 | Member B | Arrays and counters: `NoticeManager.add()` ([line 34](../src/unihub/service/NoticeManager.java#L34)), `grow()` doubling the array ([line 246](../src/unihub/service/NoticeManager.java#L246)), `remove()` shifting left ([line 83](../src/unihub/service/NoticeManager.java#L83)). File I/O: `FileManager.saveNotices()` / `loadAll()`, and open `data/notices.txt`. |
| 2:40–3:30 | Member C | AI: `AIHelper.ask()` ([line 84](../src/unihub/ai/AIHelper.java#L84)) sends the HTTP request; `NoticeAnalyzer.analyse()` falls back to keyword rules. Connection: `ApiServer.handle()` ([line 90](../src/unihub/web/ApiServer.java#L90)), where the page calls `fetch('/api/notices')` and Java returns JSON. |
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

| Section | What it asks for | Where to get it | Owner |
|---|---|---|---|
| Cover page | Title, track, group number, lecturer, frontend tool (HTML-CSS-JS), submission date, video link, members table | Fill in; the video link goes in last | A |
| 1.1 Overview | One paragraph: what it is, who uses it | Opening paragraph of `README.md` | A |
| 1.2 Objectives | 3–5 bullet points | Write new: one inbox, AI sorting, trust labels, duplicate merging, reminders and digest | A |
| 1.3 Scope & user roles | User types, what each can do, the business rules | One role (Student); the 7 business rules in README §6 | A |
| 2.1 Class diagram | A UML image: classes, fields, methods, inheritance arrows | **Must be drawn** (draw.io / diagrams.net is free). Show both hierarchies, the managers, `UniHubService`, `FileManager`, `AIHelper`, `ApiServer` and the 5 exceptions. Not all 33 classes. | A |
| 2.2 Class descriptions | Table: class, type, purpose | README classes table, one line per class | A |
| 2.3 Inheritance & polymorphism | Overridden methods and how each subclass behaves | README §6 "Inheritance and polymorphism" | A |
| 2.4 Data files | Each `.txt` file: format and one example line | `docs/FILE_FORMATS.md` | A |
| 3.1 Arrays | Explanation plus a snippet of adding and removing | `NoticeManager.add()`, `grow()`, `remove()` | B |
| 3.2 Key methods | Table of methods and rules, with snippets | `addOrMerge()`, `priorityScore()`, `addReminder()`, `sortByPriority()` | Member 1 |
| 3.3 Exceptions | Table: exception, when thrown, where caught | README "Custom exceptions" table (already in this format) | A |
| 3.4 File I/O | How data is saved, loaded and restored on restart | `FileManager` | B |
| 3.5 Frontend | Tool, main screens, navigation, connection to Java | README "How the frontend connects", plus the Home page and top nav | C |
| 3.6 AI feature | What it does, plus **one real example input and output** | A pasted notice and its AI result (category, priority, summary) | C |
| 4. Screenshots | One per feature with a caption ("Figure 1: …"): main screen, every feature, exception errors, output files, reload after restart | Member B's shot list (section 5) | B |
| 5. Requirements checklist | 8 rows: Yes/No plus evidence (figure or section number) | Fill in last; every row is Yes | A |
| 6. Challenges | Table: problem and solution | See the list below | Everyone |
| 7. Conclusion | What it achieves, what we learned, future improvements | Write new | A |
| 8. Individual contribution | Each member's tasks and classes | Section 3 of this guide | Everyone |
| 9. References | Every source, in APA style | See the list below | A |

**Challenges we actually faced (for section 6):**
- Spectrum signs in with Microsoft 365, so a password login can't work. UniHub uses the Moodle mobile-app token instead.
- WhatsApp and Telegram have no student API. UniHub reads the Windows notification database for watched groups only.
- Java Collections weren't allowed. Arrays grow by copying into an array twice the size.
- The AI can be offline or have no key. `AIServiceException` is caught and keyword rules take over.
- No JSON library. JSON is built and read with String methods (`JsonUtil`, `JsonBuilder`).

**References to include (format them in APA):** Oracle Java SE documentation (`HttpServer`, `HttpURLConnection`), the Moodle Web Services API documentation, the AI provider's API documentation, Xerial sqlite-jdbc (GitHub), and the font sources in `web/fonts/README.txt`.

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
