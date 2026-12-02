package portfolioboss.sources;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Decision 17 of AI_ANALYSIS_TODO.md: only results that name the stock go to Claude. Since RECOMMENDATIONS_FINVIZ_TODO.md,
 * session 4, the results also say who answered, and a result may be a headline without its text.
 */
class SearchResultsTest {

    private static final String TAVILY = "Tavily";

    /** AEVA in session 0: a search by symbol alone also returned results about other companies. */
    @Test
    void aResultAboutAnotherCompanyFallsOut() {
        SearchResult aboutAeva = result("Aeva (NYSE: AEVA) price target raised", "Analysts lifted their target.");
        SearchResult aboutFedex = result("FedEx stock forecast", "FDX analysts expect growth.");

        SearchResults filtered = new SearchResults(List.of(aboutAeva, aboutFedex), 3, TAVILY).mentioning("AEVA");

        assertThat(filtered.results()).containsExactly(aboutAeva);
    }

    @Test
    void theSymbolInsideALongerWordDoesNotCount() {
        SearchResults filtered = new SearchResults(List.of(result("AEVAX fund update", "The AEVAX fund rose.")), 1, TAVILY)
                .mentioning("AEVA");

        assertThat(filtered.results()).isEmpty();
    }

    @Test
    void theSymbolAsAWholeWordCountsInTheTitleOrTheTextInAnyCase() {
        List<SearchResult> mentioningResults = List.of(
                result("$AEVA jumps 12%", "Shares rose."),
                result("Lidar maker news", "Shares of AEVA fell on Monday."),
                result("Aeva Technologies wins a contract", "The deal is worth $50 million."));

        SearchResults filtered = new SearchResults(mentioningResults, 1, TAVILY).mentioning("AEVA");

        assertThat(filtered.results()).isEqualTo(mentioningResults);
    }

    /** A headline without its text is kept by its title alone. */
    @Test
    void aHeadlineWithoutItsTextCountsByItsTitle() {
        SearchResult headline = new SearchResult("AEVA wins a lidar contract", "https://example.com/aeva", null, null,
                "Business Wire");

        SearchResults filtered = new SearchResults(List.of(headline), 0, "Finviz").mentioning("AEVA");

        assertThat(filtered.results()).containsExactly(headline);
    }

    /** Decision 22: the addresses of the results left out are kept, so "nothing found" and "all about others" differ. */
    @Test
    void theAddressesOfTheResultsLeftOutAreKept() {
        SearchResult aboutAeva = result("Aeva (NYSE: AEVA) price target raised", "Analysts lifted their target.");
        SearchResult aboutFedex = result("FedEx stock forecast", "FDX analysts expect growth.");

        SearchResults filtered = new SearchResults(List.of(aboutAeva, aboutFedex), 1, TAVILY).mentioning("AEVA");

        assertThat(filtered.droppedUrls()).containsExactly(aboutFedex.url());
        assertThat(new SearchResults(List.of(aboutAeva), 1, TAVILY).droppedUrls()).isEmpty();
    }

    @Test
    void theCreditsAndWhoAnsweredStayEvenWhenEveryResultFallsOut() {
        SearchResults filtered = new SearchResults(List.of(result("FedEx stock forecast", "FDX news.")), 2, TAVILY)
                .mentioning("AEVA");

        assertThat(filtered.results()).isEmpty();
        assertThat(filtered.credits()).isEqualTo(2);
        assertThat(filtered.answeredBy()).isEqualTo(TAVILY);
    }

    /** Results stored before 2.12.2026 have no {@code answeredBy}: Tavily was the only source then. */
    @Test
    void resultsWithoutWhoAnsweredWereTavilys() {
        assertThat(new SearchResults(List.of(), 1, List.of(), null).answeredBy()).isEqualTo(TAVILY);
    }

    private SearchResult result(String title, String content) {
        return new SearchResult(title, "https://example.com/" + title.length(), null, content, null);
    }
}
