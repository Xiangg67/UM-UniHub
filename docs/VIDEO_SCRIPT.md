# UniHub video script

Target length **6:45** (the limit is 7:00). About 900 spoken words at a calm pace.
Running order and shot numbers come from [TEAM_GUIDE.md](TEAM_GUIDE.md) sections 5 and 6.
Replace `[Member 1]`, `[Member A]`, `[Member B]` and `[Member C]` with names, and `G??` with our group number.

**Before recording:** use a fresh copy with demo data only (Sources → Import demo notices), turn on Do Not Disturb,
close WhatsApp and Telegram, never show `config.txt`, enlarge the code font, and record at 1080p.
Each segment is recorded on its own and joined in Clipchamp.

How to read this: **SCREEN** is what is shown, **SAY** is what you say word for word (you can adjust it to sound natural).
Word counts are there to help you keep to time.

---

## 1. Introduction — 0:00 to 0:30 · [Member 1]

**SCREEN:** UniHub Home page (shot 1): live counts, "How it works", latest signals. Optional title slide first for 3 seconds:
"UniHub · G?? · Track 2: Campus Life & Student Services", with the four names.

**SAY (≈65 words):**
> Hi, we are group G??: [Member 1], [Member A], [Member B] and [Member C]. Our Track 2 project is UniHub.
> At UM, notices come from Spectrum, WhatsApp groups and Telegram channels, and none of them is the one
> official place. It's easy to miss a test or a deadline. UniHub collects every notice into one inbox,
> uses AI to read them, and turns dates into reminders.

---

## 2. Architecture — 0:30 to 1:00 · [Member 1]

**SCREEN:** the diagram from README section 6 (screenshot or slide). Point at each box as you name it.

**SAY (≈70 words):**
> UniHub is all Java. Main starts a small web server, ApiServer, so the GUI runs in the browser. There is also
> a Scanner text menu. Both call one class, UniHubService. It uses NoticeManager and ReminderManager, which keep
> the data in arrays, NoticeAnalyzer for the AI, and FileManager, which saves everything to text files.
> A background thread checks Spectrum and the WhatsApp and Telegram notifications every ten seconds.

---

## 3. Inheritance and polymorphism — 1:00 to 1:50 · [Member A]

**SCREEN 1:** [Notice.java](../src/unihub/model/Notice.java) lines 70–83, the abstract methods. Highlight `getTrustLevel()` and `baseWeight()`.

**SAY (≈45 words):**
> Notice is an abstract class. It holds the common fields, like title, body and date, and declares abstract methods
> such as getChannel, getTrustLevel and baseWeight. It has three subclasses: SpectrumNotice, ChatNotice for WhatsApp
> and Telegram, and ManualNotice for notices the student pastes in.

**SCREEN 2:** split or switch between [SpectrumNotice.java](../src/unihub/model/SpectrumNotice.java) lines 43–51 and
[ChatNotice.java](../src/unihub/model/ChatNotice.java) lines 47–54.

**SAY (≈35 words):**
> Each subclass answers differently. A Spectrum notice is always OFFICIAL and starts with two priority points.
> A chat notice is UNVERIFIED, or CONFIRMED once Spectrum posts the same thing, and starts with one point.

**SCREEN 3:** [Notice.java](../src/unihub/model/Notice.java) lines 121–122, `priorityScore()` calling `baseWeight()`.

**SAY (≈35 words):**
> priorityScore calls baseWeight without knowing which subclass it has. That's polymorphism: the same text scores
> higher from Spectrum than from a group chat. NoticeSource works the same way, with four sources overriding fetchNotices.

---

## 4. Arrays and file I/O — 1:50 to 2:40 · [Member B]

**SCREEN 1:** [NoticeManager.java](../src/unihub/service/NoticeManager.java) lines 26–44: the `Notice[]` array, the counter and `add()`.

**SAY (≈40 words):**
> We store notices in a plain array with a counter, not an ArrayList. add puts the notice at position noticeCount
> and adds one to the counter. When the array is full, it calls grow first.

**SCREEN 2:** lines 246–252, `grow()`; then lines 83–95, `remove()`.

**SAY (≈35 words):**
> grow makes a new array twice the size and copies every notice across with a loop. remove does the opposite:
> it shifts every later notice one place left, clears the last cell and lowers the counter.

**SCREEN 3:** [FileManager.java](../src/unihub/storage/FileManager.java) lines 113–122 `saveNotices()`, then open `data/notices.txt`.

**SAY (≈40 words):**
> FileManager saves every notice as one line in notices.txt, with fields separated by a bar. When UniHub starts,
> loadAll reads each line back, and the first field decides which subclass to create. Reminders and the profile are saved the same way.

---

## 5. AI and the GUI connection — 2:40 to 3:30 · [Member C]

**SCREEN 1:** [AIHelper.java](../src/unihub/ai/AIHelper.java) lines 147–165, `ask()` opening the HTTP connection.

**SAY (≈40 words):**
> AIHelper.ask sends the prompt to the AI as an HTTP POST with JSON, and reads the reply. If there's no key,
> no internet, or the service returns an error, it throws our AIServiceException. If config.txt has no key, it uses our team AI relay.

**SCREEN 2:** [NoticeAnalyzer.java](../src/unihub/ai/NoticeAnalyzer.java) lines 48–66, `analyse()` with its catch block.

**SAY (≈35 words):**
> NoticeAnalyzer asks the AI for the category, priority, date, venue and a one-line summary. If the AI fails,
> it catches the exception and sorts the notice with keyword rules instead, so UniHub never stops working.

**SCREEN 3:** [ApiServer.java](../src/unihub/web/ApiServer.java) lines 94–112 `handle()`; then `web/app.js` line 44, `fetch('/api' + path)`.

**SAY (≈40 words):**
> The GUI is HTML and JavaScript, but all the logic is in Java. The page calls fetch on addresses like /api/notices.
> ApiServer.handle sends each request to UniHubService and returns JSON. Its catch blocks turn our exceptions into error messages on the page.

---

## 6. Live demo — 3:30 to 5:30 · [Member 1] (or each owner demos their part)

Keep talking while you click. Don't wait for the AI in silence: cut the waiting out when editing.

| Time | SCREEN (shot) | SAY |
|---|---|---|
| 3:30 | Inbox (shot 2): click the WhatsApp filter, search "test", open a notice | "This is the inbox. I can filter by channel and search. Each notice shows where it came from, its trust label, the AI summary, its priority and its reminder." |
| 3:50 | Paste a notice (shot 3): paste a made-up notice with a date, choose WhatsApp, Add notice | "Now I'll paste a new notice. The AI sorts it into a category, sets its priority and writes a summary. It found a date, so a reminder was created automatically." |
| 4:10 | Paste from screenshot (shot 3b): a **made-up** picture | "UniHub can also read a screenshot. The AI finds each notice in the picture, I check them, and they're added together." |
| 4:30 | Paste the same text again, choose Telegram (shot 4) | "If I paste the same notice from another channel, UniHub doesn't add it twice. It merges it, and the notice now shows it was seen on two channels." |
| 4:45 | Upcoming (shot 5): add a reminder, mark one done | "Upcoming groups reminders into Overdue, Today and Next 7 days. I can add my own reminder, or mark one done." |
| 5:00 | Daily digest (shot 6) | "The daily digest is our AI feature: it summarises unread notices into what to do today and this week." |
| 5:10 | Sources (shot 7), then Reports (shot 8): generate the weekly report | "Sources is where Spectrum and the WhatsApp and Telegram watchlist are set up. Reports makes a weekly report file." |
| 5:20 | Console menu (shot 9), then option 0 · Save and exit, run again, notice still there (shots 10–11) | "The Scanner menu has the same features. I'll save and exit, then run it again: the notice I added is still there, loaded from notices.txt." |

Tip: shot 11 (restart) takes time. Record it separately and speed it up, or cut from exit straight to the reloaded inbox.

---

## 7. Error handling — 5:30 to 6:20 · [Member A]

Trigger each one as described in TEAM_GUIDE section 5 and keep the error message on screen for about 2 seconds.

| Time | SCREEN | SAY |
|---|---|---|
| 5:30 | Paste a notice with an empty box → Add notice | "We wrote five custom exceptions. An empty notice throws InvalidInputException, and the page shows this message." |
| 5:38 | Console option 2, type `N9999` | "Opening a notice that doesn't exist throws RecordNotFoundException." |
| 5:46 | With the fake key in config.txt (don't show the file), paste a notice | "With a wrong AI key, AIServiceException is caught, the page shows AI unavailable, and the notice is still sorted by keyword rules." |
| 5:58 | Demo feed renamed → Sources → Import demo notices | "If a source can't be read, SourceUnavailableException shows a message on the Sources page." |
| 6:08 | Restart with `broken line` added to notices.txt; console shows `! … (line skipped)` | "And a damaged line in a data file throws DataFileException. That line is skipped, and everything else still loads." |

Afterwards: restore `config.txt`, rename `demo_feed.bak` back, and remove the broken line.

---

## 8. Wrap-up and contributions — 6:20 to 6:45 · [Member 1]

**SCREEN:** contributions slide: each name with the code they own (from TEAM_GUIDE section 3), then back to the Home page.

**SAY (≈55 words):**
> To sum up, UniHub puts Spectrum, WhatsApp and Telegram notices into one inbox, marks which ones are official,
> merges duplicates, and turns dates into reminders, with AI to read them. [Member A] did the class hierarchy and
> exceptions, [Member B] the arrays and file storage, [Member C] the AI and the server, and I built the sources and the GUI.
> Thank you for watching.

---

## Checklist after editing
- [ ] Total length between 5:00 and 7:00
- [ ] All 7 parts covered: intro, code, implementation, demo, results, errors, contributions
- [ ] Every member appears presenting their own part
- [ ] No real chats, no `config.txt` contents, no pop-up notifications in any frame
- [ ] Code is readable at 1080p
- [ ] Uploaded unlisted (YouTube) or "Anyone with the link" (Drive), tested in an incognito window, link on the report cover
