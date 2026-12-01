package portfolioboss.ib;

import com.ib.client.Bar;
import com.ib.client.Contract;
import com.ib.client.ContractDetails;
import com.ib.client.Decimal;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Feeds {@link PortfolioWrapper} the callbacks IB would send, so the way it collects positions, contract details, Dow
 * Jones headlines and daily closes is tested without a TWS. No socket is needed: the wrapper only uses its client to
 * unsubscribe when one is set.
 */
class PortfolioWrapperTest {

    private static final String ACCOUNT = "U1234567";
    private static final int APPLE_CON_ID = 265598;
    private static final int MICROSOFT_CON_ID = 272093;
    private static final int SPY_CON_ID = 756733;

    // A batch numbers its requests in the order expected, from its first request id.
    private static final int APPLE_DETAILS_REQUEST_ID = PortfolioWrapper.FIRST_CONTRACT_DETAILS_REQUEST_ID;
    private static final int APPLE_CLOSES_REQUEST_ID = PortfolioWrapper.FIRST_DAILY_CLOSE_REQUEST_ID;
    private static final int SPY_CLOSES_REQUEST_ID = PortfolioWrapper.FIRST_DAILY_CLOSE_REQUEST_ID + 1;

    private final PortfolioWrapper wrapper = new PortfolioWrapper();

    @Test
    void keepsTwoPositionsThatShareASymbolApartByContractId() {
        reportPosition("BRK", 1001, 10);
        reportPosition("BRK", 1002, 5);
        wrapper.accountDownloadEnd(ACCOUNT);

        assertThat(wrapper.snapshot().holdings())
                .extracting(Holding::conId)
                .containsExactly(1001, 1002);
    }

    @Test
    void dropsAPositionIbReportsAsZero() {
        reportPosition("AAPL", 265598, 10);
        reportPosition("AAPL", 265598, 0);
        wrapper.accountDownloadEnd(ACCOUNT);

        assertThat(wrapper.snapshot().holdings()).isEmpty();
    }

    @Test
    void hasNoSnapshotUntilTheDownloadEnds() {
        reportPosition("AAPL", 265598, 10);

        assertThat(wrapper.snapshot()).isNull();
    }

    /** Code 165 is a notice; in session 0, taken for an error, it ended a request before its answers came. */
    @Test
    void codeOneSixtyFiveDoesNotEndARequest() throws InterruptedException {
        int requestId = onlyRequestIdOf(wrapper.contractDetailsRequests().expect(List.of(APPLE_CON_ID)));

        wrapper.error(requestId, 0L, 165, "Historical Market Data Service query message:50 out of 990 items retrieved",
                "");

        assertThat(wrapper.contractDetailsRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isFalse();
    }

    // ── contract details ────────────────────────────────────────────────────────────────────────

    @Test
    void collectsTheContractDetailsOfEachStock() throws InterruptedException {
        wrapper.contractDetailsRequests().expect(List.of(APPLE_CON_ID));

        wrapper.contractDetails(APPLE_DETAILS_REQUEST_ID, contractDetails(APPLE_CON_ID, "NASDAQ", "APPLE INC",
                "Technology", "Computers"));
        wrapper.contractDetailsEnd(APPLE_DETAILS_REQUEST_ID);

        assertThat(wrapper.contractDetailsRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isTrue();
        assertThat(wrapper.contractDetailsRequests().answersOfFinishedRequests()).isEqualTo(Map.of(APPLE_CON_ID,
                List.of(new StockContractDetails(APPLE_CON_ID, "NASDAQ", "APPLE INC", "Technology", "Computers"))));
    }

    /**
     * A batch sent a second time on the same connection — as the holdings' contract details once went out after the old
     * scan's, and as the daily closes go out in rounds —: the ids count on, and the first send's answers stay.
     */
    @Test
    void aSecondSendOfContractDetailsCountsOnAndKeepsTheFirstOnesAnswers() throws InterruptedException {
        wrapper.contractDetailsRequests().expect(List.of(APPLE_CON_ID));
        wrapper.contractDetails(APPLE_DETAILS_REQUEST_ID, contractDetails(APPLE_CON_ID, "NASDAQ", "APPLE INC",
                "Technology", "Computers"));
        wrapper.contractDetailsEnd(APPLE_DETAILS_REQUEST_ID);

        Map<Integer, Integer> conIdByRequestId = wrapper.contractDetailsRequests().expect(List.of(MICROSOFT_CON_ID));
        assertThat(conIdByRequestId).isEqualTo(Map.of(APPLE_DETAILS_REQUEST_ID + 1, MICROSOFT_CON_ID));
        assertThat(wrapper.contractDetailsRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isFalse();

        wrapper.contractDetails(APPLE_DETAILS_REQUEST_ID + 1, contractDetails(MICROSOFT_CON_ID, "NASDAQ",
                "MICROSOFT CORP", "Technology", "Software"));
        wrapper.contractDetailsEnd(APPLE_DETAILS_REQUEST_ID + 1);

        assertThat(wrapper.contractDetailsRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isTrue();
        assertThat(wrapper.contractDetailsRequests().answersOfFinishedRequests().keySet())
                .containsExactlyInAnyOrder(APPLE_CON_ID, MICROSOFT_CON_ID);
    }

    /**
     * The live check of 2026-11-26: the old scan's contract details were still coming in at their timeout, and their
     * late ends ended the holdings' wait before any of the holdings' own requests had ended ("0 of 7"). A late end of
     * the first send counts for the first send only — its answers are still kept.
     */
    @Test
    void aLateEndOfTheFirstSendDoesNotEndTheSecondSendsWait() throws InterruptedException {
        wrapper.contractDetailsRequests().expect(List.of(APPLE_CON_ID));        // the first send, not ended in time
        wrapper.contractDetailsRequests().expect(List.of(MICROSOFT_CON_ID));    // the second send
        int microsoftDetailsRequestId = APPLE_DETAILS_REQUEST_ID + 1;

        wrapper.contractDetails(APPLE_DETAILS_REQUEST_ID, contractDetails(APPLE_CON_ID, "NASDAQ", "APPLE INC",
                "Technology", "Computers"));
        wrapper.contractDetailsEnd(APPLE_DETAILS_REQUEST_ID);

        assertThat(wrapper.contractDetailsRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isFalse();

        wrapper.contractDetails(microsoftDetailsRequestId, contractDetails(MICROSOFT_CON_ID, "NASDAQ",
                "MICROSOFT CORP", "Technology", "Software"));
        wrapper.contractDetailsEnd(microsoftDetailsRequestId);

        assertThat(wrapper.contractDetailsRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isTrue();
        assertThat(wrapper.contractDetailsRequests().answersOfFinishedRequests().keySet())
                .containsExactlyInAnyOrder(APPLE_CON_ID, MICROSOFT_CON_ID);
    }

    // ── contracts by symbol (the Recommendations page's lists) ──────────────────────────────────

    /** A stock of the lists is known by its symbol alone: its contract on a US stock exchange is kept, with its id. */
    @Test
    void keepsTheContractOfASymbolOnAUsStockExchange() throws InterruptedException {
        int requestId = onlyRequestIdOf(wrapper.contractDetailsBySymbolRequests().expect(List.of("VELQ")));

        wrapper.contractDetails(requestId, contractDetails(7001, "NASDAQ", "VELQUOR BIO INC", "Healthcare",
                "Biotechnology"));
        wrapper.contractDetailsEnd(requestId);

        assertThat(wrapper.contractDetailsBySymbolRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isTrue();
        assertThat(wrapper.contractDetailsBySymbolRequests().answersOfFinishedRequests()).isEqualTo(Map.of("VELQ",
                List.of(new StockContractDetails(7001, "NASDAQ", "VELQUOR BIO INC", "Healthcare", "Biotechnology"))));
    }

    /** The same symbol traded over the counter is another security: only the one on a US stock exchange is kept. */
    @Test
    void leavesOutAContractOfTheSymbolOffTheUsStockExchanges() {
        int requestId = onlyRequestIdOf(wrapper.contractDetailsBySymbolRequests().expect(List.of("MRWS")));

        wrapper.contractDetails(requestId, contractDetails(7002, "PINK", "MARROW HOLDINGS", "Industrial", "Misc"));
        wrapper.contractDetails(requestId, contractDetails(7003, "NYSE", "MARROW STEEL CO", "Basic Materials", "Steel"));
        wrapper.contractDetailsEnd(requestId);

        assertThat(wrapper.contractDetailsBySymbolRequests().answersOfFinishedRequests().get("MRWS"))
                .extracting(StockContractDetails::conId).containsExactly(7003);
    }

    /** IB answers a symbol it doesn't know with an error (200): that request ends, without a contract. */
    @Test
    void aSymbolIbDoesNotKnowEndsWithoutAContract() throws InterruptedException {
        int requestId = onlyRequestIdOf(wrapper.contractDetailsBySymbolRequests().expect(List.of("NONE")));

        wrapper.error(requestId, 0L, 200, "No security definition has been found for the request", "");

        assertThat(wrapper.contractDetailsBySymbolRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isTrue();
        assertThat(wrapper.contractDetailsBySymbolRequests().answersOfFinishedRequests()).isEmpty();
    }

    /** The two kinds of contract requests are numbered apart: an answer by contract id never lands among the symbols'. */
    @Test
    void aRequestByContractIdAndOneBySymbolStayApart() {
        wrapper.contractDetailsRequests().expect(List.of(APPLE_CON_ID));
        int requestId = onlyRequestIdOf(wrapper.contractDetailsBySymbolRequests().expect(List.of("VELQ")));

        wrapper.contractDetails(APPLE_DETAILS_REQUEST_ID, contractDetails(APPLE_CON_ID, "NASDAQ", "APPLE INC",
                "Technology", "Computers"));
        wrapper.contractDetailsEnd(APPLE_DETAILS_REQUEST_ID);
        wrapper.contractDetails(requestId, contractDetails(7001, "NASDAQ", "VELQUOR BIO INC", "Healthcare",
                "Biotechnology"));
        wrapper.contractDetailsEnd(requestId);

        assertThat(wrapper.contractDetailsRequests().answersOfFinishedRequests().keySet())
                .containsExactly(APPLE_CON_ID);
        assertThat(wrapper.contractDetailsBySymbolRequests().answersOfFinishedRequests().keySet())
                .containsExactly("VELQ");
    }

    // ── daily closes ────────────────────────────────────────────────────────────────────────────

    @Test
    void collectsTheDailyClosesOfEachRequestUnderItsContractId() throws InterruptedException {
        wrapper.dailyCloseRequests().expect(List.of(APPLE_CON_ID, SPY_CON_ID));

        wrapper.historicalData(APPLE_CLOSES_REQUEST_ID, bar("20261005", 333.5));
        wrapper.historicalData(APPLE_CLOSES_REQUEST_ID, bar("20261006", 335.0));
        wrapper.historicalDataEnd(APPLE_CLOSES_REQUEST_ID, "20251006", "20261006");
        wrapper.historicalData(SPY_CLOSES_REQUEST_ID, bar("20261006", 671.2));
        wrapper.historicalDataEnd(SPY_CLOSES_REQUEST_ID, "20251006", "20261006");

        assertThat(wrapper.dailyCloseRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isTrue();
        assertThat(wrapper.dailyCloseRequests().answersOfFinishedRequests())
                .containsOnlyKeys(APPLE_CON_ID, SPY_CON_ID)
                .containsEntry(APPLE_CON_ID, List.of(new DailyClose(LocalDate.of(2026, 10, 5), 333.5),
                        new DailyClose(LocalDate.of(2026, 10, 6), 335.0)))
                .containsEntry(SPY_CON_ID, List.of(new DailyClose(LocalDate.of(2026, 10, 6), 671.2)));
    }

    /** E.g. no market data permission for one contract: that request ends without closes, the others carry on. */
    @Test
    void anErrorEndsThatContractsRequestWithoutCloses() throws InterruptedException {
        wrapper.dailyCloseRequests().expect(List.of(APPLE_CON_ID, SPY_CON_ID));

        wrapper.historicalData(APPLE_CLOSES_REQUEST_ID, bar("20261006", 335.0));
        wrapper.historicalDataEnd(APPLE_CLOSES_REQUEST_ID, "20251006", "20261006");
        wrapper.error(SPY_CLOSES_REQUEST_ID, 0L, 162,
                "Historical Market Data Service error message: no market data permissions", "");

        assertThat(wrapper.dailyCloseRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isTrue();
        assertThat(wrapper.dailyCloseRequests().answersOfFinishedRequests()).containsOnlyKeys(APPLE_CON_ID);
    }

    /** What a timeout sees: a request that has not ended is left out, not served half-received. */
    @Test
    void leavesOutARequestThatHasNotEnded() throws InterruptedException {
        wrapper.dailyCloseRequests().expect(List.of(APPLE_CON_ID, SPY_CON_ID));

        wrapper.historicalData(APPLE_CLOSES_REQUEST_ID, bar("20261006", 335.0));
        wrapper.historicalDataEnd(APPLE_CLOSES_REQUEST_ID, "20251006", "20261006");
        wrapper.historicalData(SPY_CLOSES_REQUEST_ID, bar("20261005", 670.0));   // SPY's closes are still coming in

        assertThat(wrapper.dailyCloseRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isFalse();
        assertThat(wrapper.dailyCloseRequests().answersOfFinishedRequests()).containsOnlyKeys(APPLE_CON_ID);
    }

    /**
     * The closes go in rounds of up to 50, on the same batch. A round still running at its timeout ends later, during the
     * next round's wait: that ends only its own round's request — its closes are still kept — and the next round waits
     * for its own requests.
     */
    @Test
    void aLateEndOfAnEarlierRoundDoesNotEndTheNextRoundsWait() throws InterruptedException {
        wrapper.dailyCloseRequests().expect(List.of(APPLE_CON_ID));    // the first round, not ended at its timeout
        wrapper.dailyCloseRequests().expect(List.of(SPY_CON_ID));      // the second round

        wrapper.historicalData(APPLE_CLOSES_REQUEST_ID, bar("20261006", 335.0));
        wrapper.historicalDataEnd(APPLE_CLOSES_REQUEST_ID, "20251006", "20261006");

        assertThat(wrapper.dailyCloseRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isFalse();

        wrapper.historicalData(SPY_CLOSES_REQUEST_ID, bar("20261006", 671.2));
        wrapper.historicalDataEnd(SPY_CLOSES_REQUEST_ID, "20251006", "20261006");

        assertThat(wrapper.dailyCloseRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isTrue();
        assertThat(wrapper.dailyCloseRequests().answersOfFinishedRequests()).containsOnlyKeys(APPLE_CON_ID, SPY_CON_ID);
    }

    @Test
    void skipsABarWhoseDateCannotBeRead() {
        wrapper.dailyCloseRequests().expect(List.of(APPLE_CON_ID));

        wrapper.historicalData(APPLE_CLOSES_REQUEST_ID, bar("not a date", 1.0));
        wrapper.historicalData(APPLE_CLOSES_REQUEST_ID, bar("20261006 16:00:00 US/Eastern", 335.0));
        wrapper.historicalDataEnd(APPLE_CLOSES_REQUEST_ID, "20251006", "20261006");

        assertThat(wrapper.dailyCloseRequests().answersOfFinishedRequests().get(APPLE_CON_ID))
                .containsExactly(new DailyClose(LocalDate.of(2026, 10, 6), 335.0));
    }

    // ── Dow Jones's headlines ───────────────────────────────────────────────────────────────────

    @Test
    void collectsEachContractsHeadlinesWithTheirTime() throws InterruptedException {
        RequestBatch<Integer, NewsHeadline> newsRound = wrapper.startNewsRound();
        newsRound.expect(List.of(APPLE_CON_ID, MICROSOFT_CON_ID));
        int appleRequestId = PortfolioWrapper.FIRST_NEWS_REQUEST_ID;
        int microsoftRequestId = PortfolioWrapper.FIRST_NEWS_REQUEST_ID + 1;

        wrapper.historicalNews(appleRequestId, "2026-10-12 10:25:00.0", "DJ-N", "DJ-N$1",
                "{A:800015:L:en}Apple Price Target Raised to $300.00/Share From $280.00 by Wedbush");
        wrapper.historicalNewsEnd(appleRequestId, false);
        wrapper.historicalNewsEnd(microsoftRequestId, false);   // no headline at all

        assertThat(wrapper.newsRequests().awaitAllFinished(0, TimeUnit.SECONDS)).isTrue();
        assertThat(wrapper.newsRequests().answersOfFinishedRequests()).containsOnlyKeys(APPLE_CON_ID);
        assertThat(wrapper.newsRequests().answersOfFinishedRequests().get(APPLE_CON_ID).getFirst().publishedAt())
                .isEqualTo(LocalDateTime.of(2026, 10, 12, 10, 25));
    }

    /** A page comes after the previous one's end: its round numbers its requests past the previous round's. */
    @Test
    void aLateHeadlineOfAnEarlierRoundIsDropped() {
        wrapper.startNewsRound().expect(List.of(APPLE_CON_ID));
        int firstRoundRequestId = PortfolioWrapper.FIRST_NEWS_REQUEST_ID;
        wrapper.startNewsRound().expect(List.of(APPLE_CON_ID));
        int secondRoundRequestId = PortfolioWrapper.FIRST_NEWS_REQUEST_ID + PortfolioWrapper.NEWS_REQUEST_IDS_PER_ROUND;

        wrapper.historicalNews(firstRoundRequestId, "2026-10-12 10:25:00.0", "DJ-N", "DJ-N$late", "A late one");
        wrapper.historicalNews(secondRoundRequestId, "2026-05-28 09:00:00.0", "DJ-N", "DJ-N$old", "An older one");
        wrapper.historicalNewsEnd(secondRoundRequestId, false);

        assertThat(wrapper.newsRequests().answersOfFinishedRequests().get(APPLE_CON_ID))
                .extracting(NewsHeadline::articleId)
                .containsExactly("DJ-N$old");
    }

    @Test
    void skipsAHeadlineWhoseTimeCannotBeRead() {
        wrapper.startNewsRound().expect(List.of(APPLE_CON_ID));
        int requestId = PortfolioWrapper.FIRST_NEWS_REQUEST_ID;

        wrapper.historicalNews(requestId, "not a time", "DJ-N", "DJ-N$1", "A headline");
        wrapper.historicalNews(requestId, "2026-10-12 10:25:00.0", "DJ-N", "DJ-N$2", "Another headline");
        wrapper.historicalNewsEnd(requestId, false);

        assertThat(wrapper.newsRequests().answersOfFinishedRequests().get(APPLE_CON_ID))
                .extracting(NewsHeadline::articleId)
                .containsExactly("DJ-N$2");
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────

    private Bar bar(String time, double close) {
        return new Bar(time, close, close, close, close, Decimal.get(0), 0, Decimal.get(0));
    }

    /** The request id of a batch sent for one key. */
    private int onlyRequestIdOf(Map<Integer, ?> keyByRequestId) {
        return keyByRequestId.keySet().iterator().next();
    }

    private ContractDetails contractDetails(int conId, String primaryExchange, String companyName, String industry,
                                            String category) {
        ContractDetails contractDetails = new ContractDetails();
        contractDetails.contract().conid(conId);
        contractDetails.contract().primaryExch(primaryExchange);
        contractDetails.longName(companyName);
        contractDetails.industry(industry);
        contractDetails.category(category);
        return contractDetails;
    }

    private void reportPosition(String symbol, int conId, double quantity) {
        Contract contract = new Contract();
        contract.symbol(symbol);
        contract.conid(conId);
        contract.secType("STK");
        contract.currency("USD");
        wrapper.updatePortfolio(contract, Decimal.get(quantity), 200.0, quantity * 200.0, 150.0, 0.0, 0.0, ACCOUNT);
    }
}
