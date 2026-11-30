package portfolioboss.api.recommendations;

import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import portfolioboss.api.analysis.response.AnalysisRunResponse;
import portfolioboss.api.recommendations.request.ListedStockAnalysisRequest;
import portfolioboss.recommendations.ListedStockAnalysisService;

/**
 * {@code POST /api/recommendation-lists/analysis}: the paid analysis of one stock of the Recommendations lists, from its
 * Analyze button (RECOMMENDATIONS_FINVIZ_TODO.md, session 3א2). Like {@code POST /api/analysis} it reaches outside the
 * machine — Tavily gets the symbol, Claude the symbol, currency, price and search results — and it writes only a
 * {@code stock_analysis} row, never anything at Interactive Brokers. JSON only ({@code consumes}): a page on another site
 * could otherwise start a paid run with a plain form. Its own controller, so that {@code RecommendationListsController}
 * stays GET-only.
 */
@RestController
class ListedStockAnalysisController {

    private final ListedStockAnalysisService listedStockAnalysisService;

    private ListedStockAnalysisController(ListedStockAnalysisService listedStockAnalysisService) {
        this.listedStockAnalysisService = listedStockAnalysisService;
    }

    /** 200 with the run's figures; 404 for an unknown stock and 503 without a key ({@code ApiErrorHandler}). */
    @PostMapping(path = "/api/recommendation-lists/analysis", consumes = MediaType.APPLICATION_JSON_VALUE)
    private ResponseEntity<AnalysisRunResponse> analyze(@Valid @RequestBody ListedStockAnalysisRequest request) {
        return ResponseEntity.ok(new AnalysisRunResponse(listedStockAnalysisService.analyze(request.listedStockId())));
    }
}
