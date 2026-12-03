package portfolioboss.followedstocks;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import portfolioboss.db.followedstocks.FollowedStockEntity;
import portfolioboss.db.recommendationlists.StockListsDownloadEntity;
import portfolioboss.exceptions.FinvizUnavailableException;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.sources.EarningsDate;
import portfolioboss.sources.finnhub.FinnhubClient;
import portfolioboss.sources.finnhub.NextEarningsDateFromFinnhub;
import portfolioboss.sources.finviz.FinvizScreens;
import portfolioboss.sources.finviz.FinvizStock;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * The followed stocks' part of a sync (RECOMMENDATIONS_FINVIZ_TODO.md, session 5) against the real PostgreSQL test
 * database, with Finviz's screens and Finnhub's client replaced by stand-ins: no test calls either. The latest download
 * (2.12, 21:10 UTC) has VELQ in fast growth at a price of 100; STRX and QQQZ left the lists. The refresh runs at 22:00
 * UTC the same day, after the US market's close.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({FollowedStocksSyncService.class, NextEarningsDateFromFinnhub.class})
class FollowedStocksSyncServiceTest {

    private static final Instant STARRED_AT = Instant.parse("2026-11-25T21:00:00Z");
    private static final Instant DOWNLOADED_AT = Instant.parse("2026-12-02T21:10:00Z");
    private static final Instant NOW = Instant.parse("2026-12-02T22:00:00Z");
    private static final LocalDate TODAY = LocalDate.ofInstant(NOW, ZoneId.systemDefault());
    private static final int STRX_CON_ID = 9003;

    @Autowired
    private FollowedStocksSyncService followedStocksSyncService;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private FinvizScreens finvizScreens;

    @MockitoBean
    private FinnhubClient finnhubClient;

    /** Finviz connected and Finnhub without a key, unless a test says otherwise. */
    @BeforeEach
    void storeTheLatestDownload() {
        entityManager.persist(new StockListsDownloadEntity("Finviz", DOWNLOADED_AT,
                Map.of(RecommendationList.FAST_GROWTH, List.of(screenedStockOf("VELQ", 100.0, null))),
                Map.of(), Map.of(RecommendationList.FAST_GROWTH, 1), Map.of()));
        entityManager.flush();
        given(finvizScreens.isConnected()).willReturn(true);
    }

    @Test
    void aStockStillInTheListsTakesTheDownloadsRowWithoutAskingFinviz() {
        follow("VELQ", null, screenedStockOf("VELQ", 90.0, null));

        refreshAt(NOW);

        assertThat(storedPriceOf("VELQ")).isEqualTo(100.0);
        assertThat(storedTimeOf("select figures_downloaded_at from followed_stock"))
                .isEqualTo(DOWNLOADED_AT);
        verify(finvizScreens, never()).stocksOf(anyList(), any());
    }

    @Test
    void theStocksThatLeftTheListsAreAskedOfFinvizInOneRequest() {
        follow("STRX", STRX_CON_ID, screenedStockOf("STRX", 40.0, null));
        follow("QQQZ", null, screenedStockOf("QQQZ", 12.0, null));
        given(finvizScreens.stocksOf(anyList(), any()))
                .willReturn(List.of(finvizStockOf("STRX", 44.0), finvizStockOf("QQQZ", 13.5)));

        refreshAt(NOW);

        verify(finvizScreens, times(1)).stocksOf(
                ArgumentMatchers.<List<String>>argThat(symbols -> Set.copyOf(symbols).equals(Set.of("STRX", "QQQZ"))),
                eq(TODAY));
        assertThat(storedPriceOf("STRX")).isEqualTo(44.0);
        assertThat(storedPriceOf("QQQZ")).isEqualTo(13.5);
        assertThat(jdbc.queryForObject("select count(*) from followed_stock where refreshed_at is not null",
                Integer.class)).isEqualTo(2);
    }

    @Test
    void whileFinvizIsOffTheLastRowStays() {
        given(finvizScreens.isConnected()).willReturn(false);
        follow("STRX", STRX_CON_ID, screenedStockOf("STRX", 40.0, null));

        refreshAt(NOW);

        verify(finvizScreens, never()).stocksOf(anyList(), any());
        assertThat(storedPriceOf("STRX")).isEqualTo(40.0);
        assertThat(storedTimeOf("select refreshed_at from followed_stock")).isEqualTo(NOW);
    }

    /** Nothing is stored, so the next sync asks again. */
    @Test
    void whenFinvizFailsNothingIsMarkedRefreshed() {
        follow("STRX", STRX_CON_ID, screenedStockOf("STRX", 40.0, null));
        given(finvizScreens.stocksOf(anyList(), any()))
                .willThrow(new FinvizUnavailableException("Finviz answered HTTP 500"));

        refreshAt(NOW);

        assertThat(storedPriceOf("STRX")).isEqualTo(40.0);
        assertThat(storedTimeOf("select refreshed_at from followed_stock")).isNull();
    }

    @Test
    void theNextReportIsFinnhubs() {
        given(finnhubClient.hasApiKey()).willReturn(true);
        given(finnhubClient.getNextEarningsDate(eq("VELQ"), any()))
                .willReturn(new EarningsDate(LocalDate.of(2027, 2, 12), EarningsDate.AFTER_THE_MARKET_CLOSES));
        follow("VELQ", null, screenedStockOf("VELQ", 90.0, null));

        refreshAt(NOW);

        assertThat(storedNextReportDate()).isEqualTo("2027-02-12");
    }

    /** Finviz shows the latest report until it shows the next one: only a date still ahead is a next report. */
    @Test
    void withoutFinnhubsKeyTheRowsReportDateIsTheNextOnlyWhileAhead() {
        follow("STRX", STRX_CON_ID, screenedStockOf("STRX", 40.0, TODAY.plusDays(6)));
        follow("QQQZ", null, screenedStockOf("QQQZ", 12.0, TODAY.minusDays(30)));
        given(finvizScreens.isConnected()).willReturn(false);

        refreshAt(NOW);

        assertThat(jdbc.queryForObject("select next_earnings_date ->> 'date' from followed_stock where symbol = 'STRX'",
                String.class)).isEqualTo(TODAY.plusDays(6).toString());
        assertThat(jdbc.queryForObject("select next_earnings_date from followed_stock where symbol = 'QQQZ'",
                String.class)).isNull();
    }

    @Test
    void onceATradingDay() {
        given(finnhubClient.hasApiKey()).willReturn(true);
        follow("VELQ", null, screenedStockOf("VELQ", 90.0, null));

        refreshAt(NOW);
        refreshAt(NOW.plusSeconds(3_600));

        verify(finnhubClient, times(1)).getNextEarningsDate(anyString(), any());
    }

    @Test
    void readsTheSymbolsWithoutAContractAndTheContractsKnown() {
        follow("STRX", STRX_CON_ID, screenedStockOf("STRX", 40.0, null));
        follow("QQQZ", null, screenedStockOf("QQQZ", 12.0, null));

        FollowedStocksToRead toRead = followedStocksSyncService.followedStocksToRead();

        assertThat(toRead.symbolsToFind()).containsExactly("QQQZ");
        assertThat(toRead.conIdsToRead()).containsExactly(STRX_CON_ID);
    }

    @Test
    void storesTheContractsFound() {
        follow("QQQZ", null, screenedStockOf("QQQZ", 12.0, null));

        followedStocksSyncService.storeContractsFound(Map.of("QQQZ", 9004, "OTHR", 9005));
        entityManager.flush();

        assertThat(jdbc.queryForObject("select con_id from followed_stock where symbol = 'QQQZ'", Integer.class))
                .isEqualTo(9004);
    }

    /** The refresh, then its changes written, so that the SQL below sees them. */
    private void refreshAt(Instant now) {
        followedStocksSyncService.refreshWhenDue(now);
        entityManager.flush();
    }

    /** {@code null} when the column is. */
    private Instant storedTimeOf(String query) {
        Timestamp storedTime = jdbc.queryForObject(query, Timestamp.class);
        return storedTime == null ? null : storedTime.toInstant();
    }

    private void follow(String symbol, Integer conId, ScreenedStock figures) {
        entityManager.persist(new FollowedStockEntity(symbol, conId, figures, STARRED_AT, figures.price(), STARRED_AT));
        entityManager.flush();
    }

    private Double storedPriceOf(String symbol) {
        return jdbc.queryForObject("select (figures ->> 'price')::float8 from followed_stock where symbol = ?",
                Double.class, symbol);
    }

    private String storedNextReportDate() {
        return jdbc.queryForObject("select next_earnings_date ->> 'date' from followed_stock", String.class);
    }

    /** A made-up stock as the app keeps it. */
    private ScreenedStock screenedStockOf(String symbol, double price, LocalDate reportDate) {
        return new ScreenedStock(symbol, symbol + " Inc", "Technology", "Software", "USA", 5230.40, price, 34.10, 28.40,
                1.4, 6.10, 4.20, 30.20, 12.50, 18.30, 9.40, 71.20, 22.10, 15.30, 0.42,
                reportDate == null ? null : new EarningsDate(reportDate, EarningsDate.AFTER_THE_MARKET_CLOSES),
                95.00, 1.90);
    }

    /** The same made-up stock as Finviz's row. */
    private FinvizStock finvizStockOf(String symbol, double price) {
        return new FinvizStock(symbol, symbol + " Inc", "Technology", "Software", "USA", 5230.40, price, 34.10, 28.40,
                1.4, 6.10, 4.20, 30.20, 12.50, 18.30, 9.40, 71.20, 22.10, 15.30, 0.42, null, 95.00, 1.90);
    }
}
