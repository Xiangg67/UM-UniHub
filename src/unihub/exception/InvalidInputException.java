package unihub.exception;

/**
 * Thrown when the student types something UniHub cannot accept, for example a
 * menu choice that is not a number, a date in the wrong format, an empty
 * notice or a group name that is already on the watchlist.
 * The menu or GUI catches it, shows the message and asks again.
 */
public class InvalidInputException extends Exception {

    private static final long serialVersionUID = 1L;

    /** Creates the exception with a message explaining what to type instead. */
    public InvalidInputException(String message) {
        super(message);
    }
}
