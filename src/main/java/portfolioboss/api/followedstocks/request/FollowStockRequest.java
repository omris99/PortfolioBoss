package portfolioboss.api.followedstocks.request;

import jakarta.validation.constraints.NotNull;

/**
 * The body of {@code POST /api/followed-stocks}: the star pressed on a stock of the Recommendations lists
 * (RECOMMENDATIONS_FINVIZ_TODO.md, session 5). A JSON body, so that a page on another site can't send it with a form.
 *
 * @param listedStockId the stock's {@code listed_stock} row, as {@code GET /api/recommendation-lists} gives it
 */
public record FollowStockRequest(@NotNull Long listedStockId) {
}
