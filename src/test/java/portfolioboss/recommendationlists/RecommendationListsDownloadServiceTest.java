package portfolioboss.recommendationlists;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import portfolioboss.exceptions.FinvizUnavailableException;
import portfolioboss.sources.finviz.FinvizScreen;
import portfolioboss.sources.finviz.FinvizScreens;
import portfolioboss.sources.finviz.FinvizStock;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * The Recommendations page's lists for the sync (RECOMMENDATIONS_FINVIZ_TODO.md, session 2), against the real PostgreSQL
 * test database, with Finviz's screens a stand-in ({@code @MockitoBean}): no test calls Finviz. Every stock is made up.
 * The times are New York's evenings in November, after the 16:00 close (21:00 UTC).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import(RecommendationListsDownloadService.class)
class RecommendationListsDownloadServiceTest {

    /** A Tuesday, an hour after the US market closed. */
    private static final Instant AFTER_TUESDAYS_CLOSE = Instant.parse("2026-11-10T22:00:00Z");
    private static final Instant AN_HOUR_LATER = Instant.parse("2026-11-10T23:00:00Z");
    private static final Instant AFTER_WEDNESDAYS_CLOSE = Instant.parse("2026-11-11T22:00:00Z");

    @Autowired
    private RecommendationListsDownloadService recommendationListsDownloadService;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private FinvizScreens finvizScreens;

    /** Stored in each list's own order: the same sales growth, so by symbol — "BRK B" before "VELQ". */
    @Test
    void downloadsTheThreeListsAndStoresEachStockUnderIbsSymbol() {
        finvizGives(List.of(finvizStock("VELQ"), finvizStock("BRK-B")), List.of(finvizStock("TAVR")),
                List.of(finvizStock("MRWS"), finvizStock("BRK-B")));

        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);
        entityManager.flush();

        assertThat(jdbc.queryForList("select recommendation_list || ' ' || symbol from listed_stock order by id",
                String.class)).containsExactly("FAST_GROWTH BRK B", "FAST_GROWTH VELQ", "SLOW_GROWTH TAVR",
                "VALUE BRK B", "VALUE MRWS");
        assertThat(jdbc.queryForMap("select source, downloaded_at, closes_read_at from stock_lists_download"))
                .containsEntry("source", "Finviz")
                .containsEntry("closes_read_at", null);
        assertThat(jdbc.queryForObject("select figures ->> 'peg' from listed_stock where symbol = 'VELQ'",
                String.class)).isEqualTo("1.4");
        assertThat(jdbc.queryForObject("select figures ->> 'symbol' from listed_stock where symbol = 'MRWS'",
                String.class)).isEqualTo("MRWS");
    }

    /** The user's rule of 29.11.2026: only a list's first 40 after the sort are stored, and the screen's count with them. */
    @Test
    void onlyTheFirst40StocksOfAListAfterItsSortAreStored() {
        List<FinvizStock> fastGrowth = IntStream.rangeClosed(1, 45)
                .mapToObj(number -> finvizStockWith("S%02d".formatted(number), number, 71.20, 0.95))
                .toList();
        finvizGives(fastGrowth, List.of(), List.of());

        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);
        entityManager.flush();

        assertThat(countOf("select count(*) from listed_stock")).isEqualTo(40);
        assertThat(countOf("select count(*) from listed_stock where symbol in ('S01', 'S05')")).isZero();
        assertThat(jdbc.queryForObject("select stock_count_in_each_screen ->> 'FAST_GROWTH' from stock_lists_download",
                String.class)).isEqualTo("45");
    }

    /** A value stock whose P/B is above 1.2 leaves the list before it is stored; the screen's count still holds it. */
    @Test
    void aValueStockWithAPriceToBookAbove1Point2IsNotStored() {
        finvizGives(List.of(), List.of(), List.of(finvizStock("LOWB"), finvizStockWith("HIPB", 18.30, 71.20, 4.20)));

        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);
        entityManager.flush();

        assertThat(jdbc.queryForList("select symbol from listed_stock", String.class)).containsExactly("LOWB");
        assertThat(jdbc.queryForObject("select stock_count_in_each_screen ->> 'VALUE' from stock_lists_download",
                String.class)).isEqualTo("2");
    }

    /** Fast growth recommends a gross margin of 70% or more: AAAA (55%) is first in the list and not recommended. */
    @Test
    void eachListsRecommendationsAreStoredWithTheirPlace() {
        finvizGives(List.of(finvizStockWith("AAAA", 60, 55, 0.95), finvizStockWith("BBBB", 45, 85, 0.95),
                finvizStockWith("CCCC", 40, 78, 0.95)), List.of(), List.of());

        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);
        entityManager.flush();

        assertThat(jdbc.queryForList("select symbol || ' ' || coalesce(place_among_the_recommendations::text, '-') "
                + "from listed_stock order by id", String.class)).containsExactly("AAAA -", "BBBB 1", "CCCC 2");
    }

    @Test
    void aStockFinvizSendsTwiceInOneListIsStoredOnce() {
        finvizGives(List.of(finvizStock("VELQ"), finvizStock("VELQ")), List.of(), List.of());

        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);
        entityManager.flush();

        assertThat(countOf("select count(*) from listed_stock")).isEqualTo(1);
    }

    @Test
    void nothingIsAskedWhileFinvizIsOff() {
        given(finvizScreens.isConnected()).willReturn(false);

        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);

        verify(finvizScreens, never()).stocksOf(any(FinvizScreen.class), any());
        assertThat(countOf("select count(*) from stock_lists_download")).isZero();
    }

    /** Once a trading day: a second sync on the same evening asks Finviz nothing, the next evening's does. */
    @Test
    void theListsAreDownloadedOnceATradingDay() {
        finvizGives(List.of(finvizStock("VELQ")), List.of(), List.of());

        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);
        recommendationListsDownloadService.downloadWhenDue(AN_HOUR_LATER);
        verify(finvizScreens, times(1)).stocksOf(eq(FinvizScreen.FAST_GROWTH), any());

        recommendationListsDownloadService.downloadWhenDue(AFTER_WEDNESDAYS_CLOSE);
        verify(finvizScreens, times(2)).stocksOf(eq(FinvizScreen.FAST_GROWTH), any());
    }

    /** A download is the three lists of one moment: one that fails leaves none stored, and the sync goes on. */
    @Test
    void aListThatFailsStoresNoListAndThrowsNothing() {
        finvizGives(List.of(finvizStock("VELQ")), List.of(finvizStock("TAVR")), List.of());
        given(finvizScreens.stocksOf(eq(FinvizScreen.VALUE), any()))
                .willThrow(new FinvizUnavailableException("Finviz answered HTTP 500"));

        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);

        assertThat(countOf("select count(*) from stock_lists_download")).isZero();
        assertThat(countOf("select count(*) from listed_stock")).isZero();
    }

    @Test
    void beforeTheFirstDownloadNothingIsReadFromIb() {
        assertThat(recommendationListsDownloadService.listedStocksToRead(AFTER_TUESDAYS_CLOSE))
                .isEqualTo(ListedStocksToRead.NOTHING);
    }

    /** A new download: every symbol's contract is to be found, and the closes read with them. */
    @Test
    void afterADownloadEverySymbolIsToBeFound() {
        finvizGives(List.of(finvizStock("VELQ"), finvizStock("BRK-B")), List.of(finvizStock("VELQ")), List.of());
        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);

        ListedStocksToRead toRead = recommendationListsDownloadService.listedStocksToRead(AFTER_TUESDAYS_CLOSE);

        assertThat(toRead.symbolsToFind()).containsExactly("BRK B", "VELQ");
        assertThat(toRead.conIdsToReadClosesOf()).isEmpty();
        assertThat(toRead.readsTheClosesOfEveryStock()).isTrue();
    }

    /**
     * The contracts IB found are stored, and the closes of the contracts known are read once a trading day: not again
     * an hour later, again after the next US market close.
     */
    @Test
    void theContractsFoundAreStoredAndTheClosesReadOnceATradingDay() {
        firstSyncFindsVelqButNotNone();

        assertThat(jdbc.queryForObject("select con_id from listed_stock where symbol = 'VELQ'", Integer.class))
                .isEqualTo(7001);
        ListedStocksToRead anHourLater = recommendationListsDownloadService.listedStocksToRead(AN_HOUR_LATER);
        assertThat(anHourLater.conIdsToReadClosesOf()).isEmpty();
        assertThat(anHourLater.readsTheClosesOfEveryStock()).isFalse();
        ListedStocksToRead nextEvening = recommendationListsDownloadService.listedStocksToRead(AFTER_WEDNESDAYS_CLOSE);
        assertThat(nextEvening.conIdsToReadClosesOf()).containsExactly(7001);
        assertThat(nextEvening.readsTheClosesOfEveryStock()).isTrue();
    }

    /**
     * A symbol IB didn't find is asked for again by the next sync, the same evening — not a trading day later (on
     * 2026-12-01 IB answered too slowly, and the value list was left without a contract until the next sync).
     */
    @Test
    void aSymbolNotFoundIsAskedForAgainByTheNextSyncTheSameEvening() {
        firstSyncFindsVelqButNotNone();

        assertThat(recommendationListsDownloadService.listedStocksToRead(AN_HOUR_LATER).symbolsToFind())
                .containsExactly("NONE");
    }

    /**
     * A symbol found by a later sync the same evening gets its contract (its closes come in the same reading), and the
     * time the closes of every stock were read stays the evening's first sync's; with every symbol found, the next sync
     * that evening asks IB nothing.
     */
    @Test
    void aSymbolFoundByALaterSyncTheSameEveningIsStoredAndTheClosesStayRead() {
        firstSyncFindsVelqButNotNone();

        recommendationListsDownloadService.storeContractsFound(
                recommendationListsDownloadService.listedStocksToRead(AN_HOUR_LATER), Map.of("NONE", 7002),
                AN_HOUR_LATER);
        entityManager.flush();

        assertThat(jdbc.queryForObject("select con_id from listed_stock where symbol = 'NONE'", Integer.class))
                .isEqualTo(7002);
        assertThat(jdbc.queryForObject("select extract(epoch from closes_read_at)::bigint from stock_lists_download",
                Long.class)).isEqualTo(AFTER_TUESDAYS_CLOSE.getEpochSecond());
        assertThat(recommendationListsDownloadService.listedStocksToRead(AN_HOUR_LATER))
                .isEqualTo(ListedStocksToRead.NOTHING);
    }

    /** A symbol IB found once is never asked for again: the next download takes its contract at once. */
    @Test
    void aSymbolFoundInAnEarlierDownloadGetsItsContractAtOnce() {
        finvizGives(List.of(finvizStock("VELQ")), List.of(), List.of());
        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);
        recommendationListsDownloadService.storeContractsFound(
                recommendationListsDownloadService.listedStocksToRead(AFTER_TUESDAYS_CLOSE), Map.of("VELQ", 7001),
                AFTER_TUESDAYS_CLOSE);
        entityManager.flush();

        recommendationListsDownloadService.downloadWhenDue(AFTER_WEDNESDAYS_CLOSE);
        ListedStocksToRead toRead = recommendationListsDownloadService.listedStocksToRead(AFTER_WEDNESDAYS_CLOSE);

        assertThat(toRead.symbolsToFind()).isEmpty();
        assertThat(toRead.conIdsToReadClosesOf()).containsExactly(7001);
    }

    @Test
    void nothingReadStoresNothing() {
        finvizGives(List.of(finvizStock("VELQ")), List.of(), List.of());
        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);

        recommendationListsDownloadService.storeContractsFound(ListedStocksToRead.NOTHING, Map.of("VELQ", 7001),
                AFTER_TUESDAYS_CLOSE);
        entityManager.flush();

        assertThat(countOf("select count(*) from listed_stock where con_id is not null")).isZero();
        assertThat(countOf("select count(*) from stock_lists_download where closes_read_at is not null")).isZero();
    }

    /** VELQ and NONE in the fast growth list; Tuesday evening's first sync finds VELQ's contract, and not NONE's. */
    private void firstSyncFindsVelqButNotNone() {
        finvizGives(List.of(finvizStock("VELQ"), finvizStock("NONE")), List.of(), List.of());
        recommendationListsDownloadService.downloadWhenDue(AFTER_TUESDAYS_CLOSE);
        recommendationListsDownloadService.storeContractsFound(
                recommendationListsDownloadService.listedStocksToRead(AFTER_TUESDAYS_CLOSE), Map.of("VELQ", 7001),
                AFTER_TUESDAYS_CLOSE);
        entityManager.flush();
    }

    private void finvizGives(List<FinvizStock> fastGrowth, List<FinvizStock> slowGrowth, List<FinvizStock> value) {
        given(finvizScreens.isConnected()).willReturn(true);
        given(finvizScreens.stocksOf(eq(FinvizScreen.FAST_GROWTH), any())).willReturn(fastGrowth);
        given(finvizScreens.stocksOf(eq(FinvizScreen.SLOW_GROWTH), any())).willReturn(slowGrowth);
        given(finvizScreens.stocksOf(eq(FinvizScreen.VALUE), any())).willReturn(value);
    }

    /**
     * A made-up stock that every list keeps (a P/B of 0.95) and that fast growth and value recommend (a gross margin of
     * 71.2%, a P/B up to 1.0, the analysts' target 15.6% above the price); only its symbol differs from one to another.
     */
    private FinvizStock finvizStock(String symbol) {
        return finvizStockWith(symbol, 18.30, 71.20, 0.95);
    }

    /** A made-up stock at a price of 82.15 and an analysts' target of 95.00, 15.6% above it. */
    private FinvizStock finvizStockWith(String symbol, double salesGrowthPast5YearsPercent, double grossMarginPercent,
                                        double priceToBook) {
        return new FinvizStock(symbol, symbol + " Inc", "Technology", "Software - Application", "USA", 5230.40, 82.15,
                34.10, 28.40, 1.4, 6.10, priceToBook, 30.20, 12.50, salesGrowthPast5YearsPercent, 9.40,
                grossMarginPercent, 22.10, 15.30, 0.42, null, 95.00, 1.90);
    }

    private int countOf(String query) {
        return jdbc.queryForObject(query, Integer.class);
    }
}
