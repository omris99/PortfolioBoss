package portfolioboss.api.followedstocks;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;
import portfolioboss.db.recommendationlists.StockListsDownloadEntity;
import portfolioboss.ib.DailyClose;
import portfolioboss.ib.PortfolioSnapshot;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.sync.PortfolioSyncService;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The star on the Recommendations page (RECOMMENDATIONS_FINVIZ_TODO.md, session 5) against the real PostgreSQL test
 * database: a download of two made-up stocks of fast growth, NIMX whose contract and closes are known — its last close
 * 224.50 — and VELQ whose contract TWS hasn't found, at the screen's price of 100.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({FollowedStockWriteService.class, PortfolioSyncService.class})
class FollowedStockWriteServiceTest {

    private static final String ACCOUNT = "U1234567";
    private static final Instant DOWNLOADED_AT = Instant.parse("2026-11-30T21:10:00Z");
    private static final int NIMX_CON_ID = 9002;
    private static final LocalDate START = LocalDate.of(2025, 12, 1);
    private static final int YEAR_OF_CLOSES = 250;

    @Autowired
    private FollowedStockWriteService followedStockWriteService;

    @Autowired
    private PortfolioSyncService syncService;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void storeTheListsAndNimxsCloses() {
        syncService.sync(new PortfolioSnapshot(ACCOUNT, DOWNLOADED_AT, 100_000.0, 25_000.0, List.of()),
                Map.of(NIMX_CON_ID, aRiseFrom100()));
        entityManager.persist(new StockListsDownloadEntity("Finviz", DOWNLOADED_AT,
                Map.of(RecommendationList.FAST_GROWTH, List.of(screenedStockOf("VELQ"), screenedStockOf("NIMX"))),
                Map.of(), Map.of(RecommendationList.FAST_GROWTH, 2), Map.of("NIMX", NIMX_CON_ID)));
        entityManager.flush();
    }

    @Test
    void aStockWhoseClosesAreReadIsFollowedAtIbsLastClose() {
        long followedStockId = followedStockWriteService.follow(listedStockIdOf("NIMX"));
        entityManager.flush();

        Map<String, Object> row = jdbc.queryForMap("select * from followed_stock where id = ?", followedStockId);
        assertThat(row.get("symbol")).isEqualTo("NIMX");
        assertThat(row.get("con_id")).isEqualTo(NIMX_CON_ID);
        assertThat(row.get("price_at_the_star")).isEqualTo(224.5);
        assertThat(row.get("figures_downloaded_at")).isNotNull();
        assertThat(row.get("followed_at")).isNotNull();
        assertThat(row.get("refreshed_at")).isNull();
        assertThat(jdbc.queryForObject("select figures ->> 'companyName' from followed_stock", String.class))
                .isEqualTo("NIMX Inc");
    }

    @Test
    void aStockWithoutClosesIsFollowedAtTheScreensPrice() {
        followedStockWriteService.follow(listedStockIdOf("VELQ"));
        entityManager.flush();

        Map<String, Object> row = jdbc.queryForMap("select * from followed_stock");
        assertThat(row.get("con_id")).isNull();
        assertThat(row.get("price_at_the_star")).isEqualTo(100.0);
    }

    @Test
    void aStockFollowedAlreadyIsRefused() {
        followedStockWriteService.follow(listedStockIdOf("VELQ"));

        assertThatThrownBy(() -> followedStockWriteService.follow(listedStockIdOf("VELQ")))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
                    assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(exception.getReason()).isEqualTo("VELQ is followed already.");
                });
        assertThat(countOfFollowedStocks()).isEqualTo(1);
    }

    @Test
    void anUnknownStockOfTheListsIsNotFound() {
        assertThatThrownBy(() -> followedStockWriteService.follow(999_999))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThat(countOfFollowedStocks()).isZero();
    }

    @Test
    void stoppingForgetsTheStar() {
        long followedStockId = followedStockWriteService.follow(listedStockIdOf("VELQ"));
        entityManager.flush();

        followedStockWriteService.stopFollowing(followedStockId);
        entityManager.flush();

        assertThat(countOfFollowedStocks()).isZero();
    }

    @Test
    void stoppingAnUnknownFollowedStockIsNotFound() {
        assertThatThrownBy(() -> followedStockWriteService.stopFollowing(999_999))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    private long listedStockIdOf(String symbol) {
        return jdbc.queryForObject("select id from listed_stock where symbol = ?", Long.class, symbol);
    }

    private int countOfFollowedStocks() {
        return jdbc.queryForObject("select count(*) from followed_stock", Integer.class);
    }

    /** A made-up stock at a price of 100 in the screen. */
    private ScreenedStock screenedStockOf(String symbol) {
        return new ScreenedStock(symbol, symbol + " Inc", "Technology", "Software", "USA", 5230.40, 100.0, 34.1, 28.4,
                1.4, 6.1, 0.9, 30.2, 12.5, 60.0, 9.4, 71.2, 22.1, 15.3, 0.42, null, 129.2, 1.8);
    }

    /** From 100, half a dollar a day: the last of 250 closes is 224.50. */
    private List<DailyClose> aRiseFrom100() {
        List<DailyClose> closes = new ArrayList<>();
        for (int day = 0; day < YEAR_OF_CLOSES; day++) {
            closes.add(new DailyClose(START.plusDays(day), 100 + day * 0.5));
        }
        return closes;
    }
}
