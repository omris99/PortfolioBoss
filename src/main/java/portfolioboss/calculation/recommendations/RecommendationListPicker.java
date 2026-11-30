package portfolioboss.calculation.recommendations;

import portfolioboss.model.recommendations.RecommendationCheck;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.RuleInWords;
import portfolioboss.model.recommendations.ScreenedStock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * The recommendations of one of the Recommendations page's lists (RECOMMENDATIONS_FINVIZ_TODO.md, session 3, the user's
 * rules of 29.11.2026): down the list in its order, the first three stocks that pass both the list's own threshold and an
 * analysts' target at least 15% above the price ({@link UpsideToTheAnalystsTarget}):
 * <ul>
 *   <li>Fast growth: a gross margin of 70% or more.</li>
 *   <li>Slow growth: a sales growth of the past 5 years of 30% or more, and a forward P/E below the P/E — the earnings
 *   expected to rise.</li>
 *   <li>Value: a P/B up to 1.0 — the price below the book value.</li>
 * </ul>
 * A figure the stock doesn't have fails its check. The momentum and the company risks are shown beside the stock and
 * count for nothing here (the user's choice); a stock already held, or in two lists, can be recommended. Every number is
 * an opening one, for the measurement to test.
 *
 * @param recommendationList the list
 * @param firstStocks        its stocks in its order, as {@link RecommendationListSorter#firstStocksOfTheList()} keeps them
 */
public record RecommendationListPicker(RecommendationList recommendationList, List<ScreenedStock> firstStocks) {

    private static final double LOWEST_GROSS_MARGIN_OF_A_FAST_GROWTH_RECOMMENDATION = 70;
    private static final double LOWEST_SALES_GROWTH_PAST_5_YEARS_OF_A_SLOW_GROWTH_RECOMMENDATION = 30;
    private static final double HIGHEST_PRICE_TO_BOOK_OF_A_VALUE_RECOMMENDATION = 1.0;
    /** Public so that the page writes "up to three from each list" from it. */
    public static final int MOST_RECOMMENDATIONS_IN_A_LIST = 3;
    /** The metric of the target's check: not one of the screen's, but beside them on the page. */
    private static final String UPSIDE_TO_THE_ANALYSTS_TARGET_METRIC = "upsideToTheAnalystsTargetPercent";

    /**
     * One check of the rule: its words with the metrics it looks at, and the question it asks a stock — a function
     * that answers yes or no ({@link Predicate}, Java's name for it).
     */
    private record CheckOfTheRule(RuleInWords rule, Predicate<ScreenedStock> isPassedBy) {
    }

    /** Up to three, in the list's order: the first is the list's first recommendation. Empty when none passes. */
    public List<ScreenedStock> recommendedStocks() {
        return firstStocks.stream()
                .filter(this::passesEveryCheck)
                .limit(MOST_RECOMMENDATIONS_IN_A_LIST)
                .toList();
    }

    /** The rule in words, in the order the drawer shows it: the list's own checks, then the analysts' target. */
    public List<RuleInWords> ruleInWords() {
        return checksOfTheRule().stream().map(CheckOfTheRule::rule).toList();
    }

    /** The rule's checks on one stock, in the same order: what the drawer marks ✓ or ✗. */
    public List<RecommendationCheck> checksOf(ScreenedStock stock) {
        return checksOfTheRule().stream()
                .map(check -> new RecommendationCheck(check.rule().words(), check.rule().metrics(),
                        check.isPassedBy().test(stock)))
                .toList();
    }

    private boolean passesEveryCheck(ScreenedStock stock) {
        return checksOfTheRule().stream().allMatch(check -> check.isPassedBy().test(stock));
    }

    private List<CheckOfTheRule> checksOfTheRule() {
        List<CheckOfTheRule> checks = new ArrayList<>(thresholdChecks());
        checks.add(targetCheck());
        return checks;
    }

    /** The list's own threshold, each check with its number written from its constant. */
    private List<CheckOfTheRule> thresholdChecks() {
        return switch (recommendationList) {
            case FAST_GROWTH -> List.of(new CheckOfTheRule(
                    new RuleInWords("Gross margin " + wholeNumberOf(LOWEST_GROSS_MARGIN_OF_A_FAST_GROWTH_RECOMMENDATION)
                            + "% or more", List.of("grossMarginPercent")),
                    this::hasHighGrossMargin));
            case SLOW_GROWTH -> List.of(
                    new CheckOfTheRule(new RuleInWords("Sales growth, past 5 years: "
                            + wholeNumberOf(LOWEST_SALES_GROWTH_PAST_5_YEARS_OF_A_SLOW_GROWTH_RECOMMENDATION)
                            + "% or more", List.of("salesGrowthPast5YearsPercent")),
                            this::hasHighSalesGrowthOfThePast5Years),
                    new CheckOfTheRule(new RuleInWords("A forward P/E below the P/E", List.of("pe", "forwardPe")),
                            this::hasForwardPeBelowItsPe));
            case VALUE -> List.of(new CheckOfTheRule(
                    new RuleInWords("P/B up to " + oneDecimalOf(HIGHEST_PRICE_TO_BOOK_OF_A_VALUE_RECOMMENDATION)
                            + ": the price below the book value", List.of("priceToBook")),
                    this::hasLowPriceToBook));
        };
    }

    private CheckOfTheRule targetCheck() {
        return new CheckOfTheRule(
                new RuleInWords("Analysts’ target "
                        + wholeNumberOf(UpsideToTheAnalystsTarget.LEAST_UPSIDE_PERCENT_OF_A_RECOMMENDATION)
                        + "% or more above the price", List.of(UPSIDE_TO_THE_ANALYSTS_TARGET_METRIC)),
                this::hasEnoughUpsideToTheAnalystsTarget);
    }

    /** "70". */
    private String wholeNumberOf(double number) {
        return String.format(Locale.ROOT, "%.0f", number);
    }

    /** "1.0". */
    private String oneDecimalOf(double number) {
        return String.format(Locale.ROOT, "%.1f", number);
    }

    private boolean hasHighGrossMargin(ScreenedStock stock) {
        return stock.grossMarginPercent() != null
                && stock.grossMarginPercent() >= LOWEST_GROSS_MARGIN_OF_A_FAST_GROWTH_RECOMMENDATION;
    }

    private boolean hasLowPriceToBook(ScreenedStock stock) {
        return stock.priceToBook() != null && stock.priceToBook() <= HIGHEST_PRICE_TO_BOOK_OF_A_VALUE_RECOMMENDATION;
    }

    private boolean hasHighSalesGrowthOfThePast5Years(ScreenedStock stock) {
        return stock.salesGrowthPast5YearsPercent() != null
                && stock.salesGrowthPast5YearsPercent() >= LOWEST_SALES_GROWTH_PAST_5_YEARS_OF_A_SLOW_GROWTH_RECOMMENDATION;
    }

    /** Strictly below: a forward P/E equal to the P/E expects no rise of the earnings. */
    private boolean hasForwardPeBelowItsPe(ScreenedStock stock) {
        return stock.forwardPe() != null && stock.pe() != null && stock.forwardPe() < stock.pe();
    }

    private boolean hasEnoughUpsideToTheAnalystsTarget(ScreenedStock stock) {
        return new UpsideToTheAnalystsTarget(stock.price(), stock.analystTargetPrice()).isEnoughForARecommendation();
    }
}
