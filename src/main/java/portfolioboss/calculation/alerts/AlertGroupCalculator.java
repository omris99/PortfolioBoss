package portfolioboss.calculation.alerts;

import portfolioboss.model.alerts.AlertGroup;
import portfolioboss.model.alerts.AlertType;

/**
 * Which group of the bell's panel one alert is shown in (UI_POLISH_TODO.md, stage ד). The user's rule: a stock he holds
 * is first of all his holding — its alert that it became a recommendation is in "Your holdings" too. A stock not held
 * now is in "Recommendations" when he follows it (RECOMMENDATIONS_FINVIZ_TODO.md, session 5: every alert of it), and for
 * the alerts only a stock of the Recommendations page has — it became a recommendation, it fell since its star. Every
 * other kind is a holding's own rule, its group "Your holdings" even once the holding is closed (its warning triangle).
 *
 * @param alertType          the alert's kind
 * @param stockIsHeldNow     whether the stock is an open holding of the latest sync — a closed one is held no more
 * @param stockIsFollowedNow whether the stock has its star on the Recommendations page
 */
public record AlertGroupCalculator(AlertType alertType, boolean stockIsHeldNow, boolean stockIsFollowedNow) {

    public AlertGroup group() {
        if (stockIsHeldNow) {
            return AlertGroup.YOUR_HOLDINGS;
        }
        boolean isAnAlertOfTheRecommendationsPage = alertType == AlertType.BECAME_A_RECOMMENDATION
                || alertType == AlertType.DOWN_SINCE_THE_STAR;
        return stockIsFollowedNow || isAnAlertOfTheRecommendationsPage
                ? AlertGroup.RECOMMENDATIONS
                : AlertGroup.YOUR_HOLDINGS;
    }
}
