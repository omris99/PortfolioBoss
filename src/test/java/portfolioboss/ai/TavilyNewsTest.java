package portfolioboss.ai;

import org.junit.jupiter.api.Test;
import portfolioboss.sources.SearchResult;
import portfolioboss.sources.SearchResults;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * Tavily as the second source of the news (RECOMMENDATIONS_FINVIZ_TODO.md, session 4), with {@link TavilyClient} a
 * stand-in: the news search of every analysis until then, only the results that name the stock (AI_ANALYSIS_TODO.md,
 * decision 17), an answer for every stock — none found too —, and a stock whose search fails left out.
 */
class TavilyNewsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    private static final SearchResult ABOUT_ABCD = new SearchResult("ABCD shares rise", "https://example.com/abcd", null,
            "Shares of ABCD rose 2%.", null);
    private static final SearchResult ABOUT_ANOTHER = new SearchResult("ABCDX fund update", "https://example.com/abcdx",
            null, "The fund rose.", null);

    private final TavilyClient tavilyClient = mock(TavilyClient.class);
    private final TavilyNews tavilyNews = new TavilyNews(tavilyClient, new AiKeys("tvly-made-up-key", null));

    @Test
    void onlyTheResultsThatNameTheStockWithTheAddressesOfTheOthers() {
        given(tavilyClient.searchNews("ABCD")).willReturn(new SearchResults(List.of(ABOUT_ABCD, ABOUT_ANOTHER), 1,
                "Tavily"));

        SearchResults news = tavilyNews.answersFor(List.of("ABCD"), TODAY).get("ABCD");

        assertThat(news).isEqualTo(new SearchResults(List.of(ABOUT_ABCD), 1, List.of(ABOUT_ANOTHER.url()), "Tavily"));
    }

    /** GAU's search of 30.11.2026: every result about another company — still an answer, so its credit is counted. */
    @Test
    void aStockWithoutAResultAboutItIsAnsweredWithItsCredit() {
        given(tavilyClient.searchNews("ABCD")).willReturn(new SearchResults(List.of(ABOUT_ANOTHER), 1, "Tavily"));

        SearchResults news = tavilyNews.answersFor(List.of("ABCD"), TODAY).get("ABCD");

        assertThat(news.results()).isEmpty();
        assertThat(news.credits()).isEqualTo(1);
    }

    /** A failed search leaves its stock out — its analysis then fails, as before —, the others answered. */
    @Test
    void aStockWhoseSearchFailsIsLeftOut() {
        given(tavilyClient.searchNews("ABCD")).willReturn(new SearchResults(List.of(ABOUT_ABCD), 1, "Tavily"));
        given(tavilyClient.searchNews("WXYZ")).willThrow(new IllegalStateException("Read timed out"));

        Map<String, SearchResults> news = tavilyNews.answersFor(List.of("ABCD", "WXYZ"), TODAY);

        assertThat(news).containsOnlyKeys("ABCD");
    }

    @Test
    void itIsTavilyConnectedByItsKeyAndKnowsStocksOutsideTheUs() {
        TavilyNews withoutKey = new TavilyNews(tavilyClient, new AiKeys(null, null));

        assertThat(tavilyNews.sourceName()).isEqualTo("Tavily");
        assertThat(tavilyNews.isConnected()).isTrue();
        assertThat(withoutKey.isConnected()).isFalse();
        assertThat(tavilyNews.knowsStocksOutsideTheUs()).isTrue();
    }
}
