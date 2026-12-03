package portfolioboss.calculation.alerts;

import portfolioboss.calculation.marketdata.Momentum;
import portfolioboss.ib.AnalystPriceTarget;
import portfolioboss.ib.Holding;
import portfolioboss.model.alerts.AlertType;
import portfolioboss.model.portfolio.HoldingStatus;
import portfolioboss.model.portfolio.HoldingWarning;
import portfolioboss.sources.Stock;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Which of one holding's alert conditions are true now — alerts א to ו of MY_HOLDINGS_TODO.md (decisions 6 and 16), with
 * the numbers of the settings drawer; a type turned off is not checked. א to ג are any stock's
 * ({@link StockAlertsCalculator}, shared with a followed stock since RECOMMENDATIONS_FINVIZ_TODO.md's session 5); ד to ו
 * are a holding's own: the unrealized P&L %, the weight on the Overview, the warning triangle. A closed holding has only
 * its warning checked: the other rules are about a position still held.
 *
 * @param holding             IB's figures as the last sync stored them ({@code NaN} where IB reported none)
 * @param momentum            {@code null} without stored closes
 * @param finnhubData         {@code null} while Finnhub never answered for the holding
 * @param analystPriceTargets the targets in its Dow Jones headlines, the half year the sync read
 * @param warnings            {@code HoldingHistory.warnings}: at most one
 * @param percentOfAccount    its share of the whole account ({@code PortfolioWeightsCalculator}); {@code null} when the
 *                            Overview leaves it out
 * @param today               the last sync's day: the report's days and the cuts' days are counted from it
 */
public record HoldingAlertsCalculator(Holding holding, HoldingStatus status, Momentum momentum, Stock finnhubData,
                               List<AnalystPriceTarget> analystPriceTargets, List<HoldingWarning> warnings,
                               Double percentOfAccount, AlertSettings settings, LocalDate today) {

    /** So that exactly 15% counts as it should despite floating-point rounding, as in {@code AnalystTargetCalculator}. */
    private static final double ROUNDING_TOLERANCE = 1e-9;

    public List<AlertCondition> conditionsTrueNow() {
        List<AlertCondition> conditions = new ArrayList<>();
        tradesDontMatchIbCondition().ifPresent(conditions::add);
        if (status == HoldingStatus.CLOSED) {
            return conditions;
        }
        conditions.addAll(stockAlerts().conditionsTrueNow());
        farBelowAverageCostCondition().ifPresent(conditions::add);
        aboveWeightLimitCondition().ifPresent(conditions::add);
        return conditions;
    }

    /** א to ג: the momentum and the averages, the next report, the analysts' cuts. */
    private StockAlertsCalculator stockAlerts() {
        return new StockAlertsCalculator(holding.conId(), holding.symbol(), momentum,
                finnhubData == null ? null : finnhubData.nextEarningsDate(), analystPriceTargets, settings, today);
    }

    /** ד: the unrealized P&L the drawer's percent below 0 or more — exactly that much counts. */
    private Optional<AlertCondition> farBelowAverageCostCondition() {
        double unrealizedPnlPercent = holding.unrealizedPnlPercent();
        if (!settings.isEnabled(AlertType.FAR_BELOW_AVERAGE_COST) || !Double.isFinite(unrealizedPnlPercent)) {
            return Optional.empty();
        }
        double leastPercentBelow = percentOf(AlertType.FAR_BELOW_AVERAGE_COST);
        if (unrealizedPnlPercent > -leastPercentBelow + ROUNDING_TOLERANCE) {
            return Optional.empty();
        }
        return Optional.of(conditionOf(AlertType.FAR_BELOW_AVERAGE_COST, null,
                "Down " + AlertNumberTexts.percentText(-unrealizedPnlPercent) + " from the average cost of "
                        + AlertNumberTexts.priceText(holding.averageCost())));
    }

    /** ה: more than the drawer's percent of the whole account — exactly the limit is still within it. */
    private Optional<AlertCondition> aboveWeightLimitCondition() {
        if (!settings.isEnabled(AlertType.ABOVE_WEIGHT_LIMIT) || percentOfAccount == null) {
            return Optional.empty();
        }
        double weightLimitPercent = percentOf(AlertType.ABOVE_WEIGHT_LIMIT);
        if (percentOfAccount <= weightLimitPercent + ROUNDING_TOLERANCE) {
            return Optional.empty();
        }
        return Optional.of(conditionOf(AlertType.ABOVE_WEIGHT_LIMIT, null,
                AlertNumberTexts.percentText(percentOfAccount) + " of the whole account, above the limit of "
                        + AlertNumberTexts.percentText(weightLimitPercent)));
    }

    /**
     * ו: the holding's warning triangle — a buy not entered, a sell not entered, or quantities that don't add up. Which
     * warning is the subject: a different one later is a new alert.
     */
    private Optional<AlertCondition> tradesDontMatchIbCondition() {
        if (!settings.isEnabled(AlertType.TRADES_DONT_MATCH_IB) || warnings.isEmpty()) {
            return Optional.empty();
        }
        HoldingWarning warning = warnings.getFirst();
        return Optional.of(conditionOf(AlertType.TRADES_DONT_MATCH_IB, warning.type().name(), warning.message()));
    }

    private AlertCondition conditionOf(AlertType type, String subject, String message) {
        return new AlertCondition(new AlertKey(type, holding.conId(), subject), holding.symbol(), message);
    }

    private double percentOf(AlertType type) {
        return settings.thresholdOf(type).doubleValue();
    }
}
