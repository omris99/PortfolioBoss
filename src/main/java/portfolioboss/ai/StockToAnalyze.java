package portfolioboss.ai;

/**
 * Everything Claude is told about a holding (AI_ANALYSIS_TODO.md, decision 8): never a quantity, a cost, an investor or
 * the account number — {@link StockAnalyzer} gets nothing else to tell.
 *
 * @param marketPrice IB's last price; {@code null} when IB did not report one
 */
public record StockToAnalyze(String symbol, String currency, Double marketPrice) {

    private static final String US_DOLLAR = "USD";

    /**
     * Only a stock in dollars is asked of a news source that knows US stocks alone (RECOMMENDATIONS_FINVIZ_TODO.md,
     * session 4): on a foreign exchange IB's symbol may be another company's in the US (MY_HOLDINGS_TODO.md, decision 10).
     */
    public boolean isInUsDollars() {
        return US_DOLLAR.equals(currency);
    }
}
