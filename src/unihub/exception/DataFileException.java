package unihub.exception;

/**
 * Thrown while loading a .txt data file when one line is damaged
 * (wrong number of fields, a bad date, an unknown notice type).
 * FileManager catches it, skips that line, records a warning and keeps
 * loading the rest of the file, so one bad line never stops the program.
 */
public class DataFileException extends Exception {

    private static final long serialVersionUID = 1L;

    /**
     * @param fileName   the data file being read, e.g. notices.txt
     * @param lineNumber the 1-based line number of the bad line
     * @param reason     what is wrong with the line
     */
    public DataFileException(String fileName, int lineNumber, String reason) {
        super(fileName + " line " + lineNumber + ": " + reason);
    }
}
