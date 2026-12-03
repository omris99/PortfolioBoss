package portfolioboss.api.alerts;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import portfolioboss.api.alerts.response.AlertResponse;
import portfolioboss.api.alerts.response.AlertSettingResponse;
import portfolioboss.calculation.alerts.AlertCondition;
import portfolioboss.calculation.alerts.AlertKey;
import portfolioboss.calculation.alerts.AlertSetting;
import portfolioboss.db.alerts.AlertEntity;
import portfolioboss.db.alerts.AlertRepository;
import portfolioboss.db.alerts.AlertSettingEntity;
import portfolioboss.db.alerts.AlertSettingRepository;
import portfolioboss.db.followedstocks.FollowedStockEntity;
import portfolioboss.db.followedstocks.FollowedStockRepository;
import portfolioboss.ib.Holding;
import portfolioboss.ib.PortfolioSnapshot;
import portfolioboss.model.alerts.AlertGroup;
import portfolioboss.model.alerts.AlertType;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.sync.PortfolioSyncService;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * What the bell reads ({@code GET /api/alerts}) against the real PostgreSQL test database: the alerts are stored here
 * as a check would store them — which alerts a check makes is {@code alerts.AlertServiceTest}'s. Two made-up holdings,
 * ABCD and WXYZ, and a stock of the Recommendations lists not held, HOTA.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({AlertsReadService.class, PortfolioSyncService.class})
class AlertsReadServiceTest {

    private static final String ACCOUNT = "U7654321";
    private static final int ABCD_CON_ID = 8101;
    private static final int WXYZ_CON_ID = 8102;
    private static final int HOTA_CON_ID = 9001;
    private static final Instant SYNCED_AT = Instant.parse("2026-11-10T21:40:00Z");

    @Autowired
    private AlertsReadService alertsReadService;

    @Autowired
    private PortfolioSyncService portfolioSyncService;

    @Autowired
    private AlertRepository alertRepository;

    @Autowired
    private AlertSettingRepository alertSettingRepository;

    @Autowired
    private FollowedStockRepository followedStockRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void syncTheTwoHoldings() {
        portfolioSyncService.sync(new PortfolioSnapshot(ACCOUNT, SYNCED_AT, 70_000.0, 50_000.0, List.of(
                holdingOf("ABCD", ABCD_CON_ID), holdingOf("WXYZ", WXYZ_CON_ID))));
    }

    @Test
    void theBellsListIsTheNewestFirstWithEachHoldingsId() {
        storeAlert(AlertType.FAR_BELOW_AVERAGE_COST, ABCD_CON_ID, "ABCD", SYNCED_AT);
        storeAlert(AlertType.FAR_BELOW_AVERAGE_COST, WXYZ_CON_ID, "WXYZ", SYNCED_AT.plusSeconds(60));

        List<AlertResponse> alerts = alertsReadService.currentAlerts().alerts();

        assertThat(alerts).extracting(AlertResponse::symbol).containsExactly("WXYZ", "ABCD");
        assertThat(alerts).extracting(AlertResponse::holdingId)
                .containsExactly(holdingIdOf(WXYZ_CON_ID), holdingIdOf(ABCD_CON_ID));
    }

    /** A stock of the Recommendations lists that isn't held has no drawer to open: the bell links it to the page. */
    @Test
    void aStockNotHeldHasNoHoldingId() {
        storeAlert(AlertType.BECAME_A_RECOMMENDATION, HOTA_CON_ID, "HOTA", SYNCED_AT);

        assertThat(alertsReadService.currentAlerts().alerts()).singleElement().satisfies(alert -> {
            assertThat(alert.symbol()).isEqualTo("HOTA");
            assertThat(alert.holdingId()).isNull();
        });
    }

    /**
     * The panel's two groups (the user's rule: a stock held is first of all a holding). WXYZ is sold before the alerts are
     * read: its recommendation's alert is then a stock not held, while its warning stays a holding's own.
     */
    @Test
    void onlyARecommendationsAlertOfAStockNotHeldNowIsInTheRecommendationsGroup() {
        portfolioSyncService.sync(new PortfolioSnapshot(ACCOUNT, SYNCED_AT.plusSeconds(3600), 70_000.0, 50_000.0,
                List.of(holdingOf("ABCD", ABCD_CON_ID))));
        storeAlert(AlertType.BECAME_A_RECOMMENDATION, HOTA_CON_ID, "HOTA", SYNCED_AT);
        storeAlert(AlertType.BECAME_A_RECOMMENDATION, ABCD_CON_ID, "ABCD", SYNCED_AT.plusSeconds(60));
        storeAlert(AlertType.BECAME_A_RECOMMENDATION, WXYZ_CON_ID, "WXYZ", SYNCED_AT.plusSeconds(120));
        storeAlert(AlertType.TRADES_DONT_MATCH_IB, WXYZ_CON_ID, "WXYZ", SYNCED_AT.plusSeconds(180));

        List<AlertResponse> alerts = alertsReadService.currentAlerts().alerts();

        assertThat(alerts).extracting(alert -> alert.alertType() + " " + alert.symbol(), AlertResponse::group)
                .containsExactly(
                        tuple("TRADES_DONT_MATCH_IB WXYZ", AlertGroup.YOUR_HOLDINGS),
                        tuple("BECAME_A_RECOMMENDATION WXYZ", AlertGroup.RECOMMENDATIONS),
                        tuple("BECAME_A_RECOMMENDATION ABCD", AlertGroup.YOUR_HOLDINGS),
                        tuple("BECAME_A_RECOMMENDATION HOTA", AlertGroup.RECOMMENDATIONS));
    }

    /**
     * RECOMMENDATIONS_FINVIZ_TODO.md, session 5: HOTA is followed and not held — its momentum alert is the Recommendations
     * page's; ABCD is followed and held — first of all a holding.
     */
    @Test
    void aFollowedStockNotHeldHasItsAlertsInTheRecommendationsGroup() {
        followedStockRepository.save(followedStockOf("HOTA", HOTA_CON_ID));
        followedStockRepository.save(followedStockOf("ABCD", ABCD_CON_ID));
        storeAlert(AlertType.MOMENTUM_TURNED_WEAK, HOTA_CON_ID, "HOTA", SYNCED_AT);
        storeAlert(AlertType.MOMENTUM_TURNED_WEAK, ABCD_CON_ID, "ABCD", SYNCED_AT.plusSeconds(60));

        List<AlertResponse> alerts = alertsReadService.currentAlerts().alerts();

        assertThat(alerts).extracting(AlertResponse::symbol, AlertResponse::group).containsExactly(
                tuple("ABCD", AlertGroup.YOUR_HOLDINGS),
                tuple("HOTA", AlertGroup.RECOMMENDATIONS));
    }

    @Test
    void aTypeTurnedOffIsNotShown() {
        storeAlert(AlertType.FAR_BELOW_AVERAGE_COST, ABCD_CON_ID, "ABCD", SYNCED_AT);
        alertSettingRepository.save(new AlertSettingEntity(
                new AlertSetting(AlertType.FAR_BELOW_AVERAGE_COST, false, BigDecimal.valueOf(15))));

        assertThat(alertsReadService.currentAlerts().alerts()).isEmpty();
    }

    /** Every type, in the drawer's order: the number saved, or the type's own when none was. */
    @Test
    void eachTypesSettingIsTheSavedOneOrItsDefault() {
        alertSettingRepository.save(new AlertSettingEntity(
                new AlertSetting(AlertType.FAR_BELOW_AVERAGE_COST, true, BigDecimal.valueOf(10))));

        List<AlertSettingResponse> settings = alertsReadService.currentAlerts().settings();

        assertThat(settings).extracting(AlertSettingResponse::alertType).containsExactly(AlertType.values());
        assertThat(settings).filteredOn(setting -> setting.alertType() == AlertType.FAR_BELOW_AVERAGE_COST)
                .singleElement()
                .satisfies(setting -> {
                    assertThat(setting.threshold()).isEqualByComparingTo("10");
                    assertThat(setting.defaultThreshold()).isEqualByComparingTo("15");
                });
        assertThat(settings).filteredOn(setting -> setting.alertType() == AlertType.EARNINGS_SOON)
                .singleElement()
                .satisfies(setting -> {
                    assertThat(setting.enabled()).isTrue();
                    assertThat(setting.threshold()).isEqualByComparingTo("7");
                });
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────

    private void storeAlert(AlertType type, int conId, String symbol, Instant createdAt) {
        alertRepository.save(new AlertEntity(
                new AlertCondition(new AlertKey(type, conId, null), symbol, "A made-up alert of " + symbol), createdAt));
    }

    /** Every figure made up; only the symbol and the contract matter here. */
    private FollowedStockEntity followedStockOf(String symbol, int conId) {
        ScreenedStock figures = new ScreenedStock(symbol, symbol + " Inc", "Technology", "Software", "USA", 5230.40,
                82.15, 34.10, 28.40, 1.4, 6.10, 4.20, 30.20, 12.50, 18.30, 9.40, 71.20, 22.10, 15.30, 0.42, null, 95.00,
                1.90);
        return new FollowedStockEntity(symbol, conId, figures, SYNCED_AT, 82.15, SYNCED_AT);
    }

    private Holding holdingOf(String symbol, int conId) {
        return new Holding(symbol, conId, "STK", "USD", 100, 100.0, 100.0, 10_000.0, 0.0, 0.0, ACCOUNT);
    }

    private long holdingIdOf(int conId) {
        return jdbc.queryForObject("select id from holding where account = ? and con_id = ?", Long.class, ACCOUNT, conId);
    }
}
