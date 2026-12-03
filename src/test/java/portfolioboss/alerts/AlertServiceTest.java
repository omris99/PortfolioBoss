package portfolioboss.alerts;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import portfolioboss.calculation.alerts.AlertSetting;
import portfolioboss.calculation.splits.StockSplit;
import portfolioboss.db.alerts.AlertSettingEntity;
import portfolioboss.db.alerts.AlertSettingRepository;
import portfolioboss.db.followedstocks.FollowedStockEntity;
import portfolioboss.db.recommendationlists.StockListsDownloadEntity;
import portfolioboss.db.recommendationlists.StockListsDownloadRepository;
import portfolioboss.db.splits.StockSplitEntity;
import portfolioboss.db.splits.StockSplitRepository;
import portfolioboss.ib.DailyClose;
import portfolioboss.ib.Holding;
import portfolioboss.ib.PortfolioSnapshot;
import portfolioboss.model.alerts.AlertType;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.sync.PortfolioSyncService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The check, "seen" and the settings' Save against the real PostgreSQL test database — what they store in the
 * {@code alert} and {@code alert_setting} tables; what the bell reads of them is {@code AlertsReadServiceTest}'s. Two
 * made-up holdings, ABCD and WXYZ, 100 shares each at an average of $100; a P&L of −2,000 is −20%. The "trades" alert is
 * turned off in each test — a holding synced without trades has the "no buy entered" warning —, except in the one about
 * it. The Recommendations lists' downloads are stored as the download stores them, with made-up stocks, VELQ and MRWS.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({AlertService.class, PortfolioSyncService.class})
class AlertServiceTest {

    private static final String ACCOUNT = "U7654321";
    private static final int ABCD_CON_ID = 8101;
    private static final int WXYZ_CON_ID = 8102;
    private static final Instant FIRST_SYNC = Instant.parse("2026-11-10T21:40:00Z");
    private static final Instant SECOND_SYNC = Instant.parse("2026-11-11T21:40:00Z");
    private static final Instant THIRD_SYNC = Instant.parse("2026-11-12T21:40:00Z");
    private static final Instant FIRST_DOWNLOAD = Instant.parse("2026-11-10T21:30:00Z");
    private static final Instant SECOND_DOWNLOAD = Instant.parse("2026-11-11T21:30:00Z");
    private static final int VELQ_CON_ID = 9001;
    private static final int MRWS_CON_ID = 9002;
    /** Both made-up stocks' contracts, as an earlier download found them. */
    private static final Map<String, Integer> BOTH_CONTRACTS_FOUND = Map.of("VELQ", VELQ_CON_ID, "MRWS", MRWS_CON_ID);
    private static final AlertSetting TRADES_ALERT_OFF = new AlertSetting(AlertType.TRADES_DONT_MATCH_IB, false, null);

    @Autowired
    private AlertService alertService;

    @Autowired
    private PortfolioSyncService portfolioSyncService;

    @Autowired
    private AlertSettingRepository alertSettingRepository;

    @Autowired
    private StockListsDownloadRepository stockListsDownloadRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StockSplitRepository stockSplitRepository;

    @BeforeEach
    void turnOffTheTradesAlert() {
        alertSettingRepository.save(new AlertSettingEntity(TRADES_ALERT_OFF));
    }

    @Test
    void nothingIsCheckedBeforeTheFirstSync() {
        alertService.checkAlerts();

        assertThat(countOf("select count(*) from alert")).isZero();
    }

    /** Nothing is open yet, so what is true now becomes an alert: the starting point. */
    @Test
    void theFirstCheckAlertsWhatIsTrueNow() {
        syncAt(FIRST_SYNC, -2_000, 0);

        alertService.checkAlerts();

        assertThat(jdbc.queryForMap("select alert_type, con_id, symbol, subject, message, ended_at, seen_at from alert"))
                .containsEntry("alert_type", "FAR_BELOW_AVERAGE_COST")
                .containsEntry("con_id", ABCD_CON_ID)
                .containsEntry("symbol", "ABCD")
                .containsEntry("subject", null)
                .containsEntry("message", "Down 20.0% from the average cost of 100.00")
                .containsEntry("ended_at", null)
                .containsEntry("seen_at", null);
    }

    @Test
    void aSecondCheckOfTheSameFiguresAddsNothing() {
        syncAt(FIRST_SYNC, -2_000, 0);
        alertService.checkAlerts();

        syncAt(SECOND_SYNC, -2_000, 0);
        alertService.checkAlerts();

        assertThat(countOf("select count(*) from alert")).isEqualTo(1);
    }

    /** No longer true: the alert ends. True again: a new alert, and the ended one stays in the history. */
    @Test
    void aConditionNoLongerTrueEndsAndComingBackIsANewAlert() {
        syncAt(FIRST_SYNC, -2_000, 0);
        alertService.checkAlerts();

        syncAt(SECOND_SYNC, -500, 0);
        alertService.checkAlerts();
        assertThat(countOf("select count(*) from alert where ended_at is not null")).isEqualTo(1);

        syncAt(THIRD_SYNC, -2_000, 0);
        alertService.checkAlerts();
        assertThat(countOf("select count(*) from alert")).isEqualTo(2);
        assertThat(countOf("select count(*) from alert where ended_at is null")).isEqualTo(1);
    }

    @Test
    void aHoldingsWarningIsAnAlertWhenTheTradesAlertIsOn() {
        alertSettingRepository.deleteAll();   // every type on, as it starts
        syncAt(FIRST_SYNC, 0, 0);

        alertService.checkAlerts();

        assertThat(jdbc.queryForList("select subject from alert where alert_type = 'TRADES_DONT_MATCH_IB'",
                String.class)).containsExactly("NO_TRADES_LOGGED", "NO_TRADES_LOGGED");
    }

    /** STOCK_SPLITS_TODO.md: 25 ABCD typed in before a split of 4 for 1 are IB's 100 — no warning, so no alert. */
    @Test
    void tradesHeldThroughASplitMatchIbAndMakeNoAlert() {
        alertSettingRepository.deleteAll();   // every type on, as it starts
        syncAt(FIRST_SYNC, 0, 0);
        typeInABuy(ABCD_CON_ID, LocalDate.of(2026, 10, 1), "25", "400");
        typeInABuy(WXYZ_CON_ID, LocalDate.of(2026, 10, 1), "100", "100");
        stockSplitRepository.save(new StockSplitEntity(new StockSplit("A1", "ABCD", ABCD_CON_ID, ABCD_CON_ID,
                LocalDateTime.of(2026, 10, 15, 20, 25), 1, 4), FIRST_SYNC));
        entityManager.flush();
        entityManager.clear();

        alertService.checkAlerts();

        assertThat(countOf("select count(*) from alert where alert_type = 'TRADES_DONT_MATCH_IB'")).isZero();
    }

    // ── the Recommendations lists (RECOMMENDATIONS_FINVIZ_TODO.md, session 3ב) ───────────────────────

    /** VELQ is the fast growth list's first recommendation; MRWS is on the list, not recommended: no alert. */
    @Test
    void aRecommendationOfTheLatestDownloadIsAnAlertWithoutAHolding() {
        syncAt(FIRST_SYNC, 0, 0);
        storeDownload(FIRST_DOWNLOAD, Map.of(RecommendationList.FAST_GROWTH, List.of("VELQ", "MRWS")),
                Map.of(RecommendationList.FAST_GROWTH, List.of("VELQ")), BOTH_CONTRACTS_FOUND);

        alertService.checkAlerts();

        assertThat(jdbc.queryForMap("select alert_type, con_id, symbol, subject, message from alert"))
                .containsEntry("alert_type", "BECAME_A_RECOMMENDATION")
                .containsEntry("con_id", VELQ_CON_ID)
                .containsEntry("symbol", "VELQ")
                .containsEntry("subject", "FAST_GROWTH")
                .containsEntry("message", "Became a recommendation: fast growth, #1");
    }

    /** The user's rule of 29.11: a stock in two lists can be recommended in both — each list its own alert. */
    @Test
    void aStockRecommendedInTwoListsIsTwoAlerts() {
        syncAt(FIRST_SYNC, 0, 0);
        storeDownload(FIRST_DOWNLOAD,
                Map.of(RecommendationList.SLOW_GROWTH, List.of("MRWS", "VELQ"), RecommendationList.VALUE, List.of("VELQ")),
                Map.of(RecommendationList.SLOW_GROWTH, List.of("MRWS", "VELQ"), RecommendationList.VALUE, List.of("VELQ")),
                BOTH_CONTRACTS_FOUND);

        alertService.checkAlerts();

        assertThat(jdbc.queryForList("select subject, message from alert where symbol = 'VELQ' order by subject"))
                .extracting(row -> row.get("subject"), row -> row.get("message"))
                .containsExactly(
                        tuple("SLOW_GROWTH", "Became a recommendation: slow growth, #2"),
                        tuple("VALUE", "Became a recommendation: value, #1"));
    }

    /** An alert is kept by contract: a symbol TWS hasn't found has none. */
    @Test
    void aRecommendationWhoseContractIsntFoundIsNoAlert() {
        syncAt(FIRST_SYNC, 0, 0);
        storeDownload(FIRST_DOWNLOAD, Map.of(RecommendationList.FAST_GROWTH, List.of("VELQ")),
                Map.of(RecommendationList.FAST_GROWTH, List.of("VELQ")), Map.of());

        alertService.checkAlerts();

        assertThat(countOf("select count(*) from alert")).isZero();
    }

    /** The place is only in the words: from #2 to #1 is the same recommendation, still open, its words of then. */
    @Test
    void aRecommendationMovingUpAPlaceStaysOneAlert() {
        syncAt(FIRST_SYNC, 0, 0);
        storeDownload(FIRST_DOWNLOAD, Map.of(RecommendationList.FAST_GROWTH, List.of("MRWS", "VELQ")),
                Map.of(RecommendationList.FAST_GROWTH, List.of("MRWS", "VELQ")), BOTH_CONTRACTS_FOUND);
        alertService.checkAlerts();

        storeDownload(SECOND_DOWNLOAD, Map.of(RecommendationList.FAST_GROWTH, List.of("VELQ")),
                Map.of(RecommendationList.FAST_GROWTH, List.of("VELQ")), BOTH_CONTRACTS_FOUND);
        alertService.checkAlerts();

        assertThat(jdbc.queryForList("select message from alert where symbol = 'VELQ' and ended_at is null",
                String.class)).containsExactly("Became a recommendation: fast growth, #2");
        assertThat(countOf("select count(*) from alert where symbol = 'VELQ'")).isEqualTo(1);
    }

    /** Only the latest download counts: VELQ still on the list, no longer recommended — its alert ends. */
    @Test
    void aStockNoLongerRecommendedEndsItsAlert() {
        syncAt(FIRST_SYNC, 0, 0);
        storeDownload(FIRST_DOWNLOAD, Map.of(RecommendationList.FAST_GROWTH, List.of("VELQ")),
                Map.of(RecommendationList.FAST_GROWTH, List.of("VELQ")), BOTH_CONTRACTS_FOUND);
        alertService.checkAlerts();

        storeDownload(SECOND_DOWNLOAD, Map.of(RecommendationList.FAST_GROWTH, List.of("VELQ")), Map.of(),
                BOTH_CONTRACTS_FOUND);
        alertService.checkAlerts();

        assertThat(countOf("select count(*) from alert where symbol = 'VELQ' and ended_at is not null")).isEqualTo(1);
        assertThat(countOf("select count(*) from alert where ended_at is null")).isZero();
    }

    /**
     * Off: not checked — WXYZ falling as far makes no alert — and an alert open when it was turned off isn't ended,
     * nobody looked. That the bell doesn't show it is {@code AlertsReadServiceTest}'s.
     */
    @Test
    void aTypeTurnedOffIsNotCheckedAndItsOpenAlertStaysOpen() {
        syncAt(FIRST_SYNC, -2_000, 0);
        alertService.checkAlerts();

        alertService.saveSettings(settingsWith(TRADES_ALERT_OFF,
                new AlertSetting(AlertType.FAR_BELOW_AVERAGE_COST, false, BigDecimal.valueOf(15))));
        syncAt(SECOND_SYNC, -2_000, -2_000);
        alertService.checkAlerts();

        assertThat(jdbc.queryForList("select symbol from alert where ended_at is null", String.class))
                .containsExactly("ABCD");
    }

    /** −12% is not 15% below the average, but it is 10% below: saving the new number checks again, without a sync. */
    @Test
    void savingTheSettingsChecksAgainWithTheNewNumbers() {
        syncAt(FIRST_SYNC, -1_200, 0);
        alertService.checkAlerts();
        assertThat(countOf("select count(*) from alert")).isZero();

        alertService.saveSettings(settingsWith(TRADES_ALERT_OFF,
                new AlertSetting(AlertType.FAR_BELOW_AVERAGE_COST, true, BigDecimal.valueOf(10))));

        assertThat(countOf("select count(*) from alert where alert_type = 'FAR_BELOW_AVERAGE_COST'")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select threshold from alert_setting where alert_type = 'FAR_BELOW_AVERAGE_COST'",
                BigDecimal.class)).isEqualByComparingTo("10");
    }

    /** Opening the bell sees everything there is; an alert that comes later is new again. */
    @Test
    void markingAsSeenSeesWhatThereIsAndALaterAlertIsUnseen() {
        syncAt(FIRST_SYNC, -2_000, 0);
        alertService.checkAlerts();

        alertService.markAllAsSeen();
        syncAt(SECOND_SYNC, -2_000, -2_000);
        alertService.checkAlerts();

        assertThat(jdbc.queryForList("select symbol from alert where seen_at is null", String.class))
                .containsExactly("WXYZ");
    }

    // ── the followed stocks (RECOMMENDATIONS_FINVIZ_TODO.md, session 5) ────────────────────────

    /** VELQ, not held, starred at 100, last closed at 80: 20% down since the star. */
    @Test
    void aFollowedStockThatFellSinceItsStarIsAnAlert() {
        syncWithClosesOf(VELQ_CON_ID, closesFallingTo(80.0));
        follow("VELQ", VELQ_CON_ID, 100.0);

        alertService.checkAlerts();

        assertThat(jdbc.queryForMap("select con_id, symbol, message from alert where alert_type = 'DOWN_SINCE_THE_STAR'"))
                .containsEntry("con_id", VELQ_CON_ID)
                .containsEntry("symbol", "VELQ")
                .containsEntry("message", "Down 20.0% since the star at 100.00");
    }

    /** ABCD is held and followed: its close under the 50-day average is one alert, the holding's. */
    @Test
    void aStockHeldAndFollowedHasOneAlertOfACondition() {
        syncWithClosesOf(ABCD_CON_ID, closesFallingTo(80.0));
        follow("ABCD", ABCD_CON_ID, 80.0);

        alertService.checkAlerts();

        assertThat(countOf("select count(*) from alert where alert_type = 'CLOSED_BELOW_SMA50' and con_id = "
                + ABCD_CON_ID)).isEqualTo(1);
    }

    @Test
    void aStockNoLongerFollowedEndsItsAlerts() {
        syncWithClosesOf(VELQ_CON_ID, closesFallingTo(80.0));
        follow("VELQ", VELQ_CON_ID, 100.0);
        alertService.checkAlerts();

        jdbc.update("delete from followed_stock");
        alertService.checkAlerts();

        assertThat(countOf("select count(*) from alert where con_id = " + VELQ_CON_ID + " and ended_at is null"))
                .isZero();
        assertThat(countOf("select count(*) from alert where con_id = " + VELQ_CON_ID)).isPositive();
    }

    /** An alert is kept by IB contract: a followed stock TWS hasn't found has none. */
    @Test
    void aFollowedStockWithoutAContractHasNoAlert() {
        syncAt(FIRST_SYNC, 0, 0);
        follow("NEWQ", null, 100.0);

        alertService.checkAlerts();

        assertThat(countOf("select count(*) from alert where symbol = 'NEWQ'")).isZero();
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────

    /** The first sync of ABCD and WXYZ, no P&L, with a year of one contract's closes. */
    private void syncWithClosesOf(int conId, List<DailyClose> closes) {
        portfolioSyncService.sync(new PortfolioSnapshot(ACCOUNT, FIRST_SYNC, 70_000.0, 50_000.0, List.of(
                holdingOf("ABCD", ABCD_CON_ID, 0),
                holdingOf("WXYZ", WXYZ_CON_ID, 0))), Map.of(conId, closes));
    }

    /** 250 closes falling half a dollar a day to {@code lastClose}: under its 50-day average. */
    private List<DailyClose> closesFallingTo(double lastClose) {
        List<DailyClose> closes = new ArrayList<>();
        LocalDate lastDay = LocalDate.of(2026, 11, 10);
        for (int daysBefore = 249; daysBefore >= 0; daysBefore--) {
            closes.add(new DailyClose(lastDay.minusDays(daysBefore), lastClose + daysBefore * 0.5));
        }
        return closes;
    }

    private void follow(String symbol, Integer conId, double priceAtTheStar) {
        entityManager.persist(new FollowedStockEntity(symbol, conId, screenedStockOf(symbol), FIRST_DOWNLOAD,
                priceAtTheStar, FIRST_DOWNLOAD));
        entityManager.flush();
    }

    /** ABCD and WXYZ, 100 shares each at an average of $100, with these unrealized P&Ls; $50,000 of cash. */
    private void syncAt(Instant syncedAt, double abcdUnrealizedPnl, double wxyzUnrealizedPnl) {
        portfolioSyncService.sync(new PortfolioSnapshot(ACCOUNT, syncedAt, 70_000.0, 50_000.0, List.of(
                holdingOf("ABCD", ABCD_CON_ID, abcdUnrealizedPnl),
                holdingOf("WXYZ", WXYZ_CON_ID, wxyzUnrealizedPnl))));
    }

    private Holding holdingOf(String symbol, int conId, double unrealizedPnl) {
        double marketValue = 10_000 + unrealizedPnl;
        return new Holding(symbol, conId, "STK", "USD", 100, 100.0, marketValue / 100, marketValue, unrealizedPnl,
                0.0, ACCOUNT);
    }

    /** Every type as it starts, but for the lines given — the whole drawer, as its Save sends it. */
    private List<AlertSetting> settingsWith(AlertSetting... changedSettings) {
        return Arrays.stream(AlertType.values())
                .map(type -> Arrays.stream(changedSettings)
                        .filter(changedSetting -> changedSetting.type() == type)
                        .findFirst()
                        .orElse(new AlertSetting(type, true, type.defaultThreshold())))
                .toList();
    }

    /**
     * A download of the lists, as the download stores it: each list's stocks in its order, its recommendations among them
     * the first first.
     *
     * @param knownConIdBySymbol the contracts found for the symbols; a symbol without one has no contract yet
     */
    private void storeDownload(Instant downloadedAt, Map<RecommendationList, List<String>> symbolsOfEachList,
                               Map<RecommendationList, List<String>> recommendedSymbolsOfEachList,
                               Map<String, Integer> knownConIdBySymbol) {
        Map<RecommendationList, Integer> stockCountInEachScreen = new HashMap<>();
        symbolsOfEachList.forEach((recommendationList, symbols) ->
                stockCountInEachScreen.put(recommendationList, symbols.size()));
        stockListsDownloadRepository.save(new StockListsDownloadEntity("Finviz", downloadedAt,
                screenedStocksOfEachList(symbolsOfEachList), screenedStocksOfEachList(recommendedSymbolsOfEachList),
                stockCountInEachScreen, knownConIdBySymbol));
    }

    private Map<RecommendationList, List<ScreenedStock>> screenedStocksOfEachList(
            Map<RecommendationList, List<String>> symbolsOfEachList) {
        Map<RecommendationList, List<ScreenedStock>> stocksOfEachList = new HashMap<>();
        symbolsOfEachList.forEach((recommendationList, symbols) ->
                stocksOfEachList.put(recommendationList, symbols.stream().map(this::screenedStockOf).toList()));
        return stocksOfEachList;
    }

    /** Every figure made up, the same for every stock: only the symbol tells two apart. */
    private ScreenedStock screenedStockOf(String symbol) {
        return new ScreenedStock(symbol, symbol + " Inc", "Technology", "Software", "USA", 5230.40, 82.15, 34.10,
                28.40, 1.4, 6.10, 4.20, 30.20, 12.50, 18.30, 9.40, 71.20, 22.10, 15.30, 0.42, null, 95.00, 1.90);
    }

    private int countOf(String countQuery) {
        entityManager.flush();
        return jdbc.queryForObject(countQuery, Integer.class);
    }

    /** The account owner's buy, without a commission. */
    private void typeInABuy(int conId, LocalDate tradeDate, String quantity, String price) {
        entityManager.flush();
        long holdingId = jdbc.queryForObject("select id from holding where con_id = ?", Long.class, conId);
        long accountOwnerId = jdbc.queryForObject("select id from investor where is_account_owner", Long.class);
        jdbc.update("insert into trade (holding_id, investor_id, trade_date, side, quantity, price, commission) "
                        + "values (?, ?, ?, 'BUY', ?, ?, 0)",
                holdingId, accountOwnerId, tradeDate, new BigDecimal(quantity), new BigDecimal(price));
    }
}
