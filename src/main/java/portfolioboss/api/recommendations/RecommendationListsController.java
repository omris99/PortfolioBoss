package portfolioboss.api.recommendations;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import portfolioboss.api.recommendations.response.RecommendationListsResponse;

/**
 * Serves the Recommendations page the three lists from Finviz the sync stored, as JSON (RECOMMENDATIONS_FINVIZ_TODO.md,
 * session 3). Beside {@code GET /api/recommendations}, the old page's scan, until the page moves to this one.
 *
 * <p>Read-only by construction — a single GET endpoint; Spring answers 405 to every other method.
 */
@RestController
class RecommendationListsController {

    private final RecommendationListsReadService recommendationListsReadService;

    private RecommendationListsController(RecommendationListsReadService recommendationListsReadService) {
        this.recommendationListsReadService = recommendationListsReadService;
    }

    /** Always 200: before the first download the lists are empty, and the page says why. */
    @GetMapping("/api/recommendation-lists")
    private ResponseEntity<RecommendationListsResponse> recommendationLists() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(recommendationListsReadService.currentLists());
    }
}
