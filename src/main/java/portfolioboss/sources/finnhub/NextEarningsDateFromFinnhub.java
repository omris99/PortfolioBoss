package portfolioboss.sources.finnhub;

import org.springframework.stereotype.Component;
import portfolioboss.sources.EarningsDate;
import portfolioboss.sources.Stock;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * The next earnings report from Finnhub's calendar, for the stocks another source gave the company figures of
 * (RECOMMENDATIONS_FINVIZ_TODO.md, session 0): Finviz's "Earnings Date" is the latest report until it shows the next one —
 * 37 of the 40 stocks of a screen read on 29.11.2026 had a date already past —, so Finviz gives the four figures and
 * Finnhub the date. A stock Finnhub itself answered for already has its date, from the same calendar.
 */
@Component
public class NextEarningsDateFromFinnhub {

    private final FinnhubClient finnhubClient;

    protected NextEarningsDateFromFinnhub(FinnhubClient finnhubClient) {
        this.finnhubClient = finnhubClient;
    }

    /**
     * The same stocks, in the same order, each one another source answered for with Finnhub's next report in it — its
     * figures and {@code answeredBy} as they came. Records don't change once built, so the answer is a new map. Every
     * stock is asked about at once, each on a virtual thread of its own. Without Finnhub's key nothing is asked, and a
     * stock whose call fails stays without a next report: in both the stocks come back as they came, without a date.
     *
     * @param stocksBySymbol the company figures' answers, by symbol
     * @param today          the caller's day: the calendar is read from it on
     */
    public Map<String, Stock> addToStocksAnsweredByOtherSources(Map<String, Stock> stocksBySymbol, LocalDate today) {
        if (!finnhubClient.hasApiKey()) {
            return stocksBySymbol;
        }
        Map<String, Future<EarningsDate>> pendingNextEarningsDatesBySymbol = new LinkedHashMap<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            stocksBySymbol.forEach((symbol, stock) -> {
                if (isAnsweredBySourceOtherThanFinnhub(stock)) {
                    pendingNextEarningsDatesBySymbol.put(symbol,
                            executor.submit(() -> getNextEarningsDateOrNullWhenTheCallFails(symbol, today)));
                }
            });
        }   // closing the executor waits for every call to end

        Map<String, Stock> stocksWithTheirNextEarningsDate = new LinkedHashMap<>();
        stocksBySymbol.forEach((symbol, stock) -> {
            Future<EarningsDate> pendingNextEarningsDate = pendingNextEarningsDatesBySymbol.get(symbol);
            stocksWithTheirNextEarningsDate.put(symbol, pendingNextEarningsDate == null
                    ? stock
                    : copyOfStockWithNextEarningsDate(stock, pendingNextEarningsDate.resultNow()));
        });
        return stocksWithTheirNextEarningsDate;
    }

    private boolean isAnsweredBySourceOtherThanFinnhub(Stock stock) {
        return !FinnhubClient.SOURCE_NAME.equals(stock.answeredBy());
    }

    /** A failed call prints {@code [finnhub error] SYMBOL: why}; the other stocks are asked all the same. */
    private EarningsDate getNextEarningsDateOrNullWhenTheCallFails(String symbol, LocalDate today) {
        try {
            return finnhubClient.getNextEarningsDate(symbol, today);
        } catch (RuntimeException e) {
            System.err.println("[finnhub error] " + symbol + ": " + e.getMessage());
            return null;
        }
    }

    private Stock copyOfStockWithNextEarningsDate(Stock stock, EarningsDate nextEarningsDate) {
        return new Stock(stock.symbol(), nextEarningsDate, stock.companyFacts(), stock.answeredBy());
    }
}
