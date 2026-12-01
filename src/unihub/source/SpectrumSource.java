package unihub.source;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import unihub.exception.InvalidInputException;
import unihub.exception.SourceUnavailableException;
import unihub.model.Notice;
import unihub.model.SpectrumNotice;
import unihub.storage.AppConfig;
import unihub.util.DateUtil;
import unihub.util.JsonUtil;
import unihub.util.TextUtil;

/**
 * Collects official notices from Spectrum (UM's Moodle site) through the
 * Moodle mobile web service, the same read-only service the official Moodle
 * app uses:
 *   - announcements posted in each enrolled course, and
 *   - upcoming deadlines from the Spectrum calendar.
 *
 * Spectrum logs students in through Microsoft 365, so there is no password to
 * send. Instead the student signs in once in the browser and pastes the
 * "moodlemobile://token=..." link back into UniHub (see README). The token is
 * kept in config.txt only.
 */
public class SpectrumSource extends NoticeSource {

    /** Announcements older than this are not imported. */
    private static final int RECENT_DAYS = 30;
    private static final int TIMEOUT_MS = 20000;

    private final AppConfig config;
    private long userId = -1;

    public SpectrumSource(AppConfig config) {
        this.config = config;
    }

    @Override
    public String getName() {
        return "Spectrum";
    }

    @Override
    public int getIntervalSeconds() {
        return Math.max(5, config.getInt("spectrum_poll_minutes", 15)) * 60;
    }

    /** Ready once a token has been saved in config.txt. */
    @Override
    public boolean isReady() {
        return !AppConfig.isMissing(config.get("spectrum_token"));
    }

    /** Forgets the cached user, e.g. after the token changes. */
    public synchronized void resetUser() {
        userId = -1;
    }

    /** The web address of the Spectrum site, without a trailing slash. */
    public String getBaseUrl() {
        String url = config.get("spectrum_url", "https://spectrum.um.edu.my").trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

    /** The address the student opens in the browser to get a token. */
    public String getLaunchUrl() {
        int passport = (int) (Math.random() * 900000) + 100000;
        return getBaseUrl() + "/admin/tool/mobile/launch.php?service=moodle_mobile_app&passport="
                + passport + "&urlscheme=moodlemobile";
    }

    /** Checks the saved token and returns the student's full name from Spectrum. */
    public synchronized String testConnection() throws SourceUnavailableException {
        String info = call("core_webservice_get_site_info", "");
        userId = JsonUtil.getLong(info, "userid", -1);
        if (userId < 0) {
            throw new SourceUnavailableException("Spectrum did not return your user ID. Try connecting again.");
        }
        String name = JsonUtil.getString(info, "fullname");
        return name == null ? "Spectrum user" : name;
    }

    @Override
    public synchronized Notice[] fetchNotices() throws SourceUnavailableException {
        if (!isReady()) {
            throw new SourceUnavailableException("Spectrum is not connected yet. Use Sources > Connect Spectrum.");
        }
        if (userId < 0) {
            testConnection();
        }
        LocalDateTime now = LocalDateTime.now();
        Notice[] found = new Notice[20];
        int count = 0;

        // 1. the student's courses
        String[] courses = JsonUtil.splitArray(call("core_enrol_get_users_courses", "userid=" + userId));
        long[] courseIds = new long[courses.length];
        String[] courseNames = new String[courses.length];
        StringBuilder courseParams = new StringBuilder();
        for (int i = 0; i < courses.length; i++) {
            courseIds[i] = JsonUtil.getLong(courses[i], "id", -1);
            String shortName = JsonUtil.getString(courses[i], "shortname");
            courseNames[i] = shortName != null ? shortName : TextUtil.safe(JsonUtil.getString(courses[i], "fullname"));
            if (i > 0) {
                courseParams.append('&');
            }
            courseParams.append("courseids[").append(i).append("]=").append(courseIds[i]);
        }

        // 2. announcements: the "news" forum of each course
        if (courses.length > 0) {
            String[] forums = JsonUtil.splitArray(call("mod_forum_get_forums_by_courses", courseParams.toString()));
            for (int f = 0; f < forums.length; f++) {
                if (!"news".equals(JsonUtil.getString(forums[f], "type"))) {
                    continue;
                }
                long forumId = JsonUtil.getLong(forums[f], "id", -1);
                String courseName = courseNameFor(JsonUtil.getLong(forums[f], "course", -1), courseIds, courseNames);
                String reply = call("mod_forum_get_forum_discussions", "forumid=" + forumId + "&page=0&perpage=10");
                String[] discussions = JsonUtil.splitArray(JsonUtil.getRaw(reply, "discussions"));
                for (int d = 0; d < discussions.length; d++) {
                    Notice notice = toAnnouncement(discussions[d], courseName, now);
                    if (notice != null) {
                        found = append(found, count, notice);
                        count++;
                    }
                }
            }
        }

        // 3. upcoming deadlines from the Spectrum calendar (already structured: no AI needed)
        String reply = call("core_calendar_get_action_events_by_timesort",
                "timesortfrom=" + DateUtil.toEpochSeconds(now) + "&limitnum=20");
        String[] events = JsonUtil.splitArray(JsonUtil.getRaw(reply, "events"));
        for (int e = 0; e < events.length; e++) {
            found = append(found, count, toDeadline(events[e], now));
            count++;
        }
        return trim(found, count);
    }

    /** Turns one forum discussion into a notice (null if it is older than RECENT_DAYS). */
    private Notice toAnnouncement(String json, String courseName, LocalDateTime now) {
        LocalDateTime created = DateUtil.fromEpochSeconds(JsonUtil.getLong(json, "created", 0));
        if (created.isBefore(now.minusDays(RECENT_DAYS))) {
            return null;
        }
        long discussionId = JsonUtil.getLong(json, "discussion", JsonUtil.getLong(json, "id", 0));
        String subject = JsonUtil.getString(json, "subject");
        if (subject == null) {
            subject = JsonUtil.getString(json, "name");
        }
        String message = TextUtil.stripHtml(JsonUtil.getString(json, "message"));
        String author = TextUtil.safe(JsonUtil.getString(json, "userfullname"));
        return new SpectrumNotice("SPECTRUM-D" + discussionId, subject, author, message, created, courseName,
                getBaseUrl() + "/mod/forum/discuss.php?d=" + discussionId);
    }

    /** Turns one calendar event (assignment or quiz deadline) into an already-sorted notice. */
    private Notice toDeadline(String json, LocalDateTime now) {
        long eventId = JsonUtil.getLong(json, "id", 0);
        String name = TextUtil.safe(JsonUtil.getString(json, "name"));
        String module = TextUtil.safe(JsonUtil.getString(json, "modulename"));
        String courseName = TextUtil.safe(JsonUtil.getString(JsonUtil.getRaw(json, "course"), "fullname"));
        LocalDateTime due = DateUtil.fromEpochSeconds(JsonUtil.getLong(json, "timesort", 0));
        String body = "Spectrum calendar deadline: " + name + (courseName.isEmpty() ? "" : " (" + courseName + ")")
                + ", due " + DateUtil.format(due) + ".";
        SpectrumNotice notice = new SpectrumNotice("SPECTRUM-E" + eventId, name, "Spectrum calendar", body, now,
                courseName, TextUtil.safe(JsonUtil.getString(json, "url")));
        String category = module.equals("quiz") ? "EXAM" : "ASSIGNMENT";
        notice.applyAnalysis(name, category, Notice.MEDIUM, due, "Spectrum",
                "Complete \"" + name + "\" on Spectrum before " + DateUtil.format(due) + ".", "SPECTRUM");
        return notice;
    }

    /** Finds a course's short name by its ID. */
    private static String courseNameFor(long courseId, long[] courseIds, String[] courseNames) {
        for (int i = 0; i < courseIds.length; i++) {
            if (courseIds[i] == courseId) {
                return courseNames[i];
            }
        }
        return "";
    }

    /**
     * Calls one Moodle web service function and returns the JSON reply.
     * The token is sent in the POST body, not in the address, so it does not
     * end up in logs.
     */
    private String call(String function, String params) throws SourceUnavailableException {
        String token = config.get("spectrum_token", "");
        String body = "wstoken=" + URLEncoder.encode(token, StandardCharsets.UTF_8)
                + "&wsfunction=" + function + "&moodlewsrestformat=json"
                + (params.isEmpty() ? "" : "&" + params);
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(getBaseUrl() + "/webservice/rest/server.php").toURL().openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body.getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            String reply = readAll(status >= 400 ? connection.getErrorStream() : connection.getInputStream());
            if (status != 200) {
                throw new SourceUnavailableException("Spectrum answered with HTTP " + status + ".");
            }
            if (reply.contains("\"exception\"") && reply.contains("\"errorcode\"")) {
                String code = TextUtil.safe(JsonUtil.getString(reply, "errorcode"));
                if (code.equals("invalidtoken")) {
                    throw new SourceUnavailableException("Your Spectrum token is invalid or expired. Connect Spectrum again on the Sources page.");
                }
                throw new SourceUnavailableException("Spectrum refused " + function + ": "
                        + TextUtil.shorten(TextUtil.safe(JsonUtil.getString(reply, "message")), 160));
            }
            return reply;
        } catch (IOException e) {
            throw new SourceUnavailableException("Cannot reach Spectrum. Check your internet connection ("
                    + e.getClass().getSimpleName() + ").");
        } catch (IllegalArgumentException e) {
            throw new SourceUnavailableException("spectrum_url in config.txt is not a valid web address.");
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /**
     * Gets the token out of what the student pasted: the full
     * "moodlemobile://token=BASE64" link (BASE64 decodes to
     * "signature:::TOKEN:::privatetoken") or the 32-character token itself.
     */
    public static String extractToken(String pasted) throws InvalidInputException {
        if (TextUtil.isBlank(pasted)) {
            throw new InvalidInputException("Paste the moodlemobile://token=... link first.");
        }
        String text = pasted.trim();
        int index = text.indexOf("token=");
        if (index >= 0) {
            String encoded = text.substring(index + 6);
            int end = 0;
            while (end < encoded.length() && "\"' <>\n\r\t".indexOf(encoded.charAt(end)) < 0) {
                end++;
            }
            encoded = URLDecoder.decode(encoded.substring(0, end), StandardCharsets.UTF_8);
            String plain;
            try {
                plain = new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                throw new InvalidInputException("That link is damaged. Copy the whole moodlemobile://token=... link again.");
            }
            String[] parts = plain.split(":::");
            if (parts.length >= 2 && isToken(parts[1])) {
                return parts[1];
            }
            throw new InvalidInputException("That link did not contain a Spectrum token.");
        }
        if (isToken(text)) {
            return text.toLowerCase();
        }
        throw new InvalidInputException("Paste the full moodlemobile://token=... link, or the 32-character token.");
    }

    /** True for a 32-character Moodle token made of hex digits. */
    private static boolean isToken(String text) {
        if (text.length() != 32) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (Character.digit(text.charAt(i), 16) < 0) {
                return false;
            }
        }
        return true;
    }

    /** Reads a whole response stream as UTF-8 text. */
    private static String readAll(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        try (InputStream in = stream) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int read = in.read(chunk);
            while (read != -1) {
                buffer.write(chunk, 0, read);
                read = in.read(chunk);
            }
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
