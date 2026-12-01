package unihub.exception;

/**
 * Thrown by a notice source when it cannot collect notices right now:
 * Spectrum is not connected or its token expired, the Windows notification
 * database is missing or locked, or the SQLite driver is not installed.
 * The sync code catches it, records the problem on the Sources page and
 * carries on with the other sources.
 */
public class SourceUnavailableException extends Exception {

    private static final long serialVersionUID = 1L;

    /** Creates the exception with a message explaining how to fix the source. */
    public SourceUnavailableException(String message) {
        super(message);
    }
}
