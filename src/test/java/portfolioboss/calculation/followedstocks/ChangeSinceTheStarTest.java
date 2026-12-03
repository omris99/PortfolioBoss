package portfolioboss.calculation.followedstocks;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** A followed stock's change since its star, on made-up prices. */
class ChangeSinceTheStarTest {

    @Test
    void aRiseIsPositive() {
        assertThat(new ChangeSinceTheStar(100.0, 108.2).percent()).isCloseTo(8.2, within(1e-9));
    }

    @Test
    void aFallIsNegative() {
        assertThat(new ChangeSinceTheStar(100.0, 85.0).percent()).isCloseTo(-15.0, within(1e-9));
    }

    @Test
    void theSamePriceIsZero() {
        assertThat(new ChangeSinceTheStar(170.86, 170.86).percent()).isZero();
    }

    @Test
    void withoutAPriceAtTheStarThereIsNone() {
        assertThat(new ChangeSinceTheStar(null, 108.2).percent()).isNull();
        assertThat(new ChangeSinceTheStar(0.0, 108.2).percent()).isNull();
    }

    @Test
    void withoutAPriceNowThereIsNone() {
        assertThat(new ChangeSinceTheStar(100.0, null).percent()).isNull();
    }
}
