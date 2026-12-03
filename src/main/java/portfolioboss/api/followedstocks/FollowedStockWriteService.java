package portfolioboss.api.followedstocks;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import portfolioboss.db.followedstocks.FollowedStockEntity;
import portfolioboss.db.followedstocks.FollowedStockRepository;
import portfolioboss.db.marketdata.DailyCloseRepository;
import portfolioboss.db.recommendationlists.ListedStockEntity;
import portfolioboss.db.recommendationlists.ListedStockRepository;
import portfolioboss.ib.DailyClose;

import java.time.Instant;
import java.util.List;

/**
 * The star on the Recommendations page (RECOMMENDATIONS_FINVIZ_TODO.md, session 5): following a stock of the lists, and
 * no longer following it. It writes only the {@code followed_stock} table — nothing is bought, nothing leaves the
 * machine. An unknown id is a {@code ResponseStatusException} with 404, a stock followed already one with 409; Spring
 * turns them into the HTTP answer with the message as its {@code detail}.
 */
@Service
public class FollowedStockWriteService {

    private final FollowedStockRepository followedStockRepository;
    private final ListedStockRepository listedStockRepository;
    private final DailyCloseRepository dailyCloseRepository;

    public FollowedStockWriteService(FollowedStockRepository followedStockRepository,
                                     ListedStockRepository listedStockRepository,
                                     DailyCloseRepository dailyCloseRepository) {
        this.followedStockRepository = followedStockRepository;
        this.listedStockRepository = listedStockRepository;
        this.dailyCloseRepository = dailyCloseRepository;
    }

    /**
     * The star pressed on a stock of the lists: it is followed from now on, with its row of figures and its price now.
     *
     * @return the new followed stock's id
     */
    @Transactional
    public long follow(long listedStockId) {
        ListedStockEntity listedStock = listedStockRepository.findById(listedStockId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No stock of the lists with id " + listedStockId + "."));
        if (followedStockRepository.existsBySymbol(listedStock.symbol())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, listedStock.symbol() + " is followed already.");
        }
        FollowedStockEntity followedStock = followedStockRepository.save(new FollowedStockEntity(listedStock.symbol(),
                listedStock.conId(), listedStock.figures(), listedStock.downloadedAt(),
                priceAtTheStarOf(listedStock), Instant.now()));
        return followedStock.id();
    }

    /** The star pressed again: the stock is no longer followed, and its star's date and price are forgotten. */
    @Transactional
    public void stopFollowing(long followedStockId) {
        if (!followedStockRepository.existsById(followedStockId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "No followed stock with id " + followedStockId + ".");
        }
        followedStockRepository.deleteById(followedStockId);
    }

    /**
     * IB's last close once the stock's closes are read — the price the page shows —, the screen's price before; as the
     * paid analysis is told the price ({@code RecommendationListsReadService}).
     */
    private Double priceAtTheStarOf(ListedStockEntity listedStock) {
        Integer conId = listedStock.conId();
        List<DailyClose> closes = conId == null ? List.of()
                : dailyCloseRepository.dailyClosesByConId(List.of(conId)).getOrDefault(conId, List.of());
        return closes.isEmpty() ? listedStock.figures().price() : closes.getLast().close();
    }
}
