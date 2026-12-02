package portfolioboss.analysis;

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
import portfolioboss.ai.StockAnalysisOutcome;
import portfolioboss.ai.StockAnalysisPipeline;
import portfolioboss.ai.StockAnalysisResult;
import portfolioboss.ai.StockAnalysisRun;
import portfolioboss.ai.StockAnalyzer;
import portfolioboss.ai.StockSearches;
import portfolioboss.ai.StockToAnalyze;
import portfolioboss.ai.TavilyClient;
import portfolioboss.ai.TavilyNews;
import portfolioboss.db.analysis.StockAnalysisEntity;
import portfolioboss.db.analysis.StockAnalysisRepository;
import portfolioboss.exceptions.AnalysisOffException;
import portfolioboss.exceptions.FinvizUnavailableException;
import portfolioboss.exceptions.HoldingIsClosedException;
import portfolioboss.exceptions.HoldingNotFoundException;
import portfolioboss.sources.SearchResult;
import portfolioboss.sources.SearchResults;
import portfolioboss.sources.finviz.FinvizClient;
import portfolioboss.sources.finviz.FinvizNews;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * A run of the analysis against the real PostgreSQL test database, with Tavily, Finviz and Claude replaced by fixed
 * answers ({@code @MockitoBean}): no test searches, asks Finviz or calls Claude (AI_ANALYSIS_TODO.md, "fixed
 * principles"). The two news sources are the real ones, in their order (RECOMMENDATIONS_FINVIZ_TODO.md, session 4):
 * Finviz without its token unless a test gives it one. Same setup as {@code PortfolioSyncServiceTest}; every test is
 * rolled back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({AnalysisService.class, StockAnalysisPipeline.class, FinvizNews.class, TavilyNews.class})
class AnalysisServiceTest {

    private static final Instant SYNCED_AT = Instant.parse("2026-10-08T07:00:00Z");
    private static final DateTimeFormatter FINVIZ_DATE_AND_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final StockAnalysisResult FOUND_NOTHING =
            new StockAnalysisResult(List.of(), List.of(), List.of(), null, null, null, List.of());
    private static final ClaudeReply REPLY = new ClaudeReply(new StockAnalysisResult(List.of(), List.of(), List.of(),
            Sentiment.NEUTRAL, "Nothing new.", null, List.of()), "claude-sonnet-5-5", 10_500, 900,
            new BigDecimal("0.030000"));

    @Autowired
    private AnalysisService analysisService;

    @Autowired
    private StockAnalysisRepository stockAnalysisRepository;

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

    private long appleHoldingId;
    private long aevaHoldingId;
    private long intelHoldingId;

    /**
     * Two open holdings and a closed one; both keys set, Finviz's not; every search and every call to Claude succeeds.
     */
    @BeforeEach
    void storeHoldingsAndAnswerEverySearch() {
        appleHoldingId = insertHolding(265598, "AAPL", "USD", 200.0, "OPEN");
        aevaHoldingId = insertHolding(495512557, "AEVA", "USD", 5.0, "OPEN");
        intelHoldingId = insertHolding(270639, "INTC", "USD", 30.0, "CLOSED");
        given(aiKeys.findMissingKeyName()).willReturn(null);
        given(aiKeys.tavilyApiKey()).willReturn("tvly-made-up-key");
        given(tavilyClient.searchAnalystForecasts(anyString())).willReturn(tavilySearchOf(2));
        given(tavilyClient.searchMarketBeatAnalystActions(anyString())).willReturn(tavilySearchOf(1));
        given(tavilyClient.searchLatestAnalystActions(anyString())).willReturn(tavilySearchOf(1));
        given(tavilyClient.searchNews(anyString())).willReturn(tavilySearchOf(1));
        given(stockAnalyzer.analyze(any(), any(), any())).willReturn(REPLY);
        given(finvizClient.finvizSymbolOf(anyString())).willCallRealMethod();
    }

    @Test
    void analyzesEveryOpenHoldingWhenNoneIsNamed() {
        StockAnalysisRun run = analysisService.analyze(null);

        assertThat(storedAnalysisSymbols()).containsExactly("AAPL", "AEVA");
        assertThat(run.analyzedOutcomes()).hasSize(2);
        assertThat(run.failedOutcomes()).isEmpty();
        assertThat(run.tavilyCredits()).isEqualTo(10);
        assertThat(run.inputTokens()).isEqualTo(21_000);
        assertThat(run.outputTokens()).isEqualTo(1_800);
        assertThat(run.costUsd()).isEqualByComparingTo("0.06");
    }

    /** Decision 8: the symbol, the currency and IB's price — nothing else about the holding. */
    @Test
    void claudeIsToldOnlyTheSymbolTheCurrencyAndThePrice() {
        analysisService.analyze(List.of(appleHoldingId));

        then(stockAnalyzer).should()
                .analyze(eq(new StockToAnalyze("AAPL", "USD", 200.0)), any(), any());
    }

    @Test
    void storesWhatTheRunFoundAndWhatItCost() {
        analysisService.analyze(List.of(appleHoldingId));
        entityManager.flush();

        assertThat(jdbc.queryForMap("""
                select model, input_tokens, output_tokens, tavily_credits, cost_usd, result ->> 'sentiment' as sentiment
                from stock_analysis"""))
                .containsEntry("model", "claude-sonnet-5-5")
                .containsEntry("input_tokens", 10_500)
                .containsEntry("output_tokens", 900)
                .containsEntry("tavily_credits", 5)
                .containsEntry("cost_usd", new BigDecimal("0.030000"))
                .containsEntry("sentiment", "NEUTRAL");
    }

    /**
     * Decisions 17 and 22: a MarketBeat article about FedEx is dropped before Claude reads the results — its address
     * kept — and what is stored with the analysis is exactly what Claude read, so a missing fact can be traced to the
     * search or to Claude.
     */
    @Test
    void storesTheSearchResultsClaudeReadAndOnlyThoseAboutTheStock() {
        SearchResult aboutApple = new SearchResult("Apple Inc. $AAPL Shares Sold",
                "https://www.marketbeat.com/instant-alerts/aapl", "Fri, 09 Oct 2026 07:28:41 GMT",
                "Morgan Stanley lowered their price target on Apple from $360.00 to $355.00.", null);
        SearchResult aboutFedex = new SearchResult("FedEx (FDX) price target cut",
                "https://www.marketbeat.com/instant-alerts/fdx", null, "Analysts cut FedEx's target.", null);
        given(tavilyClient.searchMarketBeatAnalystActions("AAPL"))
                .willReturn(new SearchResults(List.of(aboutApple, aboutFedex), 1, "Tavily"));

        analysisService.analyze(List.of(appleHoldingId));
        entityManager.flush();

        StockSearches whatClaudeRead = new StockSearches(tavilySearchOf(2),
                new SearchResults(List.of(aboutApple), 1, List.of(aboutFedex.url()), "Tavily"), tavilySearchOf(1),
                tavilySearchOf(1));
        then(stockAnalyzer).should().analyze(any(), any(), eq(whatClaudeRead));
        assertThat(stockAnalysisRepository.findLatestOfEveryHolding().getFirst().searchResults())
                .isEqualTo(whatClaudeRead);
        assertThat(jdbc.queryForObject(
                "select search_results -> 'marketBeatActions' -> 'results' -> 0 ->> 'published_date' "
                        + "from stock_analysis", String.class))
                .isEqualTo("Fri, 09 Oct 2026 07:28:41 GMT");
        assertThat(jdbc.queryForObject(
                "select search_results -> 'marketBeatActions' -> 'droppedUrls' ->> 0 from stock_analysis", String.class))
                .isEqualTo("https://www.marketbeat.com/instant-alerts/fdx");
    }

    @Test
    void analyzesOnlyTheHoldingsNamed() {
        StockAnalysisRun run = analysisService.analyze(List.of(aevaHoldingId));

        assertThat(storedAnalysisSymbols()).containsExactly("AEVA");
        assertThat(run.analyzedOutcomes()).hasSize(1);
        then(tavilyClient).should(never()).searchAnalystForecasts("AAPL");
    }

    /** AEVA's call to Claude fails: Apple is still analyzed and stored, and AEVA keeps the analysis it had. */
    @Test
    void aStockThatFailsIsNotStoredAndKeepsItsPreviousAnalysis() {
        stockAnalysisRepository.save(new StockAnalysisEntity(aevaHoldingId, SYNCED_AT, "claude-sonnet-5-5",
                FOUND_NOTHING, null, 9_000, 800, 3, new BigDecimal("0.026000")));
        given(stockAnalyzer.analyze(argThat(stock -> stock != null && stock.symbol().equals("AEVA")), any(), any()))
                .willThrow(new IllegalStateException("Claude declined to answer"));

        StockAnalysisRun run = analysisService.analyze(null);

        assertThat(run.analyzedOutcomes()).hasSize(1);
        assertThat(run.failedOutcomes())
                .extracting(StockAnalysisOutcome::symbol, StockAnalysisOutcome::failureMessage)
                .containsExactly(tuple("AEVA", "Claude declined to answer"));
        assertThat(run.tavilyCredits()).isEqualTo(5);
        entityManager.flush();
        List<StockAnalysisEntity> latest = stockAnalysisRepository.findLatestOfEveryHolding();
        assertThat(latest).extracting(StockAnalysisEntity::holdingId).containsExactly(appleHoldingId, aevaHoldingId);
        assertThat(latest.get(1).analyzedAt()).isEqualTo(SYNCED_AT);
    }

    @Test
    void aMissingKeyStopsTheRunBeforeAnythingIsSearched() {
        given(aiKeys.findMissingKeyName()).willReturn("TAVILY_API_KEY");

        assertThatThrownBy(() -> analysisService.analyze(null))
                .isInstanceOf(AnalysisOffException.class)
                .hasMessage("The analysis is off: TAVILY_API_KEY is not set in config/local.env");
        verifyNoInteractions(tavilyClient, stockAnalyzer);
    }

    @Test
    void anUnknownHoldingAndAClosedOneAreRefusedBeforeAnythingIsSearched() {
        assertThatThrownBy(() -> analysisService.analyze(List.of(appleHoldingId, 999_999L)))
                .isInstanceOf(HoldingNotFoundException.class)
                .hasMessage("No holding with id 999999");
        assertThatThrownBy(() -> analysisService.analyze(List.of(intelHoldingId)))
                .isInstanceOf(HoldingIsClosedException.class)
                .hasMessage("INTC is closed: only open holdings are analyzed");
        verifyNoInteractions(tavilyClient, stockAnalyzer);
    }

    // ── the news, Finviz first (RECOMMENDATIONS_FINVIZ_TODO.md, session 4) ──────────────────────────

    /**
     * With Finviz's token the news is Finviz's: a headline of yesterday, with its publisher and no text, kept although it
     * doesn't write the symbol (Finviz's feed is tagged by the stock); Tavily's news search isn't asked, and its credit
     * isn't spent.
     */
    @Test
    void withFinvizsTokenTheNewsIsFinvizsAndTavilysNewsSearchIsNotAsked() {
        given(finvizClient.hasToken()).willReturn(true);
        given(finvizClient.newsOfOneStockAsCsv("AAPL")).willReturn(
                finvizNewsOf("AAPL", "Apple Unveils a New Chip", "Business Wire", LocalDateTime.now().minusDays(1)));

        StockAnalysisRun run = analysisService.analyze(List.of(appleHoldingId));
        entityManager.flush();

        then(tavilyClient).should(never()).searchNews(anyString());
        SearchResults newsClaudeRead = stockAnalysisRepository.findLatestOfEveryHolding().getFirst().searchResults().news();
        assertThat(newsClaudeRead.answeredBy()).isEqualTo("Finviz");
        assertThat(newsClaudeRead.results())
                .extracting(SearchResult::title, SearchResult::publisher, SearchResult::content)
                .containsExactly(tuple("Apple Unveils a New Chip", "Business Wire", null));
        assertThat(run.tavilyCredits()).isEqualTo(4);
    }

    /** Nothing may require Finviz (the user's rule): without its token every stock's news is Tavily's, as before. */
    @Test
    void withoutFinvizsTokenEveryStocksNewsIsTavilysAsBefore() {
        analysisService.analyze(null);
        entityManager.flush();

        then(finvizClient).should(never()).newsOfOneStockAsCsv(anyString());
        then(tavilyClient).should().searchNews("AAPL");
        then(tavilyClient).should().searchNews("AEVA");
        assertThat(newsSourceOfEveryStoredAnalysis()).containsExactly("Tavily", "Tavily");
    }

    /** A subscription closed with its token still set: Finviz refuses, every stock goes to Tavily, the run goes on. */
    @Test
    void whenFinvizFailsEveryStocksNewsIsTavilysAndTheAnalysesAreStored() {
        given(finvizClient.hasToken()).willReturn(true);
        given(finvizClient.newsOfOneStockAsCsv(anyString()))
                .willThrow(new FinvizUnavailableException("Finviz refused the token (HTTP 401)"));

        StockAnalysisRun run = analysisService.analyze(null);

        assertThat(run.analyzedOutcomes()).hasSize(2);
        assertThat(storedAnalysisSymbols()).containsExactly("AAPL", "AEVA");
        assertThat(newsSourceOfEveryStoredAnalysis()).containsExactly("Tavily", "Tavily");
    }

    /** A whole stock moves to the next source: AEVA's only Finviz headline is forty days old, so its news is Tavily's. */
    @Test
    void aStockWithoutAFinvizHeadlineOfTheMonthGetsTavilysNews() {
        given(finvizClient.hasToken()).willReturn(true);
        given(finvizClient.newsOfOneStockAsCsv("AAPL")).willReturn(
                finvizNewsOf("AAPL", "Apple Unveils a New Chip", "Business Wire", LocalDateTime.now().minusDays(1)));
        given(finvizClient.newsOfOneStockAsCsv("AEVA")).willReturn(
                finvizNewsOf("AEVA", "Aeva Reports Its Quarter", "GlobeNewswire", LocalDateTime.now().minusDays(40)));

        analysisService.analyze(null);
        entityManager.flush();

        then(tavilyClient).should(never()).searchNews("AAPL");
        then(tavilyClient).should().searchNews("AEVA");
        assertThat(newsSourceOfEveryStoredAnalysis()).containsExactly("Finviz", "Tavily");
    }

    /**
     * MY_HOLDINGS_TODO.md, decision 10: on a foreign exchange IB's symbol may be another company's in the US, so a stock
     * in Hong Kong dollars is asked only of a source that knows stocks outside the US.
     */
    @Test
    void aStockNotInDollarsIsNeverAskedOfFinviz() {
        long hongKongHoldingId = insertHolding(990001, "9999", "HKD", 50.0, "OPEN");
        given(finvizClient.hasToken()).willReturn(true);

        analysisService.analyze(List.of(hongKongHoldingId));

        then(finvizClient).should(never()).newsOfOneStockAsCsv(anyString());
        then(tavilyClient).should().searchNews("9999");
    }

    /**
     * Tavily's news search of AEVA fails, and no other source knows it: AEVA fails before its other searches — its
     * previous analysis stays, where one without the news would show the news as unknown —, and Apple is analyzed.
     */
    @Test
    void aStockNoSourceGaveTheNewsOfFailsBeforeItsOtherSearches() {
        given(tavilyClient.searchNews("AEVA")).willThrow(new IllegalStateException("Read timed out"));

        StockAnalysisRun run = analysisService.analyze(null);

        assertThat(run.failedOutcomes())
                .extracting(StockAnalysisOutcome::symbol, StockAnalysisOutcome::failureMessage)
                .containsExactly(tuple("AEVA", "no source could give the month's news"));
        then(tavilyClient).should(never()).searchAnalystForecasts("AEVA");
        assertThat(storedAnalysisSymbols()).containsExactly("AAPL");
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────

    private SearchResults tavilySearchOf(int credits) {
        return new SearchResults(List.of(), credits, "Tavily");
    }

    /** Finviz's news export of one stock with one headline, in the shape of the real one (1.12.2026), made-up values. */
    private String finvizNewsOf(String symbol, String title, String publisher, LocalDateTime publishedAt) {
        return "\"Title\",\"Source\",\"Date\",\"Url\",\"Category\",\"Ticker\"\n"
                + "\"" + title + "\",\"" + publisher + "\",\"" + publishedAt.format(FINVIZ_DATE_AND_TIME)
                + "\",\"https://elite.finviz.com/news/100001/made-up\",\"Stock\",\"" + symbol + "\"\n";
    }

    /** Who answered the news of each stored analysis, by the holding's symbol. */
    private List<String> newsSourceOfEveryStoredAnalysis() {
        entityManager.flush();
        return jdbc.queryForList("""
                select stock_analysis.search_results -> 'news' ->> 'answeredBy'
                from stock_analysis join holding on holding.id = stock_analysis.holding_id
                order by holding.symbol""", String.class);
    }

    private List<String> storedAnalysisSymbols() {
        entityManager.flush();
        return jdbc.queryForList("""
                select holding.symbol from stock_analysis join holding on holding.id = stock_analysis.holding_id
                order by holding.symbol""", String.class);
    }

    private long insertHolding(int conId, String symbol, String currency, double marketPrice, String status) {
        Timestamp syncedAt = Timestamp.from(SYNCED_AT);
        return jdbc.queryForObject("""
                insert into holding (account, con_id, symbol, sec_type, currency, position, market_price, status,
                                     first_seen_at, last_synced_at)
                values ('U1234567', ?, ?, 'STK', ?, 10, ?, ?, ?, ?) returning id
                """, Long.class, conId, symbol, currency, marketPrice, status, syncedAt, syncedAt);
    }
}
