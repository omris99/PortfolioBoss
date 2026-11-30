package portfolioboss.sources.finviz;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Finviz's three screens for the Recommendations page's lists (RECOMMENDATIONS_FINVIZ_TODO.md, decisions 1 and 12): the
 * filters and the order as Finviz writes them in a screen's address — the user's own addresses, built on Finviz's site —,
 * each filter with its words beside it (session 3ג). The app sorts the lists itself, so a screen without an order is in
 * Finviz's. A threshold changes in one line here, its words in the same line.
 */
public enum FinvizScreen {

    /** Fast growth, the "dream" list; highest sales growth over 5 years first. */
    FAST_GROWTH(List.of(
            new FinvizFilter("cap_smallover", "Market cap over $300M", "marketCapMillions"),
            new FinvizFilter("fa_grossmargin_o50", "Gross margin over 50%", "grossMarginPercent"),
            new FinvizFilter("fa_pe_o50", "P/E over 50", "pe"),
            new FinvizFilter("fa_salesqoq_o30", "Sales this quarter over 30% above a year ago",
                    "salesGrowthQuarterOverQuarterPercent")),
            "-sales5years"),

    /** Slow growth. */
    SLOW_GROWTH(List.of(
            new FinvizFilter("cap_smallover", "Market cap over $300M", "marketCapMillions"),
            new FinvizFilter("fa_fpe_profitable", "Forward P/E above 0: profitable", "forwardPe"),
            new FinvizFilter("fa_sales5years_o10", "Sales growth, past 5 years, over 10%",
                    "salesGrowthPast5YearsPercent"),
            new FinvizFilter("fa_salesqoq_o5", "Sales this quarter over 5% above a year ago",
                    "salesGrowthQuarterOverQuarterPercent"),
            new FinvizFilter("fa_opermargin_o10", "Operating margin over 10%", "operatingMarginPercent"),
            new FinvizFilter("fa_ps_u5", "Price to sales under 5", "priceToSales")),
            null),

    /** Value. */
    VALUE(List.of(
            new FinvizFilter("cap_midover", "Market cap over $2B", "marketCapMillions"),
            new FinvizFilter("fa_eps5years_o5", "EPS growth, past 5 years, over 5%", "epsGrowthPast5YearsPercent"),
            new FinvizFilter("fa_fpe_u20", "Forward P/E under 20", "forwardPe"),
            new FinvizFilter("fa_netmargin_o5", "Net profit margin over 5%", "netProfitMarginPercent"),
            new FinvizFilter("fa_opermargin_o10", "Operating margin over 10%", "operatingMarginPercent"),
            new FinvizFilter("fa_pfcf_u20", "Price to free cash flow under 20", "priceToFreeCashFlow"),
            new FinvizFilter("fa_sales5years_o5", "Sales growth, past 5 years, over 5%",
                    "salesGrowthPast5YearsPercent"),
            new FinvizFilter("sh_price_o5", "Price over $5", "price")),
            null);

    private final List<FinvizFilter> filters;
    private final String order;

    private FinvizScreen(List<FinvizFilter> filters, String order) {
        this.filters = filters;
        this.order = order;
    }

    /** The screen's filters, in the order of its address, each with its words. */
    public List<FinvizFilter> filters() {
        return filters;
    }

    /** "cap_smallover,fa_pe_o50": Finviz's {@code f=}. */
    public String filterCodes() {
        return filters.stream().map(FinvizFilter::code).collect(Collectors.joining(","));
    }

    /** "-sales5years", highest first: Finviz's {@code o=}; {@code null} for Finviz's own order. */
    public String order() {
        return order;
    }
}
