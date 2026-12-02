package portfolioboss.sources;

import java.util.List;
import java.util.stream.Stream;

/**
 * What one search, or one source's news of a stock, gave: its results, the credits it cost (Tavily's; 0 for a source
 * without credits), the addresses of the results the symbol filter left out (AI_ANALYSIS_TODO.md, decision 22) and who
 * answered — stored with the analysis, the addresses never sent to Claude, so that an empty search can be told apart
 * from one whose results were all about other companies.
 *
 * @param droppedUrls empty for a search as the source answered it, and in analyses stored before 2026-10-10
 * @param answeredBy  the source, as the screens name it: "Tavily", "Finviz"
 */
public record SearchResults(List<SearchResult> results, int credits, List<String> droppedUrls, String answeredBy) {

    /** Until 2.12.2026 Tavily was the only source of every search, and its results were stored without {@code answeredBy}. */
    public static final String SOURCE_OF_THE_RESULTS_STORED_BEFORE = "Tavily";

    /** As the source answered: nothing left out yet. */
    public SearchResults(List<SearchResult> results, int credits, String answeredBy) {
        this(results, credits, List.of(), answeredBy);
    }

    /** An analysis stored before the addresses, or the source, were kept has no {@code droppedUrls} or {@code answeredBy}. */
    public SearchResults {
        droppedUrls = droppedUrls == null ? List.of() : droppedUrls;
        answeredBy = answeredBy == null ? SOURCE_OF_THE_RESULTS_STORED_BEFORE : answeredBy;
    }

    /**
     * Only the results that name the stock (AI_ANALYSIS_TODO.md, decision 17): a cheap guard against another company's
     * ratings ending up under this one, and fewer tokens. The addresses of the others are kept, and the credits stay —
     * they were spent either way.
     */
    public SearchResults mentioning(String symbol) {
        List<SearchResult> mentioningResults = results.stream()
                .filter(result -> result.mentions(symbol))
                .toList();
        List<String> newlyDroppedUrls = results.stream()
                .filter(result -> !result.mentions(symbol))
                .map(SearchResult::url)
                .toList();
        return new SearchResults(mentioningResults, credits,
                Stream.concat(droppedUrls.stream(), newlyDroppedUrls.stream()).toList(), answeredBy);
    }
}
