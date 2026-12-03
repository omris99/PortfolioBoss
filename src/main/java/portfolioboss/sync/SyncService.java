package portfolioboss.sync;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import portfolioboss.exceptions.TwsBusyException;
import portfolioboss.exceptions.TwsUnavailableException;
import portfolioboss.followedstocks.FollowedStocksSyncService;
import portfolioboss.followedstocks.FollowedStocksToRead;
import portfolioboss.ib.Holding;
import portfolioboss.ib.PortfolioSnapshot;
import portfolioboss.ib.TwsReader;
import portfolioboss.ib.TwsReading;
import portfolioboss.recommendationlists.ListedStocksToRead;
import portfolioboss.recommendationlists.RecommendationListsDownloadService;
import portfolioboss.sources.CompanyFiguresSource;
import portfolioboss.sources.SourcesInOrder;
import portfolioboss.sources.Stock;
import portfolioboss.sources.finnhub.NextEarningsDateFromFinnhub;
import portfolioboss.tax.CapitalGainsTaxService;
import portfolioboss.tax.FlexDownloadService;
import portfolioboss.tax.SettlementDayRatesService;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One sync from TWS, the same for its two callers — {@code ./run.sh}'s startup and the Sync now button
 * (MY_HOLDINGS_TODO.md, session 5א): the Recommendations page's lists from Finviz once a trading day
 * ({@link RecommendationListsDownloadService}, RECOMMENDATIONS_FINVIZ_TODO.md, session 2) — before TWS, so that the same
 * connection finds their stocks —, and the followed stocks' figures once a trading day ({@link FollowedStocksSyncService},
 * session 5), then the reading from TWS through {@link TwsReader} — the portfolio, the holdings' contract details, the
 * Dow Jones targets of the holdings and the followed stocks, the contracts of the lists' and the followed stocks'
 * symbols, the daily closes —, then the
 * company figures of the holdings in dollars (Finviz first, then Finnhub: RECOMMENDATIONS_FINVIZ_TODO.md, decision 9),
 * then all of it stored in one transaction
 * ({@link PortfolioSyncService}), then the contracts found for the lists' stocks, then a {@link PortfolioSyncedEvent} for
 * whoever reacts to a sync — the alerts, which then see the lists' recommendations with their contracts
 * (RECOMMENDATIONS_FINVIZ_TODO.md, session 3ב) —, then the days of IB's Flex reports not stored yet ({@link FlexDownloadService}, CAPITAL_GAINS_TAX_TODO.md, session 1), then
 * the splits they brought ({@link StockSplitDetectionService}, STOCK_SPLITS_TODO.md), then the Bank of Israel's dollar
 * rates of the settlement days that have none yet ({@link SettlementDayRatesService},
 * session 2), and last the capital gains tax they make, printed ({@link CapitalGainsTaxService}, session 3).
 *
 * <p>Not {@code @Transactional}: reading TWS, asking for the company figures, waiting for IB to prepare a Flex report and
 * asking the Bank of Israel take seconds, and no database connection should wait on them. Each store is a transaction of
 * its own.
 */
@Service
public class SyncService {

    /**
     * The company figures are asked for only about holdings in dollars: on a foreign exchange IB's symbol is not
     * Finviz's or Finnhub's, and may belong to another, American company (MY_HOLDINGS_TODO.md, decision 10).
     */
    private static final String US_DOLLAR = "USD";

    private final TwsReader twsReader;
    private final PortfolioSyncService portfolioSyncService;
    private final SourcesInOrder<Stock> companyFigures;
    private final NextEarningsDateFromFinnhub nextEarningsDateFromFinnhub;
    private final ApplicationEventPublisher eventPublisher;
    private final FlexDownloadService flexDownloadService;
    private final SettlementDayRatesService settlementDayRatesService;
    private final CapitalGainsTaxService capitalGainsTaxService;
    private final StockSplitDetectionService stockSplitDetectionService;
    private final RecommendationListsDownloadService recommendationListsDownloadService;
    private final FollowedStocksSyncService followedStocksSyncService;

    /**
     * @param companyFiguresSources every source of the company figures, in their {@code @Order} — Spring hands them so
     */
    public SyncService(TwsReader twsReader, PortfolioSyncService portfolioSyncService,
                       List<CompanyFiguresSource> companyFiguresSources,
                       NextEarningsDateFromFinnhub nextEarningsDateFromFinnhub,
                       ApplicationEventPublisher eventPublisher, FlexDownloadService flexDownloadService,
                       SettlementDayRatesService settlementDayRatesService,
                       CapitalGainsTaxService capitalGainsTaxService,
                       StockSplitDetectionService stockSplitDetectionService,
                       RecommendationListsDownloadService recommendationListsDownloadService,
                       FollowedStocksSyncService followedStocksSyncService) {
        this.twsReader = twsReader;
        this.portfolioSyncService = portfolioSyncService;
        this.companyFigures = new SourcesInOrder<>("company figures", companyFiguresSources);
        this.nextEarningsDateFromFinnhub = nextEarningsDateFromFinnhub;
        this.eventPublisher = eventPublisher;
        this.flexDownloadService = flexDownloadService;
        this.settlementDayRatesService = settlementDayRatesService;
        this.capitalGainsTaxService = capitalGainsTaxService;
        this.stockSplitDetectionService = stockSplitDetectionService;
        this.recommendationListsDownloadService = recommendationListsDownloadService;
        this.followedStocksSyncService = followedStocksSyncService;
    }

    /**
     * {@code ./run.sh}'s startup. Waits for a reading already running to end. When TWS can't be read, says so and stores
     * nothing from IB — only the splits in the Flex reports stored before, if any is new: the API serves whatever the
     * last sync stored. A database failure of the sync is thrown — the startup exits on it.
     */
    public void syncAtStartup() throws InterruptedException {
        Instant now = Instant.now();
        ListedStocksToRead listedStocksToRead = downloadTheListsWhenDue(now);
        FollowedStocksToRead followedStocksToRead = refreshTheFollowedStocksWhenDue(now);
        TwsReading reading = twsReader.readPortfolio(symbolsToFindOf(listedStocksToRead, followedStocksToRead),
                conIdsToReadClosesOf(listedStocksToRead, followedStocksToRead), followedStocksToRead.conIdsToRead());
        if (reading == null) {
            // TwsReader already printed why.
            System.out.println("[db] TWS unreachable; serving the portfolio from the last sync, if any");
            storeNewStockSplits();
            return;
        }
        storeWithCompanyFigures(reading);
        storeTheContractsOfTheListedStocks(listedStocksToRead, reading);
        storeTheContractsOfTheFollowedStocks(reading);
        announceTheStoredSync();
        downloadMissingFlexReports(reading.snapshot());
        storeNewStockSplits();
        downloadMissingDollarRates(reading.snapshot());
        printCapitalGainsTax();
    }

    /**
     * The Sync now button: what the startup reads, without restarting the app.
     *
     * @return the portfolio IB sent, as now stored
     * @throws TwsBusyException        while another reading from TWS runs
     * @throws TwsUnavailableException when TWS can't be read
     */
    public PortfolioSnapshot syncNow() throws InterruptedException {
        Instant now = Instant.now();
        ListedStocksToRead listedStocksToRead = downloadTheListsWhenDue(now);
        FollowedStocksToRead followedStocksToRead = refreshTheFollowedStocksWhenDue(now);
        TwsReading reading = twsReader.readPortfolioUnlessBusy(symbolsToFindOf(listedStocksToRead, followedStocksToRead),
                conIdsToReadClosesOf(listedStocksToRead, followedStocksToRead), followedStocksToRead.conIdsToRead());
        storeWithCompanyFigures(reading);
        storeTheContractsOfTheListedStocks(listedStocksToRead, reading);
        storeTheContractsOfTheFollowedStocks(reading);
        announceTheStoredSync();
        downloadMissingFlexReports(reading.snapshot());
        storeNewStockSplits();
        downloadMissingDollarRates(reading.snapshot());
        printCapitalGainsTax();
        return reading.snapshot();
    }

    /**
     * Before TWS: the lists from Finviz when a download is due — never failing the sync —, then what the reading asks IB
     * for them: the symbols without a contract on every sync, and the closes once a trading day, Finviz connected or not.
     */
    private ListedStocksToRead downloadTheListsWhenDue(Instant now) {
        recommendationListsDownloadService.downloadWhenDue(now);
        return recommendationListsDownloadService.listedStocksToRead(now);
    }

    /**
     * After the lists' download, whose rows it takes: the followed stocks' figures and next report once a trading day —
     * never failing the sync —, then what the reading asks IB for them, on every sync (RECOMMENDATIONS_FINVIZ_TODO.md,
     * session 5).
     */
    private FollowedStocksToRead refreshTheFollowedStocksWhenDue(Instant now) {
        followedStocksSyncService.refreshWhenDue(now);
        return followedStocksSyncService.followedStocksToRead();
    }

    /** The lists' symbols without a contract and the followed stocks', each once. */
    private List<String> symbolsToFindOf(ListedStocksToRead listedStocksToRead,
                                         FollowedStocksToRead followedStocksToRead) {
        Set<String> symbolsToFind = new LinkedHashSet<>(listedStocksToRead.symbolsToFind());
        symbolsToFind.addAll(followedStocksToRead.symbolsToFind());
        return List.copyOf(symbolsToFind);
    }

    /** The lists' contracts when their closes are due, and the followed stocks' on every sync, each once. */
    private List<Integer> conIdsToReadClosesOf(ListedStocksToRead listedStocksToRead,
                                               FollowedStocksToRead followedStocksToRead) {
        Set<Integer> conIds = new LinkedHashSet<>(listedStocksToRead.conIdsToReadClosesOf());
        conIds.addAll(followedStocksToRead.conIdsToRead());
        return List.copyOf(conIds);
    }

    /**
     * After the store: the contracts found for the followed stocks' symbols. A failure is printed and the sync goes on:
     * the next sync asks for the symbols again.
     */
    private void storeTheContractsOfTheFollowedStocks(TwsReading reading) {
        try {
            followedStocksSyncService.storeContractsFound(reading.conIdsFoundBySymbol());
        } catch (RuntimeException e) {
            System.err.println("[db error] could not store the contracts of the followed stocks: " + e.getMessage());
        }
    }

    /**
     * After the store, which holds their closes: the contracts found for the lists' symbols, and when their closes were
     * read. A failure is printed and the sync, already stored, goes on: the next sync asks for the symbols again, and
     * reads the closes again when they were due.
     */
    private void storeTheContractsOfTheListedStocks(ListedStocksToRead listedStocksRead, TwsReading reading) {
        try {
            recommendationListsDownloadService.storeContractsFound(listedStocksRead, reading.conIdsFoundBySymbol(),
                    reading.snapshot().asOf());
        } catch (RuntimeException e) {
            System.err.println("[db error] could not store the contracts of the lists' stocks: " + e.getMessage());
        }
    }

    /** After the connection to TWS has closed: the company figures, then everything stored together. */
    private void storeWithCompanyFigures(TwsReading reading) {
        portfolioSyncService.sync(reading, readCompanyFiguresOfHoldings(reading.snapshot()));
    }

    /**
     * The news that a sync is stored — the alerts are checked on it ({@link PortfolioSyncedEvent}). After the contracts
     * of the lists' stocks, so that a stock that became a recommendation in this sync's download has its contract, and
     * with it its alert, in this very sync.
     */
    private void announceTheStoredSync() {
        eventPublisher.publishEvent(new PortfolioSyncedEvent());
    }

    /**
     * The days of IB's Flex reports not stored yet, up to the sync's day ({@link FlexDownloadService}). After the store
     * and the alerts: a day's first sync waits for IB to prepare a report, and nothing before it needs one. A failure
     * here never fails the sync — {@code FlexDownloadService} prints it.
     */
    private void downloadMissingFlexReports(PortfolioSnapshot snapshot) throws InterruptedException {
        flexDownloadService.downloadWhatIsMissing(syncDateOf(snapshot));
    }

    /**
     * The splits the Flex reports brought, stored once ({@link StockSplitDetectionService}) — after the reports, and
     * before the tax that is translated by them. A failure is printed and the sync, already stored, goes on: the next
     * sync tries again.
     */
    private void storeNewStockSplits() {
        try {
            stockSplitDetectionService.storeNewSplits();
        } catch (RuntimeException e) {
            System.err.println("[db error] could not store the stock splits: " + e.getMessage());
        }
    }

    /**
     * The Bank of Israel's dollar rates of the settlement days that have none yet, up to the sync's day
     * ({@link SettlementDayRatesService}). After the Flex reports: they bring the account's settlement days. A failure
     * here never fails the sync — it is printed as {@code [exchangerates error]}.
     */
    private void downloadMissingDollarRates(PortfolioSnapshot snapshot) {
        settlementDayRatesService.downloadMissingDollarRates(syncDateOf(snapshot));
    }

    /**
     * The capital gains tax of every year, and our FIFO against IB's, in the console ({@link CapitalGainsTaxService}) —
     * after the Flex reports and the rates it is computed from. Like the alerts, a failure is printed and the sync, already
     * stored, goes on.
     */
    private void printCapitalGainsTax() {
        try {
            capitalGainsTaxService.printCapitalGainsTax();
        } catch (RuntimeException e) {
            System.err.println("[tax error] could not compute the capital gains tax: " + e.getMessage());
        }
    }

    /**
     * The sync's day, by the local calendar: the company figures' "today", and the day the Flex reports and the exchange
     * rates are downloaded up to.
     */
    private LocalDate syncDateOf(PortfolioSnapshot snapshot) {
        return LocalDate.ofInstant(snapshot.asOf(), ZoneId.systemDefault());
    }

    /**
     * The company figures of each holding in dollars — its next report and four of the company's figures
     * (MY_HOLDINGS_TODO.md, decision 10) —, from Finviz first and Finnhub for what Finviz didn't answer
     * ({@link SourcesInOrder}, which prints who answered); the next report is Finnhub's for every holding, since Finviz
     * shows the latest report until it shows the next one ({@link NextEarningsDateFromFinnhub}). Only the symbols leave
     * the app. Empty while no source is connected; a holding no source answered for is left out, and keeps what was
     * stored before.
     */
    private Map<Integer, Stock> readCompanyFiguresOfHoldings(PortfolioSnapshot snapshot) {
        if (!companyFigures.isAnySourceConnected()) {
            return Map.of();
        }
        List<Holding> holdingsInDollars = snapshot.holdings().stream()
                .filter(holding -> US_DOLLAR.equals(holding.currency()))
                .toList();
        List<String> symbols = holdingsInDollars.stream().map(Holding::symbol).toList();
        LocalDate syncDate = syncDateOf(snapshot);
        Map<String, Stock> companyFiguresBySymbol = companyFigures.answersFor(symbols, syncDate);
        Map<String, Stock> companyFiguresWithNextEarningsDate =
                nextEarningsDateFromFinnhub.addToStocksAnsweredByOtherSources(companyFiguresBySymbol, syncDate);

        Map<Integer, Stock> companyFiguresByConId = new LinkedHashMap<>();
        for (Holding holding : holdingsInDollars) {
            Stock companyFiguresOfTheHolding = companyFiguresWithNextEarningsDate.get(holding.symbol());
            if (companyFiguresOfTheHolding != null) {
                companyFiguresByConId.put(holding.conId(), companyFiguresOfTheHolding);
            }
        }
        return companyFiguresByConId;
    }
}
