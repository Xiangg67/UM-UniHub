package unihub.util;

/**
 * Small text helpers shared by the whole program: escaping fields for the
 * .txt files, shortening text for the screen, removing HTML from Spectrum
 * posts and measuring how similar two notices are.
 * Only String/char methods and plain arrays are used (no collections).
 */
public class TextUtil {

    /** Common English and Malay words ignored when comparing two notices. */
    private static final String[] STOP_WORDS = {
        "the", "and", "for", "with", "this", "that", "are", "will", "you", "your",
        "from", "have", "has", "all", "our", "was", "were", "been", "please", "dear",
        "students", "student", "kindly", "thank", "thanks", "regards", "hello", "everyone",
        "yang", "dan", "untuk", "kepada", "pada", "ini", "itu", "dengan", "akan", "semua",
        "para", "pelajar", "sila", "terima", "kasih"
    };

    private TextUtil() {
        // utility class: only static methods
    }

    /** Returns true if the text is null, empty or only spaces. */
    public static boolean isBlank(String text) {
        return text == null || text.trim().isEmpty();
    }

    /** Returns the text, or "" when it is null. */
    public static String safe(String text) {
        return text == null ? "" : text;
    }

    /**
     * Escapes one value so it can be stored as a field of a '|' separated line.
     * '\' becomes "\\", '|' becomes "\p" and a line break becomes "\n".
     */
    public static String escapeField(String value) {
        String text = safe(value);
        StringBuilder sb = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                sb.append("\\\\");
            } else if (c == '|') {
                sb.append("\\p");
            } else if (c == '\n') {
                sb.append("\\n");
            } else if (c != '\r') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Reverses escapeField. */
    public static String unescapeField(String value) {
        String text = safe(value);
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                char next = text.charAt(i + 1);
                if (next == 'p') {
                    sb.append('|');
                } else if (next == 'n') {
                    sb.append('\n');
                } else {
                    sb.append(next);
                }
                i++;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Joins the fields into one line, escaping each field. */
    public static String joinFields(String[] fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                sb.append('|');
            }
            sb.append(escapeField(fields[i]));
        }
        return sb.toString();
    }

    /** Splits a stored line into its fields and unescapes each one. */
    public static String[] splitFields(String line) {
        String[] fields = line.split("\\|", -1);   // -1 keeps empty fields at the end
        for (int i = 0; i < fields.length; i++) {
            fields[i] = unescapeField(fields[i]);
        }
        return fields;
    }

    /** Puts the text on one line: line breaks and tabs become single spaces. */
    public static String oneLine(String text) {
        String flat = safe(text).replace("\r", " ").replace("\n", " ").replace("\t", " ");
        while (flat.contains("  ")) {
            flat = flat.replace("  ", " ");
        }
        return flat.trim();
    }

    /** Cuts the text to at most max characters, adding "..." when it was cut. */
    public static String shorten(String text, int max) {
        String flat = oneLine(text);
        if (flat.length() <= max) {
            return flat;
        }
        return flat.substring(0, Math.max(0, max - 3)).trim() + "...";
    }

    /** Returns the first few words of a text (used as a title when there is none). */
    public static String firstWords(String text, int count) {
        String flat = oneLine(text);
        if (flat.isEmpty()) {
            return "(no text)";
        }
        String[] words = flat.split(" ");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length && i < count; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(words[i]);
        }
        if (words.length > count) {
            sb.append("...");
        }
        return shorten(sb.toString(), 80);
    }

    /** Returns the first sentence of a text, cut to maxChars. */
    public static String firstSentence(String text, int maxChars) {
        String flat = oneLine(text);
        for (int i = 20; i < flat.length(); i++) {
            char c = flat.charAt(i);
            boolean endsSentence = c == '.' || c == '!' || c == '?';
            if (endsSentence && (i + 1 == flat.length() || flat.charAt(i + 1) == ' ')) {
                return shorten(flat.substring(0, i + 1), maxChars);
            }
        }
        return shorten(flat, maxChars);
    }

    /** Case-insensitive "contains". */
    public static boolean containsIgnoreCase(String text, String part) {
        if (text == null || part == null) {
            return false;
        }
        return text.toLowerCase().contains(part.toLowerCase());
    }

    /** Splits a text into lower-case words made only of letters and digits. */
    public static String[] words(String text) {
        String[] raw = safe(text).toLowerCase().split("[^\\p{L}\\p{N}]+");
        int count = 0;
        for (int i = 0; i < raw.length; i++) {
            if (!raw[i].isEmpty()) {
                count++;
            }
        }
        String[] result = new String[count];
        int index = 0;
        for (int i = 0; i < raw.length; i++) {
            if (!raw[i].isEmpty()) {
                result[index] = raw[i];
                index++;
            }
        }
        return result;
    }

    /** Returns the distinct meaningful words of a text (3+ characters, not a stop word). */
    public static String[] keywords(String text) {
        String[] all = words(text);
        String[] unique = new String[all.length];
        int count = 0;
        for (int i = 0; i < all.length; i++) {
            String word = all[i];
            boolean useful = word.length() >= 3 && indexOf(STOP_WORDS, STOP_WORDS.length, word) < 0;
            if (useful && indexOf(unique, count, word) < 0) {
                unique[count] = word;
                count++;
            }
        }
        String[] result = new String[count];
        for (int i = 0; i < count; i++) {
            result[i] = unique[i];
        }
        return result;
    }

    /**
     * Business rule helper: how similar two notices are, from 0.0 to 1.0.
     * It is the share of the shorter notice's keywords that also appear in the
     * other notice, so a short forwarded copy still matches the full original.
     * Very short texts (under 4 keywords) never match, to avoid false merges.
     */
    public static double similarity(String a, String b) {
        String[] wordsA = keywords(a);
        String[] wordsB = keywords(b);
        if (wordsA.length < 4 || wordsB.length < 4) {
            return 0.0;
        }
        int common = 0;
        for (int i = 0; i < wordsA.length; i++) {
            if (indexOf(wordsB, wordsB.length, wordsA[i]) >= 0) {
                common++;
            }
        }
        int smaller = Math.min(wordsA.length, wordsB.length);
        return (double) common / smaller;
    }

    /** Linear search in the first count cells of arr; returns the index or -1. */
    public static int indexOf(String[] arr, int count, String value) {
        for (int i = 0; i < count; i++) {
            if (arr[i] != null && arr[i].equals(value)) {
                return i;
            }
        }
        return -1;
    }

    /** Removes HTML tags (Spectrum posts are HTML) but keeps paragraph breaks. */
    public static String stripHtml(String html) {
        if (html == null) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        StringBuilder tag = new StringBuilder();
        boolean inTag = false;
        for (int i = 0; i < html.length(); i++) {
            char c = html.charAt(i);
            if (c == '<') {
                inTag = true;
                tag.setLength(0);
            } else if (c == '>' && inTag) {
                inTag = false;
                String name = tag.toString().toLowerCase();
                if (name.startsWith("br") || name.startsWith("/p") || name.startsWith("/div")
                        || name.startsWith("/li") || name.startsWith("/h")) {
                    text.append('\n');
                } else if (name.startsWith("li")) {
                    text.append("- ");
                }
            } else if (inTag) {
                tag.append(c);
            } else {
                text.append(c);
            }
        }
        // tidy up: trim every line and keep at most one empty line in a row
        String[] lines = decodeEntities(text.toString()).split("\n");
        StringBuilder out = new StringBuilder();
        int emptyInRow = 0;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                emptyInRow++;
                if (emptyInRow > 1) {
                    continue;
                }
            } else {
                emptyInRow = 0;
            }
            out.append(line).append('\n');
        }
        return out.toString().trim();
    }

    /** Turns HTML/XML entities such as &amp; and &#39; back into characters. */
    public static String decodeEntities(String text) {
        if (text == null || text.indexOf('&') < 0) {
            return safe(text);
        }
        StringBuilder sb = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '&') {
                int semi = text.indexOf(';', i);
                if (semi > i && semi - i <= 10) {
                    String replacement = entityValue(text.substring(i + 1, semi));
                    if (replacement != null) {
                        sb.append(replacement);
                        i = semi + 1;
                        continue;
                    }
                }
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    /** Returns the character for one entity name, or null if it is unknown. */
    private static String entityValue(String name) {
        switch (name) {
            case "amp":
                return "&";
            case "lt":
                return "<";
            case "gt":
                return ">";
            case "quot":
                return "\"";
            case "apos":
                return "'";
            case "nbsp":
                return " ";
            default:
                break;
        }
        try {
            int code;
            if (name.startsWith("#x") || name.startsWith("#X")) {
                code = Integer.parseInt(name.substring(2), 16);
            } else if (name.startsWith("#")) {
                code = Integer.parseInt(name.substring(1));
            } else {
                return null;
            }
            return new String(Character.toChars(code));
        } catch (IllegalArgumentException e) {
            return null;   // not a valid number or code point
        }
    }
}
