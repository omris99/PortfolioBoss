package portfolioboss.api.recommendations.response;

import portfolioboss.api.analysis.response.StockAnalysisResponse;
import portfolioboss.api.marketdata.response.CompanyInfoResponse;
import portfolioboss.api.marketdata.response.MomentumResponse;
import portfolioboss.model.recommendations.RecommendationCheck;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.ScreenedStock;

import java.util.List;

/**
 * One stock of a list (RECOMMENDATIONS_FINVIZ_TODO.md, session 3): the screen's figures as they came, and what is worked
 * out beside them on this read.
 *
 * @param listedStockId                     the {@code listed_stock} row: the drawer's address
 * @param conId                             its IB contract; {@code null} while TWS hasn't found the symbol
 * @param figures                           the screen's figures, as {@code ScreenedStock} keeps them
 * @param upsideToTheAnalystsTargetPercent  the screen's analysts' target against its price: {@code 29.2} is +29.2%;
 *                                          {@code null} without a target
 * @param placeAmongTheRecommendations      1, 2 or 3 when recommended with the download; {@code null} when not
 * @param alsoInLists                       the other lists the stock is in, in their order: "also in Value"
 * @param heldByInvestorIds                 the investors who hold some of it already; empty when nobody does
 * @param momentum                          from IB's daily closes; {@code null} before its closes are read
 * @param companyInfo                       the four figures of the company risks from the screen, with the risks and
 *                                          the timing note worked out from them, counted from the download's day
 * @param correlations                      the open holdings it moves with most, highest first
 * @param analysis                          its latest paid analysis, from any download (session 3א2); {@code null} while
 *                                          never analyzed. It counts for nothing in the recommendation.
 * @param recommendationChecks              its list's recommendation rule checked on it, each ✓ or ✗ (session 3ג): why
 *                                          it is recommended or not, worked out on this read from the stored figures
 */
public record ListedStockResponse(
        long listedStockId,
        Integer conId,
        ScreenedStock figures,
        Double upsideToTheAnalystsTargetPercent,
        Integer placeAmongTheRecommendations,
        List<RecommendationList> alsoInLists,
        List<Long> heldByInvestorIds,
        MomentumResponse momentum,
        CompanyInfoResponse companyInfo,
        List<CorrelationResponse> correlations,
        StockAnalysisResponse analysis,
        List<RecommendationCheck> recommendationChecks) {
}
