package portfolioboss.ai;

import org.junit.jupiter.api.Test;
import portfolioboss.sources.SearchResult;
import portfolioboss.sources.SearchResults;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What Claude reads about one stock, together: what it cost in Tavily's credits. Which results are kept is the
 * pipeline's ({@code AnalysisServiceTest}).
 */
class StockSearchesTest {

    private static final SearchResult ABOUT_APPLE = new SearchResult("Apple (AAPL) price target raised",
            "https://example.com/aapl", "2026-10-09", "Apple (AAPL) price target raised.", null);

    @Test
    void theCreditsOfTheFourSearchesAddUp() {
        StockSearches searches = new StockSearches(tavilySearchOf(2), tavilySearchOf(1), tavilySearchOf(1),
                tavilySearchOf(1));

        assertThat(searches.credits()).isEqualTo(5);
    }

    /** RECOMMENDATIONS_FINVIZ_TODO.md, session 4: Finviz's news is the subscription's, not Tavily's credits. */
    @Test
    void finvizsNewsCostsNoCredit() {
        SearchResults finvizNews = new SearchResults(List.of(ABOUT_APPLE), 0, "Finviz");

        StockSearches searches = new StockSearches(tavilySearchOf(2), tavilySearchOf(1), tavilySearchOf(1), finvizNews);

        assertThat(searches.credits()).isEqualTo(4);
    }

    private static SearchResults tavilySearchOf(int credits) {
        return new SearchResults(List.of(ABOUT_APPLE), credits, "Tavily");
    }
}
