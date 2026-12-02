package portfolioboss.sources;

/**
 * The socket of the news (RECOMMENDATIONS_FINVIZ_TODO.md, session 4): the month's news of each stock, which Claude reads
 * in the analysis. Finviz first ({@code finviz.FinvizNews}, {@code @Order(1)}: its headlines are tagged by the stock),
 * then Tavily ({@code ai.TavilyNews}, {@code @Order(2)}: a search, only the results that name the stock). Only the
 * symbols leave the app. Outside the Recommendations lists nothing may require Finviz (the user's rule, 30.11.2026):
 * without its token, or when it fails, every stock's news is Tavily's.
 */
public interface NewsSource extends StockDataSource<SearchResults> {

    /**
     * Whether a stock outside the US can be asked about. On a foreign exchange IB's symbol is not the US one and may be
     * another company's there (MY_HOLDINGS_TODO.md, decision 10), so a stock not in dollars is asked only of the sources
     * that answer {@code true} — and the analysis never names a source.
     */
    boolean knowsStocksOutsideTheUs();
}
