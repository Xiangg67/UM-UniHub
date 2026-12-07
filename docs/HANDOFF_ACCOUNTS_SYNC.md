# Handoff: user accounts and phone sync

**For:** a new Claude Code session, started with `/plan` · **Written:** 7 Dec 2026
**Project deadline:** Thu 10 Dec 2026, 11:00 pm (WIX1002, Universiti Malaya). The team guide set a code freeze on Sun 6 Dec.

> **Decide first:** is this in the 10 Dec submission, or future work after it? The report, screenshots and video all
> need a stable build. If it's after the deadline, nothing below is urgent; if it's in, cut scope to stages 1–3.

---

## 1. Goal

Today UniHub is a **single-user app on one PC**: data in `data/*.txt`, a web GUI served only to `localhost`, and a Scanner
text menu. The goal: **each student signs in to their own account and sees the same inbox on a PC, a Mac or a phone.**

How the pieces fit once it's done:

```
Phone / any browser ──HTTPS──► Caddy ──► UniHub server (Java) ──► data/users/<id>/*.txt
                                              ▲      │
PC / Mac "collector" ──HTTPS upload──────────┘      └─► Spectrum (checked on the server, per user)
(captures WhatsApp/Telegram notifications,
 only it can do this)
```

- The **server holds the data** (single source of truth). Phone and computers all use the same web app.
- **Spectrum checking moves to the server**, so it works even when every computer is off.
- **WhatsApp/Telegram capture stays on the computer** (Windows now; macOS is being built by a teammate). The computer
  runs UniHub in a "collector" mode that uploads new watched-group notices to the user's account.
- **The phone is a viewer/editor**: read, search, mark read, reminders, digest, paste a notice. It can't capture chats:
  phones don't let a web page read other apps' notifications.

---

## 2. Constraints (marked by the course, don't break)

- **Plain Java 17, JDK only**, plus the one existing jar `lib/sqlite-jdbc.jar`. No frameworks, no new libraries without asking.
- **Arrays with counters, never `ArrayList`/collections** to store objects (business rule 7). New managers follow the
  `NoticeManager` pattern (array + count + `grow()` doubling).
- **Custom exceptions** for expected failures, with student-friendly messages. Adding new ones (e.g. `AuthenticationException`,
  `AccessDeniedException`) is welcome.
- **Inheritance/polymorphism** stays central: new notice sources extend `NoticeSource`.
- **Local mode must keep working.** The evaluator unzips and runs `run.bat` with demo data and no server or sign-up.
  Accounts and sync are **off by default** behind a setting in `config.txt`.
- **The Scanner menu (`ConsoleMenu`) must keep working**, at least in local mode.
- **The existing 86 self-tests keep passing** (`test.bat`). Add tests for new logic.
- **Never commit** `config.txt`, `data/` (except `data/demo/`), keys, tokens or real messages.

---

## 3. Recommended solution (decided in discussion; confirm in the plan)

| Area | Recommendation |
|---|---|
| **Hosting** | Small Ubuntu VM on **Azure for Students** (GitHub Student Pack, no card) or **Oracle Cloud Always Free** (needs a card). A VM keeps files on a permanent disk. Avoid Render/Heroku-style free tiers: files are wiped on restart. |
| **HTTPS** | **Caddy** in front (automatic Let's Encrypt certificates), needing a domain (free DuckDNS subdomain or the VM's DNS name). UniHub keeps listening on `127.0.0.1:8080`; only Caddy faces the internet. Run both as `systemd` services. |
| **Accounts** | Course version: own accounts with **PBKDF2** (`SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")`), random salt from `SecureRandom`, constant-time compare. Lock out for a few minutes after 5 failed logins. No email reset (needs a library); show a one-time recovery code at sign-up. **Better later:** "Sign in with Microsoft" (UM accounts), so no passwords are stored. |
| **Sessions** | Random 32-byte token (`SecureRandom`, Base64URL) in a cookie: `HttpOnly; Secure; SameSite=Strict`, with an expiry. Sessions are held server-side in an array-based `SessionManager`. Keep the existing `X-UniHub` header check on POST/DELETE (it blocks other websites from sending requests as the user). |
| **Storage** | **One folder per user**: `data/users/<userId>/notices.txt`, `reminders.txt`, `profile.txt`, `watchlist.txt`, `seen_ids.txt`. Reuse `FileManager` by giving it the user's folder. Plus `data/users.txt` (`id\|email\|salt\|hash\|createdAt`) and `data/consent.txt`. No database library. |
| **Sync rules** | Server assigns all notice/reminder IDs. **Read** anywhere = read everywhere. **Done** reminder stays done. Other edits and deletes: latest `updatedAt` wins. Duplicates: existing `sourceRef` + `seen_ids` + 70% similarity merge. |
| **Collector** | A device key the user creates in settings (stored hashed on the server). The PC sends only new watched-group notices, with their source IDs (`WIN-…`, later `MAC-…`), keeps unsent ones and retries if the server is asleep. |
| **Phone** | Same web app (already responsive at 375px). Add a web-app manifest so it can be installed on the home screen. Slow the 20-second refresh when the page is hidden. Push notifications: later. |
| **Privacy (PDPA)** | Bilingual (BM + English) privacy notice at sign-up; **separate unticked** consent boxes for AI processing, chat capture and storing the Spectrum token (app still works if declined); consent recorded with time. Encrypt Spectrum tokens with **AES-GCM** (`javax.crypto`), key from a server setting, never in the repo. Every API call checks the record belongs to the signed-in user. Pages to export data, delete account, withdraw consent. Never log message text; strip phone numbers before AI; auto-delete after one semester. |

---

## 4. Where the current code needs to change (checked)

| Code | Today | Problem for multi-user |
|---|---|---|
| `src/unihub/service/UniHubService.java` | One `NoticeManager`, `ReminderManager`, `StudentProfile`, `AppConfig`; almost every method `synchronized` on itself | Needs **one service object (or "workspace") per user**, loaded from their folder. One global lock would make users wait on each other. Biggest refactor. |
| `src/unihub/Main.java` | Creates one `UniHubService` from the project folder, one `ApiServer`, one `SyncWorker`, one `ConsoleMenu` | Server mode needs an account registry and per-user services; local mode stays as now. |
| `src/unihub/web/ApiServer.java` | Listens on the loopback address only (line ~61); `isTrusted()` (line ~410) accepts only `Host: localhost:<port>` | Must route every request to the signed-in user's service, add sign-up/login/logout/consent/export/delete endpoints, and accept the public domain via Caddy. **Only relax the Host check after login works.** |
| `src/unihub/service/SyncWorker.java` | Checks the sources of one inbox every 10 s | Must check Spectrum for every user without overlapping or flooding Spectrum. |
| `src/unihub/source/SpectrumSource.java` + `config.txt` | One global `spectrum_token` | Token per user, stored encrypted in the user's folder. |
| `src/unihub/service/NoticeManager.java` / `ReminderManager.java` | IDs `N0001…` / `R0001…` numbered per inbox | Fine per user on the server, but **collectors must never assign IDs**. |
| `src/unihub/model/Notice.java`, `Reminder.java`, `storage/FileManager.java` | No "updated at" field | Add `updatedAt` for conflict rules. **Old data files must still load** (missing field = treat as old). Update `docs/FILE_FORMATS.md`. |
| Dates everywhere (`LocalDateTime.now()`, `DateUtil`) | Use the computer's time zone | Cloud VMs run on UTC, so reminders/"Today"/"overdue" would be **8 hours off**. Set the server to `Asia/Kuala_Lumpur`, or pass `ZoneId.of("Asia/Kuala_Lumpur")` explicitly. |
| `src/unihub/ai/AIHelper.java` | One key from `config.txt` | On a server one key pays for everyone: add a per-user daily limit, keep AI optional (consent). |
| `src/unihub/ui/ConsoleMenu.java` | Single user | Keep working in local mode (or add a login step). |
| `web/index.html`, `web/app.js`, `web/styles.css` | No sign-in; hover-only tooltips (e.g. AI status) | Add sign-up (with consent boxes), sign-in, settings (consent, export, delete, device keys). Make hover info tap-friendly. Keep the existing noir neo-brutalist style and CSS tokens at the top of `styles.css`. |

Read `README.md` §6 (architecture, classes, business rules), `docs/API.md` and `docs/FILE_FORMATS.md` before planning.

---

## 5. Stages (each must work before the next)

1. **Multi-user on one PC.** Accounts (sign-up, login, logout, sessions), per-user folders, every API call scoped to the
   user, consent at sign-up. Still `localhost`, no phone. Local single-user mode unchanged when the setting is off.
2. **Deploy.** VM + Caddy + HTTPS + `systemd`, server time zone set, secrets only in the server's `config.txt`.
   Add `DEPLOY.md` and a `Caddyfile` with placeholders.
3. **Phone.** Open the deployed site on a phone; fix mobile issues; add the web-app manifest.
4. **Collector.** Device keys; PC uploads watched-group notices; retry queue; dedupe.
5. **Sync rules.** `updatedAt`, read/done/latest-wins rules, file-format migration.
6. **Later:** Sign in with Microsoft, web push, PostgreSQL if it grows.

---

## 6. Known risks while building

- **Phone can't reach `localhost`.** Before deploying, testing on a phone needs the PC's Wi-Fi address or a tunnel; only do
  that once login works, with test data.
- **Secure cookies need HTTPS.** Over plain `http://` from a phone, logins won't stick until stage 2.
- **Cross-user leaks.** Test with two accounts and try to open the other account's notice and reminder IDs.
- **DNS/firewall/HTTPS setup** usually takes an afternoon (ports 80/443, cloud network rules).
- **iOS Safari** quirks for installed web apps.
- **Free server sleeping:** collectors must queue and retry.
- **Duplicates** when a PC and a Mac watch the same group (different source IDs): rely on the similarity merge, and test it.

---

## 7. Coordination with the macOS work

A teammate is building `MacNotificationSource` on branch `feature/mac-notifications` (see
`docs/HANDOFF_MAC_NOTIFICATIONS.md`); it isn't pushed yet. It doesn't block this work: sync doesn't care which source
produced a `Notice`. Overlap: `UniHubService` (he adds his source to the `sources` array), `web/app.js` and
`web/index.html` (Sources card), `config.example.txt`, `README.md`, `SelfTest.java`.

- Work on **`feature/accounts-sync`**, branched from current `main`. Don't commit to `main`.
- Let the Mac PR merge first, then `git fetch origin && git merge origin/main`, and merge `main` in daily after that.
- This project folder is shared with other Claude sessions. Use a separate worktree:
  `git worktree add ../UniHub-sync -b feature/accounts-sync`.

---

## 8. Done means

- Two students can each sign up (with consent), sign in on a PC and a phone, and see only their own inbox.
- A notice marked read on the phone shows as read on the PC within one refresh; a completed reminder stays completed.
- A watched-group WhatsApp message captured on the PC appears on the phone.
- Spectrum notices arrive with every computer off.
- Requesting another user's notice ID returns an error, not data.
- `run.bat` with the setting off behaves exactly as before; all self-tests pass, plus new ones (hashing, sessions,
  per-user isolation, sync rules, old-file loading).
- No secrets or real messages in the repo; deploy steps documented with placeholders.

## 9. Report and video impact (if it makes the submission)

New classes in the class diagram (`UserAccount`, `AccountManager`, `SessionManager`, `PasswordHasher`, `SyncService`,
`CryptoUtil`, `ConsentRecord`, maybe `RemoteCollectorSource extends NoticeSource`), new data files, new custom exceptions,
new screenshots (sign-up with consent, wrong password, phone inbox, before/after sync), new challenges and references
(hosting docs, Caddy/Let's Encrypt, OWASP Password Storage Cheat Sheet, PDPA 2010 and its 2024 amendment). In the video,
a side-by-side PC + phone demo replaces some code walkthrough time; the 7-minute limit doesn't change. Update
`docs/TEAM_GUIDE.md` sections 5–7 accordingly.

---

## 10. Prompt for the new session

Open a new Claude Code session in the worktree (or project folder), then paste:

```text
/plan Build user accounts and phone sync for UniHub.

Read docs/HANDOFF_ACCOUNTS_SYNC.md first and treat it as the brief: goal, course constraints, recommended
solution, the code that must change, stages, risks and "done means". Also read README.md (section 6),
docs/API.md, docs/FILE_FORMATS.md, src/unihub/service/UniHubService.java, src/unihub/web/ApiServer.java,
src/unihub/Main.java and src/unihub/storage/FileManager.java.

Before planning, ask me:
1. Is this for the 10 Dec submission (then plan stages 1-3 only) or after it (all stages)?
2. Own passwords (PBKDF2) or Sign in with Microsoft?
3. Azure for Students or Oracle Always Free?

Then plan stage by stage, with the files to change, new classes, new tests and how to verify each stage.
Keep to plain Java 17 (JDK only), arrays with counters (no collections), custom exceptions, and local
single-user mode working by default. Work on branch feature/accounts-sync, never main.
```
