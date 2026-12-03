package portfolioboss.sync;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import portfolioboss.db.marketdata.AnalystPriceTargetEntity;
import portfolioboss.db.marketdata.AnalystPriceTargetRepository;
import portfolioboss.db.marketdata.DailyCloseEntity;
import portfolioboss.db.marketdata.DailyCloseRepository;
import portfolioboss.db.marketdata.StockEntity;
import portfolioboss.db.marketdata.StockRepository;
import portfolioboss.db.portfolio.AccountStateEntity;
import portfolioboss.db.portfolio.AccountStateRepository;
import portfolioboss.db.portfolio.HoldingEntity;
import portfolioboss.db.portfolio.HoldingRepository;
import portfolioboss.ib.AnalystPriceTarget;
import portfolioboss.ib.DailyClose;
import portfolioboss.ib.Holding;
import portfolioboss.ib.PortfolioSnapshot;
import portfolioboss.ib.StockContractDetails;
import portfolioboss.ib.TwsReading;
import portfolioboss.model.portfolio.HoldingStatus;
import portfolioboss.sources.Stock;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Brings the database up to date with one snapshot from TWS, once per connection. A holding TWS reported is
 * created or refreshed, its sector and industry from its contract details; an open holding TWS no longer reports is
 * marked closed, never deleted, so the trades entered by hand survive. The daily closes read on the same connection
 * (for the momentum), the holdings' analysts' price targets and their company figures — Finviz's or Finnhub's — are
 * stored with it.
 *
 * <p>Everything happens in one transaction: either the whole snapshot is stored or nothing is.
 */
@Service
public class PortfolioSyncService {

    private final HoldingRepository holdingRepository;
    private final AccountStateRepository accountStateRepository;
    private final DailyCloseRepository dailyCloseRepository;
    private final AnalystPriceTargetRepository analystPriceTargetRepository;
    private final StockRepository stockRepository;

    public PortfolioSyncService(HoldingRepository holdingRepository, AccountStateRepository accountStateRepository,
                                DailyCloseRepository dailyCloseRepository,
                                AnalystPriceTargetRepository analystPriceTargetRepository,
                                StockRepository stockRepository) {
        this.holdingRepository = holdingRepository;
        this.accountStateRepository = accountStateRepository;
        this.dailyCloseRepository = dailyCloseRepository;
        this.analystPriceTargetRepository = analystPriceTargetRepository;
        this.stockRepository = stockRepository;
    }

    /** A sync without daily closes: the ones stored before stay as they are. */
    @Transactional
    public SyncResult sync(PortfolioSnapshot snapshot) {
        return sync(snapshot, Map.of());
    }

    /**
     * A sync without the holdings' contract details, analysts' price targets and company figures: what is stored of
     * them stays as it is.
     *
     * @param dailyCloses by IB contract id — the holdings', SPY's and the listed stocks', as many as IB sent this
     *                    connection
     */
    @Transactional
    public SyncResult sync(PortfolioSnapshot snapshot, Map<Integer, List<DailyClose>> dailyCloses) {
        return sync(new TwsReading(snapshot, dailyCloses), Map.of());
    }

    /**
     * Everything one {@code ./run.sh} connection read, and the holdings' company figures asked for after it.
     *
     * @param reading            the portfolio, the closes, each holding's contract details — its sector —, and the
     *                           analysts' price targets of the holdings and the followed stocks
     * @param companyFiguresByConId by contract id, the company figures of each holding a source answered for
     *                              (MY_HOLDINGS_TODO.md, decision 10); a holding missing from it keeps what was stored
     */
    @Transactional
    public SyncResult sync(TwsReading reading, Map<Integer, Stock> companyFiguresByConId) {
        PortfolioSnapshot snapshot = reading.snapshot();
        String account = snapshot.account();
        Instant syncedAt = snapshot.asOf();
        Set<Integer> reportedConIds = new HashSet<>();
        int addedCount = 0;
        int updatedCount = 0;

        for (Holding holdingFromIb : snapshot.holdings()) {
            reportedConIds.add(holdingFromIb.conId());
            Optional<HoldingEntity> storedHolding =
                    holdingRepository.findByAccountAndConId(account, holdingFromIb.conId());
            HoldingEntity holding;
            if (storedHolding.isPresent()) {
                holding = storedHolding.get();
                holding.refreshFromIb(holdingFromIb, syncedAt);   // Hibernate writes the change at commit
                updatedCount++;
            } else {
                holding = holdingRepository.save(new HoldingEntity(account, holdingFromIb, syncedAt));
                addedCount++;
            }
            StockContractDetails contractDetails = reading.holdingContractDetailsByConId().get(holdingFromIb.conId());
            if (contractDetails != null) {
                holding.refreshSectorAndIndustryFromIb(contractDetails);
            }
        }

        int closedCount = markMissingAsClosed(account, reportedConIds, syncedAt);
        accountStateRepository.save(new AccountStateEntity(snapshot));
        System.out.printf("[db] synced %d holdings (%d new, %d updated, %d closed)%n",
                reportedConIds.size(), addedCount, updatedCount, closedCount);
        storeDailyCloses(reading.dailyCloses());
        storeAnalystPriceTargets(reading.analystPriceTargetsByConId());
        storeCompanyFigures(companyFiguresByConId);
        return new SyncResult(addedCount, updatedCount, closedCount);
    }

    /**
     * A contract a source answered for gets the answer in place of the one stored before; one no source answered for (a
     * failed call, no key, not in USD) keeps its old one, like the closes.
     */
    private void storeCompanyFigures(Map<Integer, Stock> companyFiguresByConId) {
        if (companyFiguresByConId.isEmpty()) {
            return;
        }
        Instant fetchedAt = Instant.now();
        stockRepository.deleteForContracts(companyFiguresByConId.keySet());
        List<StockEntity> rows = new ArrayList<>();
        companyFiguresByConId.forEach(
                (conId, companyFigures) -> rows.add(new StockEntity(conId, companyFigures, fetchedAt)));
        stockRepository.saveAll(rows);
        System.out.printf("[db] stored the company figures of %d holdings%n", rows.size());
    }

    /**
     * A stock whose Dow Jones headlines were read gets their targets in place of the ones stored before — an empty list
     * too: its headlines hold none now. One whose headlines did not come keeps its old ones, like the closes.
     */
    private void storeAnalystPriceTargets(Map<Integer, List<AnalystPriceTarget>> analystPriceTargetsByConId) {
        if (analystPriceTargetsByConId.isEmpty()) {
            return;
        }
        analystPriceTargetRepository.deleteForContracts(analystPriceTargetsByConId.keySet());
        List<AnalystPriceTargetEntity> rows = analystPriceTargetsByConId.entrySet().stream()
                .flatMap(stockTargets -> stockTargets.getValue().stream()
                        .map(analystPriceTarget ->
                                new AnalystPriceTargetEntity(stockTargets.getKey(), analystPriceTarget)))
                .toList();
        analystPriceTargetRepository.saveAll(rows);
        System.out.printf("[db] stored %d analysts' price targets for %d stocks%n",
                rows.size(), analystPriceTargetsByConId.size());
    }

    /**
     * A contract IB sent closes for gets them in place of the ones stored before — IB adjusts past prices for splits,
     * so nothing old is kept. A contract it sent none for (an error, a timeout) keeps its old ones. A date IB sent twice
     * is stored once, the later value: a duplicate would break the table's {@code UNIQUE} constraint and, with it, the
     * whole sync.
     */
    private void storeDailyCloses(Map<Integer, List<DailyClose>> dailyCloses) {
        if (dailyCloses.isEmpty()) {
            return;
        }
        dailyCloseRepository.deleteForContracts(dailyCloses.keySet());
        List<DailyCloseEntity> rows = dailyCloses.entrySet().stream()
                .flatMap(contractCloses -> oneClosePerDate(contractCloses.getValue()).stream()
                        .map(dailyClose -> new DailyCloseEntity(contractCloses.getKey(), dailyClose)))
                .toList();
        dailyCloseRepository.saveAll(rows);
        System.out.printf("[db] stored %d daily closes for %d contracts%n", rows.size(), dailyCloses.size());
    }

    private Collection<DailyClose> oneClosePerDate(List<DailyClose> closes) {
        Map<LocalDate, DailyClose> closeByDate = new TreeMap<>();
        closes.forEach(dailyClose -> closeByDate.put(dailyClose.date(), dailyClose));
        return closeByDate.values();
    }

    /**
     * Closing is reversible: if the holding shows up again it is reopened by {@code refreshFromIb}, so a partial
     * read from IB costs nothing permanent.
     */
    private int markMissingAsClosed(String account, Set<Integer> reportedConIds, Instant syncedAt) {
        int closedCount = 0;
        for (HoldingEntity openHolding : holdingRepository.findByAccountAndStatus(account, HoldingStatus.OPEN)) {
            if (!reportedConIds.contains(openHolding.conId())) {
                openHolding.markClosed(syncedAt);
                closedCount++;
            }
        }
        return closedCount;
    }
}
