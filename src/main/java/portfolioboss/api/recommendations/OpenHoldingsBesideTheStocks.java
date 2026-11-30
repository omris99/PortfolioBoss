package portfolioboss.api.recommendations;

import org.springframework.stereotype.Component;
import portfolioboss.api.recommendations.response.CorrelationResponse;
import portfolioboss.calculation.marketdata.DailyClosesWithSpy;
import portfolioboss.calculation.recommendations.ReturnsCorrelation;
import portfolioboss.calculation.splits.StoredStockSplits;
import portfolioboss.db.investors.InvestorRepository;
import portfolioboss.db.portfolio.AccountStateRepository;
import portfolioboss.db.portfolio.HoldingEntity;
import portfolioboss.db.portfolio.HoldingRepository;
import portfolioboss.db.splits.StockSplitRepository;
import portfolioboss.ib.DailyClose;
import portfolioboss.model.portfolio.HoldingStatus;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The account's open holdings beside the stocks of the Recommendations page — the old page's scanned stocks and the
 * Finviz lists' stocks alike: who holds each stock already, and the holdings it moves with most. Read inside the
 * caller's read-only transaction: with {@code open-in-view=false} the holdings' trades can be read only there.
 */
@Component
public class OpenHoldingsBesideTheStocks {

    /** The open holdings a stock moves with most, shown next to it. */
    private static final int MOST_CORRELATIONS_SHOWN = 3;

    private final AccountStateRepository accountStateRepository;
    private final HoldingRepository holdingRepository;
    private final InvestorRepository investorRepository;
    private final StockSplitRepository stockSplitRepository;

    public OpenHoldingsBesideTheStocks(AccountStateRepository accountStateRepository,
                                       HoldingRepository holdingRepository, InvestorRepository investorRepository,
                                       StockSplitRepository stockSplitRepository) {
        this.accountStateRepository = accountStateRepository;
        this.holdingRepository = holdingRepository;
        this.investorRepository = investorRepository;
        this.stockSplitRepository = stockSplitRepository;
    }

    /** The open holdings of the account the last sync read, with their trades; none before the first sync. */
    public List<HoldingEntity> openHoldings() {
        return accountStateRepository.findFirstByOrderByAsOfDesc()
                .map(accountState -> holdingRepository.findByAccountOrderById(accountState.account()))
                .orElse(List.of())
                .stream()
                .filter(holding -> holding.status() == HoldingStatus.OPEN)
                .toList();
    }

    /**
     * The investors who hold some of each open holding, by its contract id — from its trades after its splits, as the
     * investors' cards count them.
     */
    public Map<Integer, List<Long>> investorIdsHoldingEachContract(List<HoldingEntity> openHoldings) {
        long accountOwnerId = investorRepository.accountOwner().id();
        StoredStockSplits stockSplits = stockSplitRepository.storedStockSplits();
        Map<Integer, List<Long>> investorIdsByConId = new HashMap<>();
        for (HoldingEntity holding : openHoldings) {
            Set<Long> investorIds = holding.toPositionTrades(stockSplits).partsByInvestor(accountOwnerId).keySet();
            investorIdsByConId.put(holding.conId(), List.copyOf(investorIds));
        }
        return investorIdsByConId;
    }

    /**
     * The open holdings the stock moves with most, highest first — not the stock itself when it is one of them.
     *
     * @param dailyCloses the stored closes of the stock and of every open holding
     */
    public List<CorrelationResponse> correlationsWithHoldings(int conId, List<HoldingEntity> openHoldings,
                                                              DailyClosesWithSpy dailyCloses) {
        List<DailyClose> closesOfTheStock = dailyCloses.closesOf(conId);
        Comparator<CorrelationResponse> highestFirst =
                Comparator.comparingDouble(CorrelationResponse::coefficient).reversed();
        return openHoldings.stream()
                .filter(holding -> holding.conId() != conId)
                .map(holding -> correlationResponseOf(holding, new ReturnsCorrelation(closesOfTheStock,
                        dailyCloses.closesOf(holding.conId()))))
                .filter(Objects::nonNull)
                .sorted(highestFirst)
                .limit(MOST_CORRELATIONS_SHOWN)
                .toList();
    }

    /** {@code null} when there is no coefficient: too few shared dates, or a price that never moved. */
    private CorrelationResponse correlationResponseOf(HoldingEntity holding, ReturnsCorrelation correlation) {
        Double coefficient = correlation.coefficient();
        if (coefficient == null) {
            return null;
        }
        return new CorrelationResponse(holding.id(), holding.symbol(), coefficient, correlation.movesTogether());
    }
}
