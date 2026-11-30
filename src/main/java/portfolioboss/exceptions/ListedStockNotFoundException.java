package portfolioboss.exceptions;

/**
 * No stock of the Recommendations lists has the id asked for (a {@code listed_stock} row) — an id of a download no
 * longer stored, say. The API answers it with 404 ({@code api.ApiErrorHandler}), the twin of
 * {@link CandidateNotFoundException} for the old page's scanned stocks.
 */
public class ListedStockNotFoundException extends RuntimeException {

    public ListedStockNotFoundException(long listedStockId) {
        super("No stock of the Recommendations lists with id " + listedStockId);
    }
}
