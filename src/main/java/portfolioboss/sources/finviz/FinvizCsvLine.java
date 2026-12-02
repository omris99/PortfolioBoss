package portfolioboss.sources.finviz;

import java.util.List;

/**
 * One line of a CSV Finviz sent, after its header: its number in the CSV (the header is line 1), and its fields as
 * written, quotes taken off.
 */
record FinvizCsvLine(int lineNumber, List<String> fields) {
}
