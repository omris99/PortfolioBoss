package portfolioboss.sources.finviz;

/**
 * One filter of a Finviz screen (RECOMMENDATIONS_FINVIZ_TODO.md, session 3ג): the code Finviz's address takes, and the
 * same rule in words beside it, so that a threshold changed in the code is seen to change in the words too.
 *
 * @param code   as Finviz writes it in a screen's {@code f=}: "fa_grossmargin_o50"
 * @param words  as the page shows it: "Gross margin over 50%"
 * @param metric the name of the {@link FinvizStock} metric the filter is on: "grossMarginPercent"
 */
public record FinvizFilter(String code, String words, String metric) {
}
