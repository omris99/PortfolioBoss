package portfolioboss.sources.finviz;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import portfolioboss.exceptions.FinvizUnavailableException;
import portfolioboss.sources.SearchResult;
import portfolioboss.sources.SearchResults;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Finviz as the first source of the news (RECOMMENDATIONS_FINVIZ_TODO.md, session 4), with {@link FinvizClient} a
 * stand-in that answers made-up exports: each stock asked alone by Finviz's symbol and answered by IB's, the headlines
 * of the month before today — its thirtieth day included —, each as a result without text but with its publisher, at no
 * credit; a stock without a headline of the month left out for the next source.
 */
class FinvizNewsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    private static final String HEADER = "\"Title\",\"Source\",\"Date\",\"Url\",\"Category\",\"Ticker\"\n";

    private final FinvizClient finvizClient = mock(FinvizClient.class);
    private final FinvizNews finvizNews = new FinvizNews(finvizClient);

    @BeforeEach
    void writeTheSymbolsAsFinvizDoes() {
        given(finvizClient.finvizSymbolOf(anyString())).willCallRealMethod();
    }

    /** NVDA took 98 of the 100 headlines of a request of three stocks (1.12.2026): each stock is a request of its own. */
    @Test
    void eachStockIsAskedAloneByFinvizsSymbolAndAnsweredByIbs() {
        given(finvizClient.newsOfOneStockAsCsv("ABCD")).willReturn(HEADER + row("Abcd Wins", "2026-11-30 08:00:00", "ABCD"));
        given(finvizClient.newsOfOneStockAsCsv("BRK-B")).willReturn(HEADER + row("Berkshire Buys", "2026-11-29 09:30:00",
                "BRK-B"));

        Map<String, SearchResults> news = finvizNews.answersFor(List.of("ABCD", "BRK B"), TODAY);

        assertThat(news).containsOnlyKeys("ABCD", "BRK B");
        verify(finvizClient).newsOfOneStockAsCsv("ABCD");
        verify(finvizClient).newsOfOneStockAsCsv("BRK-B");
    }

    /** A headline as Claude reads a result: its title, address and New York time, its publisher, and no text. */
    @Test
    void aHeadlineIsAResultWithItsPublisherAndNoTextAtNoCredit() {
        given(finvizClient.newsOfOneStockAsCsv("ABCD")).willReturn(HEADER + row("Abcd Wins", "2026-11-30 08:00:00", "ABCD"));

        SearchResults news = finvizNews.answersFor(List.of("ABCD"), TODAY).get("ABCD");

        assertThat(news).isEqualTo(new SearchResults(List.of(new SearchResult("Abcd Wins",
                "https://example.com/abcd-wins", "2026-11-30T08:00 New York time", null, "GlobeNewswire")), 0,
                "Finviz"));
    }

    /** The month before today: 1.11, the thirtieth day back, counts; 31.10 doesn't. */
    @Test
    void onlyTheHeadlinesOfTheMonthBeforeTodayCount() {
        given(finvizClient.newsOfOneStockAsCsv("ABCD")).willReturn(HEADER
                + row("Today's", "2026-12-01 06:00:00", "ABCD")
                + row("A month back", "2026-11-01 23:59:00", "ABCD")
                + row("Thirty-one days back", "2026-10-31 10:00:00", "ABCD"));

        SearchResults news = finvizNews.answersFor(List.of("ABCD"), TODAY).get("ABCD");

        assertThat(news.results()).extracting(SearchResult::title).containsExactly("Today's", "A month back");
    }

    /** AEVA and REPX had no headline in the week of 2.12.2026; a stock with none in the month is left out, for Tavily. */
    @Test
    void aStockWithoutAHeadlineOfTheMonthIsLeftOut() {
        given(finvizClient.newsOfOneStockAsCsv("ABCD")).willReturn(HEADER + row("Old News", "2026-10-20 17:05:00", "ABCD"));
        given(finvizClient.newsOfOneStockAsCsv("WXYZ")).willReturn(HEADER);

        assertThat(finvizNews.answersFor(List.of("ABCD", "WXYZ"), TODAY)).isEmpty();
    }

    /** A failure fails the whole answer: every stock goes to the next source ({@code SourcesInOrder}). */
    @Test
    void aFailureIsPassedOn() {
        given(finvizClient.newsOfOneStockAsCsv("ABCD")).willThrow(new FinvizUnavailableException("Finviz answered HTTP 500"));

        assertThatThrownBy(() -> finvizNews.answersFor(List.of("ABCD"), TODAY))
                .isInstanceOf(FinvizUnavailableException.class)
                .hasMessage("Finviz answered HTTP 500");
    }

    /** Connected while the token is set; US stocks only. */
    @Test
    void itIsFinvizConnectedByItsTokenAndKnowsUsStocksOnly() {
        given(finvizClient.hasToken()).willReturn(true);

        assertThat(finvizNews.sourceName()).isEqualTo("Finviz");
        assertThat(finvizNews.isConnected()).isTrue();
        assertThat(finvizNews.knowsStocksOutsideTheUs()).isFalse();
    }

    /** One row of the export, made up: the title's address, GlobeNewswire as the publisher. */
    private String row(String title, String publishedAt, String finvizSymbol) {
        String address = "https://example.com/" + title.toLowerCase().replace(' ', '-').replace("'", "");
        return "\"" + title + "\",\"GlobeNewswire\",\"" + publishedAt + "\",\"" + address + "\",\"Stock\",\""
                + finvizSymbol + "\"\n";
    }
}
