package portfolioboss.api.followedstocks;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import portfolioboss.api.followedstocks.request.FollowStockRequest;
import portfolioboss.api.followedstocks.response.AddedFollowedStockResponse;

/**
 * The star on the Recommendations page (RECOMMENDATIONS_FINVIZ_TODO.md, session 5): {@code POST /api/followed-stocks}
 * follows a stock of the lists, {@code DELETE /api/followed-stocks/{followedStockId}} stops following it. They write only
 * PortfolioBoss's own {@code followed_stock} table. JSON only ({@code consumes}); a DELETE needs a CORS preflight that
 * nothing grants, so no other site can send either.
 */
@RestController
class FollowedStockController {

    private final FollowedStockWriteService followedStockWriteService;

    private FollowedStockController(FollowedStockWriteService followedStockWriteService) {
        this.followedStockWriteService = followedStockWriteService;
    }

    /** 201 with the new id; 404 for an unknown stock of the lists, 409 for a stock followed already. */
    @PostMapping(path = "/api/followed-stocks", consumes = MediaType.APPLICATION_JSON_VALUE)
    private ResponseEntity<AddedFollowedStockResponse> follow(@Valid @RequestBody FollowStockRequest request) {
        long followedStockId = followedStockWriteService.follow(request.listedStockId());
        return ResponseEntity.status(HttpStatus.CREATED).body(new AddedFollowedStockResponse(followedStockId));
    }

    /** 204; 404 for an unknown followed stock. */
    @DeleteMapping("/api/followed-stocks/{followedStockId}")
    private ResponseEntity<Void> stopFollowing(@PathVariable long followedStockId) {
        followedStockWriteService.stopFollowing(followedStockId);
        return ResponseEntity.noContent().build();
    }
}
