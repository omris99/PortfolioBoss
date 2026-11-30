package portfolioboss.calculation.recommendations;

/**
 * How far the analysts' target is above the price, for a stock of the Recommendations lists (RECOMMENDATIONS_FINVIZ_TODO.md,
 * session 3, the user's rule of 29.11.2026): the screen's own target — Finviz's "Target Price" — against the screen's
 * price. A recommendation needs it at least 15% above, as the old page's Dow Jones target did (RECOMMENDATIONS_TODO.md,
 * decision 14).
 *
 * @param price              the stock's price in the screen; {@code null} when the screen has none
 * @param analystTargetPrice the analysts' target in the screen; {@code null} when the screen has none
 */
public record UpsideToTheAnalystsTarget(Double price, Double analystTargetPrice) {

    /**
     * "A rise of at least 15% by the analysts". An opening number. Public so that the rule's words are written from it
     * ({@link RecommendationListPicker#ruleInWords()}).
     */
    public static final double LEAST_UPSIDE_PERCENT_OF_A_RECOMMENDATION = 15;
    /**
     * So that exactly 15% counts despite floating-point rounding — 115 against 100 is 14.999999999999991% —, as in
     * {@code AnalystTargetCalculator}.
     */
    private static final double ROUNDING_TOLERANCE = 1e-9;

    /** 17.60 against 13.62 is +29.2; {@code null} without a price above 0 or without a target. */
    public Double percent() {
        if (price == null || price <= 0 || analystTargetPrice == null) {
            return null;
        }
        return (analystTargetPrice / price - 1) * 100;
    }

    /** At least 15% above the price, 15% exactly included; never without a target. */
    public boolean isEnoughForARecommendation() {
        Double percent = percent();
        return percent != null && percent >= LEAST_UPSIDE_PERCENT_OF_A_RECOMMENDATION - ROUNDING_TOLERANCE;
    }
}
