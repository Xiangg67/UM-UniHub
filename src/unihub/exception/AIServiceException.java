package unihub.exception;

/**
 * Thrown by AIHelper when the AI service cannot be used: there is no API key
 * in config.txt, there is no internet connection, or the server sends back an
 * error. Callers catch it, show a clear fallback message and keep working
 * without AI (keyword rules sort the notice instead).
 */
public class AIServiceException extends Exception {

    private static final long serialVersionUID = 1L;

    /** Creates the exception with a message the student can understand. */
    public AIServiceException(String message) {
        super(message);
    }

    /** Creates the exception and keeps the original low-level cause. */
    public AIServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
