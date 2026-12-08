package unihub.ai;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import unihub.exception.AIServiceException;
import unihub.storage.AppConfig;
import unihub.storage.FileManager;
import unihub.util.DateUtil;
import unihub.util.JsonUtil;
import unihub.util.TextUtil;

/**
 * The only class in UniHub that talks to the AI service.
 * Every AI request in the program goes through ask(String prompt).
 *
 * It sends the prompt to an OpenAI-compatible "chat completions" endpoint
 * with java.net.HttpURLConnection, builds the JSON request and reads the JSON
 * reply with plain String methods (JsonUtil), and saves every reply to
 * data/ai_log.txt. The URL, key and model come from config.txt. Requests
 * with a picture can use a separate model that is better at reading images
 * (ai_vision_model). Every request asks for temperature 0, so the same notice
 * gets the same answer each time.
 *
 * When config.txt has no key of its own, fromConfig() points it at the team
 * AI relay (SharedAi) instead, so the AI works with no setup.
 *
 * When the key is missing or the internet is down it throws
 * AIServiceException, and the caller shows a fallback message instead.
 */
public class AIHelper {

    public static final String READY = "READY";
    public static final String OFFLINE = "OFFLINE";
    public static final String NOT_SET_UP = "NOT_SET_UP";

    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 60000;

    private final String apiUrl;
    private final String apiKey;
    private final String model;
    private final String visionModel;
    private final FileManager files;
    /** True when requests go through the team AI relay instead of the student's own key. */
    private final boolean teamRelay;

    /** Last problem, or null when the last request worked. Read by the status screen. */
    private volatile String lastError = null;

    /**
     * @param apiUrl full URL of the chat completions endpoint
     * @param apiKey secret key from config.txt
     * @param model  model name from config.txt
     * @param files  used to append replies to ai_log.txt
     */
    public AIHelper(String apiUrl, String apiKey, String model, FileManager files) {
        this(apiUrl, apiKey, model, "", files);
    }

    /**
     * @param visionModel model used for requests with a picture, e.g. ilmu-vision-v1.3;
     *                    empty means use model for pictures too
     */
    public AIHelper(String apiUrl, String apiKey, String model, String visionModel, FileManager files) {
        this(apiUrl, apiKey, model, visionModel, files, false);
    }

    /** @param teamRelay true when apiUrl is the team AI relay (changes the status and error messages) */
    private AIHelper(String apiUrl, String apiKey, String model, String visionModel, FileManager files,
                     boolean teamRelay) {
        this.teamRelay = teamRelay;
        this.apiUrl = TextUtil.safe(apiUrl).trim();
        this.apiKey = TextUtil.safe(apiKey).trim();
        this.model = TextUtil.safe(model).trim();
        this.visionModel = TextUtil.safe(visionModel).trim();
        this.files = files;
    }

    /**
     * Builds the helper from config.txt. With a real ai_api_key it uses the
     * student's own URL, key and models. When the key is empty or still the
     * PASTE_... placeholder, it uses all four SharedAi values instead, so the
     * AI works through the team relay with no setup.
     */
    public static AIHelper fromConfig(AppConfig config, FileManager files) {
        if (AppConfig.isMissing(config.get("ai_api_key"))) {
            return new AIHelper(SharedAi.RELAY_URL, SharedAi.TEAM_PASS, SharedAi.MODEL, SharedAi.VISION_MODEL,
                    files, true);
        }
        return new AIHelper(config.get("ai_api_url"), config.get("ai_api_key"), config.get("ai_model"),
                config.get("ai_vision_model"), files, false);
    }

    /** True when requests go through the team AI relay, false when they use the key in config.txt. */
    public boolean isUsingTeamRelay() {
        return teamRelay;
    }

    /** The model a request uses: the vision model for a picture when one is set, otherwise the normal model. */
    public String modelFor(boolean withImage) {
        return withImage && !AppConfig.isMissing(visionModel) ? visionModel : model;
    }

    /** True when config.txt has a URL, a real key and a model name. */
    public boolean isConfigured() {
        return !TextUtil.isBlank(apiUrl) && !AppConfig.isMissing(apiKey) && !AppConfig.isMissing(model);
    }

    /** READY, OFFLINE (last request failed) or NOT_SET_UP (no key in config.txt). */
    public String getState() {
        if (!isConfigured()) {
            return NOT_SET_UP;
        }
        return lastError == null ? READY : OFFLINE;
    }

    /** The last problem as a sentence, or "" when everything worked. */
    public String getLastError() {
        return lastError == null ? "" : lastError;
    }

    /**
     * Sends one prompt to the AI and returns its reply as text.
     *
     * @throws AIServiceException when there is no API key, no internet
     *         connection, or the AI service returns an error
     */
    public String ask(String prompt) throws AIServiceException {
        return ask(prompt, null);
    }

    /**
     * Sends one prompt together with a picture, for example a screenshot of a
     * notice, and returns the AI's reply. The model in config.txt must be one
     * that can read images. The picture is never saved or logged.
     *
     * @param imageDataUrl the picture as "data:image/jpeg;base64,...", or null for text only
     * @throws AIServiceException when there is no API key, no internet
     *         connection, or the AI service returns an error
     */
    public String ask(String prompt, String imageDataUrl) throws AIServiceException {
        if (!isConfigured()) {
            throw fail("No AI key set up. Add ai_api_key, ai_api_url and ai_model to config.txt (see README).");
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(apiUrl).toURL().openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Authorization", "Bearer " + apiKey);

            byte[] body = buildRequestJson(modelFor(imageDataUrl != null), prompt, imageDataUrl).getBytes(StandardCharsets.UTF_8);
            if (teamRelay && body.length > SharedAi.MAX_REQUEST_BYTES) {
                throw fail(relayProblem(413, null));
            }
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }

            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String response = readAll(stream);
            if (status != 200) {
                String detail = JsonUtil.getString(response, "message");
                String relayMessage = teamRelay ? relayProblem(status, detail) : null;
                if (relayMessage != null) {
                    throw fail(relayMessage);
                }
                throw fail("The AI service answered with HTTP " + status
                        + (detail == null ? "." : ": " + TextUtil.shorten(detail, 160)));
            }
            String reply = extractReply(response);
            if (TextUtil.isBlank(reply)) {
                throw fail("The AI reply was empty or in an unexpected format.");
            }
            lastError = null;
            logReply(prompt, reply.trim());
            return reply.trim();
        } catch (IOException e) {
            throw fail("Cannot reach the AI service. Check your internet connection ("
                    + e.getClass().getSimpleName() + ").", e);
        } catch (IllegalArgumentException e) {
            throw fail("ai_api_url in config.txt is not a valid web address.");
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /**
     * Explains a refusal from the team AI relay in plain words, so a used-up
     * daily limit does not look like a bug. Returns null for other statuses.
     *
     * @param status the HTTP status from the relay
     * @param detail the relay's own message, or null
     */
    public static String relayProblem(int status, String detail) {
        String ownKey = " To keep using AI now, put your own ai_api_key in config.txt (see README).";
        switch (status) {
            case 429:
                return (TextUtil.isBlank(detail) ? "The team AI relay has reached today's limit." : detail.trim())
                        + " It resets at midnight (Malaysia time)." + ownKey;
            case 403:
                return "The team AI relay has expired: it was only for the WIX1002 grading period." + ownKey;
            case 401:
                return "The team AI relay did not accept UniHub's team pass. Run git pull to get the latest UniHub."
                        + ownKey;
            case 413:
                return "That picture is too large for the team AI relay. Crop it or use a smaller screenshot.";
            default:
                return null;
        }
    }

    /**
     * Builds the request body by hand:
     * {"model":"...","temperature":0,"messages":[{"role":"user","content":"..."}]}
     * Temperature 0 makes the model give its most likely answer every time,
     * so the same notice is read and sorted the same way each time.
     */
    public static String buildRequestJson(String model, String prompt) {
        return buildRequestJson(model, prompt, null);
    }

    /**
     * Builds the request body, with a picture when imageDataUrl is not null.
     * With a picture, "content" becomes a list of two parts, the format
     * OpenAI-compatible services (including ILMU) use for image input:
     * "content":[{"type":"text","text":"..."},{"type":"image_url","image_url":{"url":"data:image/..."}}]
     */
    public static String buildRequestJson(String model, String prompt, String imageDataUrl) {
        String content;
        if (imageDataUrl == null) {
            content = "\"" + JsonUtil.escape(prompt) + "\"";
        } else {
            content = "[{\"type\":\"text\",\"text\":\"" + JsonUtil.escape(prompt) + "\"},"
                    + "{\"type\":\"image_url\",\"image_url\":{\"url\":\"" + JsonUtil.escape(imageDataUrl) + "\"}}]";
        }
        return "{"
                + "\"model\":\"" + JsonUtil.escape(model) + "\","
                + "\"temperature\":0,"
                + "\"messages\":[{\"role\":\"user\",\"content\":" + content + "}]"
                + "}";
    }

    /**
     * Finds the reply text in a chat completions response:
     * {"choices":[{"message":{"role":"assistant","content":"THE REPLY"}}]}
     * Returns null when the response does not have that shape.
     */
    public static String extractReply(String responseJson) {
        if (responseJson == null) {
            return null;
        }
        int choices = responseJson.indexOf("\"choices\"");
        if (choices < 0) {
            return null;
        }
        return JsonUtil.getString(responseJson, "content", choices);
    }

    /** Saves the reply to ai_log.txt: time | first line of the prompt | reply. */
    private void logReply(String prompt, String reply) {
        if (files == null) {
            return;
        }
        String task = TextUtil.shorten(prompt.split("\n")[0], 60);
        String line = DateUtil.format(LocalDateTime.now()) + " | " + task + " | " + TextUtil.escapeField(reply);
        try {
            files.appendLine(FileManager.AI_LOG_FILE, line);
        } catch (IOException e) {
            System.err.println("[UniHub] Could not write ai_log.txt: " + e.getMessage());
        }
    }

    /** Remembers the problem for the status screen and creates the exception. */
    private AIServiceException fail(String message) {
        lastError = message;
        return new AIServiceException(message);
    }

    private AIServiceException fail(String message, Throwable cause) {
        lastError = message;
        return new AIServiceException(message, cause);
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
