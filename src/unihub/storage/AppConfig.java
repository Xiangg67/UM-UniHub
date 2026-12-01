package unihub.storage;

import java.io.File;
import java.io.IOException;
import unihub.util.TextUtil;

/**
 * Reads and writes config.txt, a text file of "key=value" lines.
 * It holds the AI API key and the Spectrum token, so the real values never
 * appear in the source code (config.txt is also listed in .gitignore).
 *
 * The lines are kept in a plain String[] array (not a HashMap), so comment
 * lines are preserved when the file is saved again.
 */
public class AppConfig {

    private final File file;
    private String[] lines = new String[40];
    private int lineCount = 0;

    public AppConfig(File file) {
        this.file = file;
    }

    /** Loads config.txt. Returns false if the file does not exist yet. */
    public synchronized boolean load() throws IOException {
        lineCount = 0;
        if (!file.exists()) {
            return false;
        }
        String[] read = FileManager.readLines(file);
        for (int i = 0; i < read.length; i++) {
            addLine(read[i]);
        }
        return true;
    }

    /** Returns the value for key, or null if it is not set. */
    public synchronized String get(String key) {
        for (int i = 0; i < lineCount; i++) {
            String line = lines[i].trim();
            if (line.startsWith("#")) {
                continue;
            }
            int equals = line.indexOf('=');
            if (equals > 0 && line.substring(0, equals).trim().equals(key)) {
                return line.substring(equals + 1).trim();
            }
        }
        return null;
    }

    /** Returns the value for key, or defaultValue when it is missing or empty. */
    public String get(String key, String defaultValue) {
        String value = get(key);
        return TextUtil.isBlank(value) ? defaultValue : value;
    }

    /** Returns a whole-number setting, or defaultValue when it is missing or not a number. */
    public int getInt(String key, int defaultValue) {
        try {
            return Integer.parseInt(get(key, String.valueOf(defaultValue)));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /** Returns a true/false setting, or defaultValue when it is missing. */
    public boolean getBoolean(String key, boolean defaultValue) {
        String value = get(key);
        if (TextUtil.isBlank(value)) {
            return defaultValue;
        }
        return value.equalsIgnoreCase("true") || value.equalsIgnoreCase("yes");
    }

    /** Changes a setting in memory (call save() to write it to config.txt). */
    public synchronized void set(String key, String value) {
        String newLine = key + "=" + TextUtil.oneLine(value);
        for (int i = 0; i < lineCount; i++) {
            String line = lines[i].trim();
            int equals = line.indexOf('=');
            if (!line.startsWith("#") && equals > 0 && line.substring(0, equals).trim().equals(key)) {
                lines[i] = newLine;
                return;
            }
        }
        addLine(newLine);
    }

    /** Writes every line back to config.txt. */
    public synchronized void save() throws IOException {
        FileManager.writeLines(file, lines, lineCount);
    }

    /** True when a value is empty or still the placeholder from config.example.txt. */
    public static boolean isMissing(String value) {
        return TextUtil.isBlank(value) || value.trim().startsWith("PASTE_");
    }

    public File getFile() {
        return file;
    }

    /** Appends a line, doubling the array when it is full. */
    private void addLine(String line) {
        if (lineCount == lines.length) {
            String[] bigger = new String[lines.length * 2];
            for (int i = 0; i < lineCount; i++) {
                bigger[i] = lines[i];
            }
            lines = bigger;
        }
        lines[lineCount] = line;
        lineCount++;
    }
}
