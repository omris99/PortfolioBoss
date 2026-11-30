package portfolioboss.api.recommendations.response;

import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.RuleInWords;

import java.util.List;

/**
 * One of the three lists: its first 40 stocks in its order (RECOMMENDATIONS_FINVIZ_TODO.md, session 3), and its rules in
 * words (session 3ג) — written in Java beside their numbers, so that the page holds none of them.
 *
 * @param stockCountInTheScreen how many stocks the list's screen passed before the list was cut to 40 — the page's
 *                              "40 of 453"; {@code null} for a download stored before the count was
 * @param screenRules           the screen's filters, each with the metric it is on, then the list's own rule (the value
 *                              list's P/B), if it has one
 * @param orderInWords          "Sorted by PEG, lowest first; …"
 * @param sortedByMetric        the metric the list is sorted by: the arrow on its column
 * @param sortedFromTheHighest  the arrow's direction: down, the highest first, or up, the lowest first
 * @param recommendationRule    the checks a stock must pass to be recommended, in the drawer's order
 * @param stocks                in the list's order, the recommended ones among them with their place
 */
public record RecommendationListResponse(
        RecommendationList recommendationList,
        Integer stockCountInTheScreen,
        List<RuleInWords> screenRules,
        String orderInWords,
        String sortedByMetric,
        boolean sortedFromTheHighest,
        List<RuleInWords> recommendationRule,
        List<ListedStockResponse> stocks) {
}
