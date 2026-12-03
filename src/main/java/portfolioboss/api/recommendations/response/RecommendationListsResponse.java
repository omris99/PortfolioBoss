package portfolioboss.api.recommendations.response;

import java.time.Instant;
import java.util.List;

/**
 * The Recommendations page's three lists from Finviz, as {@code GET /api/recommendation-lists} serves them
 * (RECOMMENDATIONS_FINVIZ_TODO.md, session 3): the latest download's. The component names are JSON keys.
 *
 * @param finvizConnected Finviz's token is set: without it the page says "Finviz is not connected", and shows the lists
 *                        stored before with their date (decision 10)
 * @param downloadedAt    when the lists shown were downloaded; {@code null} before the first download
 * @param lists           fast growth, slow growth and value, in that order; empty before the first download
 * @param mostRecommendationsInAList how many recommendations a list has at most: "up to three from each list"
 * @param followedStocks  the stocks marked with a star, the latest star first (session 5); empty when none is
 */
public record RecommendationListsResponse(
        boolean finvizConnected,
        Instant downloadedAt,
        List<RecommendationListResponse> lists,
        int mostRecommendationsInAList,
        List<FollowedStockResponse> followedStocks) {
}
