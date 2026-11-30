package portfolioboss.calculation.recommendations;

import org.junit.jupiter.api.Test;
import portfolioboss.model.recommendations.RecommendationCheck;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.RuleInWords;
import portfolioboss.model.recommendations.ScreenedStock;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The recommendations of each list by the user's rules of 29.11.2026 (RECOMMENDATIONS_FINVIZ_TODO.md, session 3), on
 * made-up stocks given already in the list's order: each threshold at its limit, the analysts' target, a figure missing,
 * and three at most. Every stock's price is 100, so its target is its upside plus 100.
 */
class RecommendationListPickerTest {

    private static final double TARGET_30_PERCENT_ABOVE = 130.0;

    /** The user's example of 26.11: AAAA's margin is too low, so the first recommendation is BBBB. */
    @Test
    void fastGrowthRecommendsTheFirstWithAGrossMarginOf70PercentOrMore() {
        List<String> recommended = recommendedSymbolsOf(RecommendationList.FAST_GROWTH,
                fastGrowthStockOf("AAAA", 55.0, TARGET_30_PERCENT_ABOVE),
                fastGrowthStockOf("BBBB", 85.0, TARGET_30_PERCENT_ABOVE),
                fastGrowthStockOf("CCCC", 78.0, TARGET_30_PERCENT_ABOVE));

        assertThat(recommended).containsExactly("BBBB", "CCCC");
    }

    @Test
    void aGrossMarginOfExactly70PercentIsEnoughAnd69Point9IsNot() {
        List<String> recommended = recommendedSymbolsOf(RecommendationList.FAST_GROWTH,
                fastGrowthStockOf("LOWR", 69.9, TARGET_30_PERCENT_ABOVE),
                fastGrowthStockOf("AT70", 70.0, TARGET_30_PERCENT_ABOVE));

        assertThat(recommended).containsExactly("AT70");
    }

    /** The same rule in every list: exactly 15% above the price is enough, 14.9% is not, and no target is not. */
    @Test
    void aRecommendationNeedsTheAnalystsTargetAtLeast15PercentAboveThePrice() {
        List<String> recommended = recommendedSymbolsOf(RecommendationList.FAST_GROWTH,
                fastGrowthStockOf("NOTG", 90.0, null),
                fastGrowthStockOf("T149", 90.0, 114.9),
                fastGrowthStockOf("T150", 90.0, 115.0));

        assertThat(recommended).containsExactly("T150");
    }

    @Test
    void slowGrowthNeedsSalesGrowthOfThePast5YearsOf30PercentOrMoreAndAForwardPeBelowThePe() {
        List<String> recommended = recommendedSymbolsOf(RecommendationList.SLOW_GROWTH,
                slowGrowthStockOf("S299", 29.9, 20.0, 18.0),
                slowGrowthStockOf("S300", 30.0, 20.0, 18.0),
                slowGrowthStockOf("SAME", 45.0, 20.0, 20.0),
                slowGrowthStockOf("HIGH", 45.0, 20.0, 22.0),
                slowGrowthStockOf("NOPE", 45.0, null, 18.0));

        assertThat(recommended).containsExactly("S300");
    }

    @Test
    void valueRecommendsAPriceToBookUpTo1Point0() {
        List<String> recommended = recommendedSymbolsOf(RecommendationList.VALUE,
                valueStockOf("B101", 1.01),
                valueStockOf("B100", 1.0),
                valueStockOf("NOPB", null),
                valueStockOf("B079", 0.79));

        assertThat(recommended).containsExactly("B100", "B079");
    }

    @Test
    void atMostThreeAreRecommendedInTheListsOrder() {
        List<String> recommended = recommendedSymbolsOf(RecommendationList.VALUE,
                valueStockOf("FRST", 0.9),
                valueStockOf("SCND", 0.9),
                valueStockOf("THRD", 0.9),
                valueStockOf("FRTH", 0.9));

        assertThat(recommended).containsExactly("FRST", "SCND", "THRD");
    }

    @Test
    void noStockPassingRecommendsNothing() {
        assertThat(recommendedSymbolsOf(RecommendationList.VALUE, valueStockOf("B150", 1.5))).isEmpty();
    }

    // ── the rule in words, and checked on one stock (session 3ג) ──────────────────────────────────

    /** The numbers come from the constants: a threshold changed there is changed in the words too. */
    @Test
    void eachListsRuleIsWrittenWithItsNumbersAndTheMetricsItChecks() {
        assertThat(ruleOf(RecommendationList.FAST_GROWTH)).containsExactly(
                new RuleInWords("Gross margin 70% or more", List.of("grossMarginPercent")),
                new RuleInWords("Analysts’ target 15% or more above the price",
                        List.of("upsideToTheAnalystsTargetPercent")));
        assertThat(ruleOf(RecommendationList.SLOW_GROWTH)).extracting(RuleInWords::words).containsExactly(
                "Sales growth, past 5 years: 30% or more", "A forward P/E below the P/E",
                "Analysts’ target 15% or more above the price");
        assertThat(ruleOf(RecommendationList.SLOW_GROWTH).get(1).metrics()).containsExactly("pe", "forwardPe");
        assertThat(ruleOf(RecommendationList.VALUE)).extracting(RuleInWords::words).containsExactly(
                "P/B up to 1.0: the price below the book value", "Analysts’ target 15% or more above the price");
    }

    /** HLDR of the drawing: its sales growth and its target fail, its forward P/E passes. */
    @Test
    void eachCheckOnAStockSaysWhetherItPasses() {
        ScreenedStock stock = stockOf("HLDR", 40.0, 16.3, 14.1, 12.9, 1.5, 112.9);

        List<RecommendationCheck> checks =
                new RecommendationListPicker(RecommendationList.SLOW_GROWTH, List.of(stock)).checksOf(stock);

        assertThat(checks).extracting(RecommendationCheck::words, RecommendationCheck::passes).containsExactly(
                tuple("Sales growth, past 5 years: 30% or more", false),
                tuple("A forward P/E below the P/E", true),
                tuple("Analysts’ target 15% or more above the price", false));
    }

    /** A missing metric fails its check, as it fails the recommendation. */
    @Test
    void aMissingMetricFailsItsCheck() {
        ScreenedStock stock = valueStockOf("NOPB", null);

        assertThat(new RecommendationListPicker(RecommendationList.VALUE, List.of(stock)).checksOf(stock))
                .extracting(RecommendationCheck::passes).containsExactly(false, true);
    }

    private List<RuleInWords> ruleOf(RecommendationList recommendationList) {
        return new RecommendationListPicker(recommendationList, List.of()).ruleInWords();
    }

    private List<String> recommendedSymbolsOf(RecommendationList recommendationList, ScreenedStock... firstStocks) {
        return new RecommendationListPicker(recommendationList, List.of(firstStocks)).recommendedStocks().stream()
                .map(ScreenedStock::symbol)
                .toList();
    }

    private ScreenedStock fastGrowthStockOf(String symbol, Double grossMarginPercent, Double analystTargetPrice) {
        return stockOf(symbol, grossMarginPercent, 40.0, 60.0, 50.0, 1.5, analystTargetPrice);
    }

    private ScreenedStock slowGrowthStockOf(String symbol, Double salesGrowthPast5YearsPercent, Double pe,
                                            Double forwardPe) {
        return stockOf(symbol, 40.0, salesGrowthPast5YearsPercent, pe, forwardPe, 1.5, TARGET_30_PERCENT_ABOVE);
    }

    private ScreenedStock valueStockOf(String symbol, Double priceToBook) {
        return stockOf(symbol, 40.0, 10.0, 12.0, 10.0, priceToBook, TARGET_30_PERCENT_ABOVE);
    }

    /** A made-up stock at a price of 100: only the figures the rules read differ from one to another. */
    private ScreenedStock stockOf(String symbol, Double grossMarginPercent, Double salesGrowthPast5YearsPercent,
                                  Double pe, Double forwardPe, Double priceToBook, Double analystTargetPrice) {
        return new ScreenedStock(symbol, symbol + " Inc", "Technology", "Software", "USA", 5230.40, 100.0, pe,
                forwardPe, 1.2, 6.10, priceToBook, 30.20, 12.50, salesGrowthPast5YearsPercent, 9.40,
                grossMarginPercent, 22.10, 15.30, 0.42, null, analystTargetPrice, 1.80);
    }
}
