package portfolioboss.api.recommendations.request;

import jakarta.validation.constraints.NotNull;

/**
 * The body of {@code POST /api/recommendation-lists/analysis}: which stock of the Recommendations lists to analyze. A JSON
 * body, so that a page on another site can't start a paid run with a form.
 *
 * @param listedStockId the stock's {@code listed_stock} row, as {@code GET /api/recommendation-lists} gives it
 */
public record ListedStockAnalysisRequest(@NotNull Long listedStockId) {
}
