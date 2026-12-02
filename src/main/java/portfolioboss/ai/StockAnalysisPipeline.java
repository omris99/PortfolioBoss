package portfolioboss.ai;

import org.springframework.stereotype.Component;
import portfolioboss.sources.NewsSource;
import portfolioboss.sources.SearchResults;
import portfolioboss.sources.SourcesInOrder;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * The analysis of stocks from start to end, the same for the holdings' Analyze and the Recommendations page's: first the
 * month's news of every stock, from the news sources in their order (RECOMMENDATIONS_FINVIZ_TODO.md, session 4) — which
 * source, it never names —, then for each stock Tavily's three searches about the analysts, only the results that name it
 * (AI_ANALYSIS_TODO.md, decision 17), then Claude's reading of it all — every stock at once. A stock that fails doesn't
 * stop the others: its outcome says why. It stores nothing; what to keep is the caller's.
 */
@Component
public class StockAnalysisPipeline {

    /**
     * Why a stock no news source answered for fails — only on a failure: Tavily answers for every stock, with no result
     * too. Failing keeps its previous analysis, where one without the news would show the news as unknown.
     */
    private static final String NO_SOURCE_GAVE_THE_NEWS = "no source could give the month's news";
    private static final String KIND_OF_DATA = "news";

    private final TavilyClient tavilyClient;
    private final StockAnalyzer stockAnalyzer;
    private final List<NewsSource> newsSourcesInOrder;

    /** @param newsSourcesInOrder every news source, in the order of their {@code @Order}: Finviz, then Tavily */
    private StockAnalysisPipeline(TavilyClient tavilyClient, StockAnalyzer stockAnalyzer,
                                  List<NewsSource> newsSourcesInOrder) {
        this.tavilyClient = tavilyClient;
        this.stockAnalyzer = stockAnalyzer;
        this.newsSourcesInOrder = newsSourcesInOrder;
    }

    /**
     * Every stock at once, each on a virtual thread of its own — Java 21's cheap threads, made for waiting on the
     * network. Closing the executor waits until every stock is done; each call's own time limit keeps that short. Prints
     * the run's {@code [ai]} line, and an {@code [ai error]} line for each stock that failed.
     *
     * @return an outcome per stock, in the order of {@code stocks}
     */
    public StockAnalysisRun analyzeAll(List<StockToAnalyze> stocks, LocalDate today) {
        Map<String, SearchResults> newsOfTheMonthBySymbol = newsOfTheMonthOfEveryStock(stocks, today);
        List<Future<StockAnalysisOutcome>> pendingOutcomes;
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            pendingOutcomes = stocks.stream()
                    .map(stock -> executor.submit(
                            () -> analyzeOne(stock, newsOfTheMonthBySymbol.get(stock.symbol()), today)))
                    .toList();
        }
        StockAnalysisRun run = new StockAnalysisRun(pendingOutcomes.stream().map(Future::resultNow).toList());
        printSummary(run);
        return run;
    }

    /**
     * The news of each stock, by symbol: a stock in dollars from every source in their order, any other only from the
     * sources that know stocks outside the US (MY_HOLDINGS_TODO.md, decision 10). A stock no source answered for is
     * left out. Prints who answered, "[sources] news of 7 stocks: Finviz 6, Tavily 1".
     */
    private Map<String, SearchResults> newsOfTheMonthOfEveryStock(List<StockToAnalyze> stocks, LocalDate today) {
        List<String> symbolsInUsDollars = stocks.stream()
                .filter(StockToAnalyze::isInUsDollars)
                .map(StockToAnalyze::symbol)
                .toList();
        List<String> otherSymbols = stocks.stream()
                .filter(stock -> !stock.isInUsDollars())
                .map(StockToAnalyze::symbol)
                .toList();
        Map<String, SearchResults> newsOfTheMonthBySymbol = new HashMap<>();
        newsOfTheMonthBySymbol.putAll(
                new SourcesInOrder<>(KIND_OF_DATA, newsSourcesInOrder).answersFor(symbolsInUsDollars, today));
        newsOfTheMonthBySymbol.putAll(new SourcesInOrder<>(KIND_OF_DATA, newsSourcesThatKnowStocksOutsideTheUs())
                .answersFor(otherSymbols, today));
        return newsOfTheMonthBySymbol;
    }

    private List<NewsSource> newsSourcesThatKnowStocksOutsideTheUs() {
        return newsSourcesInOrder.stream()
                .filter(NewsSource::knowsStocksOutsideTheUs)
                .toList();
    }

    /**
     * Never throws: a failure becomes an outcome with its reason, so one stock can't stop the others. Of Tavily's
     * searches only the results that name the stock go to Claude (decision 17), and the very same are kept with its
     * answer (decision 22).
     *
     * @param newsOfTheMonth {@code null} when no news source answered for the stock: it fails before anything is searched
     */
    private StockAnalysisOutcome analyzeOne(StockToAnalyze stock, SearchResults newsOfTheMonth, LocalDate today) {
        String symbol = stock.symbol();
        if (newsOfTheMonth == null) {
            System.err.println("[ai error] " + symbol + ": " + NO_SOURCE_GAVE_THE_NEWS);
            return new StockAnalysisOutcome(symbol, null, null, NO_SOURCE_GAVE_THE_NEWS);
        }
        try {
            StockSearches searchesAboutTheStock = new StockSearches(
                    tavilyClient.searchAnalystForecasts(symbol).mentioning(symbol),
                    tavilyClient.searchMarketBeatAnalystActions(symbol).mentioning(symbol),
                    tavilyClient.searchLatestAnalystActions(symbol).mentioning(symbol),
                    newsOfTheMonth);
            ClaudeReply reply = stockAnalyzer.analyze(stock, today, searchesAboutTheStock);
            return new StockAnalysisOutcome(symbol, reply, searchesAboutTheStock, null);
        } catch (RuntimeException e) {
            String failureMessage = describeFailure(e);
            System.err.println("[ai error] " + symbol + ": " + failureMessage);
            return new StockAnalysisOutcome(symbol, null, null, failureMessage);
        }
    }

    private String describeFailure(RuntimeException exception) {
        return exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
    }

    /** For example "[ai] analyzed 7 of 7 stocks: 21 Tavily credits, 73,500 input and 9,800 output tokens, $0.2450". */
    private void printSummary(StockAnalysisRun run) {
        System.out.printf("[ai] analyzed %d of %d stocks: %d Tavily credits, %,d input and %,d output tokens, $%s%n",
                run.analyzedOutcomes().size(), run.outcomes().size(), run.tavilyCredits(), run.inputTokens(),
                run.outputTokens(), run.costUsd().setScale(4, RoundingMode.HALF_UP).toPlainString());
    }
}
