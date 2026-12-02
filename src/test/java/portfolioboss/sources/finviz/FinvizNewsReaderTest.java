package portfolioboss.sources.finviz;

import org.junit.jupiter.api.Test;
import portfolioboss.exceptions.FinvizUnavailableException;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Finviz's news export of a stock, read (RECOMMENDATIONS_FINVIZ_TODO.md, session 4): rows in the shape of the export read
 * live on 1.12.2026 — the columns, their order, the quotes, the date's form —, every value made up.
 */
class FinvizNewsReaderTest {

    private static final String HEADER = "\"Title\",\"Source\",\"Date\",\"Url\",\"Category\",\"Ticker\"\n";

    private final FinvizNewsReader reader = new FinvizNewsReader();

    @Test
    void everyHeadlineWithItsPublisherItsNewYorkTimeAndItsAddress() {
        String csv = HEADER
                + "\"Abcd Announces a Strategic Investment\",\"GlobeNewswire\",\"2026-11-30 08:00:00\","
                + "\"https://elite.finviz.com/news/100001/abcd-announces\",\"Stock\",\"ABCD\"\n"
                + "\"Abcd, the Lidar Maker, Falls 4%\",\"Investing.com\",\"2026-11-28 15:42:10\","
                + "\"https://finance.yahoo.com/news/abcd-falls\",\"Stock\",\"ABCD\"\n";

        assertThat(reader.newsItemsIn(csv)).containsExactly(
                new FinvizNewsItem("ABCD", "Abcd Announces a Strategic Investment", "GlobeNewswire",
                        LocalDateTime.of(2026, 11, 30, 8, 0), "https://elite.finviz.com/news/100001/abcd-announces"),
                new FinvizNewsItem("ABCD", "Abcd, the Lidar Maker, Falls 4%", "Investing.com",
                        LocalDateTime.of(2026, 11, 28, 15, 42, 10), "https://finance.yahoo.com/news/abcd-falls"));
    }

    /** Each column is found by its name, in any order and case: Category isn't read at all. */
    @Test
    void theColumnsAreFoundByTheirNamesInAnyOrder() {
        String csv = "\"ticker\",\"URL\",\"date\",\"title\",\"source\"\n"
                + "\"BRK-B\",\"https://example.com/brk\",\"2026-11-27 10:15:00\",\"A Made-Up Headline\",\"Reuters\"\n";

        assertThat(reader.newsItemsIn(csv)).containsExactly(new FinvizNewsItem("BRK-B", "A Made-Up Headline", "Reuters",
                LocalDateTime.of(2026, 11, 27, 10, 15), "https://example.com/brk"));
    }

    @Test
    void aStockWithoutNewsHasNone() {
        assertThat(reader.newsItemsIn(HEADER)).isEmpty();
    }

    @Test
    void aMissingColumnFailsNamingIt() {
        String csv = "\"Title\",\"Source\",\"Url\",\"Category\",\"Ticker\"\n";

        assertThatThrownBy(() -> reader.newsItemsIn(csv))
                .isInstanceOf(FinvizUnavailableException.class)
                .hasMessage("Finviz's news has no column \"Date\"");
    }

    /** A refused token can come back as a web page: it is said so, rather than a missing column alone. */
    @Test
    void aWebPageSaysItLooksLikeOne() {
        assertThatThrownBy(() -> reader.newsItemsIn("<!DOCTYPE html><html><body>Login</body></html>"))
                .isInstanceOf(FinvizUnavailableException.class)
                .hasMessage("Finviz's news has no column \"Title\" — it looks like a web page, as when the token isn't "
                        + "accepted");
    }

    @Test
    void anEmptyFieldFailsNamingTheLineAndTheColumn() {
        String csv = HEADER + "\"Abcd Wins\",\"\",\"2026-11-30 08:00:00\",\"https://example.com/abcd\",\"Stock\",\"ABCD\"\n";

        assertThatThrownBy(() -> reader.newsItemsIn(csv))
                .isInstanceOf(FinvizUnavailableException.class)
                .hasMessage("line 2 of Finviz's news has no Source");
    }

    @Test
    void aDateThatCantBeReadFailsNamingTheLine() {
        String csv = HEADER + "\"Abcd Wins\",\"Reuters\",\"Nov 30 08:00AM\",\"https://example.com/abcd\",\"Stock\",\"ABCD\"\n";

        assertThatThrownBy(() -> reader.newsItemsIn(csv))
                .isInstanceOf(FinvizUnavailableException.class)
                .hasMessage("line 2 of Finviz's news: Date is \"Nov 30 08:00AM\", not a date and time");
    }
}
