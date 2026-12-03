package portfolioboss.api.recommendations.response;

import java.time.Instant;

/**
 * One stock of the Following card (RECOMMENDATIONS_FINVIZ_TODO.md, session 5): a stock the user marked with a star, and
 * how it did since. The component names are JSON keys.
 *
 * @param followedStockId           its {@code followed_stock} row: the star's second press removes it by it
 * @param followedAt                when the star was pressed
 * @param priceAtTheStar            its price then; {@code null} when it had none
 * @param changeSinceTheStarPercent its price now against then — IB's last close once its closes are read, the screen's
 *                                  price before —: {@code 8.2} is +8.2%; {@code null} without one of the two
 * @param inTheLists                whether the latest download has it in a list; when not, the card says "No longer in
 *                                  the lists"
 * @param figuresDownloadedAt       when its figures came: the latest download's while in the lists, its own request's
 *                                  after
 * @param stock                     the stock as a list's row shows it — its first list's while in the lists, built from
 *                                  its own latest figures after, without a place or a rule's checks
 */
public record FollowedStockResponse(
        long followedStockId,
        String symbol,
        Instant followedAt,
        Double priceAtTheStar,
        Double changeSinceTheStarPercent,
        boolean inTheLists,
        Instant figuresDownloadedAt,
        ListedStockResponse stock) {
}
