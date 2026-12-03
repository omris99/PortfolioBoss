package portfolioboss.ib;

import java.util.List;
import java.util.Map;

/**
 * What one {@code ./run.sh} connection read: the portfolio, the daily closes of its holdings, of SPY and of the stocks
 * asked for by contract or by symbol, the holdings' contract details (MY_HOLDINGS_TODO.md, session 2), the analysts'
 * price targets of the holdings and the followed stocks (RECOMMENDATIONS_FINVIZ_TODO.md, session 5), and the contracts
 * of the stocks asked for by symbol (RECOMMENDATIONS_FINVIZ_TODO.md, session 2).
 *
 * @param holdingContractDetailsByConId by contract id, the contract details of each holding they came for: its sector
 *                                      (decision 11) and the name its headlines are read with
 * @param analystPriceTargetsByConId    by contract id, the price targets in each stock's Dow Jones headlines — a
 *                                      holding's or a followed stock's —, an empty list when its headlines hold none; a
 *                                      stock whose headlines did not come is missing, and keeps the targets stored
 *                                      before
 * @param conIdsFoundBySymbol           by symbol, the contract found on a US stock exchange for each stock asked for by
 *                                      its symbol; a symbol not found is missing. Empty when none was asked
 */
public record TwsReading(PortfolioSnapshot snapshot, Map<Integer, List<DailyClose>> dailyCloses,
                         Map<Integer, StockContractDetails> holdingContractDetailsByConId,
                         Map<Integer, List<AnalystPriceTarget>> analystPriceTargetsByConId,
                         Map<String, Integer> conIdsFoundBySymbol) {

    /** Without the contracts of stocks asked for by symbol: none was asked. */
    public TwsReading(PortfolioSnapshot snapshot, Map<Integer, List<DailyClose>> dailyCloses,
                      Map<Integer, StockContractDetails> holdingContractDetailsByConId,
                      Map<Integer, List<AnalystPriceTarget>> analystPriceTargetsByConId) {
        this(snapshot, dailyCloses, holdingContractDetailsByConId, analystPriceTargetsByConId, Map.of());
    }

    /** Without the holdings' contract details and targets: what is stored before stays as it is. */
    public TwsReading(PortfolioSnapshot snapshot, Map<Integer, List<DailyClose>> dailyCloses) {
        this(snapshot, dailyCloses, Map.of(), Map.of());
    }
}
