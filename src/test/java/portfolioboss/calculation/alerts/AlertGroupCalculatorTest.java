package portfolioboss.calculation.alerts;

import org.junit.jupiter.api.Test;
import portfolioboss.model.alerts.AlertGroup;
import portfolioboss.model.alerts.AlertType;

import static org.assertj.core.api.Assertions.assertThat;

/** The bell's two groups: a stock held now is first of all a holding (the user's rule). */
class AlertGroupCalculatorTest {

    @Test
    void aStockNotHeldThatBecameARecommendationIsInRecommendations() {
        assertThat(new AlertGroupCalculator(AlertType.BECAME_A_RECOMMENDATION, false).group())
                .isEqualTo(AlertGroup.RECOMMENDATIONS);
    }

    @Test
    void aStockHeldThatBecameARecommendationIsInYourHoldings() {
        assertThat(new AlertGroupCalculator(AlertType.BECAME_A_RECOMMENDATION, true).group())
                .isEqualTo(AlertGroup.YOUR_HOLDINGS);
    }

    /** A closed holding's warning triangle: a holding's own rule, though the stock is no longer held. */
    @Test
    void everyOtherKindIsInYourHoldingsHeldOrNot() {
        for (AlertType alertType : AlertType.values()) {
            if (alertType == AlertType.BECAME_A_RECOMMENDATION) {
                continue;
            }
            assertThat(new AlertGroupCalculator(alertType, false).group()).as(alertType.name())
                    .isEqualTo(AlertGroup.YOUR_HOLDINGS);
            assertThat(new AlertGroupCalculator(alertType, true).group()).as(alertType.name())
                    .isEqualTo(AlertGroup.YOUR_HOLDINGS);
        }
    }
}
