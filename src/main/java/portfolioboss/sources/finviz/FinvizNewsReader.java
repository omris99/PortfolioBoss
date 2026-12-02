package portfolioboss.sources.finviz;

import portfolioboss.exceptions.FinvizUnavailableException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Finviz's news export of a stock, read into {@link FinvizNewsItem}s (RECOMMENDATIONS_FINVIZ_TODO.md, session 4). The
 * export read live on 1.12.2026 had the columns Title, Source, Date, Url, Category and Ticker, every field filled, the
 * newest first, the date in New York's time as "2026-11-30 12:00:00"; each column is found by its name all the same, in
 * any case. A column missing, a field empty or a date that can't be read fails the whole answer, naming the column and
 * the line, as {@link FinvizScreenerReader} does: a headline read wrong would be worse than none.
 */
final class FinvizNewsReader {

    private static final String TITLE = "Title";
    private static final String PUBLISHER = "Source";
    private static final String PUBLISHED_AT = "Date";
    private static final String URL = "Url";
    private static final String SYMBOL = "Ticker";
    private static final List<String> COLUMNS_READ = List.of(TITLE, PUBLISHER, PUBLISHED_AT, URL, SYMBOL);
    private static final DateTimeFormatter PUBLISHED_AT_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US);

    /**
     * Every headline, in Finviz's order; none for a stock without news.
     *
     * @throws FinvizUnavailableException when the answer isn't the news export, a column is missing, a field is empty,
     *                                    a line has more or fewer fields than the header, or a date can't be read
     */
    protected List<FinvizNewsItem> newsItemsIn(String csv) {
        FinvizCsvLines csvLines = new FinvizCsvLines(csv);
        Map<String, Integer> placeOfEachColumn = placeOfEachColumnIn(csvLines.header(), csvLines.text());
        List<FinvizNewsItem> newsItems = new ArrayList<>();
        for (FinvizCsvLine line : csvLines.linesAfterTheHeader()) {
            newsItems.add(newsItemIn(line, placeOfEachColumn));
        }
        return newsItems;
    }

    /** Where each column read is, by its name as {@link #COLUMNS_READ} writes it. */
    private Map<String, Integer> placeOfEachColumnIn(List<String> header, String text) {
        Map<String, Integer> placeOfEachColumn = new LinkedHashMap<>();
        for (int place = 0; place < header.size(); place++) {
            String columnName = header.get(place).trim();
            for (String columnRead : COLUMNS_READ) {
                if (columnRead.equalsIgnoreCase(columnName) && !placeOfEachColumn.containsKey(columnRead)) {
                    placeOfEachColumn.put(columnRead, place);
                }
            }
        }
        for (String columnRead : COLUMNS_READ) {
            if (!placeOfEachColumn.containsKey(columnRead)) {
                String looksLike = text.stripLeading().startsWith("<")
                        ? " — it looks like a web page, as when the token isn't accepted"
                        : "";
                throw new FinvizUnavailableException(
                        "Finviz's news has no column \"" + columnRead + "\"" + looksLike);
            }
        }
        return placeOfEachColumn;
    }

    private FinvizNewsItem newsItemIn(FinvizCsvLine line, Map<String, Integer> placeOfEachColumn) {
        return new FinvizNewsItem(
                requiredFieldOf(line, SYMBOL, placeOfEachColumn),
                requiredFieldOf(line, TITLE, placeOfEachColumn),
                requiredFieldOf(line, PUBLISHER, placeOfEachColumn),
                publishedAtIn(requiredFieldOf(line, PUBLISHED_AT, placeOfEachColumn), line.lineNumber()),
                requiredFieldOf(line, URL, placeOfEachColumn));
    }

    private String requiredFieldOf(FinvizCsvLine line, String column, Map<String, Integer> placeOfEachColumn) {
        String value = line.fields().get(placeOfEachColumn.get(column)).trim();
        if (value.isEmpty()) {
            throw new FinvizUnavailableException("line " + line.lineNumber() + " of Finviz's news has no " + column);
        }
        return value;
    }

    private LocalDateTime publishedAtIn(String value, int lineNumber) {
        try {
            return LocalDateTime.parse(value, PUBLISHED_AT_FORMAT);
        } catch (DateTimeParseException e) {
            throw new FinvizUnavailableException("line " + lineNumber + " of Finviz's news: " + PUBLISHED_AT + " is \""
                    + value + "\", not a date and time");
        }
    }
}
