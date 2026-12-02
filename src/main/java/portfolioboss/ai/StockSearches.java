package portfolioboss.ai;

import portfolioboss.sources.SearchResults;

/**
 * What Claude reads about one stock (AI_ANALYSIS_TODO.md, decisions 2, 19 and 21): Tavily's three searches about the
 * analysts, and the month's news. {@code StockAnalysisPipeline} keeps of the three searches only the results that name the
 * stock (decision 17); the news comes from its source already about the stock. Stored with the analysis as JSON
 * (decision 22), so a component may be added, never renamed.
 *
 * @param analystForecasts  forecast pages: the consensus and the targets of several sources
 * @param marketBeatActions MarketBeat's articles of the last month, listing the analysts' recent reports
 * @param latestActions     the week's news about analysts' actions, on any site
 * @param news              the month's news (a week's until 2.12.2026), from the first news source that answered
 *                          (RECOMMENDATIONS_FINVIZ_TODO.md, session 4): Finviz's headlines, or Tavily's search
 */
public record StockSearches(SearchResults analystForecasts, SearchResults marketBeatActions,
                            SearchResults latestActions, SearchResults news) {

    /** What the searches cost together, in Tavily's credits; Finviz's news costs none. */
    public int credits() {
        return analystForecasts.credits() + marketBeatActions.credits() + latestActions.credits() + news.credits();
    }
}
