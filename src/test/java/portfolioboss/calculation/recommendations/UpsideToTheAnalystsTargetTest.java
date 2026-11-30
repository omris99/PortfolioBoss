package portfolioboss.calculation.recommendations;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The analysts' target against the screen's price, and the 15% a recommendation needs (exactly 15% included). */
class UpsideToTheAnalystsTargetTest {

    @Test
    void theUpsideIsTheTargetAgainstThePriceInPercent() {
        assertThat(new UpsideToTheAnalystsTarget(13.62, 17.60).percent()).isCloseTo(29.22, within(0.01));
        assertThat(new UpsideToTheAnalystsTarget(69.46, 66.67).percent()).isCloseTo(-4.02, within(0.01));
    }

    /** 115 against 100 is 14.999999999999991% in floating point: still 15%. */
    @Test
    void exactly15PercentIsEnoughAnd14Point9IsNot() {
        assertThat(new UpsideToTheAnalystsTarget(100.0, 115.0).isEnoughForARecommendation()).isTrue();
        assertThat(new UpsideToTheAnalystsTarget(100.0, 114.9).isEnoughForARecommendation()).isFalse();
    }

    @Test
    void withoutATargetOrAPriceThereIsNoUpsideAndNoRecommendation() {
        assertThat(new UpsideToTheAnalystsTarget(100.0, null).percent()).isNull();
        assertThat(new UpsideToTheAnalystsTarget(null, 115.0).percent()).isNull();
        assertThat(new UpsideToTheAnalystsTarget(0.0, 115.0).percent()).isNull();
        assertThat(new UpsideToTheAnalystsTarget(100.0, null).isEnoughForARecommendation()).isFalse();
    }
}
