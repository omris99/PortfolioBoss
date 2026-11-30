package portfolioboss.model.alerts;

/**
 * The two groups of the bell's panel (UI_POLISH_TODO.md, stage ד), in the order the panel shows them: the holdings'
 * alerts first, so that the recommendations' many can't push them out of sight. Which group an alert is in is
 * {@code calculation.alerts.AlertGroupCalculator}'s. The names reach the JSON as they are ({@code ui/src/types/alerts.ts}
 * mirrors them).
 */
public enum AlertGroup {
    /** "Your holdings": every alert about a stock held now, and every alert of a holding's own rules. */
    YOUR_HOLDINGS,
    /** "Recommendations": a stock that became one of the Recommendations lists' recommendations and isn't held now. */
    RECOMMENDATIONS
}
