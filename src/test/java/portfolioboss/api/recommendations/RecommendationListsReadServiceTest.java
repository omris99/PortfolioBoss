package portfolioboss.api.recommendations;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import portfolioboss.ai.Sentiment;
import portfolioboss.ai.StockAnalysisResult;
import portfolioboss.api.marketdata.response.CompanyInfoResponse;
import portfolioboss.api.recommendations.response.FollowedStockResponse;
import portfolioboss.api.recommendations.response.ListedStockResponse;
import portfolioboss.api.recommendations.response.RecommendationListResponse;
import portfolioboss.api.recommendations.response.RecommendationListsResponse;
import portfolioboss.db.analysis.StockAnalysisEntity;
import portfolioboss.db.analysis.StockAnalysisRepository;
import portfolioboss.db.followedstocks.FollowedStockEntity;
import portfolioboss.db.investors.InvestorRepository;
import portfolioboss.db.recommendationlists.StockListsDownloadEntity;
import portfolioboss.ib.DailyClose;
import portfolioboss.ib.Holding;
import portfolioboss.ib.PortfolioSnapshot;
import portfolioboss.model.recommendations.RecommendationCheck;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.RuleInWords;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.sources.CompanyFacts;
import portfolioboss.sources.EarningsDate;
import portfolioboss.sources.finviz.FinvizScreens;
import portfolioboss.sync.PortfolioSyncService;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.IntToDoubleFunction;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.BDDMockito.given;

/**
 * The Recommendations lists from Finviz as the page reads them (RECOMMENDATIONS_FINVIZ_TODO.md, session 3), against the
 * real PostgreSQL test database, with Finviz's screens a stand-in ({@code @MockitoBean}: only whether Finviz is
 * connected is asked). Every stock is made up. A download of three stocks in fast growth — NOVO and VELQ, and AAPL, which
 * the account holds and which is in the value list too —, with a year of closes for AAPL and VELQ, VELQ at half AAPL's
 * price every day: they move together exactly.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({PortfolioSyncService.class, RecommendationListsReadService.class, OpenHoldingsBesideTheStocks.class})
class RecommendationListsReadServiceTest {

    private static final String ACCOUNT = "U1234567";
    private static final Instant SYNCED_AT = Instant.parse("2026-05-08T12:00:00Z");
    private static final Instant DOWNLOADED_AT = Instant.parse("2026-05-08T12:00:00Z");
    private static final LocalDate START = LocalDate.of(2025, 5, 1);
    private static final int YEAR_OF_CLOSES = 250;
    private static final int APPLE_CON_ID = 265598;
    private static final int VELQ_CON_ID = 9001;
    private static final int STRX_CON_ID = 9003;
    private static final Instant STARRED_AT = Instant.parse("2026-05-08T13:00:00Z");
    /** A report the screen shows from before the download: the latest, not the next. */
    private static final EarningsDate LATEST_REPORT =
            new EarningsDate(LocalDate.of(2026, 4, 30), EarningsDate.AFTER_THE_MARKET_CLOSES);
    private static final EarningsDate NEXT_REPORT =
            new EarningsDate(LocalDate.of(2026, 5, 20), EarningsDate.BEFORE_THE_MARKET_OPENS);

    @Autowired
    private PortfolioSyncService syncService;

    @Autowired
    private RecommendationListsReadService recommendationListsReadService;

    @Autowired
    private InvestorRepository investorRepository;

    @Autowired
    private StockAnalysisRepository stockAnalysisRepository;

    @Autowired
    private TestEntityManager entityManager;

    @MockitoBean
    private FinvizScreens finvizScreens;

    @Test
    void beforeTheFirstDownloadThereIsNoListAndNoError() {
        given(finvizScreens.isConnected()).willReturn(true);

        RecommendationListsResponse lists = readTheLists();

        assertThat(lists.finvizConnected()).isTrue();
        assertThat(lists.downloadedAt()).isNull();
        assertThat(lists.lists()).isEmpty();
    }

    /** Fast growth by its sales growth of the past 5 years, highest first; the screen's count beside it. */
    @Test
    void eachListIsInItsOrderWithItsScreensCount() {
        storeTheSyncAndTheDownload();

        RecommendationListsResponse lists = readTheLists();

        assertThat(lists.downloadedAt()).isEqualTo(DOWNLOADED_AT);
        assertThat(lists.lists()).extracting(RecommendationListResponse::recommendationList)
                .containsExactly(RecommendationList.FAST_GROWTH, RecommendationList.SLOW_GROWTH,
                        RecommendationList.VALUE);
        RecommendationListResponse fastGrowth = lists.lists().getFirst();
        assertThat(fastGrowth.stockCountInTheScreen()).isEqualTo(45);
        assertThat(fastGrowth.stocks()).extracting(stock -> stock.figures().symbol())
                .containsExactly("NOVO", "VELQ", "AAPL");
        assertThat(lists.lists().get(1).stocks()).isEmpty();
    }

    @Test
    void aRecommendedStockHasItsPlaceAndEveryStockItsUpsideToTheAnalystsTarget() {
        storeTheSyncAndTheDownload();

        ListedStockResponse velq = fastGrowthStockNamed("VELQ");

        assertThat(velq.placeAmongTheRecommendations()).isEqualTo(1);
        assertThat(velq.upsideToTheAnalystsTargetPercent()).isCloseTo(29.2, within(0.001));
        assertThat(fastGrowthStockNamed("NOVO").placeAmongTheRecommendations()).isNull();
    }

    @Test
    void aStockInTwoListsNamesTheOtherAndAHeldStockWhoHoldsIt() {
        storeTheSyncAndTheDownload();
        long accountOwnerId = investorRepository.accountOwner().id();

        RecommendationListsResponse lists = readTheLists();

        ListedStockResponse appleInFastGrowth = stockNamed(lists.lists().getFirst(), "AAPL");
        ListedStockResponse appleInValue = stockNamed(lists.lists().get(2), "AAPL");
        assertThat(appleInFastGrowth.alsoInLists()).containsExactly(RecommendationList.VALUE);
        assertThat(appleInValue.alsoInLists()).containsExactly(RecommendationList.FAST_GROWTH);
        assertThat(appleInFastGrowth.heldByInvestorIds()).containsExactly(accountOwnerId);
        assertThat(fastGrowthStockNamed("VELQ").heldByInvestorIds()).isEmpty();
    }

    /** VELQ is AAPL at half the price: the correlation is 1. NOVO's contract TWS hasn't found yet. */
    @Test
    void theMomentumAndTheHoldingsItMovesWithComeFromTheStoredCloses() {
        storeTheSyncAndTheDownload();

        ListedStockResponse velq = fastGrowthStockNamed("VELQ");
        ListedStockResponse novo = fastGrowthStockNamed("NOVO");

        assertThat(velq.momentum()).isNotNull();
        assertThat(velq.correlations()).singleElement()
                .satisfies(correlation -> {
                    assertThat(correlation.symbol()).isEqualTo("AAPL");
                    assertThat(correlation.coefficient()).isCloseTo(1.0, within(1e-9));
                });
        assertThat(novo.conId()).isNull();
        assertThat(novo.momentum()).isNull();
        assertThat(novo.correlations()).isEmpty();
    }

    /**
     * The company risks are read from the screen's own figures; its report date counts as the next only from the
     * download's day on (session 0: Finviz shows the latest report until it shows the next).
     */
    @Test
    void theCompanyRisksComeFromTheScreensFiguresAndOnlyAReportAheadIsTheNext() {
        storeTheSyncAndTheDownload();

        CompanyInfoResponse velq = fastGrowthStockNamed("VELQ").companyInfo();
        CompanyInfoResponse novo = fastGrowthStockNamed("NOVO").companyInfo();

        assertThat(velq.answeredBy()).isEqualTo("Finviz");
        assertThat(velq.answeredAt()).isEqualTo(DOWNLOADED_AT);
        assertThat(velq.companyFacts()).isEqualTo(new CompanyFacts(9.4, 15.3, 0.42, 34.1));
        assertThat(velq.nextEarningsDate()).isEqualTo(NEXT_REPORT);
        assertThat(velq.riskSigns()).isEmpty();
        assertThat(novo.nextEarningsDate()).isNull();
    }

    /**
     * Session 3א2: a stock keeps its paid analysis from an earlier download — VELQ was analyzed as a stock of
     * yesterday's lists. Never analyzed, NOVO has none.
     */
    @Test
    void aStockKeepsItsLatestAnalysisFromAnEarlierDownload() {
        StockListsDownloadEntity yesterdaysDownload = new StockListsDownloadEntity("Finviz",
                DOWNLOADED_AT.minusSeconds(86_400),
                Map.of(RecommendationList.FAST_GROWTH, List.of(screenedStockOf("VELQ", 60.0, NEXT_REPORT))),
                Map.of(), Map.of(RecommendationList.FAST_GROWTH, 1), Map.of());
        entityManager.persist(yesterdaysDownload);
        Instant analyzedAt = DOWNLOADED_AT.minusSeconds(3_600);
        stockAnalysisRepository.save(new StockAnalysisEntity(yesterdaysDownload.listedStocks().getFirst(), analyzedAt,
                "claude-sonnet-5-5", new StockAnalysisResult(List.of(), List.of(), List.of(), Sentiment.NEUTRAL,
                "Nothing new.", null, List.of()), null, 10_500, 900, 5, new BigDecimal("0.030000")));
        storeTheSyncAndTheDownload();

        assertThat(fastGrowthStockNamed("VELQ").analysis().analyzedAt()).isEqualTo(analyzedAt);
        assertThat(fastGrowthStockNamed("NOVO").analysis()).isNull();
    }

    /** Decision 10: without Finviz the lists stored before are still shown, and the page is told. */
    @Test
    void withoutFinvizTheStoredListsAreShownAndThePageIsTold() {
        storeTheSyncAndTheDownload();
        given(finvizScreens.isConnected()).willReturn(false);

        RecommendationListsResponse lists = readTheLists();

        assertThat(lists.finvizConnected()).isFalse();
        assertThat(lists.lists().getFirst().stocks()).hasSize(3);
    }

    /**
     * Session 3ג: each list with its rules in words — the screen's filters, the value list's own P/B rule after them, the
     * order and the recommendation rule —, and each stock with that rule checked on it. VELQ's gross margin, 71.2%, and
     * its target, 29.2% above the price, pass both checks.
     */
    @Test
    void eachListComesWithItsRulesInWordsAndEachStockWithItsChecks() {
        storeTheSyncAndTheDownload();

        RecommendationListsResponse lists = readTheLists();

        RecommendationListResponse fastGrowth = lists.lists().getFirst();
        RecommendationListResponse value = lists.lists().get(2);
        assertThat(lists.mostRecommendationsInAList()).isEqualTo(3);
        assertThat(fastGrowth.screenRules().getFirst())
                .isEqualTo(new RuleInWords("Market cap over $300M", List.of("marketCapMillions")));
        assertThat(value.screenRules().getLast().words()).isEqualTo("PortfolioBoss’s own rule: a P/B up to 1.2");
        assertThat(fastGrowth.sortedByMetric()).isEqualTo("salesGrowthPast5YearsPercent");
        assertThat(fastGrowth.sortedFromTheHighest()).isTrue();
        assertThat(fastGrowth.orderInWords()).startsWith("Sorted by sales growth over the past 5 years");
        assertThat(fastGrowth.recommendationRule()).extracting(RuleInWords::words)
                .containsExactly("Gross margin 70% or more", "Analysts’ target 15% or more above the price");
        assertThat(stockNamed(fastGrowth, "VELQ").recommendationChecks()).extracting(RecommendationCheck::passes)
                .containsExactly(true, true);
    }

    /** The page writes each metric a rule names from the stock it is given: a name it can't find would show nothing. */
    @Test
    void everyMetricARuleNamesIsOneThePageHas() {
        storeTheSyncAndTheDownload();
        List<String> metricsOfAStock = new ArrayList<>(Arrays.stream(ScreenedStock.class.getRecordComponents())
                .map(RecordComponent::getName)
                .toList());
        metricsOfAStock.add("upsideToTheAnalystsTargetPercent");   // a ListedStockResponse component, beside them

        readTheLists().lists().stream()
                .flatMap(list -> Stream.concat(list.screenRules().stream(), list.recommendationRule().stream()))
                .flatMap(rule -> rule.metrics().stream())
                .forEach(metric -> assertThat(metricsOfAStock).contains(metric));
    }

    // ── the followed stocks (session 5) ─────────────────────────────────────────────────────────

    /** VELQ starred at 50; its closes are read, so its change is from IB's last close — AAPL's half. */
    @Test
    void aFollowedStockStillInTheListsIsItsFirstListsRow() {
        storeTheSyncAndTheDownload();
        follow("VELQ", VELQ_CON_ID, screenedStockOf("VELQ", 60.0, NEXT_REPORT), 50.0, STARRED_AT);

        RecommendationListsResponse lists = readTheLists();

        FollowedStockResponse velq = lists.followedStocks().getFirst();
        assertThat(velq.symbol()).isEqualTo("VELQ");
        assertThat(velq.inTheLists()).isTrue();
        assertThat(velq.followedAt()).isEqualTo(STARRED_AT);
        assertThat(velq.figuresDownloadedAt()).isEqualTo(DOWNLOADED_AT);
        assertThat(velq.stock()).isEqualTo(stockNamed(lists.lists().getFirst(), "VELQ"));
        double lastClose = appleClose(YEAR_OF_CLOSES - 1) / 2;
        assertThat(velq.changeSinceTheStarPercent()).isCloseTo((lastClose / 50.0 - 1) * 100, within(1e-9));
    }

    /**
     * STRX left the lists after yesterday's download: it is built from its own latest figures — at 40, its target 52 —,
     * without a place, other lists or a rule's checks, its Analyze by its row of yesterday, its next report Finnhub's.
     * Its closes aren't stored, so its change is from the figures' price.
     */
    @Test
    void aFollowedStockThatLeftTheListsIsBuiltFromItsOwnFigures() {
        StockListsDownloadEntity yesterdaysDownload = new StockListsDownloadEntity("Finviz",
                DOWNLOADED_AT.minusSeconds(86_400),
                Map.of(RecommendationList.SLOW_GROWTH, List.of(screenedStockOf("STRX", 30.0, null))),
                Map.of(), Map.of(RecommendationList.SLOW_GROWTH, 1), Map.of("STRX", STRX_CON_ID));
        entityManager.persist(yesterdaysDownload);
        storeTheSyncAndTheDownload();
        Instant refreshedAt = DOWNLOADED_AT.plusSeconds(60);
        FollowedStockEntity strx = follow("STRX", STRX_CON_ID, strxAt40WithATargetOf52(), 50.0, STARRED_AT);
        strx.changeFigures(strxAt40WithATargetOf52(), refreshedAt);
        strx.markRefreshed(NEXT_REPORT, refreshedAt);

        RecommendationListsResponse lists = readTheLists();

        FollowedStockResponse followedStrx = lists.followedStocks().getFirst();
        assertThat(followedStrx.inTheLists()).isFalse();
        assertThat(followedStrx.figuresDownloadedAt()).isEqualTo(refreshedAt);
        assertThat(followedStrx.changeSinceTheStarPercent()).isCloseTo(-20.0, within(1e-9));
        ListedStockResponse stock = followedStrx.stock();
        assertThat(stock.listedStockId()).isEqualTo(yesterdaysDownload.listedStocks().getFirst().id());
        assertThat(stock.conId()).isEqualTo(STRX_CON_ID);
        assertThat(stock.figures().price()).isEqualTo(40.0);
        assertThat(stock.upsideToTheAnalystsTargetPercent()).isCloseTo(30.0, within(1e-9));
        assertThat(stock.placeAmongTheRecommendations()).isNull();
        assertThat(stock.alsoInLists()).isEmpty();
        assertThat(stock.recommendationChecks()).isEmpty();
        assertThat(stock.momentum()).isNull();
        assertThat(stock.companyInfo().nextEarningsDate()).isEqualTo(NEXT_REPORT);
        assertThat(stock.companyInfo().answeredAt()).isEqualTo(refreshedAt);
    }

    /** NOVO's screen shows its latest report, already past; followed, its next report is the one Finnhub gave. */
    @Test
    void aFollowedStocksNextReportIsFinnhubsInItsListsRowToo() {
        storeTheSyncAndTheDownload();
        follow("NOVO", null, screenedStockOf("NOVO", 80.0, LATEST_REPORT), 100.0, STARRED_AT)
                .markRefreshed(NEXT_REPORT, DOWNLOADED_AT);

        assertThat(fastGrowthStockNamed("NOVO").companyInfo().nextEarningsDate()).isEqualTo(NEXT_REPORT);
    }

    @Test
    void theLatestStarIsFirst() {
        storeTheSyncAndTheDownload();
        follow("VELQ", VELQ_CON_ID, screenedStockOf("VELQ", 60.0, NEXT_REPORT), 50.0, STARRED_AT);
        follow("NOVO", null, screenedStockOf("NOVO", 80.0, LATEST_REPORT), 100.0, STARRED_AT.plusSeconds(60));

        assertThat(readTheLists().followedStocks()).extracting(FollowedStockResponse::symbol)
                .containsExactly("NOVO", "VELQ");
    }

    @Test
    void withoutAStarThereIsNoFollowedStock() {
        storeTheSyncAndTheDownload();

        assertThat(readTheLists().followedStocks()).isEmpty();
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────

    private FollowedStockEntity follow(String symbol, Integer conId, ScreenedStock figures, double priceAtTheStar,
                                      Instant followedAt) {
        FollowedStockEntity followedStock =
                new FollowedStockEntity(symbol, conId, figures, DOWNLOADED_AT, priceAtTheStar, followedAt);
        entityManager.persist(followedStock);
        return followedStock;
    }

    /** STRX's own latest row: a price of 40, the analysts' target 52 — 30% above it. */
    private ScreenedStock strxAt40WithATargetOf52() {
        return new ScreenedStock("STRX", "STRX Inc", "Industrials", "Engineering", "USA", 2100.0, 40.0, 18.0, 15.0,
                1.1, 2.0, 0.9, 20.0, 10.0, 30.0, 6.0, 40.0, 12.0, 8.0, 0.5, null, 52.0, 2.0);
    }

    /** The account holds AAPL; the closes of AAPL and VELQ are stored; the lists were downloaded the same day. */
    private void storeTheSyncAndTheDownload() {
        Holding appleHolding =
                new Holding("AAPL", APPLE_CON_ID, "STK", "USD", 10, 150.0, 1500.0, 120.0, 300.0, 0.0, ACCOUNT);
        syncService.sync(new PortfolioSnapshot(ACCOUNT, SYNCED_AT, 100_000.0, 25_000.0, List.of(appleHolding)), Map.of(
                APPLE_CON_ID, series(this::appleClose),
                VELQ_CON_ID, series(day -> appleClose(day) / 2)));
        ScreenedStock velq = screenedStockOf("VELQ", 60.0, NEXT_REPORT);
        ScreenedStock novo = screenedStockOf("NOVO", 80.0, LATEST_REPORT);
        ScreenedStock apple = screenedStockOf("AAPL", 40.0, NEXT_REPORT);
        entityManager.persist(new StockListsDownloadEntity("Finviz", DOWNLOADED_AT,
                Map.of(RecommendationList.FAST_GROWTH, List.of(velq, novo, apple),
                        RecommendationList.SLOW_GROWTH, List.of(),
                        RecommendationList.VALUE, List.of(apple)),
                Map.of(RecommendationList.FAST_GROWTH, List.of(velq)),
                Map.of(RecommendationList.FAST_GROWTH, 45, RecommendationList.SLOW_GROWTH, 453,
                        RecommendationList.VALUE, 247),
                Map.of("VELQ", VELQ_CON_ID, "AAPL", APPLE_CON_ID)));
    }

    /**
     * The API reads in a later request than the sync and the download: {@code clear()} gives the test the same
     * starting point, so the read loads them from the database.
     */
    private RecommendationListsResponse readTheLists() {
        entityManager.flush();
        entityManager.clear();
        return recommendationListsReadService.currentLists();
    }

    private ListedStockResponse fastGrowthStockNamed(String symbol) {
        return stockNamed(readTheLists().lists().getFirst(), symbol);
    }

    private ListedStockResponse stockNamed(RecommendationListResponse list, String symbol) {
        return list.stocks().stream()
                .filter(stock -> stock.figures().symbol().equals(symbol))
                .findFirst()
                .orElseThrow();
    }

    /**
     * A made-up stock at a price of 100, the analysts' target 129.2 — 29.2% above it —, a P/B of 0.9 that the value
     * list keeps, and a healthy company's figures: no company risk.
     */
    private ScreenedStock screenedStockOf(String symbol, double salesGrowthPast5YearsPercent,
                                          EarningsDate latestOrNextEarningsDate) {
        return new ScreenedStock(symbol, symbol + " Inc", "Technology", "Software", "USA", 5230.40, 100.0, 34.1, 28.4,
                1.4, 6.1, 0.9, 30.2, 12.5, salesGrowthPast5YearsPercent, 9.4, 71.2, 22.1, 15.3, 0.42,
                latestOrNextEarningsDate, 129.2, 1.8);
    }

    private double appleClose(int day) {
        return 100 + day * 0.2 + 3 * Math.sin(day / 3.0);
    }

    private List<DailyClose> series(IntToDoubleFunction priceOfDay) {
        List<DailyClose> closes = new ArrayList<>();
        for (int day = 0; day < YEAR_OF_CLOSES; day++) {
            closes.add(new DailyClose(START.plusDays(day), priceOfDay.applyAsDouble(day)));
        }
        return closes;
    }
}
