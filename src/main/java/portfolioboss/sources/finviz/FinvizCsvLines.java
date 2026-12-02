package portfolioboss.sources.finviz;

import portfolioboss.exceptions.FinvizUnavailableException;

import java.util.ArrayList;
import java.util.List;

/**
 * A CSV Finviz sent, in lines and fields — what both readers share, a screen's ({@link FinvizScreenerReader}) and the
 * news' ({@link FinvizNewsReader}). A field may be in quotes, with commas and doubled quotes ({@code ""}) inside it; a
 * line ends with a line feed, with or without a carriage return before it; a byte-order mark at the start is skipped,
 * and a blank line is left out.
 */
final class FinvizCsvLines {

    private static final String BYTE_ORDER_MARK = "﻿";

    private final String text;
    private final List<List<String>> rows;

    /** @param csv as Finviz sent it; {@code null} reads as empty */
    protected FinvizCsvLines(String csv) {
        String textAsSent = csv == null ? "" : csv;
        this.text = textAsSent.startsWith(BYTE_ORDER_MARK) ? textAsSent.substring(BYTE_ORDER_MARK.length()) : textAsSent;
        this.rows = rowsOf(text);
    }

    /** The text without its byte-order mark — what a reader looks at to tell a web page from a CSV. */
    protected String text() {
        return text;
    }

    /**
     * The first line's fields: the columns' names.
     *
     * @throws FinvizUnavailableException when the answer is empty
     */
    protected List<String> header() {
        if (rows.isEmpty()) {
            throw new FinvizUnavailableException("Finviz's answer is empty");
        }
        return rows.getFirst();
    }

    /**
     * Every line after the header but the blank ones, each with its number in the CSV.
     *
     * @throws FinvizUnavailableException when the answer is empty, or a line has more or fewer fields than the header
     */
    protected List<FinvizCsvLine> linesAfterTheHeader() {
        int headerFieldCount = header().size();
        List<FinvizCsvLine> lines = new ArrayList<>();
        for (int rowIndex = 1; rowIndex < rows.size(); rowIndex++) {
            List<String> fields = rows.get(rowIndex);
            if (isBlankLine(fields)) {
                continue;
            }
            int lineNumber = rowIndex + 1;
            if (fields.size() != headerFieldCount) {
                throw new FinvizUnavailableException("line " + lineNumber + " of Finviz's CSV has " + fields.size()
                        + " fields, its header " + headerFieldCount);
            }
            lines.add(new FinvizCsvLine(lineNumber, fields));
        }
        return lines;
    }

    private List<List<String>> rowsOf(String text) {
        List<List<String>> rowsOfTheText = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean insideQuotes = false;
        int index = 0;
        while (index < text.length()) {
            char character = text.charAt(index);
            boolean nextIsAQuote = index + 1 < text.length() && text.charAt(index + 1) == '"';
            if (insideQuotes && character == '"' && nextIsAQuote) {
                field.append('"');
                index++;
            } else if (character == '"') {
                insideQuotes = !insideQuotes;
            } else if (insideQuotes || (character != ',' && character != '\n' && character != '\r')) {
                field.append(character);
            } else if (character == ',') {
                fields.add(field.toString());
                field.setLength(0);
            } else if (character == '\n' || !(index + 1 < text.length() && text.charAt(index + 1) == '\n')) {
                // a line feed, or a carriage return alone; a carriage return before a line feed waits for it
                fields.add(field.toString());
                field.setLength(0);
                rowsOfTheText.add(fields);
                fields = new ArrayList<>();
            }
            index++;
        }
        if (field.length() > 0 || !fields.isEmpty()) {
            fields.add(field.toString());
            rowsOfTheText.add(fields);
        }
        return rowsOfTheText;
    }

    private boolean isBlankLine(List<String> fields) {
        return fields.stream().allMatch(String::isBlank);
    }
}
