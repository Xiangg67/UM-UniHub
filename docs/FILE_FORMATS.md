# UniHub data file formats

All files are plain UTF-8 text in the `data/` folder, with one record per line.
Lines starting with `#` are comments (UniHub writes a header describing the format) and empty lines are ignored.

**Field separator:** `|`. Inside a field, three characters are escaped so a record always stays on one line:

| Character | Written as |
|---|---|
| `\` | `\\` |
| `\|` | `\p` |
| line break | `\n` |

**Dates** are written as `yyyy-MM-dd HH:mm` (for example `2026-12-03 14:00`). An empty field means "no date".

Files are saved to a `.tmp` file first and then moved into place, so a crash while saving cannot leave half a file.
When loading, a damaged line is skipped and reported as a warning (`DataFileException`); the rest of the file still loads.

---

## notices.txt

```
TYPE|id|receivedAt|sourceRef|title|sender|category|aiPriority|read|confirmations|alsoSeenOn|eventTime|venue|analysedBy|summary|body|extra fields...
```

| # | Field | Meaning |
|---|---|---|
| 0 | TYPE | `SPECTRUM`, `CHAT` or `MANUAL` — which `Notice` subclass to create |
| 1 | id | `N0001`, `N0002`, … |
| 2 | receivedAt | when the notice arrived |
| 3 | sourceRef | ID in its source, e.g. `SPECTRUM-D123`, `WIN-45-1338...`, `DEMO-D01`, `MANUAL-1764583...` |
| 4 | title | short title |
| 5 | sender | who posted it |
| 6 | category | `EXAM`, `ASSIGNMENT`, `CLASS`, `EVENT`, `ADMIN`, `FINANCE` or `OTHER` |
| 7 | aiPriority | the AI's (or keyword rules') opinion: `HIGH`, `MEDIUM`, `LOW` |
| 8 | read | `true` / `false` |
| 9 | confirmations | how many channels carried it (1 = only one) |
| 10 | alsoSeenOn | the other channels, comma-separated |
| 11 | eventTime | the date the notice is about (empty if none) |
| 12 | venue | place, or empty |
| 13 | analysedBy | `AI`, `RULES` (AI unavailable), `SPECTRUM` (calendar data) or `EDITED` (the student corrected a notice they added) |
| 14 | summary | one-sentence summary |
| 15 | body | the full text |
| 16+ | extra | `SPECTRUM`: courseName, url · `CHAT`: app (`WHATSAPP`/`TELEGRAM`), groupName · `MANUAL`: where the student saw it |

Example lines:

```
SPECTRUM|N0002|2026-12-01 13:52|SPECTRUM-D8812|Test 2 arrangement|Dr. Aminah Rahman|EXAM|HIGH|false|1||2026-12-03 14:00|DK1, FSKTM|AI|Sit Test 2 in DK1 on Thursday at 2 pm.|Dear students,\n\nTest 2 for WIX1002 will be held...|WIX1002|https://spectrum.um.edu.my/mod/forum/discuss.php?d=8812
CHAT|N0001|2026-12-01 12:52|DEMO-D01|Test 2 on Thursday in DK1|Hafiz (Class Rep)|EXAM|HIGH|true|2|Spectrum / WIX1002 Fundamentals of Programming|2026-12-03 14:00|DK1|AI|Sit Test 2 in DK1 on Thursday at 2 pm.|Fwd from lecturer: Test 2 for WIX1002...|WHATSAPP|FSKTM Y1 2026 Official
MANUAL|N0010|2026-12-01 18:53|MANUAL-1764586380000|Quiz 3 moved to 9 Dec|Me|EXAM|MEDIUM|false|1||2026-12-09 15:00|Makmal 2|RULES|Salam semua, kuiz 3 WIX1002 diganti ke 9/12/2026 jam 3pm di Makmal 2.|Salam semua, kuiz 3 WIX1002 diganti ke 9/12/2026 jam 3pm di Makmal 2. Please inform your friends.|WhatsApp
```

## reminders.txt

```
id|noticeId|title|due|venue|status
```

`noticeId` is empty for a reminder the student added by hand. `status` is `PENDING` or `DONE`.

```
R0001|N0001|Test 2 on Thursday in DK1|2026-12-03 14:00|DK1|PENDING
R0011||Return library book|2026-12-04 17:00||DONE
```

## profile.txt

`KEY=value` lines.

```
NAME=Nur Aisyah
MATRIC=U2100123
```

## watchlist.txt

The WhatsApp/Telegram groups UniHub may capture. `APP` is `WHATSAPP`, `TELEGRAM` or `ANY`. The name matches any chat title that contains it (not case-sensitive).

```
APP|group name
WHATSAPP|FSKTM Y1 2026
ANY|WIX1002 Group 5
```

## seen_ids.txt

One source ID per line. These messages were already imported, so they are never imported again, even after the notice is deleted.

```
DEMO-D01
SPECTRUM-D8812
WIN-45-133777777777777777
```

## ai_log.txt

Every AI reply shown to the student, appended as it happens: time, the first line of the prompt (the task), and the reply with line breaks written as `\n`.

```
2026-12-01 18:53 | TASK: SORT NOTICE MANUAL-1764586380000 | TITLE: Quiz 3 moved to 9 Dec\nCATEGORY: EXAM\nPRIORITY: HIGH\nDATE: 2026-12-09 15:00\nVENUE: Makmal 2\nSUMMARY: ...
2026-12-01 19:02 | TASK: DAILY DIGEST | 1. Do today - ...
```

## config.txt

`KEY=value` lines (see `config.example.txt`). It holds the AI key and the Spectrum token, so it is listed in `.gitignore`.

## demo/demo_feed.txt (input only)

```
TYPE|minutesAgo|ref|place|sender|title|body
WHATSAPP|360|D01|FSKTM Y1 2026 Official|Hafiz (Class Rep)|-|Fwd from lecturer: Test 2 for WIX1002 will be held on {D+2} at 2:00 pm...
```

`TYPE` is `SPECTRUM`, `WHATSAPP`, `TELEGRAM` or `MANUAL`. `title` is `-` when there is none. `{D+n}` becomes the date n days from today.

## Reports (reports/ folder)

| File | Created by |
|---|---|
| `weekly_YYYY-MM-DD.txt` | Reports → Generate weekly report (menu option 11) |
| `digest_YYYY-MM-DD.txt` | Daily digest → Write today's digest (menu option 10) |
