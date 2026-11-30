package portfolioboss.calculation.recommendations;

import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.RuleInWords;
import portfolioboss.model.recommendations.ScreenedStock;

import java.util.List;
import java.util.Locale;

/**
 * Sorts one of the Recommendations page's three lists — the app's own order, not the source's
 * (RECOMMENDATIONS_FINVIZ_TODO.md, decision 13 and session 2ב, the user's rules):
 * <ul>
 *   <li>Fast growth: the sales growth of the past 5 years, highest first.</li>
 *   <li>Slow growth: the PEG, lowest first; a PEG of 0 or less — earnings expected to fall — goes to the end, with the
 *   stocks without one.</li>
 *   <li>Value: the sales growth of the past 5 years, highest first; a stock whose P/B is above 1.2, or that has none,
 *   leaves the list.</li>
 * </ul>
 * A stock without the figure its list is sorted by stays, at the end: it passed the screen (a company younger than five
 * years has no sales growth of the past 5 years). Stocks with the same figure, and those at the end, are in the order of
 * their symbols. Only the first 40 are kept ({@link #firstStocksOfTheList()}). The list's order only: which stock the page
 * recommends is {@link RecommendationListPicker}'s.
 *
 * @param recommendationList the list
 * @param stocksAsDownloaded its stocks as the source sent them, every one, whatever its P/B
 */
public record RecommendationListSorter(RecommendationList recommendationList, List<ScreenedStock> stocksAsDownloaded) {

    /** A value stock's P/B may be up to this, inclusive (the user's rule: "not above 1.2"). */
    private static final double HIGHEST_PRICE_TO_BOOK_OF_A_VALUE_STOCK = 1.2;
    /**
     * A list keeps its first 40 stocks after the sort (the user's rule, 29.11.2026): the slow growth screen alone passed
     * 453, and nobody reads a stock 300th in a sorted list.
     */
    private static final int MOST_STOCKS_IN_A_LIST = 40;

    /** The list's stocks in its order, without the value stocks the P/B rule leaves out. */
    public List<ScreenedStock> sortedStocks() {
        return stocksAsDownloaded.stream()
                .filter(this::isKeptInTheList)
                .sorted(this::compareByPlaceInTheList)
                .toList();
    }

    /** The first 40 of {@link #sortedStocks()}: the stocks the list keeps — stored, shown and recommended from. */
    public List<ScreenedStock> firstStocksOfTheList() {
        return sortedStocks().stream().limit(MOST_STOCKS_IN_A_LIST).toList();
    }

    /** The order in words, as the list's "?" shows it; the numbers from the constants beside it. */
    public String orderInWords() {
        String keptStocks = " Only the first " + MOST_STOCKS_IN_A_LIST + " are kept.";
        if (recommendationList == RecommendationList.SLOW_GROWTH) {
            return "Sorted by PEG, lowest first; a PEG of 0 or less — earnings expected to fall — and a stock without "
                    + "one at the end." + keptStocks;
        }
        return "Sorted by sales growth over the past 5 years, highest first; a stock without it at the end." + keptStocks;
    }

    /** The name of the {@link ScreenedStock} metric the list is sorted by: the page's arrow on its column. */
    public String sortedByMetric() {
        return recommendationList == RecommendationList.SLOW_GROWTH ? "peg" : "salesGrowthPast5YearsPercent";
    }

    /** Sales growth: the highest first. The PEG: the lowest first. */
    public boolean isSortedFromTheHighest() {
        return recommendationList != RecommendationList.SLOW_GROWTH;
    }

    /**
     * The list's own rule beside its screen's filters: the value list's P/B, which takes a stock off it; {@code null} for
     * the other two, which keep every stock their screen passes.
     */
    public RuleInWords ownRule() {
        if (recommendationList != RecommendationList.VALUE) {
            return null;
        }
        return new RuleInWords("PortfolioBoss’s own rule: a P/B up to "
                + String.format(Locale.ROOT, "%.1f", HIGHEST_PRICE_TO_BOOK_OF_A_VALUE_STOCK), List.of("priceToBook"));
    }

    /** Only a value stock whose P/B is above 1.2, or that has none, leaves its list. */
    private boolean isKeptInTheList(ScreenedStock stock) {
        if (recommendationList != RecommendationList.VALUE) {
            return true;
        }
        return stock.priceToBook() != null && stock.priceToBook() <= HIGHEST_PRICE_TO_BOOK_OF_A_VALUE_STOCK;
    }

    /**
     * The sales growth of the past 5 years, or for slow growth the PEG; {@code null} when the stock has none — and for a
     * PEG of 0 or less, which goes to the end with them.
     */
    private Double figureTheListIsSortedByOrNullWhenItGoesLast(ScreenedStock stock) {
        if (recommendationList == RecommendationList.SLOW_GROWTH) {
            Double peg = stock.peg();
            return peg == null || peg <= 0 ? null : peg;
        }
        return stock.salesGrowthPast5YearsPercent();
    }

    /**
     * Which of two stocks comes first, as Java's sorting asks it: a negative number when the first stock does, a positive
     * one when the second does, 0 for neither. By the list's figure; a stock without it after one with it; two with the
     * same figure, or two without one, by symbol from A to Z.
     */
    private int compareByPlaceInTheList(ScreenedStock firstStock, ScreenedStock secondStock) {
        Double firstFigure = figureTheListIsSortedByOrNullWhenItGoesLast(firstStock);
        Double secondFigure = figureTheListIsSortedByOrNullWhenItGoesLast(secondStock);
        boolean onlyTheFirstHasNoFigure = firstFigure == null && secondFigure != null;
        boolean onlyTheSecondHasNoFigure = firstFigure != null && secondFigure == null;
        if (onlyTheFirstHasNoFigure) {
            return 1;
        }
        if (onlyTheSecondHasNoFigure) {
            return -1;
        }
        boolean bothHaveTheirFigure = firstFigure != null;
        if (bothHaveTheirFigure) {
            int byFigure = isSortedFromTheHighest()
                    ? Double.compare(secondFigure, firstFigure)
                    : Double.compare(firstFigure, secondFigure);
            if (byFigure != 0) {
                return byFigure;
            }
        }
        return firstStock.symbol().compareTo(secondStock.symbol());
    }
}
