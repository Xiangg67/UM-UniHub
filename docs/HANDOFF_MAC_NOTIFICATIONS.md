# Handoff: WhatsApp & Telegram capture on macOS

**For:** the teammate taking over macOS support · **From:** Member 1 · **Written:** 6 Dec 2026
**Project deadline:** Thu 10 Dec 2026, 11:00 pm. **Aim to merge by Tue 8 Dec** so the video and screenshots aren't held up.

> The team guide set a **code freeze on Sun 6 Dec**. This feature is extra, so it lives on its own branch and is merged
> only if it works and Member 1 agrees. If it isn't ready in time, we submit without it; nothing else depends on it.

---

## 1. What this is about

UniHub reads WhatsApp and Telegram group messages from the **pop-up notifications** the computer shows, because
neither app has a student API. Today that only works on **Windows**:
[`WindowsNotificationSource.java`](../src/unihub/source/WindowsNotificationSource.java) copies the Windows notification
database (SQLite), reads WhatsApp/Telegram pop-ups, keeps only groups on the watchlist, and turns each into a `ChatNotice`.

**Your job:** do the same on a Mac with a new class, `MacNotificationSource`. Everything else in UniHub (GUI, menu,
Spectrum, AI, files) already runs on macOS, because the rest of the code is plain cross-platform Java.

**Done means:** on a Mac, a message posted in a watched WhatsApp or Telegram group shows up in the UniHub inbox within
about 30 seconds; chats not on the watchlist are never saved; and nothing changes on Windows (all self-tests still pass).

---

## 2. GitHub workflow

Repo: **https://github.com/Xiangg67/UM-UniHub** (branch `main`).

1. **Get access.** Send Member 1 your GitHub username. They add you under the repo's *Settings → Collaborators*; accept the email invite.
2. **Clone it** (first time only):
   ```bash
   git clone https://github.com/Xiangg67/UM-UniHub.git
   cd UM-UniHub
   ```
   If you already have it: `git switch main && git pull`.
3. **Make your own branch.** Never commit straight to `main`:
   ```bash
   git switch -c feature/mac-notifications
   ```
4. **Commit small and often**, with clear messages ("Add MacNotificationSource", "Add run.sh for macOS").
   Your commits are also your evidence in the report's Individual Contribution section.
5. **Push the branch** and open a pull request:
   ```bash
   git push -u origin feature/mac-notifications
   ```
   Then on GitHub: *Compare & pull request* → base `main` → describe what you tested on your Mac → assign Member 1.
6. **Member 1 reviews, tests on Windows and merges.** Don't merge your own PR.
7. Before opening the PR, bring in anything new from `main`: `git fetch origin && git merge origin/main`.

**Never commit:** `config.txt` (it holds the AI key and Spectrum token), anything in `data/` except `data/demo/`,
the notification database or a copy of it, `lib/sqlite-jdbc.jar`, or real chat messages pasted into tests or docs.
`.gitignore` already covers most of these, but check `git status` before each commit.

---

## 3. Set up the project on your Mac

1. **JDK 17 or newer.** `brew install openjdk@17`, or download Temurin 17 from adoptium.net. Check with `java -version`.
2. **SQLite driver** (git-ignored, so not in the repo). Download
   `https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.54.1.0/sqlite-jdbc-3.54.1.0.jar`,
   save it in `lib/` and rename it to `sqlite-jdbc.jar`. It already contains the macOS native code (Intel and Apple Silicon).
3. **Compile and run.** `run.bat` is Windows-only. On a Mac the class-path separator is `:` instead of `;`:
   ```bash
   mkdir -p out
   javac --release 17 -encoding UTF-8 -d out -sourcepath src src/unihub/Main.java
   java --enable-native-access=ALL-UNNAMED -cp "out:lib/*" unihub.Main
   ```
   The browser opens at http://localhost:8080. Go to **Sources → Import demo notices** to check everything works.
4. **Self-tests:**
   ```bash
   javac --release 17 -encoding UTF-8 -d out -sourcepath "src:test" test/unihub/test/SelfTest.java
   java -cp "out:lib/*" unihub.test.SelfTest
   ```
   Expect `86 passed, 0 failed` before you change anything.
5. **Apps to test with.** Install **WhatsApp** for Mac (Mac App Store) and **Telegram** for macOS. In *System Settings →
   Notifications*, allow both to show notifications **with previews** ("Show previews: Always"). Make a small test group
   with a friend so you never need real class chats while developing.
6. **Full Disk Access.** Newer macOS versions protect the notification database. Give *Full Disk Access* (System Settings →
   Privacy & Security) to the app you run Java from: Terminal, iTerm, NetBeans or IntelliJ. Restart that app afterwards.

---

## 4. What we know about macOS notifications (verify on your Mac)

These details come from public write-ups and change between macOS versions. **Check each one on your own machine
before writing code that depends on it.**

| Thing | What to expect |
|---|---|
| Database file | macOS 15 (Sequoia) and later: `~/Library/Group Containers/group.com.apple.usernoted/db2/db`. Older versions: `$(getconf DARWIN_USER_DIR)com.apple.notificationcenter/db2/db`. It's SQLite with `-wal`/`-shm` journal files, like the Windows one. |
| Tables | `record` (one row per notification: `rec_id`, `app_id`, `data`, `delivered_date`, …) and `app` (`app_id`, `identifier`). Join them on `app_id`. |
| App identifiers | WhatsApp: `net.whatsapp.WhatsApp` (older Electron app: `desktop.WhatsApp`). Telegram for macOS: `ru.keepcoder.Telegram`; Telegram Desktop: `org.telegram.desktop`. Match loosely, like the Windows code does with `LIKE '%WhatsApp%'`. |
| Message text | `record.data` is a **binary property list (bplist)**. Inside, the `req` dictionary holds `titl` (title), `subt` (subtitle) and `body`. For a group, the group name is probably in the title and the sender in the subtitle or at the start of the body, but **look at real records to confirm**. |
| Time | `delivered_date` is seconds since **1 Jan 2001** (Apple's reference date), stored as a decimal number. |

**First step, before writing the source:** write a throwaway check (not committed) that lists the last few WhatsApp/Telegram
rows from a **copy** of the database, converts each `data` blob to readable text, and prints only the keys, so you can see
the real shape. Use your test group, and delete the copy when done.

**Reading the bplist without a library.** The project allows only the JDK (plus the one SQLite jar). Two options:
- **Recommended:** write the blob to a temp file and run macOS's built-in `/usr/bin/plutil -convert xml1 -o - <file>` with
  `ProcessBuilder`, then read `titl`/`subt`/`body` out of the XML with `indexOf`/`substring`, the same way
  `parseToastTexts()` reads the Windows XML. Delete the temp file in a `finally` block.
- **Alternative:** a small binary-plist reader in Java. More code and more to explain in the video; only if `plutil` doesn't work.

---

## 5. What to build

Mirror `WindowsNotificationSource` closely so the code reads the same and fits the report's inheritance section.

| File | Change |
|---|---|
| `src/unihub/source/MacNotificationSource.java` | **New.** `extends NoticeSource`. `getName()` returns `"WhatsApp / Telegram (macOS notifications)"`; it must start with "WhatsApp" because the GUI looks the source up by that prefix. `isReady()`: `os.name` starts with `"Mac"` and `capture_mac_notifications` is true. `getIntervalSeconds()`: same `notification_poll_seconds` setting. `fetchNotices()`: same steps as Windows (watchlist check → find database → load driver → copy database → query → turn rows into `ChatNotice`s → delete the copy in `finally`). |
| `src/unihub/util/DateUtil.java` | Add `fromAppleTime(double seconds)`: seconds since 2001-01-01 → `LocalDateTime` (offset 978307200 seconds to the Unix epoch). |
| `src/unihub/service/UniHubService.java` | Create the new source next to `windows` and add it to the `sources` array. Only one of the two is ever "ready", because each checks the OS. |
| `config.example.txt` | Add `capture_mac_notifications=true` under the WhatsApp/Telegram section. |
| `web/app.js` (`loadSources`) | `find('WhatsApp')` takes the first match. Change it to prefer the source that is `ready`, so a Mac shows the Mac source's status. |
| `web/index.html` | Sources card text: "Windows or macOS shows", not just Windows. |
| `run.sh`, `test.sh` | **New.** Mac versions of `run.bat` / `test.bat` (commands from section 3). Make them executable with `chmod +x` before committing. |
| `README.md` | Section 4: add a "On a Mac" part (apps, previews on, Full Disk Access, `run.sh`). Update the classes table (34 classes) and the `NoticeSource` hierarchy line. |
| `test/unihub/test/SelfTest.java` | Add tests that need no Mac: the plist-XML text parser on a **made-up** sample string, `fromAppleTime` on a known date, and the summary-only filter. |

**Rules the code must keep** (they're marked in the report):
- **Arrays with counters, no `ArrayList`/collections** for storing objects. Use the `append`/`trim` helpers inherited from `NoticeSource`, as the Windows source does.
- **Business rule 5:** check `profile.isWatched(app, chat)` **before** keeping a notice; skip everything else. Also skip
  summary-only pop-ups ("5 new messages", "Photo", "Sticker").
- **Errors:** every expected failure throws `SourceUnavailableException` with a message a student understands, for example
  "Give Full Disk Access to Terminal/your IDE (System Settings → Privacy & Security), then restart it." Never let a raw
  exception reach the GUI.
- **Unique IDs:** `sourceRef` = `"MAC-" + rec_id + "-" + delivered time`, so the existing `seen_ids.txt` logic never
  imports the same message twice.
- **Privacy:** read from a copy, delete the copy (and its `-wal`/`-shm`) in `finally`, and never log message text.
- **Style:** match the existing code: Javadoc on each method, plain names, short methods.

---

## 6. How to test it

1. Self-tests pass on your Mac (86 + your new ones).
2. Run UniHub, add your test group on **Sources → WhatsApp & Telegram**, and send a message to it from your phone.
   Within about 30 seconds it appears in the Inbox as **Unverified**, with the right group, sender and text.
3. A message in a chat **not** on the watchlist never appears and isn't in `data/notices.txt`.
4. With Full Disk Access turned off, the Sources page shows your friendly error, not a crash.
5. After it's captured, `data/tmp/` holds no database copy.
6. Restart UniHub: the notice is still there and isn't imported a second time.
7. In the PR description, list what you tested and on which macOS version. Member 1 then checks Windows still works.

---

## 7. Instructions to give your Claude

Install Claude Code (https://claude.com/claude-code) or use the Claude desktop app's Code tab, open the `UM-UniHub` folder,
make sure you're on the `feature/mac-notifications` branch, then paste this:

```text
I'm continuing a university Java project (WIX1002, due 10 Dec 2026). My task is macOS support for capturing
WhatsApp and Telegram group messages from notifications.

Read these first and follow them exactly:
- docs/HANDOFF_MAC_NOTIFICATIONS.md (my task, the rules and the checklist)
- README.md (sections 4 and 6: how the program is built and the business rules)
- src/unihub/source/WindowsNotificationSource.java (the Windows version to mirror)
- src/unihub/source/NoticeSource.java and src/unihub/service/UniHubService.java

Then, before writing any code:
1. Plan the work and show me the plan for approval.
2. Help me verify the macOS facts in section 4 on THIS Mac: the database path, the tables, the app identifiers
   and the plist keys. Work on a copy of the database in data/tmp/, print only the structure and keys (not
   message text), and delete the copy afterwards.

Rules:
- Plain Java 17 (JDK only, plus lib/sqlite-jdbc.jar). Arrays with counters, no ArrayList or other collections
  for storing objects. Expected failures throw SourceUnavailableException with a student-friendly message.
- Never store or print chats that aren't on the watchlist. Never commit config.txt, data/, the database or its copy,
  or real messages. Use only made-up text in tests.
- Don't change how Windows behaves. Keep the existing 86 self-tests passing.
- Match the existing code style (Javadoc, short methods, plain names).
- Work on the branch feature/mac-notifications. Commit in small steps when I ask. Don't merge into main.
When it works, help me run the test checklist in section 6 and write the pull request description.
```

**Tips:**
- Claude can't change System Settings for you: you turn on Full Disk Access and notification previews yourself.
- If it suggests a library (for example a plist parser), say no: only the JDK is allowed.
- You must be able to explain every line in the video (your segment covers this source). Ask Claude to walk you through the finished class.

---

## 8. Who to ask

- **Member 1:** anything about the existing code, merging, or whether to keep going if time runs short.
- Message the group chat if your PR is ready, and include the PR link.
