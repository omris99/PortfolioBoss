package portfolioboss.calculation.followedstocks;

/**
 * How far a followed stock's price has moved since its star was pressed (RECOMMENDATIONS_FINVIZ_TODO.md, session 5): the
 * Following card's "+8.2% since the star", and the alert of a stock that fell since.
 *
 * @param priceAtTheStar the price when the star was pressed; {@code null} when it had none
 * @param priceNow       IB's last close once its closes are read, the screen's price before; {@code null} without one
 */
public record ChangeSinceTheStar(Double priceAtTheStar, Double priceNow) {

    /** 184.87 against 170.86 is +8.2; {@code null} without a price at the star above 0 or without a price now. */
    public Double percent() {
        if (priceAtTheStar == null || priceAtTheStar <= 0 || priceNow == null) {
            return null;
        }
        return (priceNow / priceAtTheStar - 1) * 100;
    }
}
