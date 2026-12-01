package unihub.util;

/**
 * Builds and reads JSON text using only String methods such as indexOf,
 * substring and charAt. No JSON library is used, as the project rules require.
 *
 * It is not a full JSON parser: it finds the value of a named key, which is
 * all UniHub needs for the AI replies, the Moodle (Spectrum) replies and the
 * small request bodies sent by the web GUI.
 */
public class JsonUtil {

    private JsonUtil() {
        // utility class: only static methods
    }

    /** Escapes a value so it can be placed between double quotes in JSON. */
    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    /** Returns the value as a JSON string literal, e.g. hi "you" becomes "hi \"you\"". */
    public static String quote(String value) {
        return value == null ? "null" : "\"" + escape(value) + "\"";
    }

    /** Reverses escape: turns \n, \" and é back into real characters. */
    public static String unescape(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c != '\\' || i + 1 >= text.length()) {
                sb.append(c);
                continue;
            }
            i++;
            char code = text.charAt(i);
            switch (code) {
                case 'n':
                    sb.append('\n');
                    break;
                case 'r':
                    sb.append('\r');
                    break;
                case 't':
                    sb.append('\t');
                    break;
                case 'b':
                    sb.append('\b');
                    break;
                case 'f':
                    sb.append('\f');
                    break;
                case 'u':
                    if (i + 4 < text.length()) {
                        try {
                            sb.append((char) Integer.parseInt(text.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (NumberFormatException e) {
                            sb.append("\\u");
                        }
                    } else {
                        sb.append("\\u");
                    }
                    break;
                default:
                    sb.append(code);   // \" \\ \/
            }
        }
        return sb.toString();
    }

    /** Returns the string value of the first "key" in the JSON, or null. */
    public static String getString(String json, String key) {
        return getString(json, key, 0);
    }

    /** Returns the string value of the first "key" found at or after fromIndex, or null. */
    public static String getString(String json, String key, int fromIndex) {
        if (json == null) {
            return null;
        }
        int start = findValueStart(json, key, Math.max(0, fromIndex));
        if (start < 0 || json.charAt(start) != '"') {
            return null;   // missing, or not a string (for example null)
        }
        int end = findStringEnd(json, start);
        if (end < 0) {
            return null;
        }
        return unescape(json.substring(start + 1, end));
    }

    /** Returns the number value of "key", or defaultValue if it is missing. */
    public static long getLong(String json, String key, long defaultValue) {
        if (json == null) {
            return defaultValue;
        }
        int start = findValueStart(json, key, 0);
        if (start < 0) {
            return defaultValue;
        }
        int end = start;
        while (end < json.length() && (Character.isDigit(json.charAt(end)) || json.charAt(end) == '-')) {
            end++;
        }
        if (end == start) {
            return defaultValue;
        }
        try {
            return Long.parseLong(json.substring(start, end));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /** Returns the true/false value of "key", or defaultValue if it is missing. */
    public static boolean getBoolean(String json, String key, boolean defaultValue) {
        if (json == null) {
            return defaultValue;
        }
        int start = findValueStart(json, key, 0);
        if (start < 0) {
            return defaultValue;
        }
        if (json.startsWith("true", start)) {
            return true;
        }
        if (json.startsWith("false", start)) {
            return false;
        }
        return defaultValue;
    }

    /** Returns the raw JSON text of a value (object, array, string or number), or null. */
    public static String getRaw(String json, String key) {
        if (json == null) {
            return null;
        }
        int start = findValueStart(json, key, 0);
        if (start < 0) {
            return null;
        }
        return json.substring(start, findValueEnd(json, start));
    }

    /**
     * Splits a JSON array such as [ {...}, {...} ] into its elements.
     * Each element is returned as raw JSON text. Returns an empty array for
     * null or for text that is not an array.
     */
    public static String[] splitArray(String arrayJson) {
        if (arrayJson == null) {
            return new String[0];
        }
        String text = arrayJson.trim();
        if (!text.startsWith("[")) {
            return new String[0];
        }
        String[] items = new String[10];
        int count = 0;
        int depth = 0;
        boolean inString = false;
        int itemStart = -1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inString) {
                if (c == '\\') {
                    i++;              // skip the escaped character
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
                if (depth == 1 && itemStart < 0) {
                    itemStart = i;
                }
            } else if (c == '[' || c == '{') {
                if (depth == 1 && itemStart < 0) {
                    itemStart = i;
                }
                depth++;
            } else if (c == ']' || c == '}') {
                depth--;
                if (depth == 0) {      // end of the outer array
                    if (itemStart >= 0) {
                        items = grow(items, count);
                        items[count] = text.substring(itemStart, i).trim();
                        count++;
                    }
                    break;
                }
            } else if (c == ',' && depth == 1) {
                if (itemStart >= 0) {
                    items = grow(items, count);
                    items[count] = text.substring(itemStart, i).trim();
                    count++;
                }
                itemStart = -1;
            } else if (depth == 1 && itemStart < 0 && !Character.isWhitespace(c)) {
                itemStart = i;         // a number, true, false or null
            }
        }
        String[] result = new String[count];
        for (int i = 0; i < count; i++) {
            result[i] = items[i];
        }
        return result;
    }

    /** Returns a bigger copy of the array when it is full, otherwise the same array. */
    private static String[] grow(String[] items, int count) {
        if (count < items.length) {
            return items;
        }
        String[] bigger = new String[items.length * 2];
        for (int i = 0; i < count; i++) {
            bigger[i] = items[i];
        }
        return bigger;
    }

    /**
     * Finds where the value of "key" starts. The key must be followed by a
     * colon, so the same word appearing as a value is not mistaken for a key.
     */
    private static int findValueStart(String json, String key, int fromIndex) {
        String pattern = "\"" + key + "\"";
        int position = json.indexOf(pattern, fromIndex);
        while (position >= 0) {
            int i = skipSpaces(json, position + pattern.length());
            if (i < json.length() && json.charAt(i) == ':') {
                int valueStart = skipSpaces(json, i + 1);
                return valueStart < json.length() ? valueStart : -1;
            }
            position = json.indexOf(pattern, position + 1);
        }
        return -1;
    }

    /** Returns the index of the closing quote of the string that opens at openQuote. */
    private static int findStringEnd(String json, int openQuote) {
        int i = openQuote + 1;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '\\') {
                i += 2;
            } else if (c == '"') {
                return i;
            } else {
                i++;
            }
        }
        return -1;
    }

    /** Returns the index just after the value that starts at start. */
    private static int findValueEnd(String json, int start) {
        char first = json.charAt(start);
        if (first == '"') {
            int end = findStringEnd(json, start);
            return end < 0 ? json.length() : end + 1;
        }
        if (first == '{' || first == '[') {
            int depth = 0;
            boolean inString = false;
            for (int i = start; i < json.length(); i++) {
                char c = json.charAt(i);
                if (inString) {
                    if (c == '\\') {
                        i++;
                    } else if (c == '"') {
                        inString = false;
                    }
                } else if (c == '"') {
                    inString = true;
                } else if (c == '{' || c == '[') {
                    depth++;
                } else if (c == '}' || c == ']') {
                    depth--;
                    if (depth == 0) {
                        return i + 1;
                    }
                }
            }
            return json.length();
        }
        int i = start;
        while (i < json.length() && ",}] \n\r\t".indexOf(json.charAt(i)) < 0) {
            i++;
        }
        return i;
    }

    /** Skips spaces, tabs and line breaks. */
    private static int skipSpaces(String json, int index) {
        int i = index;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        return i;
    }
}
