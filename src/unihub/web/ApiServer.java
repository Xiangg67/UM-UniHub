package unihub.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.concurrent.Executor;
import unihub.ai.ExtractedNotice;
import unihub.exception.InvalidInputException;
import unihub.exception.RecordNotFoundException;
import unihub.exception.SourceUnavailableException;
import unihub.model.ManualNotice;
import unihub.model.Notice;
import unihub.model.Reminder;
import unihub.model.StudentProfile;
import unihub.service.ActionResult;
import unihub.service.UniHubService;
import unihub.source.NoticeSource;
import unihub.util.DateUtil;
import unihub.util.JsonBuilder;
import unihub.util.JsonUtil;
import unihub.util.TextUtil;

/**
 * Connects the HTML/CSS/JavaScript frontend (the web folder) to the Java backend.
 *
 * It uses the small HTTP server built into the JDK (com.sun.net.httpserver),
 * so no extra library is needed. The browser page calls addresses such as
 * GET /api/notices or POST /api/digest with fetch(), and this class answers
 * with JSON built by hand. All the real work is done by UniHubService;
 * the JavaScript only shows the results.
 *
 * The server only listens on 127.0.0.1, so other people on the same Wi-Fi
 * cannot open the inbox.
 */
public class ApiServer implements HttpHandler {

    private final UniHubService service;
    private final File webDir;
    private final int port;
    private HttpServer server;

    /**
     * @param webDir folder with index.html, styles.css and app.js
     * @param port   port to listen on, e.g. 8080
     */
    public ApiServer(UniHubService service, File webDir, int port) {
        this.service = service;
        this.webDir = webDir;
        this.port = port;
    }

    /** Starts listening. Throws IOException when the port is already in use. */
    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        server.createContext("/", this);
        // One short-lived thread per request, so a slow AI request does not
        // freeze the rest of the page. (Executor is an interface, not a collection.)
        server.setExecutor(new Executor() {
            @Override
            public void execute(Runnable task) {
                Thread worker = new Thread(task, "UniHub-web");
                worker.setDaemon(true);
                worker.start();
            }
        });
        server.start();
    }

    /** Stops the server. */
    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    /** Address to open in the browser. */
    public String getUrl() {
        return "http://localhost:" + port + "/";
    }

    /** Handles every request: /api/... goes to the backend, anything else is a file from web/. */
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        try {
            if (path.startsWith("/api/")) {
                handleApi(exchange, path);
            } else {
                serveFile(exchange, path);
            }
        } catch (InvalidInputException e) {
            sendJson(exchange, 400, error(e.getMessage()));
        } catch (RecordNotFoundException e) {
            sendJson(exchange, 404, error(e.getMessage()));
        } catch (SourceUnavailableException e) {
            sendJson(exchange, 502, error(e.getMessage()));
        } catch (RuntimeException e) {
            e.printStackTrace();
            sendJson(exchange, 500, error("Something went wrong in the Java backend: " + e));
        } finally {
            exchange.close();
        }
    }

    // ===================== API routing =====================

    private void handleApi(HttpExchange ex, String path)
            throws IOException, InvalidInputException, RecordNotFoundException, SourceUnavailableException {
        if (!isTrusted(ex)) {
            sendJson(ex, 403, error("Blocked: UniHub only answers its own page on this computer."));
            return;
        }
        String method = ex.getRequestMethod();
        String[] parts = path.substring("/api/".length()).split("/");
        String resource = parts[0];
        String id = parts.length > 1 ? decode(parts[1]) : "";
        String action = parts.length > 2 ? parts[2] : "";
        String query = ex.getRequestURI().getRawQuery();
        String body = method.equals("GET") ? "" : readBody(ex);
        LocalDateTime now = LocalDateTime.now();

        String json;
        switch (resource) {
            case "status":
                json = statusJson(now);
                break;
            case "notices":
                json = handleNotices(method, id, action, query, body, now);
                break;
            case "reminders":
                json = handleReminders(method, id, action, body, now);
                break;
            case "sync":
                requirePost(method);
                json = new JsonBuilder().add("message", service.syncAll()).build();
                break;
            case "demo":
                requirePost(method);
                json = new JsonBuilder().add("message", service.importDemo()).build();
                break;
            case "digest":
                requirePost(method);
                json = resultJson(service.generateDigest(), now);
                break;
            case "report":
                requirePost(method);
                json = resultJson(service.generateWeeklyReport(), now);
                break;
            case "watchlist":
                json = handleWatchlist(method, id, body);
                break;
            case "spectrum":
                json = handleSpectrum(method, id, body);
                break;
            case "profile":
                json = handleProfile(method, body);
                break;
            default:
                throw new RecordNotFoundException("Unknown API address: " + path);
        }
        sendJson(ex, 200, json);
    }

    /** /api/notices, /api/notices/{id}, /api/notices/{id}/unread */
    private String handleNotices(String method, String id, String action, String query, String body, LocalDateTime now)
            throws InvalidInputException, RecordNotFoundException {
        if (id.isEmpty() && method.equals("GET")) {
            Notice[] list = service.listNotices(param(query, "channel"), param(query, "category"),
                    "true".equals(param(query, "unread")), param(query, "q"));
            String[] items = new String[list.length];
            for (int i = 0; i < list.length; i++) {
                items[i] = noticeJson(list[i], now, false);
            }
            return new JsonBuilder().addRaw("notices", JsonBuilder.array(items, items.length))
                    .add("count", list.length).build();
        }
        if (id.isEmpty() && method.equals("POST")) {
            ActionResult result = service.addManualNotice(JsonUtil.getString(body, "text"),
                    JsonUtil.getString(body, "channel"), JsonUtil.getString(body, "from"),
                    DateUtil.parseAiDate(JsonUtil.getString(body, "posted")),
                    JsonUtil.getString(body, "eventDate"), JsonUtil.getString(body, "eventTime"));
            return resultJson(result, now);
        }
        if (id.equals("read-image") && action.isEmpty() && method.equals("POST")) {
            return extractedJson(service.readNoticeImage(JsonUtil.getString(body, "image")));
        }
        if (!id.isEmpty() && action.isEmpty() && method.equals("GET")) {
            Notice notice = service.openNotice(id);
            return new JsonBuilder().addRaw("notice", noticeJson(notice, now, true))
                    .addRaw("reminders", remindersArray(service.getRemindersForNotice(notice.getId()), now)).build();
        }
        if (!id.isEmpty() && action.isEmpty() && method.equals("DELETE")) {
            int removed = service.deleteNotice(id);
            return new JsonBuilder().add("ok", true).add("removedReminders", removed).build();
        }
        if (!id.isEmpty() && action.equals("edit") && method.equals("POST")) {
            ActionResult result = service.editNotice(id, JsonUtil.getString(body, "title"), JsonUtil.getString(body, "text"),
                    JsonUtil.getString(body, "channel"), JsonUtil.getString(body, "from"),
                    JsonUtil.getString(body, "category"), JsonUtil.getString(body, "priority"),
                    TextUtil.safe(JsonUtil.getString(body, "eventDate")), JsonUtil.getString(body, "eventTime"),
                    JsonUtil.getString(body, "venue"), JsonUtil.getString(body, "summary"));
            return resultJson(result, now);
        }
        if (!id.isEmpty() && action.equals("unread") && method.equals("POST")) {
            service.markUnread(id);
            return new JsonBuilder().add("ok", true).build();
        }
        throw new InvalidInputException("Unsupported request: " + method + " /api/notices/" + id);
    }

    /** /api/reminders, /api/reminders/{id}/done */
    private String handleReminders(String method, String id, String action, String body, LocalDateTime now)
            throws InvalidInputException, RecordNotFoundException {
        if (id.isEmpty() && method.equals("GET")) {
            return new JsonBuilder().addRaw("reminders", remindersArray(service.getPendingReminders(), now)).build();
        }
        if (id.isEmpty() && method.equals("POST")) {
            Reminder reminder = service.addReminder(JsonUtil.getString(body, "noticeId"), JsonUtil.getString(body, "title"),
                    JsonUtil.getString(body, "due"), JsonUtil.getString(body, "venue"));
            return new JsonBuilder().addRaw("reminder", reminderJson(reminder, now)).build();
        }
        if (!id.isEmpty() && action.equals("done") && method.equals("POST")) {
            return new JsonBuilder().addRaw("reminder", reminderJson(service.completeReminder(id), now)).build();
        }
        throw new InvalidInputException("Unsupported request: " + method + " /api/reminders/" + id);
    }

    /** /api/watchlist, /api/watchlist/{index} */
    private String handleWatchlist(String method, String id, String body) throws InvalidInputException {
        if (method.equals("POST")) {
            service.addWatch(JsonUtil.getString(body, "app"), JsonUtil.getString(body, "name"));
        } else if (method.equals("DELETE")) {
            int index;
            try {
                index = Integer.parseInt(id);
            } catch (NumberFormatException e) {
                throw new InvalidInputException("Watchlist number must be a number, not \"" + id + "\".");
            }
            service.removeWatch(index);
        }
        StudentProfile profile = service.getProfile();
        String[] items = new String[profile.getWatchCount()];
        for (int i = 0; i < items.length; i++) {
            items[i] = new JsonBuilder().add("index", i).add("app", profile.getWatchApp(i))
                    .add("name", profile.getWatchName(i)).build();
        }
        return new JsonBuilder().addRaw("items", JsonBuilder.array(items, items.length)).build();
    }

    /** /api/spectrum, /api/spectrum/connect, /api/spectrum/disconnect */
    private String handleSpectrum(String method, String id, String body)
            throws InvalidInputException, SourceUnavailableException, IOException {
        if (method.equals("POST") && id.equals("connect")) {
            String user = service.connectSpectrum(JsonUtil.getString(body, "link"));
            return new JsonBuilder().add("user", user).build();
        }
        if (method.equals("POST") && id.equals("disconnect")) {
            service.disconnectSpectrum();
            return new JsonBuilder().add("ok", true).build();
        }
        NoticeSource spectrum = service.getSpectrumSource();
        return new JsonBuilder().add("connected", service.isSpectrumConnected())
                .add("launchUrl", service.getSpectrumLaunchUrl())
                .add("status", spectrum.getLastStatus()).build();
    }

    /** /api/profile */
    private String handleProfile(String method, String body) throws InvalidInputException {
        if (method.equals("POST")) {
            service.updateProfile(JsonUtil.getString(body, "name"), JsonUtil.getString(body, "matric"));
        }
        StudentProfile profile = service.getProfile();
        return new JsonBuilder().add("name", profile.getName()).add("matric", profile.getMatricNo()).build();
    }

    // ===================== JSON builders =====================

    private String statusJson(LocalDateTime now) {
        NoticeSource[] sources = service.getSources();
        String[] items = new String[sources.length];
        for (int i = 0; i < sources.length; i++) {
            NoticeSource s = sources[i];
            items[i] = new JsonBuilder().add("name", s.getName()).add("ready", s.isReady())
                    .add("lastRun", s.getLastRun() == null ? "never" : DateUtil.friendly(s.getLastRun(), now))
                    .add("status", s.getLastStatus()).add("auto", s.getIntervalSeconds() > 0)
                    .add("forThisComputer", s.isForThisComputer()).build();
        }
        return new JsonBuilder()
                .add("student", service.getProfile().getName())
                .add("total", service.getTotalCount())
                .add("unread", service.getUnreadCount())
                .add("overdue", service.getOverdueCount())
                .add("aiState", service.getAiState())
                .add("aiMessage", service.getAiMessage())
                .add("spectrumConnected", service.isSpectrumConnected())
                .add("watchCount", service.getProfile().getWatchCount())
                .addRaw("sources", JsonBuilder.array(items, items.length))
                .build();
    }

    /** JSON for one notice; full = true adds the whole text, sender and link. */
    private static String noticeJson(Notice n, LocalDateTime now, boolean full) {
        JsonBuilder b = new JsonBuilder()
                .add("id", n.getId())
                .add("title", n.getTitle())
                .add("channel", n.getChannel())
                .add("sourceLabel", n.getSourceLabel())
                .add("trust", n.getTrustLevel())
                .add("category", n.getCategory())
                .add("priority", n.getPriority(now))
                .add("read", n.isRead())
                .add("confirmations", n.getConfirmations())
                .add("alsoSeenOn", n.getAlsoSeenOn())
                .add("received", DateUtil.friendly(n.getReceivedAt(), now))
                .add("eventTime", DateUtil.format(n.getEventTime()))
                .add("eventFriendly", DateUtil.friendly(n.getEventTime(), now))
                .add("eventPassed", n.getEventTime() != null && n.getEventTime().isBefore(now))
                .add("venue", n.getVenue())
                .add("summary", n.getSummary())
                .add("analysedBy", n.getAnalysedBy())
                .add("editable", n.isEditable())
                .add("preview", TextUtil.shorten(n.getBody(), 140));
        if (full) {
            b.add("body", n.getBody()).add("sender", n.getSender()).add("link", n.getLink())
                    .add("aiPriority", n.getAiPriority())
                    .add("pastedFrom", n instanceof ManualNotice ? ((ManualNotice) n).getPastedFrom() : "");
        }
        return b.build();
    }

    private static String reminderJson(Reminder r, LocalDateTime now) {
        return new JsonBuilder()
                .add("id", r.getId())
                .add("noticeId", r.getNoticeId())
                .add("title", r.getTitle())
                .add("due", DateUtil.format(r.getDue()))
                .add("dueFriendly", DateUtil.friendly(r.getDue(), now))
                .add("venue", r.getVenue())
                .add("status", r.getStatus())
                .add("bucket", r.getBucket(now))
                .build();
    }

    private static String remindersArray(Reminder[] list, LocalDateTime now) {
        String[] items = new String[list.length];
        for (int i = 0; i < list.length; i++) {
            items[i] = reminderJson(list[i], now);
        }
        return JsonBuilder.array(items, items.length);
    }

    private static String resultJson(ActionResult r, LocalDateTime now) {
        return new JsonBuilder()
                .add("message", r.getMessage())
                .add("usedAI", r.isUsedAI())
                .add("merged", r.isMerged())
                .add("text", r.getText())
                .add("file", r.getFilePath())
                .addRaw("notice", r.getNotice() == null ? "null" : noticeJson(r.getNotice(), now, false))
                .addRaw("reminder", r.getReminder() == null ? "null" : reminderJson(r.getReminder(), now))
                .build();
    }

    /**
     * {notices:[{sender, channel, posted, text, eventDate, eventTime, timeStated}], count}: what the AI read in
     * a picture, for the student to check. eventTime is "" when the notice does not write a time.
     */
    private static String extractedJson(ExtractedNotice[] found) {
        String[] items = new String[found.length];
        for (int i = 0; i < found.length; i++) {
            LocalDateTime when = found[i].getEventTime();
            items[i] = new JsonBuilder()
                    .add("sender", found[i].getSender())
                    .add("channel", found[i].getChannel())
                    .add("posted", found[i].getPosted() == null ? "" : DateUtil.format(found[i].getPosted()))
                    .add("text", found[i].getText())
                    .add("eventDate", when == null ? "" : when.toLocalDate().toString())
                    .add("eventTime", when == null || !found[i].isTimeStated() ? "" : when.toLocalTime().toString())
                    .add("timeStated", found[i].isTimeStated())
                    .build();
        }
        return new JsonBuilder().addRaw("notices", JsonBuilder.array(items, items.length))
                .add("count", found.length).build();
    }

    private static String error(String message) {
        return new JsonBuilder().add("error", message).build();
    }

    // ===================== static files =====================

    /** Sends index.html, styles.css, app.js or a font from the web folder. */
    private void serveFile(HttpExchange ex, String path) throws IOException {
        String method = ex.getRequestMethod();
        if (!method.equals("GET") && !method.equals("HEAD")) {
            sendBytes(ex, 405, "text/plain; charset=utf-8", "Method not allowed".getBytes(StandardCharsets.UTF_8));
            return;
        }
        String relative = path.equals("/") ? "index.html" : path.substring(1);
        File file = new File(webDir, relative);
        if (relative.contains("..") || relative.contains("\\") || !file.isFile()) {
            sendBytes(ex, 404, "text/plain; charset=utf-8", ("Not found: " + path).getBytes(StandardCharsets.UTF_8));
            return;
        }
        if (method.equals("HEAD")) {
            ex.getResponseHeaders().set("Content-Type", contentType(relative));
            ex.sendResponseHeaders(200, -1);   // headers only, no body
            return;
        }
        sendBytes(ex, 200, contentType(relative), Files.readAllBytes(file.toPath()));
    }

    private static String contentType(String name) {
        if (name.endsWith(".html")) {
            return "text/html; charset=utf-8";
        }
        if (name.endsWith(".css")) {
            return "text/css; charset=utf-8";
        }
        if (name.endsWith(".js")) {
            return "application/javascript; charset=utf-8";
        }
        if (name.endsWith(".svg")) {
            return "image/svg+xml";
        }
        if (name.endsWith(".png")) {
            return "image/png";
        }
        if (name.endsWith(".woff2")) {
            return "font/woff2";
        }
        return "application/octet-stream";
    }

    // ===================== helpers =====================

    /**
     * Only answers requests made to localhost by UniHub's own page. Changes
     * (POST/DELETE) must also carry the X-UniHub header, which other websites
     * cannot add, so a web page you visit cannot change your inbox.
     */
    private boolean isTrusted(HttpExchange ex) {
        String host = ex.getRequestHeaders().getFirst("Host");
        boolean hostOk = ("localhost:" + port).equals(host) || ("127.0.0.1:" + port).equals(host);
        if (!hostOk) {
            return false;
        }
        return ex.getRequestMethod().equals("GET") || "1".equals(ex.getRequestHeaders().getFirst("X-UniHub"));
    }

    /** Largest request body accepted: a picture plus a little JSON around it. */
    private static final int MAX_BODY_BYTES = UniHubService.MAX_IMAGE_CHARS + 65536;

    /**
     * Reads the request body as UTF-8 text, stopping with an error once it
     * passes MAX_BODY_BYTES, so a huge upload cannot fill the memory.
     */
    private static String readBody(HttpExchange ex) throws IOException, InvalidInputException {
        try (InputStream in = ex.getRequestBody()) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read = in.read(chunk);
            while (read != -1) {
                if (buffer.size() + read > MAX_BODY_BYTES) {
                    throw new InvalidInputException("That upload is too big. Use a screenshot or a smaller photo (up to about 6 MB).");
                }
                buffer.write(chunk, 0, read);
                read = in.read(chunk);
            }
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static void requirePost(String method) throws InvalidInputException {
        if (!method.equals("POST")) {
            throw new InvalidInputException("Use POST for this action.");
        }
    }

    /** Reads one value from a query string such as channel=WHATSAPP&q=test. */
    private static String param(String rawQuery, String name) {
        if (rawQuery == null || rawQuery.isEmpty()) {
            return "";
        }
        String[] pairs = rawQuery.split("&");
        for (int i = 0; i < pairs.length; i++) {
            int equals = pairs[i].indexOf('=');
            String key = equals < 0 ? pairs[i] : pairs[i].substring(0, equals);
            if (decode(key).equals(name)) {
                return equals < 0 ? "" : decode(pairs[i].substring(equals + 1));
            }
        }
        return "";
    }

    private static String decode(String text) {
        try {
            return URLDecoder.decode(text, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return text;
        }
    }

    private static void sendJson(HttpExchange ex, int status, String json) throws IOException {
        sendBytes(ex, status, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    private static void sendBytes(HttpExchange ex, int status, String type, byte[] bytes) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
}
