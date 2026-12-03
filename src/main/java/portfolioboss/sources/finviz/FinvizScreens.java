package portfolioboss.sources.finviz;

import org.springframework.stereotype.Component;
import portfolioboss.exceptions.FinvizUnavailableException;

import java.time.LocalDate;
import java.util.List;

/**
 * Downloads one of the three screens of the Recommendations page's lists (RECOMMENDATIONS_FINVIZ_TODO.md, decision 9,
 * option א of 26.11: the lists have no socket — only Finviz can give them —, and {@code recommendationlists} turns these
 * rows into the app's own), and the rows of the followed stocks that left them (session 5).
 */
@Component
public class FinvizScreens {

    /** No screen filters: only the stocks named. */
    private static final String NO_FILTERS = "";

    private final FinvizClient finvizClient;

    protected FinvizScreens(FinvizClient finvizClient) {
        this.finvizClient = finvizClient;
    }

    /** {@code false} without the token: the page then says "Finviz is not connected" (decision 10). */
    public boolean isConnected() {
        return finvizClient.hasToken();
    }

    /**
     * Every stock that passes the screen today, in the screen's order.
     *
     * @param today the day of the download, for a date Finviz writes without its year
     * @throws FinvizUnavailableException when Finviz refuses, doesn't answer, or its answer can't be read
     */
    public List<FinvizStock> stocksOf(FinvizScreen screen, LocalDate today) {
        String csv = finvizClient.screenAsCsv(screen.filterCodes(), screen.order(), List.of());
        return new FinvizScreenerReader(today).stocksIn(csv);
    }

    /**
     * The rows of these stocks, by their symbols, without any filter — with the same columns as a screen's rows. For the
     * followed stocks that left the lists (RECOMMENDATIONS_FINVIZ_TODO.md, session 5): the day's screens no longer bring
     * them. One request: a handful of stocks. A stock Finviz doesn't know is left out. Empty, without a request, for no
     * symbol.
     *
     * @param ibSymbols as IB writes them: "BRK B" is asked as Finviz writes it, "BRK-B", and comes back so
     * @throws FinvizUnavailableException when Finviz refuses, doesn't answer, or its answer can't be read
     */
    public List<FinvizStock> stocksOf(List<String> ibSymbols, LocalDate today) {
        if (ibSymbols.isEmpty()) {
            return List.of();
        }
        List<String> finvizSymbols = ibSymbols.stream().map(finvizClient::finvizSymbolOf).toList();
        String csv = finvizClient.screenAsCsv(NO_FILTERS, null, finvizSymbols);
        return new FinvizScreenerReader(today).stocksIn(csv);
    }
}
