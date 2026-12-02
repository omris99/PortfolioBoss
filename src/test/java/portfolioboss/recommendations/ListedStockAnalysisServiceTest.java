package portfolioboss.recommendations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import portfolioboss.ai.AiKeys;
import portfolioboss.ai.ClaudeReply;
import portfolioboss.ai.Sentiment;
import portfolioboss.ai.StockAnalysisPipeline;
import portfolioboss.ai.StockAnalysisResult;
import portfolioboss.ai.StockAnalysisRun;
import portfolioboss.ai.StockAnalyzer;
import portfolioboss.ai.StockToAnalyze;
import portfolioboss.ai.TavilyClient;
import portfolioboss.ai.TavilyNews;
import portfolioboss.db.recommendationlists.StockListsDownloadEntity;
import portfolioboss.exceptions.AnalysisOffException;
import portfolioboss.exceptions.FinvizUnavailableException;
import portfolioboss.exceptions.ListedStockNotFoundException;
import portfolioboss.ib.DailyClose;
import portfolioboss.ib.PortfolioSnapshot;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.sources.SearchResults;
import portfolioboss.sources.finviz.FinvizClient;
import portfolioboss.sources.finviz.FinvizNews;
import portfolioboss.sync.PortfolioSyncService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * The paid analysis of a stock of the Recommendations lists (RECOMMENDATIONS_FINVIZ_TODO.md, session 3א2), against the
 * real PostgreSQL test database, with Tavily, Finviz and Claude replaced by fixed answers ({@code @MockitoBean}): no
 * test searches, asks Finviz or calls Claude. The two news sources are the real ones, in their order (session 4),
 * Finviz without its token unless a test gives it one. A download of two made-up stocks in fast growth: VELQ, whose
 * contract TWS hasn't found yet, and NIMX, whose closes are stored — a rise of 0.5 a day from 100.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({ListedStockAnalysisService.class, StockAnalysisPipeline.class, PortfolioSyncService.class, FinvizNews.class,
        TavilyNews.class})
class ListedStockAnalysisServiceTest {

    private static final DateTimeFormatter FINVIZ_DATE_AND_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String ACCOUNT = "U1234567";
    private static final Instant SYNCED_AT = Instant.parse("2026-05-08T12:00:00Z");
    private static final int NIMX_CON_ID = 9002;
    private static final LocalDate START = LocalDate.of(2025, 5, 1);
    private static final int YEAR_OF_CLOSES = 250;
    private static final ClaudeReply REPLY = new ClaudeReply(new StockAnalysisResult(List.of(), List.of(), List.of(),
            Sentiment.NEUTRAL, "Nothing new.", null, List.of()), "claude-sonnet-5-5", 10_500, 900,
            new BigDecimal("0.030000"));

    @Autowired
    private ListedStockAnalysisService listedStockAnalysisService;

    @Autowired
    private PortfolioSyncService syncService;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private AiKeys aiKeys;

    @MockitoBean
    private TavilyClient tavilyClient;

    @MockitoBean
    private StockAnalyzer stockAnalyzer;

    /** Without a token unless a test gives it one: then it is asked for the news first. */
    @MockitoBean
    private FinvizClient finvizClient;

    /**
     * The download and NIMX's closes stored; every key set but Finviz's; every search and every call to Claude
     * succeeds.
     */
    @BeforeEach
    void storeTheListsAndAnswerEveryCall() {
        syncService.sync(new PortfolioSnapshot(ACCOUNT, SYNCED_AT, 100_000.0, 25_000.0, List.of()),
                Map.of(NIMX_CON_ID, aRiseFrom100()));
        entityManager.persist(new StockListsDownloadEntity("Finviz", SYNCED_AT,
                Map.of(RecommendationList.FAST_GROWTH, List.of(screenedStockOf("VELQ"), screenedStockOf("NIMX"))),
                Map.of(), Map.of(RecommendationList.FAST_GROWTH, 2), Map.of("NIMX", NIMX_CON_ID)));
        entityManager.flush();
        given(aiKeys.findMissingKeyName()).willReturn(null);
        given(aiKeys.tavilyApiKey()).willReturn("tvly-made-up-key");
        given(tavilyClient.searchAnalystForecasts(anyString())).willReturn(tavilySearchOf(2));
        given(tavilyClient.searchMarketBeatAnalystActions(anyString())).willReturn(tavilySearchOf(1));
        given(tavilyClient.searchLatestAnalystActions(anyString())).willReturn(tavilySearchOf(1));
        given(tavilyClient.searchNews(anyString())).willReturn(tavilySearchOf(1));
        given(stockAnalyzer.analyze(any(), any(), any())).willReturn(REPLY);
        given(finvizClient.finvizSymbolOf(anyString())).willCallRealMethod();
    }

    /**
     * RECOMMENDATIONS_FINVIZ_TODO.md, session 4 — the analysis that found no news about DDOG and GAU (30.11.2026): with
     * Finviz's token VELQ's news is Finviz's headline, and Tavily's news search isn't asked.
     */
    @Test
    void withFinvizsTokenTheNewsIsFinvizs() {
        given(finvizClient.hasToken()).willReturn(true);
        given(finvizClient.newsOfOneStockAsCsv("VELQ")).willReturn(
                finvizNewsOf("VELQ", "Velq Signs a Supply Deal", "GlobeNewswire", LocalDateTime.now().minusDays(2)));

        StockAnalysisRun run = listedStockAnalysisService.analyze(listedStockIdOf("VELQ"));
        entityManager.flush();

        then(tavilyClient).should(never()).searchNews(anyString());
        assertThat(run.tavilyCredits()).isEqualTo(4);
        assertThat(storedNewsSource()).isEqualTo("Finviz");
        assertThat(jdbc.queryForObject("select search_results -> 'news' -> 'results' -> 0 ->> 'title' "
                + "from stock_analysis", String.class)).isEqualTo("Velq Signs a Supply Deal");
    }

    /** Nothing outside the lists may require Finviz, and the analysis isn't the lists: without its token, Tavily's. */
    @Test
    void withoutFinvizsTokenTheNewsIsTavilys() {
        listedStockAnalysisService.analyze(listedStockIdOf("VELQ"));
        entityManager.flush();

        then(finvizClient).should(never()).newsOfOneStockAsCsv(anyString());
        assertThat(storedNewsSource()).isEqualTo("Tavily");
    }

    @Test
    void whenFinvizFailsTheNewsIsTavilysAndTheAnalysisIsStored() {
        given(finvizClient.hasToken()).willReturn(true);
        given(finvizClient.newsOfOneStockAsCsv(anyString()))
                .willThrow(new FinvizUnavailableException("Finviz answered HTTP 500"));

        StockAnalysisRun run = listedStockAnalysisService.analyze(listedStockIdOf("VELQ"));
        entityManager.flush();

        assertThat(run.analyzedOutcomes()).hasSize(1);
        assertThat(storedNewsSource()).isEqualTo("Tavily");
    }

    /** A listed stock's analysis: neither a holding's nor a scanned stock's, and with no company figures. */
    @Test
    void theAnalysisIsStoredAsTheListedStocksOwn() {
        long velqId = listedStockIdOf("VELQ");

        StockAnalysisRun run = listedStockAnalysisService.analyze(velqId);
        entityManager.flush();

        assertThat(run.analyzedOutcomes()).hasSize(1);
        assertThat(run.tavilyCredits()).isEqualTo(5);
        assertThat(jdbc.queryForMap("select listed_stock_id, holding_id, scan_candidate_id, company_figures "
                + "from stock_analysis"))
                .containsEntry("listed_stock_id", velqId)
                .containsEntry("holding_id", null)
                .containsEntry("scan_candidate_id", null)
                .containsEntry("company_figures", null);
    }

    /** VELQ has no contract yet, so no closes: Claude is told the screen's price. Nothing about the portfolio. */
    @Test
    void beforeItsClosesAreReadClaudeIsToldTheScreensPrice() {
        listedStockAnalysisService.analyze(listedStockIdOf("VELQ"));

        then(stockAnalyzer).should().analyze(eq(new StockToAnalyze("VELQ", "USD", 100.0)), any(), any());
    }

    /** NIMX's closes are stored: Claude is told IB's last close, 100 + 249 × 0.5. */
    @Test
    void onceItsClosesAreStoredClaudeIsToldIbsLastClose() {
        listedStockAnalysisService.analyze(listedStockIdOf("NIMX"));

        then(stockAnalyzer).should().analyze(eq(new StockToAnalyze("NIMX", "USD", 224.5)), any(), any());
    }

    /** A failed analysis stores nothing: the stock keeps its previous one. */
    @Test
    void aFailedAnalysisStoresNothing() {
        given(stockAnalyzer.analyze(any(), any(), any())).willThrow(new IllegalStateException("Claude declined"));

        StockAnalysisRun run = listedStockAnalysisService.analyze(listedStockIdOf("VELQ"));
        entityManager.flush();

        assertThat(run.failedOutcomes()).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from stock_analysis", Integer.class)).isZero();
    }

    @Test
    void anUnknownStockIsRefusedBeforeAnythingIsSearched() {
        assertThatThrownBy(() -> listedStockAnalysisService.analyze(999_999))
                .isInstanceOf(ListedStockNotFoundException.class)
                .hasMessage("No stock of the Recommendations lists with id 999999");
        verifyNoInteractions(tavilyClient, stockAnalyzer);
    }

    @Test
    void withoutAKeyNothingIsSearched() {
        given(aiKeys.findMissingKeyName()).willReturn("TAVILY_API_KEY");

        assertThatThrownBy(() -> listedStockAnalysisService.analyze(listedStockIdOf("VELQ")))
                .isInstanceOf(AnalysisOffException.class)
                .hasMessage("The analysis is off: TAVILY_API_KEY is not set in config/local.env");
        verifyNoInteractions(tavilyClient, stockAnalyzer);
    }

    private long listedStockIdOf(String symbol) {
        return jdbc.queryForObject("select id from listed_stock where symbol = ?", Long.class, symbol);
    }

    private String storedNewsSource() {
        return jdbc.queryForObject("select search_results -> 'news' ->> 'answeredBy' from stock_analysis", String.class);
    }

    private SearchResults tavilySearchOf(int credits) {
        return new SearchResults(List.of(), credits, "Tavily");
    }

    /** Finviz's news export of one stock with one headline, in the shape of the real one (1.12.2026), made-up values. */
    private String finvizNewsOf(String symbol, String title, String publisher, LocalDateTime publishedAt) {
        return "\"Title\",\"Source\",\"Date\",\"Url\",\"Category\",\"Ticker\"\n"
                + "\"" + title + "\",\"" + publisher + "\",\"" + publishedAt.format(FINVIZ_DATE_AND_TIME)
                + "\",\"https://elite.finviz.com/news/100002/made-up\",\"Stock\",\"" + symbol + "\"\n";
    }

    /** A made-up stock at a price of 100 in the screen. */
    private ScreenedStock screenedStockOf(String symbol) {
        return new ScreenedStock(symbol, symbol + " Inc", "Technology", "Software", "USA", 5230.40, 100.0, 34.1, 28.4,
                1.4, 6.1, 0.9, 30.2, 12.5, 60.0, 9.4, 71.2, 22.1, 15.3, 0.42, null, 129.2, 1.8);
    }

    private List<DailyClose> aRiseFrom100() {
        List<DailyClose> closes = new ArrayList<>();
        for (int day = 0; day < YEAR_OF_CLOSES; day++) {
            closes.add(new DailyClose(START.plusDays(day), 100 + day * 0.5));
        }
        return closes;
    }
}
