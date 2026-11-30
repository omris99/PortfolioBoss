package portfolioboss.model.recommendations;

import java.util.List;

/**
 * A rule of the Recommendations lists as the page writes it, beside the metrics it is checked on
 * (RECOMMENDATIONS_FINVIZ_TODO.md, session 3ג): a filter of a list's screen, the list's own P/B rule, or a check of its
 * recommendation. The words are written in Java beside the numbers they hold, so that the UI holds none of them.
 *
 * @param words   "Gross margin 70% or more"
 * @param metrics the names of the metrics it is checked on, in the order the page writes them: a component of
 *                {@link ScreenedStock} ("grossMarginPercent"; "pe" then "forwardPe" for "18.0 → 16.2"), or
 *                {@code "upsideToTheAnalystsTargetPercent"} for the analysts' target, which the page has beside the
 *                screen's metrics. The page writes each metric itself, as its tables do.
 */
public record RuleInWords(String words, List<String> metrics) {
}
