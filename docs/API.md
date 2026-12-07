# UniHub web API (frontend ↔ Java backend)

`unihub.web.ApiServer` uses the JDK's built-in `com.sun.net.httpserver.HttpServer` and listens on `http://127.0.0.1:8080` (change `port=` in `config.txt`).
It serves the files in `web/`, and answers `/api/...` with JSON built by hand (`JsonBuilder` / `JsonUtil`). All logic runs in `UniHubService`.

**Safety:** requests must use the host `localhost` or `127.0.0.1`. Requests that change data (POST/DELETE) must also send the header `X-UniHub: 1`, which other websites cannot add, so a page you visit cannot change your inbox.

**Errors** come back as `{"error": "message"}`, with status 400 (`InvalidInputException`), 404 (`RecordNotFoundException`), 502 (`SourceUnavailableException`) or 500 (unexpected).

| Method | Path | Body (JSON) | Returns |
|---|---|---|---|
| GET | `/api/status` | – | counts, AI state, the status of each source |
| GET | `/api/notices?channel=&category=&unread=true&q=` | – | `{notices:[...], count}`, sorted by priority |
| POST | `/api/notices` | `{text, channel, from, posted?, eventDate?, eventTime?}` | `{notice, merged, reminder, usedAI, message}` (paste a notice; `posted` = `yyyy-MM-dd HH:mm` when it was posted, used for words like "tomorrow"; `eventDate` = `yyyy-MM-dd` checked by the student, `""` for no date, or left out to let the AI find it; `eventTime` = `HH:mm`, empty for 09:00, or 23:59 for a deadline) |
| POST | `/api/notices/read-image` | `{image}` (`data:image/png\|jpeg\|webp;base64,...`, at most ~6 MB) | `{notices:[{sender, channel, posted, text, eventDate, eventTime, timeStated}], count}`: what the AI read in the picture (`channel` is its guess of WhatsApp/Telegram/Email/Spectrum/Other, or empty; `eventDate`/`eventTime` are checked by `DateUtil.checkAiDate`; `eventTime` is empty and `timeStated` false when the notice writes no time). Nothing is saved; the page adds the ones the student keeps with `POST /api/notices`. 400 when the picture is not accepted or the AI is unavailable. |
| GET | `/api/notices/{id}` | – | `{notice, reminders}` and marks the notice read |
| POST | `/api/notices/{id}/edit` | `{title, text, channel, from, category, priority, eventDate, eventTime, venue, summary}` | `{notice, reminder, message}`. Only for notices the student added (`editable: true`); others get 400. The notice's pending reminder at the old date is replaced by one at the new date. |
| POST | `/api/notices/{id}/unread` | – | `{ok}` |
| DELETE | `/api/notices/{id}` | – | `{ok, removedReminders}` |
| GET | `/api/reminders` | – | `{reminders:[...]}` (pending, earliest first, each with a `bucket`) |
| POST | `/api/reminders` | `{noticeId?, title?, due, venue?}` | `{reminder}` |
| POST | `/api/reminders/{id}/done` | – | `{reminder}` |
| POST | `/api/sync` | – | `{message}` (checks Spectrum and WhatsApp/Telegram now) |
| POST | `/api/demo` | – | `{message}` (imports `data/demo/demo_feed.txt`) |
| POST | `/api/digest` | – | `{text, usedAI, message, file}` |
| POST | `/api/report` | – | `{text, message, file}` |
| GET | `/api/watchlist` | – | `{items:[{index, app, name}]}` |
| POST | `/api/watchlist` | `{app, name}` | `{items}` |
| DELETE | `/api/watchlist/{index}` | – | `{items}` |
| GET | `/api/spectrum` | – | `{connected, launchUrl, status}` |
| POST | `/api/spectrum/connect` | `{link}` | `{user}` |
| POST | `/api/spectrum/disconnect` | – | `{ok}` |
| GET / POST | `/api/profile` | `{name, matric}` | `{name, matric}` |

Notice JSON fields: `id, title, channel, sourceLabel, trust, category, priority, read, confirmations, alsoSeenOn, received, eventTime, eventFriendly, eventPassed, venue, summary, analysedBy, editable, preview`, plus `body, sender, link, aiPriority, pastedFrom` in the detail view.
