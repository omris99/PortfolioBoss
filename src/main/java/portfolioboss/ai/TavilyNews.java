package portfolioboss.ai;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import portfolioboss.sources.NewsSource;
import portfolioboss.sources.SearchResults;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Tavily as the second source of the news (RECOMMENDATIONS_FINVIZ_TODO.md, session 4): the month's news search of every
 * analysis until then, only the results that name the stock (AI_ANALYSIS_TODO.md, decision 17). It answers for every
 * stock — with no result too, so that the credits spent and the addresses left out are kept with the analysis —, and
 * for a stock outside the US too. A stock whose search fails is left out: its analysis fails, as it did before.
 */
@Component
@Order(2)
public class TavilyNews implements NewsSource {

    private final TavilyClient tavilyClient;
    private final AiKeys aiKeys;

    protected TavilyNews(TavilyClient tavilyClient, AiKeys aiKeys) {
        this.tavilyClient = tavilyClient;
        this.aiKeys = aiKeys;
    }

    @Override
    public String sourceName() {
        return TavilyClient.SOURCE_NAME;
    }

    @Override
    public boolean isConnected() {
        return aiKeys.tavilyApiKey() != null;
    }

    @Override
    public boolean knowsStocksOutsideTheUs() {
        return true;
    }

    /**
     * Every stock at once, each on a virtual thread of its own, as the analysis runs; closing the executor waits until
     * every search is done.
     */
    @Override
    public Map<String, SearchResults> answersFor(List<String> symbols, LocalDate today) {
        Map<String, Future<SearchResults>> pendingNewsBySymbol = new LinkedHashMap<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            symbols.forEach(symbol -> pendingNewsBySymbol.put(symbol,
                    executor.submit(() -> newsOfOneStockOrNullOnFailure(symbol))));
        }
        Map<String, SearchResults> newsBySymbol = new LinkedHashMap<>();
        pendingNewsBySymbol.forEach((symbol, pendingNews) -> {
            SearchResults news = pendingNews.resultNow();
            if (news != null) {
                newsBySymbol.put(symbol, news);
            }
        });
        return newsBySymbol;
    }

    /** A failed search is printed, and the stock left out. */
    private SearchResults newsOfOneStockOrNullOnFailure(String symbol) {
        try {
            return tavilyClient.searchNews(symbol).mentioning(symbol);
        } catch (RuntimeException e) {
            String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            System.err.println("[ai error] " + symbol + ": the news search failed: " + reason);
            return null;
        }
    }
}
