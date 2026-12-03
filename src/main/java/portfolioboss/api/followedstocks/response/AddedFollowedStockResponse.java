package portfolioboss.api.followedstocks.response;

/**
 * The answer of {@code POST /api/followed-stocks}: the new followed stock's id — the one its star's second press removes
 * it by. The component name is the JSON key.
 */
public record AddedFollowedStockResponse(long followedStockId) {
}
