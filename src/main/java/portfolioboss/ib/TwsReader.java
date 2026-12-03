package portfolioboss.ib;

import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Service;
import portfolioboss.exceptions.TwsBusyException;
import portfolioboss.exceptions.TwsUnavailableException;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

/**
 * The one place that connects to TWS. It owns the TWS host, port and client id, opens a new {@link IbGateway} for each
 * reading and disconnects at its end, and lets one reading through at a time: TWS refuses a second connection with the
 * same client id. {@code ./run.sh} reads the portfolio through it at startup and the Sync now button reads it again
 * ({@code sync.SyncService}, MY_HOLDINGS_TODO.md, session 5א). Read-only, like everything that talks to IB: it never
 * places, modifies or cancels an order.
 *
 * <p>{@code ./run.sh 7497 102} arrives as the two non-option arguments (port, client id).
 */
@Service
public class TwsReader {

    private static final String TWS_HOST = "127.0.0.1";
    private static final int DEFAULT_TWS_PORT = 7496;      // live TWS; use 7497 for paper
    private static final int DEFAULT_TWS_CLIENT_ID = 101;  // must differ from the trading bot (id 0)
    private static final int PORTFOLIO_DOWNLOAD_TIMEOUT_SECONDS = 15;
    // Session 0 measured four seconds for 71 stocks' contract details and three for 72 contracts' daily closes: the
    // timeouts only matter when IB is slow.
    /**
     * The contract details — the holdings', the contracts looked up by symbol — are waited for while IB keeps answering,
     * not for a fixed time: IB answers them one after another, at speeds far apart (2026-11-26: 204 symbols in 13
     * seconds; the morning of 2026-12-01: about one a second, and a fixed 15 seconds left the holdings none and the
     * value list without a contract). The wait ends once every request has ended, or when none has ended for this long —
     * IB stopped answering —, or after {@link #CONTRACT_DETAILS_LONGEST_WAIT}.
     */
    private static final Duration CONTRACT_DETAILS_LONGEST_SILENCE = Duration.ofSeconds(15);
    private static final Duration CONTRACT_DETAILS_LONGEST_WAIT = Duration.ofMinutes(3);
    private static final int DAILY_CLOSES_TIMEOUT_SECONDS = 20;
    /**
     * IB documents at most 50 historical-data requests open at once; a reading of the Recommendations page's lists asks for
     * a few hundred contracts' closes, so they are sent in rounds of 50, each waited for (its own timeout).
     */
    private static final int DAILY_CLOSE_REQUESTS_AT_ONCE = 50;
    /** How many symbols not found are named in the console line; the count is always given. */
    private static final int SYMBOLS_NOT_FOUND_NAMED = 10;
    // Read one at a time on 2026-10-29, a page of headlines took a fifth of a second; a busy stock has some 1,200 Dow
    // Jones headlines in half a year (CRWD) — four pages.
    private static final int NEWS_ROUND_TIMEOUT_SECONDS = 20;
    private static final int MOST_NEWS_ROUNDS = 8;
    /** The Sync now button's answer when TWS can't be read; the console line says why. */
    private static final String TWS_NOT_REACHABLE = "TWS is not reachable: open TWS and log in, then try again.";
    /** The Sync now button's answer while another reading runs: TWS takes one connection per client id. */
    private static final String ANOTHER_READING_RUNS =
            "TWS is already being read — by a sync or the startup: try again in a moment.";

    private final int twsPort;
    private final int twsClientId;
    private final ReentrantLock oneReadingAtATime = new ReentrantLock();

    public TwsReader(ApplicationArguments arguments) {
        List<String> positionalArguments = arguments.getNonOptionArgs();
        this.twsPort = intArgumentOrDefault(positionalArguments, 0, DEFAULT_TWS_PORT);
        this.twsClientId = intArgumentOrDefault(positionalArguments, 1, DEFAULT_TWS_CLIENT_ID);
    }

    /**
     * {@code ./run.sh}'s startup: everything {@link #readEverythingOnOneConnection} reads. Waits for a reading already
     * running to end. {@code null} when the portfolio could not be read; the reason has been printed.
     *
     * @param symbolsToFind                    stocks known only by their symbol, as IB writes it: their contracts are
     *                                         found, and their closes read
     * @param moreConIdsToReadClosesOf         contracts whose closes are read besides the holdings' and SPY's
     * @param moreConIdsToReadAnalystTargetsOf contracts whose Dow Jones targets are read besides the holdings' — the
     *                                         followed stocks' (RECOMMENDATIONS_FINVIZ_TODO.md, session 5)
     */
    public TwsReading readPortfolio(Collection<String> symbolsToFind, Collection<Integer> moreConIdsToReadClosesOf,
                                    Collection<Integer> moreConIdsToReadAnalystTargetsOf)
            throws InterruptedException {
        oneReadingAtATime.lock();
        try {
            return readEverythingOnOneConnection(symbolsToFind, moreConIdsToReadClosesOf,
                    moreConIdsToReadAnalystTargetsOf);
        } catch (TwsUnavailableException e) {
            System.err.println(e.reason());
            return null;
        } finally {
            oneReadingAtATime.unlock();
        }
    }

    /**
     * The Sync now button: the same reading as the startup's, without waiting for another one to end.
     *
     * @throws TwsBusyException        while another reading runs: the startup's, or another press of the button
     * @throws TwsUnavailableException when TWS can't be read; the reason has been printed
     */
    public TwsReading readPortfolioUnlessBusy(Collection<String> symbolsToFind,
                                              Collection<Integer> moreConIdsToReadClosesOf,
                                              Collection<Integer> moreConIdsToReadAnalystTargetsOf)
            throws InterruptedException {
        if (!oneReadingAtATime.tryLock()) {
            throw new TwsBusyException(ANOTHER_READING_RUNS);
        }
        try {
            return readEverythingOnOneConnection(symbolsToFind, moreConIdsToReadClosesOf,
                    moreConIdsToReadAnalystTargetsOf);
        } catch (TwsUnavailableException e) {
            System.err.println(e.reason());
            throw e;
        } finally {
            oneReadingAtATime.unlock();
        }
    }

    /**
     * One connection, opened here and closed at the end: the portfolio, then the contract details of the holdings and
     * of {@code moreConIdsToReadAnalystTargetsOf}, then the analysts' price targets in their Dow Jones headlines, then the
     * contracts of the stocks known only by their symbol, then the daily closes of the holdings, of SPY, of the stocks
     * found by their symbol and of {@code moreConIdsToReadClosesOf}. The caller holds the lock.
     *
     * @throws TwsUnavailableException when the portfolio could not be read
     */
    private TwsReading readEverythingOnOneConnection(Collection<String> symbolsToFind,
                                                     Collection<Integer> moreConIdsToReadClosesOf,
                                                     Collection<Integer> moreConIdsToReadAnalystTargetsOf)
            throws InterruptedException {
        IbGateway gateway = new IbGateway();
        try {
            PortfolioSnapshot snapshot = connectAndReadPortfolio(gateway);
            List<Integer> holdingConIds = snapshot.holdings().stream().map(Holding::conId).distinct().toList();
            Map<Integer, StockContractDetails> contractDetailsByConId =
                    readContractDetails(gateway, holdingConIds, moreConIdsToReadAnalystTargetsOf);
            Map<Integer, List<AnalystPriceTarget>> analystPriceTargetsByConId =
                    readAnalystPriceTargets(gateway, contractDetailsByConId);

            Map<String, Integer> conIdsFoundBySymbol = findContractsBySymbol(gateway, symbolsToFind);

            Set<Integer> conIds = new LinkedHashSet<>(holdingConIds);
            conIds.add(Benchmark.SPY_CON_ID);
            conIds.addAll(conIdsFoundBySymbol.values());
            conIds.addAll(moreConIdsToReadClosesOf);
            return new TwsReading(snapshot, readDailyCloses(gateway, conIds),
                    holdingContractDetailsOf(contractDetailsByConId, holdingConIds), analystPriceTargetsByConId,
                    conIdsFoundBySymbol);
        } finally {
            gateway.disconnect();
        }
    }

    /** Connects and waits for the portfolio, which IB sends on every connection. */
    private PortfolioSnapshot connectAndReadPortfolio(IbGateway gateway) throws InterruptedException {
        try {
            gateway.connect(TWS_HOST, twsPort, twsClientId);
        } catch (IllegalStateException e) {
            throw new TwsUnavailableException(TWS_NOT_REACHABLE, e.getMessage());
        }
        boolean portfolioReceived = gateway.awaitPortfolio(PORTFOLIO_DOWNLOAD_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        if (gateway.connectionFailed()) {
            throw new TwsUnavailableException(TWS_NOT_REACHABLE,
                    "Connection was refused by TWS. Check the port and that API access is enabled.");
        }
        if (!portfolioReceived) {
            throw new TwsUnavailableException(TWS_NOT_REACHABLE, "Timed out after " + PORTFOLIO_DOWNLOAD_TIMEOUT_SECONDS
                    + "s waiting for portfolio data. Is TWS running and logged in on port " + twsPort + "?");
        }
        return gateway.snapshot();
    }

    /**
     * Still connected: the contract of each stock known only by its symbol — the Recommendations page's lists
     * (RECOMMENDATIONS_FINVIZ_TODO.md, session 2) —, on a US stock exchange. Prints how many were found, and names the
     * ones that weren't. Empty, without a request, for no symbol.
     */
    private Map<String, Integer> findContractsBySymbol(IbGateway gateway, Collection<String> symbols)
            throws InterruptedException {
        if (symbols.isEmpty()) {
            return Map.of();
        }
        long requestedAt = System.nanoTime();
        gateway.requestContractsBySymbol(symbols);
        boolean everyRequestEnded =
                gateway.awaitContractsBySymbol(CONTRACT_DETAILS_LONGEST_SILENCE, CONTRACT_DETAILS_LONGEST_WAIT);
        printWhenStillMissing(everyRequestEnded, "contracts", requestedAt);
        Map<String, Integer> conIdsBySymbol = gateway.conIdsBySymbol();
        List<String> notFound = symbols.stream().filter(symbol -> !conIdsBySymbol.containsKey(symbol)).toList();
        String namesNotFound = notFound.stream().limit(SYMBOLS_NOT_FOUND_NAMED).collect(Collectors.joining(", "))
                + (notFound.size() > SYMBOLS_NOT_FOUND_NAMED ? ", …" : "");
        System.out.printf("[ib] contracts found for %d of %d symbols in %ds%s%n", conIdsBySymbol.size(),
                symbols.size(), secondsSince(requestedAt), notFound.isEmpty() ? "" : "; not found: " + namesNotFound);
        return conIdsBySymbol;
    }

    /**
     * "[ib] contracts still missing after 47s; keeping what arrived" — when IB stopped answering, or the longest wait
     * passed, before every request ended.
     */
    private void printWhenStillMissing(boolean everyRequestEnded, String whatWasRequested, long requestedAt) {
        if (!everyRequestEnded) {
            System.out.println("[ib] " + whatWasRequested + " still missing after " + secondsSince(requestedAt)
                    + "s; keeping what arrived");
        }
    }

    /** Whole seconds since a {@link System#nanoTime()} value. */
    private long secondsSince(long nanoTime) {
        return TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - nanoTime);
    }

    /**
     * Still connected: the contract details of every holding — its sector (MY_HOLDINGS_TODO.md, decision 11) and the
     * name its headlines are read with — and of the other stocks whose headlines are read, for their names. One whose
     * details fail or come late is left out; a holding keeps the sector stored before.
     */
    private Map<Integer, StockContractDetails> readContractDetails(IbGateway gateway, List<Integer> holdingConIds,
                                                                   Collection<Integer> moreConIds)
            throws InterruptedException {
        Set<Integer> conIds = new LinkedHashSet<>(holdingConIds);
        conIds.addAll(moreConIds);
        long requestedAt = System.nanoTime();
        if (!conIds.isEmpty()) {
            gateway.requestContractDetails(List.copyOf(conIds));
            boolean everyRequestEnded =
                    gateway.awaitContractDetails(CONTRACT_DETAILS_LONGEST_SILENCE, CONTRACT_DETAILS_LONGEST_WAIT);
            printWhenStillMissing(everyRequestEnded, "contract details", requestedAt);
        }
        Map<Integer, StockContractDetails> contractDetailsByConId = gateway.contractDetails();
        System.out.printf("[ib] contract details received for %d of %d stocks in %ds%n",
                contractDetailsByConId.size(), conIds.size(), secondsSince(requestedAt));
        return contractDetailsByConId;
    }

    /** The holdings' own contract details: the sync takes their sectors from them. */
    private Map<Integer, StockContractDetails> holdingContractDetailsOf(
            Map<Integer, StockContractDetails> contractDetailsByConId, List<Integer> holdingConIds) {
        Map<Integer, StockContractDetails> holdingContractDetailsByConId = new LinkedHashMap<>();
        holdingConIds.stream()
                .filter(contractDetailsByConId::containsKey)
                .forEach(conId -> holdingContractDetailsByConId.put(conId, contractDetailsByConId.get(conId)));
        return holdingContractDetailsByConId;
    }

    /**
     * Still connected: half a year of each stock's Dow Jones headlines — the holdings' and the followed stocks' —, page by
     * page, and the analysts' price targets in them (decision 14). A stock without a company name is not read: its
     * headlines couldn't be told from other companies'. One whose headlines fail or come late keeps the targets stored
     * before.
     *
     * @param contractDetailsByConId each stock's contract details: IB's name of its company
     */
    private Map<Integer, List<AnalystPriceTarget>> readAnalystPriceTargets(
            IbGateway gateway, Map<Integer, StockContractDetails> contractDetailsByConId)
            throws InterruptedException {
        Map<Integer, String> companyNameByConId = new LinkedHashMap<>();
        contractDetailsByConId.forEach((conId, contractDetails) ->
                companyNameByConId.put(conId, contractDetails.companyName()));
        List<Integer> conIdsToRead = companyNameByConId.keySet().stream()
                .filter(conId -> hasCompanyName(companyNameByConId.get(conId)))
                .toList();
        if (conIdsToRead.isEmpty()) {
            return Map.of();
        }
        LocalDateTime oldestWanted = LocalDate.now()
                .minusMonths(AnalystPriceTarget.MONTHS_COUNTED)
                .atStartOfDay();
        NewsHeadlinePaging paging = new NewsHeadlinePaging(conIdsToRead, oldestWanted);
        System.out.printf("[ib] requesting half a year of Dow Jones headlines for %d stocks%n", conIdsToRead.size());
        for (int round = 1; round <= MOST_NEWS_ROUNDS && paging.hasStocksToRead(); round++) {
            Map<Integer, LocalDateTime> nextPages = paging.nextPages();
            gateway.requestNewsHeadlines(nextPages);
            if (!gateway.awaitNewsHeadlines(NEWS_ROUND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                System.out.println("[ib] Dow Jones headlines still missing after " + NEWS_ROUND_TIMEOUT_SECONDS
                        + "s; keeping what arrived");
            }
            Map<Integer, List<NewsHeadline>> pages = gateway.newsHeadlines();
            nextPages.keySet().forEach(conId -> paging.addPage(conId, pages.getOrDefault(conId, List.of())));
        }

        Map<Integer, List<AnalystPriceTarget>> targetsByConId =
                priceTargetsIn(paging.headlinesByConId(), companyNameByConId);
        int targetCount = targetsByConId.values().stream().mapToInt(List::size).sum();
        System.out.printf("[ib] analysts' price targets: %d in the Dow Jones headlines of %d of %d stocks%n",
                targetCount, targetsByConId.size(), conIdsToRead.size());
        return targetsByConId;
    }

    /** Each stock's own targets, read with its IB name: other companies' headlines in its feed are left out. */
    private Map<Integer, List<AnalystPriceTarget>> priceTargetsIn(Map<Integer, List<NewsHeadline>> headlinesByConId,
                                                                  Map<Integer, String> companyNameByConId) {
        Map<Integer, List<AnalystPriceTarget>> targetsByConId = new LinkedHashMap<>();
        headlinesByConId.forEach((conId, headlines) -> {
            PriceTargetHeadlineReader headlineReader = new PriceTargetHeadlineReader(companyNameByConId.get(conId));
            targetsByConId.put(conId, headlines.stream()
                    .map(headlineReader::priceTargetIn)
                    .flatMap(Optional::stream)
                    .toList());
        });
        return targetsByConId;
    }

    /** A name its headlines can be matched with; IB may send an empty one. */
    private boolean hasCompanyName(String companyName) {
        return companyName != null && !companyName.isBlank();
    }

    /**
     * Still connected: a year of daily closes of each contract, for the momentum. A contract whose closes fail or come
     * late keeps the ones an earlier sync stored.
     */
    private Map<Integer, List<DailyClose>> readDailyCloses(IbGateway gateway, Collection<Integer> conIds)
            throws InterruptedException {
        List<Integer> allConIds = List.copyOf(conIds);
        int roundCount = (allConIds.size() + DAILY_CLOSE_REQUESTS_AT_ONCE - 1) / DAILY_CLOSE_REQUESTS_AT_ONCE;
        String inRounds = roundCount > 1
                ? ", in " + roundCount + " rounds of up to " + DAILY_CLOSE_REQUESTS_AT_ONCE
                : "";
        System.out.printf("[ib] requesting a year of daily closes for %d contracts%s%n", allConIds.size(), inRounds);
        for (int start = 0; start < allConIds.size(); start += DAILY_CLOSE_REQUESTS_AT_ONCE) {
            gateway.requestDailyCloses(
                    allConIds.subList(start, Math.min(start + DAILY_CLOSE_REQUESTS_AT_ONCE, allConIds.size())));
            if (!gateway.awaitDailyCloses(DAILY_CLOSES_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                System.out.println("[ib] daily closes still missing after " + DAILY_CLOSES_TIMEOUT_SECONDS
                        + "s; keeping what arrived");
            }
        }
        Map<Integer, List<DailyClose>> dailyCloses = gateway.dailyCloses();
        System.out.printf("[ib] daily closes received for %d of %d contracts%n", dailyCloses.size(), conIds.size());
        return dailyCloses;
    }

    private int intArgumentOrDefault(List<String> positionalArguments, int index, int defaultValue) {
        return positionalArguments.size() > index ? Integer.parseInt(positionalArguments.get(index)) : defaultValue;
    }
}
