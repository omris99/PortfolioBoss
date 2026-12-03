package portfolioboss.calculation.alerts;

import org.junit.jupiter.api.Test;
import portfolioboss.calculation.marketdata.Momentum;
import portfolioboss.ib.AnalystPriceTarget;
import portfolioboss.model.alerts.AlertType;
import portfolioboss.sources.EarningsDate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A followed stock's alerts (RECOMMENDATIONS_FINVIZ_TODO.md, session 5), on a made-up stock VELQ starred at $100: the
 * rules any stock has — each one's limits are {@code HoldingAlertsCalculatorTest}'s, the same code —, and its own, the
 * price fallen since the star. The day is the last sync's, 2026-12-03.
 */
class FollowedStockAlertsCalculatorTest {

    private static final LocalDate SYNC_DATE = LocalDate.of(2026, 12, 3);
    private static final int VELQ_CON_ID = 9001;
    private static final double PRICE_AT_THE_STAR = 100.0;
    private static final AlertSettings DEFAULT_SETTINGS = new AlertSettings(Map.of());

    @Test
    void aFollowedStockHasTheRulesOfAnyStock() {
        Momentum fallingMomentum = momentumOf(95.0, 96.0, 98.0, 99.0, 120.0, -5.0, 2.0);
        EarningsDate reportInThreeDays = new EarningsDate(SYNC_DATE.plusDays(3), EarningsDate.AFTER_THE_MARKET_CLOSES);
        AnalystPriceTarget cut = new AnalystPriceTarget(LocalDateTime.of(2026, 12, 1, 7, 30), "Firm A", 150.0,
                180.0, "Velquor Bio Price Target Cut to $150.00/Share From $180.00 by Firm A");

        List<AlertCondition> conditions = new FollowedStockAlertsCalculator(VELQ_CON_ID, "VELQ", fallingMomentum,
                PRICE_AT_THE_STAR, reportInThreeDays, List.of(cut), DEFAULT_SETTINGS, SYNC_DATE).conditionsTrueNow();

        assertThat(conditions).extracting(condition -> condition.key().type()).containsExactly(
                AlertType.MOMENTUM_TURNED_WEAK, AlertType.CLOSED_BELOW_SMA50, AlertType.CLOSED_BELOW_SMA200,
                AlertType.EARNINGS_SOON, AlertType.ANALYST_CUT_TARGET);
        assertThat(conditions).extracting(condition -> condition.key().conId()).containsOnly(VELQ_CON_ID);
        assertThat(conditions).extracting(AlertCondition::symbol).containsOnly("VELQ");
    }

    @Test
    void fifteenPercentBelowThePriceAtTheStarCounts() {
        List<AlertCondition> conditions = conditionsWithLastClose(85.0, DEFAULT_SETTINGS);

        assertThat(conditions).singleElement().satisfies(condition -> {
            assertThat(condition.key()).isEqualTo(new AlertKey(AlertType.DOWN_SINCE_THE_STAR, VELQ_CON_ID, null));
            assertThat(condition.message()).isEqualTo("Down 15.0% since the star at 100.00");
        });
    }

    @Test
    void fourteenPointNinePercentDoesNot() {
        assertThat(conditionsWithLastClose(85.1, DEFAULT_SETTINGS)).isEmpty();
    }

    @Test
    void theSettingsNumberCounts() {
        AlertSettings tenPercent = settingsWith(AlertType.DOWN_SINCE_THE_STAR, true, 10);

        assertThat(conditionsWithLastClose(89.0, tenPercent)).extracting(condition -> condition.key().type())
                .containsExactly(AlertType.DOWN_SINCE_THE_STAR);
    }

    @Test
    void turnedOffItIsNotChecked() {
        AlertSettings off = settingsWith(AlertType.DOWN_SINCE_THE_STAR, false, 15);

        assertThat(conditionsWithLastClose(50.0, off)).isEmpty();
    }

    /** Before its closes are read there is no day's price: the screen's is the download's. */
    @Test
    void withoutClosesThereIsNoFall() {
        assertThat(new FollowedStockAlertsCalculator(VELQ_CON_ID, "VELQ", null, PRICE_AT_THE_STAR, null, List.of(),
                DEFAULT_SETTINGS, SYNC_DATE).conditionsTrueNow()).isEmpty();
    }

    @Test
    void withoutAPriceAtTheStarThereIsNoFall() {
        assertThat(new FollowedStockAlertsCalculator(VELQ_CON_ID, "VELQ", risingMomentumWithLastClose(50.0), null,
                null, List.of(), DEFAULT_SETTINGS, SYNC_DATE).conditionsTrueNow()).isEmpty();
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────

    /** Above every average, so that only the fall since the star can raise an alert. */
    private List<AlertCondition> conditionsWithLastClose(double lastClose, AlertSettings settings) {
        return new FollowedStockAlertsCalculator(VELQ_CON_ID, "VELQ", risingMomentumWithLastClose(lastClose),
                PRICE_AT_THE_STAR, null, List.of(), settings, SYNC_DATE).conditionsTrueNow();
    }

    private Momentum risingMomentumWithLastClose(double lastClose) {
        return momentumOf(lastClose, lastClose - 10, lastClose - 20, lastClose - 30, lastClose + 1, 8.0, 2.0);
    }

    /** The figures the five checks and the two averages read; the year's figures don't matter here. */
    private Momentum momentumOf(double lastClose, Double sma20, Double sma50, Double sma200, Double high20,
                                Double oneMonthReturnPercent, Double spyOneMonthReturnPercent) {
        return new Momentum(SYNC_DATE, lastClose, sma20, sma50, sma200, high20, oneMonthReturnPercent,
                spyOneMonthReturnPercent, SYNC_DATE.minusYears(1), 130.0, 5.0, 20.0);
    }

    private AlertSettings settingsWith(AlertType type, boolean enabled, int threshold) {
        return new AlertSettings(Map.of(type, new AlertSetting(type, enabled, BigDecimal.valueOf(threshold))));
    }
}
