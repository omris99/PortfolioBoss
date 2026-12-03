package portfolioboss.calculation.alerts;

import org.junit.jupiter.api.Test;
import portfolioboss.model.alerts.AlertGroup;
import portfolioboss.model.alerts.AlertType;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The bell's two groups: a stock held now is first of all a holding (the user's rule); a followed stock not held, and the
 * alerts only a stock of the Recommendations page has, are the Recommendations page's.
 */
class AlertGroupCalculatorTest {

    private static final Set<AlertType> ALERTS_OF_THE_RECOMMENDATIONS_PAGE =
            Set.of(AlertType.BECAME_A_RECOMMENDATION, AlertType.DOWN_SINCE_THE_STAR);

    @Test
    void aStockNotHeldThatBecameARecommendationIsInRecommendations() {
        assertThat(new AlertGroupCalculator(AlertType.BECAME_A_RECOMMENDATION, false, false).group())
                .isEqualTo(AlertGroup.RECOMMENDATIONS);
    }

    @Test
    void aStockHeldThatBecameARecommendationIsInYourHoldings() {
        assertThat(new AlertGroupCalculator(AlertType.BECAME_A_RECOMMENDATION, true, false).group())
                .isEqualTo(AlertGroup.YOUR_HOLDINGS);
    }

    @Test
    void aStockNotHeldThatFellSinceItsStarIsInRecommendations() {
        assertThat(new AlertGroupCalculator(AlertType.DOWN_SINCE_THE_STAR, false, false).group())
                .isEqualTo(AlertGroup.RECOMMENDATIONS);
    }

    /** RECOMMENDATIONS_FINVIZ_TODO.md, session 5: the user's answer — a followed stock not held is in Recommendations. */
    @Test
    void everyAlertOfAFollowedStockNotHeldIsInRecommendations() {
        for (AlertType alertType : AlertType.values()) {
            assertThat(new AlertGroupCalculator(alertType, false, true).group()).as(alertType.name())
                    .isEqualTo(AlertGroup.RECOMMENDATIONS);
        }
    }

    @Test
    void everyAlertOfAStockHeldIsInYourHoldingsFollowedOrNot() {
        for (AlertType alertType : AlertType.values()) {
            assertThat(new AlertGroupCalculator(alertType, true, true).group()).as(alertType.name())
                    .isEqualTo(AlertGroup.YOUR_HOLDINGS);
            assertThat(new AlertGroupCalculator(alertType, true, false).group()).as(alertType.name())
                    .isEqualTo(AlertGroup.YOUR_HOLDINGS);
        }
    }

    /** A closed holding's warning triangle: a holding's own rule, though the stock is no longer held. */
    @Test
    void everyOtherKindOfAStockNeitherHeldNorFollowedIsInYourHoldings() {
        for (AlertType alertType : AlertType.values()) {
            if (ALERTS_OF_THE_RECOMMENDATIONS_PAGE.contains(alertType)) {
                continue;
            }
            assertThat(new AlertGroupCalculator(alertType, false, false).group()).as(alertType.name())
                    .isEqualTo(AlertGroup.YOUR_HOLDINGS);
        }
    }
}
