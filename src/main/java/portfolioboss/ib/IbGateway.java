package portfolioboss.ib;

import com.ib.client.Contract;
import com.ib.client.EClientSocket;
import com.ib.client.EJavaSignal;
import com.ib.client.EReader;
import com.ib.client.ScannerSubscription;
import com.ib.client.TagValue;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Owns the Interactive Brokers socket connection and message-reader loop.
 *
 * <p>This is the standard IB socket-client bootstrap (mirrors the pattern used elsewhere in the
 * IBBot codebase): a signal, an {@link EClientSocket}, and a background thread that pumps
 * {@link EReader#processMsgs()} whenever the signal fires. The gateway is strictly read-only — it
 * exposes no order-placement method.
 */
public class IbGateway {

    /** Dow Jones Global Equity Trader: the feed whose headlines carry the analysts' price targets (decision 14). */
    private static final String DOW_JONES_NEWS = "DJ-N";

    private final EJavaSignal signal = new EJavaSignal();
    private final PortfolioWrapper wrapper = new PortfolioWrapper();
    private final EClientSocket client = new EClientSocket(wrapper, signal);

    public IbGateway() {
        wrapper.setClient(client);
    }

    /**
     * Connects to TWS/Gateway and starts the reader loop.
     *
     * @param clientId must differ from every other API client on the same TWS (the trading bot
     *                 uses id 0, so this defaults to something else) — otherwise TWS rejects it.
     */
    public void connect(String host, int port, int clientId) {
        System.out.printf("[ib] connecting to %s:%d (clientId=%d, read-only)%n", host, port, clientId);
        client.eConnect(host, port, clientId);
        if (!client.isConnected()) {
            throw new IllegalStateException(
                    "Could not open a socket to TWS at " + host + ":" + port +
                    ". Is TWS/Gateway running with 'Enable ActiveX and Socket Clients' turned on?");
        }
        startReaderLoop();
    }

    private void startReaderLoop() {
        final EReader reader = new EReader(client, signal);
        reader.start();
        Thread readerThread = new Thread(() -> {
            while (client.isConnected()) {
                signal.waitForSignal();
                try {
                    reader.processMsgs();
                } catch (Exception e) {
                    System.err.println("[ib] reader error: " + e.getMessage());
                }
            }
        }, "ib-reader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    /** Blocks until the portfolio snapshot has been printed, or the timeout elapses. */
    public boolean awaitPortfolio(long timeout, TimeUnit unit) throws InterruptedException {
        return wrapper.awaitDownload(timeout, unit);
    }

    public boolean connectionFailed() {
        return wrapper.connectionFailed();
    }

    /** The downloaded portfolio, or {@code null} if {@link #awaitPortfolio} did not succeed. */
    public PortfolioSnapshot snapshot() {
        return wrapper.snapshot();
    }

    // ── the scans for hot stocks ────────────────────────────────────────────────────────────────

    /**
     * Asks IB for the stocks that rose most over the last 3 and 6 months, with the filters of {@link HotStockScan}. A
     * scan answers with up to 50 rows and would then keep updating them; the wrapper cancels each one once its first
     * answer has ended — one picture, not a subscription, a read like the portfolio.
     */
    public void requestHotStockScans() {
        Map<Integer, String> scanCodeByRequestId = wrapper.scanRequests().expect(HotStockScan.SCAN_CODES);
        System.out.println("[ib] scanning for hot stocks: " + String.join(", ", HotStockScan.SCAN_CODES));
        scanCodeByRequestId.forEach((requestId, scanCode) -> client.reqScannerSubscription(
                requestId, scannerSubscriptionOf(scanCode), null, hotStockScanFilters()));
    }

    /** Blocks until every scan has ended, or the timeout elapses. */
    public boolean awaitScans(long timeout, TimeUnit unit) throws InterruptedException {
        return wrapper.scanRequests().awaitAllFinished(timeout, unit);
    }

    /** Every row of every scan that has ended with at least one. */
    public List<ScanRow> scanRows() {
        return wrapper.scanRequests().answersOfFinishedRequests().values().stream()
                .flatMap(List::stream)
                .toList();
    }

    private ScannerSubscription scannerSubscriptionOf(String scanCode) {
        ScannerSubscription subscription = new ScannerSubscription();
        subscription.instrument(HotStockScan.INSTRUMENT);
        subscription.locationCode(HotStockScan.LOCATION);
        subscription.stockTypeFilter(HotStockScan.STOCK_TYPE);
        subscription.scanCode(scanCode);
        subscription.numberOfRows(HotStockScan.MOST_ROWS_PER_SCAN);
        return subscription;
    }

    private List<TagValue> hotStockScanFilters() {
        return List.of(
                new TagValue("priceAbove", String.valueOf(HotStockScan.LOWEST_PRICE_DOLLARS)),
                new TagValue("marketCapAbove1e6", String.valueOf(HotStockScan.LOWEST_MARKET_CAP_MILLIONS)),
                new TagValue("avgVolumeAbove", String.valueOf(HotStockScan.LOWEST_AVERAGE_DAILY_VOLUME)));
    }

    // ── contract details ────────────────────────────────────────────────────────────────────────

    /** Asks IB for the contract details of each stock — its exchange, name and sector —, one request per contract. */
    public void requestContractDetails(Collection<Integer> conIds) {
        Map<Integer, Integer> conIdByRequestId = wrapper.contractDetailsRequests().expect(conIds);
        System.out.printf("[ib] requesting the contract details of %d stocks%n", conIds.size());
        conIdByRequestId.forEach((requestId, conId) -> client.reqContractDetails(requestId, contractOf(conId)));
    }

    /**
     * Blocks until every contract-details request of the latest send has ended — the holdings' after the scan's —, or
     * the timeout elapses.
     */
    public boolean awaitContractDetails(long timeout, TimeUnit unit) throws InterruptedException {
        return wrapper.contractDetailsRequests().awaitAllFinished(timeout, unit);
    }

    /** By contract id, the contract details that came; asked by contract id, IB answers with that one contract. */
    public Map<Integer, StockContractDetails> contractDetails() {
        Map<Integer, StockContractDetails> contractDetailsByConId = new LinkedHashMap<>();
        wrapper.contractDetailsRequests().answersOfFinishedRequests()
                .forEach((conId, answers) -> contractDetailsByConId.put(conId, answers.getFirst()));
        return contractDetailsByConId;
    }

    // ── contracts by symbol ─────────────────────────────────────────────────────────────────────

    /**
     * Asks IB for the contracts of each symbol, as IB writes it ("BRK B") — a stock known by its symbol alone, as the
     * Recommendations page's lists are (RECOMMENDATIONS_FINVIZ_TODO.md, session 2): a share in dollars, through SMART.
     */
    public void requestContractsBySymbol(Collection<String> symbols) {
        Map<Integer, String> symbolByRequestId = wrapper.contractDetailsBySymbolRequests().expect(symbols);
        System.out.printf("[ib] requesting the contracts of %d stocks by their symbols%n", symbols.size());
        symbolByRequestId.forEach((requestId, symbol) -> client.reqContractDetails(requestId, contractOf(symbol)));
    }

    /** Blocks until every contract request by symbol has ended, or the timeout elapses. */
    public boolean awaitContractsBySymbol(long timeout, TimeUnit unit) throws InterruptedException {
        return wrapper.contractDetailsBySymbolRequests().awaitAllFinished(timeout, unit);
    }

    /**
     * By symbol, the contract id of the one contract found on a US stock exchange. A symbol with none is left out, and so
     * is one with two different contracts there, which can't be told apart.
     */
    public Map<String, Integer> conIdsBySymbol() {
        Map<String, Integer> conIdBySymbol = new LinkedHashMap<>();
        wrapper.contractDetailsBySymbolRequests().answersOfFinishedRequests().forEach((symbol, answers) -> {
            List<Integer> conIds = answers.stream().map(StockContractDetails::conId).distinct().toList();
            if (conIds.size() == 1) {
                conIdBySymbol.put(symbol, conIds.getFirst());
            }
        });
        return conIdBySymbol;
    }

    // ── Dow Jones's headlines ───────────────────────────────────────────────────────────────────

    /**
     * Asks IB for one page of Dow Jones headlines of each contract — a read, like the closes: up to 300, newest first,
     * from before the time given, or the newest when it is {@code null}. IB answers with the headlines published
     * <em>before</em> {@code startDateTime} and ignores {@code endDateTime} — the opposite of what their names say, as
     * tried against TWS on 2026-10-29 —, so the time goes in {@code startDateTime}.
     */
    public void requestNewsHeadlines(Map<Integer, LocalDateTime> olderThanByConId) {
        RequestBatch<Integer, NewsHeadline> newsRound = wrapper.startNewsRound();
        Map<Integer, Integer> conIdByRequestId = newsRound.expect(olderThanByConId.keySet());
        conIdByRequestId.forEach((requestId, conId) -> client.reqHistoricalNews(requestId, conId, DOW_JONES_NEWS,
                ibTimeOf(olderThanByConId.get(conId)), "", NewsHeadlinePaging.HEADLINES_PER_PAGE, null));
    }

    /** Blocks until every headline request of the round has ended, or the timeout elapses. */
    public boolean awaitNewsHeadlines(long timeout, TimeUnit unit) throws InterruptedException {
        return wrapper.newsRequests().awaitAllFinished(timeout, unit);
    }

    /** By contract id, the headlines of the round's requests that have ended with at least one. */
    public Map<Integer, List<NewsHeadline>> newsHeadlines() {
        return wrapper.newsRequests().answersOfFinishedRequests();
    }

    /** An empty text asks for the newest headlines. */
    private String ibTimeOf(LocalDateTime olderThan) {
        return olderThan == null ? "" : olderThan.format(NewsHeadline.TIME_FORMAT);
    }

    // ── daily closes ────────────────────────────────────────────────────────────────────────────

    /**
     * Asks IB for a year of daily closing prices of each contract, by contract id — a read, like the portfolio. One
     * request per contract; the bars arrive on the reader thread, and {@link #awaitDailyCloses} waits for them. IB takes
     * at most 50 at once, so {@code TwsReader} sends them in rounds; a later round's requests number on from the first's.
     */
    public void requestDailyCloses(Collection<Integer> conIds) {
        Map<Integer, Integer> conIdByRequestId = wrapper.dailyCloseRequests().expect(conIds);
        conIdByRequestId.forEach((requestId, conId) -> client.reqHistoricalData(
                requestId, contractOf(conId), "", "1 Y", "1 day", "TRADES",
                1,       // regular trading hours only
                1,       // dates as yyyyMMdd
                false,   // one answer, not a live subscription
                null));
    }

    /** Blocks until every daily-close request of the latest round has ended, or the timeout elapses. */
    public boolean awaitDailyCloses(long timeout, TimeUnit unit) throws InterruptedException {
        return wrapper.dailyCloseRequests().awaitAllFinished(timeout, unit);
    }

    /** By contract id, the closes of the requests that have ended with at least one. */
    public Map<Integer, List<DailyClose>> dailyCloses() {
        return wrapper.dailyCloseRequests().answersOfFinishedRequests();
    }

    /** A contract id and an exchange are all IB needs to know which contract is meant. */
    private Contract contractOf(int conId) {
        Contract contract = new Contract();
        contract.conid(conId);
        contract.exchange("SMART");
        return contract;
    }

    /** A symbol may have contracts of several kinds and currencies: a share in dollars, through SMART. */
    private Contract contractOf(String symbol) {
        Contract contract = new Contract();
        contract.symbol(symbol);
        contract.secType("STK");
        contract.currency("USD");
        contract.exchange("SMART");
        return contract;
    }

    public void disconnect() {
        if (client.isConnected()) {
            client.eDisconnect();
            System.out.println("[ib] disconnected");
        }
    }
}
