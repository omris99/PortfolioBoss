package portfolioboss.sources.finviz;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import portfolioboss.sources.NewsSource;
import portfolioboss.sources.SearchResult;
import portfolioboss.sources.SearchResults;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finviz as the first source of the news (RECOMMENDATIONS_FINVIZ_TODO.md, session 4): its stocks' feed, whose headlines
 * are tagged by the stock — where Tavily's search brought other companies' news, or none (DDOG and GAU, 30.11.2026).
 * Headlines only, without the article's text (the user's call, 1.12.2026: a real headline about the company is better
 * than none). Each stock is asked alone, one after another: Finviz's 100 headlines are a request's, not a stock's. A
 * stock without a headline of the month is left out, and the next source is asked about it. Its headlines don't go
 * through the symbol filter of decision 17: they are tagged by the stock already, and "Datadog launches…" doesn't
 * write DDOG.
 */
@Component
@Order(1)
public class FinvizNews implements NewsSource {

    /**
     * The news of the month before today, its thirtieth day included — as Tavily's news search ("month"). A month, not
     * a week, the user's call (2.12.2026): a small company has few headlines, and a month catches its latest quarterly
     * report about one time in three, two weeks one in seven.
     */
    private static final int DAYS_OF_NEWS = 30;
    /** Credits are Tavily's: Finviz's requests are the subscription's. */
    private static final int NO_CREDITS = 0;
    /** Finviz writes the time in New York's; Claude is told so with each headline. */
    private static final String NEW_YORK_TIME = " New York time";

    private final FinvizClient finvizClient;
    private final FinvizNewsReader finvizNewsReader = new FinvizNewsReader();

    protected FinvizNews(FinvizClient finvizClient) {
        this.finvizClient = finvizClient;
    }

    @Override
    public String sourceName() {
        return FinvizClient.SOURCE_NAME;
    }

    @Override
    public boolean isConnected() {
        return finvizClient.hasToken();
    }

    /** Finviz knows US stocks only: a stock on a foreign exchange may be another company under the same symbol there. */
    @Override
    public boolean knowsStocksOutsideTheUs() {
        return false;
    }

    /** By IB's symbol, as asked. A failure of any request fails them all: every stock goes to the next source. */
    @Override
    public Map<String, SearchResults> answersFor(List<String> symbols, LocalDate today) {
        Map<String, SearchResults> newsBySymbol = new LinkedHashMap<>();
        for (String ibSymbol : symbols) {
            SearchResults newsOfTheMonth = newsOfTheMonthOf(ibSymbol, today);
            if (newsOfTheMonth != null) {
                newsBySymbol.put(ibSymbol, newsOfTheMonth);
            }
        }
        return newsBySymbol;
    }

    /** {@code null} when Finviz has no headline of the stock from the month. */
    private SearchResults newsOfTheMonthOf(String ibSymbol, LocalDate today) {
        String csv = finvizClient.newsOfOneStockAsCsv(finvizClient.finvizSymbolOf(ibSymbol));
        List<SearchResult> headlinesOfTheMonth = finvizNewsReader.newsItemsIn(csv).stream()
                .filter(newsItem -> isFromTheMonthBefore(newsItem, today))
                .map(this::searchResultOf)
                .toList();
        return headlinesOfTheMonth.isEmpty()
                ? null
                : new SearchResults(headlinesOfTheMonth, NO_CREDITS, FinvizClient.SOURCE_NAME);
    }

    /** On or after the thirtieth day before today, by New York's date. */
    private boolean isFromTheMonthBefore(FinvizNewsItem newsItem, LocalDate today) {
        return !newsItem.publishedAtNewYorkTime().toLocalDate().isBefore(today.minusDays(DAYS_OF_NEWS));
    }

    /** A headline as Claude reads a result: no text, and who published it — the address of a Finviz page doesn't say. */
    private SearchResult searchResultOf(FinvizNewsItem newsItem) {
        return new SearchResult(newsItem.title(), newsItem.url(), newsItem.publishedAtNewYorkTime() + NEW_YORK_TIME,
                null, newsItem.publisher());
    }
}
