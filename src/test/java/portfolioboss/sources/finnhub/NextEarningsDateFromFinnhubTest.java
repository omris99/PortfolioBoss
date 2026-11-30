package portfolioboss.sources.finnhub;

import org.junit.jupiter.api.Test;
import portfolioboss.sources.CompanyFacts;
import portfolioboss.sources.EarningsDate;
import portfolioboss.sources.Stock;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Finnhub's next report for the stocks another source gave the figures of (RECOMMENDATIONS_FINVIZ_TODO.md, session 0),
 * with {@link FinnhubClient} a stand-in: the date added and nothing else changed, Finnhub's own answer not asked about
 * again, a failed call leaving only its own stock without a date, and nothing asked without the key.
 */
class NextEarningsDateFromFinnhubTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 29);
    private static final CompanyFacts ABCD_FIGURES = new CompanyFacts(9.4, 15.3, 0.42, 34.1);
    private static final CompanyFacts WXYZ_FIGURES = new CompanyFacts(-2.1, 18.0, 0.25, 15.2);
    private static final EarningsDate ABCD_NEXT_REPORT =
            new EarningsDate(LocalDate.of(2026, 12, 8), EarningsDate.AFTER_THE_MARKET_CLOSES);
    private static final EarningsDate WXYZ_NEXT_REPORT =
            new EarningsDate(LocalDate.of(2027, 1, 21), EarningsDate.BEFORE_THE_MARKET_OPENS);

    private final FinnhubClient finnhubClient = mock(FinnhubClient.class);
    private final NextEarningsDateFromFinnhub nextEarningsDateFromFinnhub =
            new NextEarningsDateFromFinnhub(finnhubClient);

    @Test
    void aStockFinvizAnsweredForGetsFinnhubsNextReportAndKeepsItsFiguresAndSource() {
        given(finnhubClient.hasApiKey()).willReturn(true);
        given(finnhubClient.getNextEarningsDate("ABCD", TODAY)).willReturn(ABCD_NEXT_REPORT);

        Map<String, Stock> stocks = nextEarningsDateFromFinnhub.addToStocksAnsweredByOtherSources(
                Map.of("ABCD", new Stock("ABCD", null, ABCD_FIGURES, "Finviz")), TODAY);

        assertThat(stocks).containsExactly(
                Map.entry("ABCD", new Stock("ABCD", ABCD_NEXT_REPORT, ABCD_FIGURES, "Finviz")));
    }

    /** Finnhub's own answer came with the date of the same calendar: asking again would be the same call twice. */
    @Test
    void aStockFinnhubAnsweredForIsNotAskedAboutAgain() {
        given(finnhubClient.hasApiKey()).willReturn(true);
        Stock answeredByFinnhub = new Stock("WXYZ", WXYZ_NEXT_REPORT, WXYZ_FIGURES, "Finnhub");

        Map<String, Stock> stocks = nextEarningsDateFromFinnhub.addToStocksAnsweredByOtherSources(
                Map.of("WXYZ", answeredByFinnhub), TODAY);

        assertThat(stocks).containsExactly(Map.entry("WXYZ", answeredByFinnhub));
        verify(finnhubClient, never()).getNextEarningsDate(anyString(), any());
    }

    @Test
    void aFailedCallLeavesItsStockWithoutANextReportAndTheOthersGetTheirs() {
        given(finnhubClient.hasApiKey()).willReturn(true);
        given(finnhubClient.getNextEarningsDate("ABCD", TODAY)).willThrow(new IllegalStateException("Read timed out"));
        given(finnhubClient.getNextEarningsDate("WXYZ", TODAY)).willReturn(WXYZ_NEXT_REPORT);
        Stock abcdAnsweredByFinviz = new Stock("ABCD", null, ABCD_FIGURES, "Finviz");

        Map<String, Stock> stocks = nextEarningsDateFromFinnhub.addToStocksAnsweredByOtherSources(
                Map.of("ABCD", abcdAnsweredByFinviz, "WXYZ", new Stock("WXYZ", null, WXYZ_FIGURES, "Finviz")), TODAY);

        assertThat(stocks).containsOnly(
                Map.entry("ABCD", abcdAnsweredByFinviz),
                Map.entry("WXYZ", new Stock("WXYZ", WXYZ_NEXT_REPORT, WXYZ_FIGURES, "Finviz")));
    }

    /** Finnhub knows the stock and has no report in the next four months: the stock stays without one. */
    @Test
    void noReportInFinnhubsCalendarLeavesTheStockWithoutANextReport() {
        given(finnhubClient.hasApiKey()).willReturn(true);
        given(finnhubClient.getNextEarningsDate(eq("ABCD"), any())).willReturn(null);
        Stock abcdAnsweredByFinviz = new Stock("ABCD", null, ABCD_FIGURES, "Finviz");

        Map<String, Stock> stocks = nextEarningsDateFromFinnhub.addToStocksAnsweredByOtherSources(
                Map.of("ABCD", abcdAnsweredByFinviz), TODAY);

        assertThat(stocks).containsExactly(Map.entry("ABCD", abcdAnsweredByFinviz));
    }

    @Test
    void withoutFinnhubsKeyNothingIsAskedAndTheStocksStayAsTheyCame() {
        given(finnhubClient.hasApiKey()).willReturn(false);
        Map<String, Stock> answeredByFinviz = Map.of("ABCD", new Stock("ABCD", null, ABCD_FIGURES, "Finviz"));

        Map<String, Stock> stocks = nextEarningsDateFromFinnhub.addToStocksAnsweredByOtherSources(answeredByFinviz,
                TODAY);

        assertThat(stocks).isEqualTo(answeredByFinviz);
        verify(finnhubClient, never()).getNextEarningsDate(anyString(), any());
    }
}
