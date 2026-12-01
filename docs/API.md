# UniHub web API (frontend ↔ Java backend)

`unihub.web.ApiServer` uses the JDK's built-in `com.sun.net.httpserver.HttpServer` and listens on `http://127.0.0.1:8080` (change `port=` in `config.txt`).
It serves the files in `web/`, and answers `/api/...` with JSON built by hand (`JsonBuilder` / `JsonUtil`). All logic runs in `UniHubService`.

**Safety:** requests must use the host `localhost` or `127.0.0.1`. Requests that change data (POST/DELETE) must also send the header `X-UniHub: 1`, which other websites cannot add, so a page you visit cannot change your inbox.

**Errors** come back as `{"error": "message"}`, with status 400 (`InvalidInputException`), 404 (`RecordNotFoundException`), 502 (`SourceUnavailableException`) or 500 (unexpected).

| Method | Path | Body (JSON) | Returns |
|---|---|---|---|
| GET | `/api/status` | – | counts, AI state, the status of each source |
| GET | `/api/notices?channel=&category=&unread=true&q=` | – | `{notices:[...], count}`, sorted by priority |
| POST | `/api/notices` | `{text, channel, from}` | `{notice, merged, reminder, usedAI, message}` (paste a notice) |
| GET | `/api/notices/{id}` | – | `{notice, reminders}` and marks the notice read |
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

Notice JSON fields: `id, title, channel, sourceLabel, trust, category, priority, read, confirmations, alsoSeenOn, received, eventTime, eventFriendly, eventPassed, venue, summary, analysedBy, preview`, plus `body, sender, link` in the detail view.
