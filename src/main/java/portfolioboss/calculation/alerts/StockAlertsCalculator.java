package portfolioboss.calculation.alerts;

import portfolioboss.calculation.marketdata.Momentum;
import portfolioboss.ib.AnalystPriceTarget;
import portfolioboss.model.alerts.AlertType;
import portfolioboss.model.marketdata.MomentumLabel;
import portfolioboss.sources.EarningsDate;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The alert conditions any stock can have — a holding's and a followed stock's (RECOMMENDATIONS_FINVIZ_TODO.md, session
 * 5) —, alerts א to ג of MY_HOLDINGS_TODO.md (decisions 6 and 16), with the numbers of the settings drawer; a type turned
 * off is not checked. Each rule reads what the screen shows: the momentum label, the next report, the Dow Jones targets.
 *
 * @param momentum            {@code null} without stored closes
 * @param nextEarningsDate    {@code null} when no next report is known
 * @param analystPriceTargets the targets in its Dow Jones headlines, the half year the sync read
 * @param today               the last sync's day: the report's days and the cuts' days are counted from it
 */
public record StockAlertsCalculator(int conId, String symbol, Momentum momentum, EarningsDate nextEarningsDate,
                                    List<AnalystPriceTarget> analystPriceTargets, AlertSettings settings,
                                    LocalDate today) {

    /** A date in a message as every screen writes one (round 6): "30/11/2026". */
    private static final DateTimeFormatter DATE_AS_THE_SCREENS_WRITE_IT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public List<AlertCondition> conditionsTrueNow() {
        List<AlertCondition> conditions = new ArrayList<>(trendConditions());
        earningsSoonCondition().ifPresent(conditions::add);
        conditions.addAll(analystCutConditions());
        return conditions;
    }

    /**
     * א: the momentum turned weak, and the last close under the 50-day and the 200-day averages, each on its own. The
     * label in the message is a word, as every screen writes it (round 6), not the enum's capitals.
     */
    private List<AlertCondition> trendConditions() {
        if (momentum == null) {
            return List.of();
        }
        List<AlertCondition> conditions = new ArrayList<>();
        if (settings.isEnabled(AlertType.MOMENTUM_TURNED_WEAK) && momentum.label() == MomentumLabel.WEAK) {
            conditions.add(conditionOf(AlertType.MOMENTUM_TURNED_WEAK, null,
                    "Momentum turned weak: " + momentum.score() + " of 5"));
        }
        if (settings.isEnabled(AlertType.CLOSED_BELOW_SMA50) && Boolean.FALSE.equals(momentum.aboveSma50())) {
            conditions.add(conditionOf(AlertType.CLOSED_BELOW_SMA50, null, "Closed below its 50-day average: "
                    + AlertNumberTexts.priceText(momentum.lastClose()) + " against "
                    + AlertNumberTexts.priceText(momentum.sma50())));
        }
        if (settings.isEnabled(AlertType.CLOSED_BELOW_SMA200) && Boolean.FALSE.equals(momentum.aboveSma200())) {
            conditions.add(conditionOf(AlertType.CLOSED_BELOW_SMA200, null, "Closed below its 200-day average: "
                    + AlertNumberTexts.priceText(momentum.lastClose()) + " against "
                    + AlertNumberTexts.priceText(momentum.sma200())));
        }
        return conditions;
    }

    /**
     * ב: the next report today, or within the drawer's number of days. Its date is the subject — each report once —, as
     * {@code LocalDate} writes it: the key of an open alert, so it never changes with the message's wording.
     */
    private Optional<AlertCondition> earningsSoonCondition() {
        if (!settings.isEnabled(AlertType.EARNINGS_SOON) || nextEarningsDate == null) {
            return Optional.empty();
        }
        LocalDate reportDate = nextEarningsDate.date();
        long daysUntilReport = ChronoUnit.DAYS.between(today, reportDate);
        if (daysUntilReport < 0 || daysUntilReport > daysOf(AlertType.EARNINGS_SOON)) {
            return Optional.empty();
        }
        return Optional.of(conditionOf(AlertType.EARNINGS_SOON, reportDate.toString(),
                "Reports on " + reportDate.format(DATE_AS_THE_SCREENS_WRITE_IT) + ", " + whenText(daysUntilReport)));
    }

    /**
     * ג: every target a firm cut — the new one below the one it replaced — published in the drawer's number of days back,
     * that day included. The firm and the headline's time are the subject: each cut once.
     */
    private List<AlertCondition> analystCutConditions() {
        if (!settings.isEnabled(AlertType.ANALYST_CUT_TARGET)) {
            return List.of();
        }
        LocalDate firstDayCounted = today.minusDays(daysOf(AlertType.ANALYST_CUT_TARGET));
        return analystPriceTargets.stream()
                .filter(this::isCut)
                .filter(target -> !target.publishedAt().toLocalDate().isBefore(firstDayCounted))
                .map(target -> conditionOf(AlertType.ANALYST_CUT_TARGET, target.firm() + " " + target.publishedAt(),
                        target.firm() + " cut its target to " + AlertNumberTexts.priceText(target.priceTarget())
                                + " from " + AlertNumberTexts.priceText(target.previousPriceTarget())))
                .toList();
    }

    private boolean isCut(AnalystPriceTarget target) {
        return target.previousPriceTarget() != null && target.priceTarget() < target.previousPriceTarget();
    }

    private AlertCondition conditionOf(AlertType type, String subject, String message) {
        return new AlertCondition(new AlertKey(type, conId, subject), symbol, message);
    }

    private long daysOf(AlertType type) {
        return settings.thresholdOf(type).longValue();
    }

    /** "in 6 days", "in 1 day", "today". */
    private String whenText(long daysUntilReport) {
        if (daysUntilReport == 0) {
            return "today";
        }
        return daysUntilReport == 1 ? "in 1 day" : "in " + daysUntilReport + " days";
    }
}
