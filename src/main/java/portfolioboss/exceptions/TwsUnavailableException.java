package portfolioboss.exceptions;

/**
 * TWS could not be read: no socket, the connection refused, or no portfolio in time.
 *
 * <p>The message is the user's — what the Sync now button shows, answered with 503
 * ({@code api.ApiErrorHandler}); {@link #reason()} is the console's, with the detail.
 */
public class TwsUnavailableException extends RuntimeException {

    private final String reason;

    public TwsUnavailableException(String message, String reason) {
        super(message);
        this.reason = reason;
    }

    public String reason() {
        return reason;
    }
}
