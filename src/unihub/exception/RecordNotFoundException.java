package unihub.exception;

/**
 * Thrown when a notice or reminder ID does not exist, for example when the
 * student types N0099 but there are only 12 notices.
 */
public class RecordNotFoundException extends Exception {

    private static final long serialVersionUID = 1L;

    /** Creates the exception with a message naming the missing ID. */
    public RecordNotFoundException(String message) {
        super(message);
    }
}
