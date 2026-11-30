package portfolioboss.model.recommendations;

import java.util.List;

/**
 * One check of a list's recommendation rule on one stock (RECOMMENDATIONS_FINVIZ_TODO.md, session 3ג): the drawer's ✓ or
 * ✗ beside the stock's metric. A stock is recommended only when it passes every check of its list — and comes before
 * the list's third recommendation.
 *
 * @param words   "Gross margin 70% or more"
 * @param metrics the metrics it is checked on, as {@link RuleInWords#metrics()} names them
 * @param passes  whether the stock passes it; a metric the stock doesn't have fails it
 */
public record RecommendationCheck(String words, List<String> metrics, boolean passes) {
}
