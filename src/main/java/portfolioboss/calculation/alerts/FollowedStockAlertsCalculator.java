package portfolioboss.calculation.alerts;

import portfolioboss.calculation.followedstocks.ChangeSinceTheStar;
import portfolioboss.calculation.marketdata.Momentum;
import portfolioboss.ib.AnalystPriceTarget;
import portfolioboss.model.alerts.AlertType;
import portfolioboss.sources.EarningsDate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Which of a followed stock's alert conditions are true now (RECOMMENDATIONS_FINVIZ_TODO.md, session 5: the same alerts
 * as a holding's, each one that can be about a stock not held): any stock's ({@link StockAlertsCalculator}), and its own
 * in place of the average cost's — the price fallen since the star. Nothing of the money: no weight, no trades.
 *
 * @param momentum            {@code null} without stored closes
 * @param priceAtTheStar      the price when the star was pressed; {@code null} when it had none
 * @param nextEarningsDate    {@code null} when no next report is known
 * @param analystPriceTargets the targets in its Dow Jones headlines, the half year the sync read
 * @param today               the last sync's day: the report's days and the cuts' days are counted from it
 */
public record FollowedStockAlertsCalculator(int conId, String symbol, Momentum momentum, Double priceAtTheStar,
                                            EarningsDate nextEarningsDate,
                                            List<AnalystPriceTarget> analystPriceTargets, AlertSettings settings,
                                            LocalDate today) {

    /** So that exactly 15% counts as it should despite floating-point rounding, as in {@code AnalystTargetCalculator}. */
    private static final double ROUNDING_TOLERANCE = 1e-9;

    public List<AlertCondition> conditionsTrueNow() {
        List<AlertCondition> conditions = new ArrayList<>(new StockAlertsCalculator(conId, symbol, momentum,
                nextEarningsDate, analystPriceTargets, settings, today).conditionsTrueNow());
        downSinceTheStarCondition().ifPresent(conditions::add);
        return conditions;
    }

    /**
     * IB's last close the drawer's percent below the price at the star, or more — exactly that much counts. Not before its
     * closes are read: the screen's price is the download's, not the day's.
     */
    private Optional<AlertCondition> downSinceTheStarCondition() {
        if (!settings.isEnabled(AlertType.DOWN_SINCE_THE_STAR) || momentum == null) {
            return Optional.empty();
        }
        Double changePercent = new ChangeSinceTheStar(priceAtTheStar, momentum.lastClose()).percent();
        double leastPercentDown = settings.thresholdOf(AlertType.DOWN_SINCE_THE_STAR).doubleValue();
        if (changePercent == null || changePercent > -leastPercentDown + ROUNDING_TOLERANCE) {
            return Optional.empty();
        }
        return Optional.of(new AlertCondition(new AlertKey(AlertType.DOWN_SINCE_THE_STAR, conId, null), symbol,
                "Down " + AlertNumberTexts.percentText(-changePercent) + " since the star at "
                        + AlertNumberTexts.priceText(priceAtTheStar)));
    }
}
