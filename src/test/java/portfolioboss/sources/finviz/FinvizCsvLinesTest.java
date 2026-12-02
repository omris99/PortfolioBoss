package portfolioboss.sources.finviz;

import org.junit.jupiter.api.Test;
import portfolioboss.exceptions.FinvizUnavailableException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A CSV Finviz sent, in lines and fields — what the screen's reader and the news' reader share
 * (RECOMMENDATIONS_FINVIZ_TODO.md, session 4). Made-up values.
 */
class FinvizCsvLinesTest {

    @Test
    void theHeaderAndEachLineAfterItWithItsNumber() {
        FinvizCsvLines csvLines = new FinvizCsvLines("\"Title\",\"Ticker\"\n\"Abcd Wins\",\"ABCD\"\n\"Wxyz Falls\",\"WXYZ\"\n");

        assertThat(csvLines.header()).containsExactly("Title", "Ticker");
        assertThat(csvLines.linesAfterTheHeader()).containsExactly(
                new FinvizCsvLine(2, List.of("Abcd Wins", "ABCD")),
                new FinvizCsvLine(3, List.of("Wxyz Falls", "WXYZ")));
    }

    /** A headline with a comma and quotes inside it is one field. */
    @Test
    void aQuotedFieldKeepsItsCommasAndDoubledQuotes() {
        FinvizCsvLines csvLines = new FinvizCsvLines(
                "\"Title\",\"Ticker\"\n\"Abcd, Inc. Says \"\"Record\"\" Quarter\",\"ABCD\"\n");

        assertThat(csvLines.linesAfterTheHeader().getFirst().fields())
                .containsExactly("Abcd, Inc. Says \"Record\" Quarter", "ABCD");
    }

    /** A byte-order mark is skipped, carriage returns end lines too, and a blank line is left out but keeps its number. */
    @Test
    void aByteOrderMarkCarriageReturnsAndBlankLines() {
        FinvizCsvLines csvLines = new FinvizCsvLines("﻿\"Ticker\"\r\n\r\n\"ABCD\"\r\n");

        assertThat(csvLines.header()).containsExactly("Ticker");
        assertThat(csvLines.text()).startsWith("\"Ticker\"");
        assertThat(csvLines.linesAfterTheHeader()).containsExactly(new FinvizCsvLine(3, List.of("ABCD")));
    }

    @Test
    void aLineOfAnotherLengthThanTheHeaderFailsNamingIt() {
        FinvizCsvLines csvLines = new FinvizCsvLines("\"Title\",\"Ticker\"\n\"Abcd Wins\"\n");

        assertThatThrownBy(csvLines::linesAfterTheHeader)
                .isInstanceOf(FinvizUnavailableException.class)
                .hasMessage("line 2 of Finviz's CSV has 1 fields, its header 2");
    }

    @Test
    void anEmptyAnswerFails() {
        assertThatThrownBy(() -> new FinvizCsvLines("").header())
                .isInstanceOf(FinvizUnavailableException.class)
                .hasMessage("Finviz's answer is empty");
        assertThatThrownBy(() -> new FinvizCsvLines(null).linesAfterTheHeader())
                .isInstanceOf(FinvizUnavailableException.class)
                .hasMessage("Finviz's answer is empty");
    }
}
