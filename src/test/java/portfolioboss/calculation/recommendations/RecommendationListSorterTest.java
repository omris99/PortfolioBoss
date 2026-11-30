package portfolioboss.calculation.recommendations;

import org.junit.jupiter.api.Test;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.RuleInWords;
import portfolioboss.model.recommendations.ScreenedStock;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The order of each of the three lists by the user's rules (RECOMMENDATIONS_FINVIZ_TODO.md, decision 13 and session 2ב),
 * on made-up stocks that differ only in the three figures the rules read: the sales growth of the past 5 years, the PEG
 * and the P/B. The stocks are given out of order, so that the order is the sorter's.
 */
class RecommendationListSorterTest {

    /** The user's example (26.11): the gross margins (55%, 85%, 78%, 90%) count in the pick, never in the order. */
    @Test
    void fastGrowthIsSortedBySalesGrowthOfThePast5YearsHighestFirst() {
        List<String> sortedSymbols = sortedSymbolsOf(RecommendationList.FAST_GROWTH,
                stockOf("CCCC", 40.0, null, null),
                stockOf("AAAA", 60.0, null, null),
                stockOf("DDDD", 25.0, null, null),
                stockOf("BBBB", 45.0, null, null));

        assertThat(sortedSymbols).containsExactly("AAAA", "BBBB", "CCCC", "DDDD");
    }

    /** A company younger than five years passed the screen: it stays, after the ones that have the figure. */
    @Test
    void aStockWithoutTheFigureStaysAtTheEndAndThoseWithoutItAreOrderedBySymbol() {
        List<String> sortedSymbols = sortedSymbolsOf(RecommendationList.FAST_GROWTH,
                stockOf("NEWB", null, null, null),
                stockOf("BBBB", -37.7, null, null),
                stockOf("NEWA", null, null, null),
                stockOf("AAAA", 60.0, null, null));

        assertThat(sortedSymbols).containsExactly("AAAA", "BBBB", "NEWA", "NEWB");
    }

    @Test
    void slowGrowthIsSortedByPegLowestFirst() {
        List<String> sortedSymbols = sortedSymbolsOf(RecommendationList.SLOW_GROWTH,
                stockOf("BBBB", 12.0, 1.5, null),
                stockOf("CCCC", 30.0, 2.3, null),
                stockOf("AAAA", 15.0, 0.8, null));

        assertThat(sortedSymbols).containsExactly("AAAA", "BBBB", "CCCC");
    }

    /** A PEG of 0 or less — earnings expected to fall — is not "the lowest": it goes last, with the stocks without one. */
    @Test
    void aPegOfZeroOrLessGoesToTheEndWithTheStocksWithoutOne() {
        List<String> sortedSymbols = sortedSymbolsOf(RecommendationList.SLOW_GROWTH,
                stockOf("CCCC", 12.0, -2.0, null),
                stockOf("ZERO", 12.0, 0.0, null),
                stockOf("BBBB", 12.0, 1.5, null),
                stockOf("NONE", 12.0, null, null),
                stockOf("AAAA", 12.0, 0.8, null));

        assertThat(sortedSymbols).containsExactly("AAAA", "BBBB", "CCCC", "NONE", "ZERO");
    }

    /** "Not above 1.2": 1.2 itself stays; a stock without a P/B can't be shown to be under it, and leaves too. */
    @Test
    void valueLeavesOutAPriceToBookAbove1Point2AndAStockWithoutOne() {
        List<String> sortedSymbols = sortedSymbolsOf(RecommendationList.VALUE,
                stockOf("ATLI", 10.0, null, 1.2),
                stockOf("ABOV", 20.0, null, 1.21),
                stockOf("NOPB", 30.0, null, null),
                stockOf("LOWB", 8.0, null, 0.8));

        assertThat(sortedSymbols).containsExactly("ATLI", "LOWB");
    }

    @Test
    void valueIsSortedBySalesGrowthOfThePast5YearsHighestFirst() {
        List<String> sortedSymbols = sortedSymbolsOf(RecommendationList.VALUE,
                stockOf("BBBB", 8.0, null, 1.0),
                stockOf("CCCC", 5.0, null, 1.0),
                stockOf("AAAA", 15.0, null, 1.0));

        assertThat(sortedSymbols).containsExactly("AAAA", "BBBB", "CCCC");
    }

    @Test
    void stocksWithTheSameFigureAreOrderedBySymbol() {
        List<String> sortedSymbols = sortedSymbolsOf(RecommendationList.FAST_GROWTH,
                stockOf("MMMM", 20.0, null, null),
                stockOf("ZZZZ", 30.0, null, null),
                stockOf("AAAA", 20.0, null, null));

        assertThat(sortedSymbols).containsExactly("ZZZZ", "AAAA", "MMMM");
    }

    /** The 1.2 is the value list's rule only: a growth stock is often far above its book value. */
    @Test
    void aHighPriceToBookTakesNoStockOutOfTheGrowthLists() {
        ScreenedStock highPriceToBook = stockOf("HIPB", 40.0, 1.5, 18.35);
        ScreenedStock noPriceToBook = stockOf("NOPB", 30.0, 1.8, null);

        assertThat(sortedSymbolsOf(RecommendationList.FAST_GROWTH, highPriceToBook, noPriceToBook))
                .containsExactly("HIPB", "NOPB");
        assertThat(sortedSymbolsOf(RecommendationList.SLOW_GROWTH, highPriceToBook, noPriceToBook))
                .containsExactly("HIPB", "NOPB");
    }

    /** The user's rule of 29.11.2026: a list keeps its first 40 after the sort — here the 40 highest of 45. */
    @Test
    void aListKeepsItsFirst40StocksAfterTheSort() {
        List<ScreenedStock> stocksAsDownloaded = IntStream.rangeClosed(1, 45)
                .mapToObj(number -> stockOf("S%02d".formatted(number), (double) number, null, null))
                .toList();

        List<ScreenedStock> firstStocks =
                new RecommendationListSorter(RecommendationList.FAST_GROWTH, stocksAsDownloaded).firstStocksOfTheList();

        assertThat(firstStocks).hasSize(40);
        assertThat(firstStocks.getFirst().symbol()).isEqualTo("S45");
        assertThat(firstStocks.getLast().symbol()).isEqualTo("S06");
    }

    // ── the order in words (session 3ג) ─────────────────────────────────────────────────────────────

    /** The list's "?" and the arrow on its column: what it is sorted by, which way, and the 40 from the constant. */
    @Test
    void eachListSaysWhatItIsSortedByAndWhichWay() {
        RecommendationListSorter slowGrowth = new RecommendationListSorter(RecommendationList.SLOW_GROWTH, List.of());
        RecommendationListSorter value = new RecommendationListSorter(RecommendationList.VALUE, List.of());

        assertThat(slowGrowth.sortedByMetric()).isEqualTo("peg");
        assertThat(slowGrowth.isSortedFromTheHighest()).isFalse();
        assertThat(slowGrowth.orderInWords()).startsWith("Sorted by PEG, lowest first").endsWith(
                "Only the first 40 are kept.");
        assertThat(value.sortedByMetric()).isEqualTo("salesGrowthPast5YearsPercent");
        assertThat(value.isSortedFromTheHighest()).isTrue();
    }

    /** Only the value list has a rule of its own beside its screen, the P/B that takes a stock off it. */
    @Test
    void onlyTheValueListHasARuleOfItsOwn() {
        assertThat(new RecommendationListSorter(RecommendationList.VALUE, List.of()).ownRule()).isEqualTo(
                new RuleInWords("PortfolioBoss’s own rule: a P/B up to 1.2", List.of("priceToBook")));
        assertThat(new RecommendationListSorter(RecommendationList.FAST_GROWTH, List.of()).ownRule()).isNull();
        assertThat(new RecommendationListSorter(RecommendationList.SLOW_GROWTH, List.of()).ownRule()).isNull();
    }

    private List<String> sortedSymbolsOf(RecommendationList recommendationList, ScreenedStock... stocksAsDownloaded) {
        return new RecommendationListSorter(recommendationList, List.of(stocksAsDownloaded)).sortedStocks().stream()
                .map(ScreenedStock::symbol)
                .toList();
    }

    /** A made-up stock: only its symbol and the three figures the rules read differ from one to another. */
    private ScreenedStock stockOf(String symbol, Double salesGrowthPast5YearsPercent, Double peg, Double priceToBook) {
        return new ScreenedStock(symbol, symbol + " Inc", "Technology", "Software", "USA", 5230.40, 82.15, 34.10, 28.40,
                peg, 6.10, priceToBook, 30.20, 12.50, salesGrowthPast5YearsPercent, 9.40, 71.20, 22.10, 15.30, 0.42,
                null, 95.00, 1.80);
    }
}
