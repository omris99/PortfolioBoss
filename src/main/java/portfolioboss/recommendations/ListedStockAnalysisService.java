package portfolioboss.recommendations;

import org.springframework.stereotype.Service;
import portfolioboss.ai.AiKeys;
import portfolioboss.ai.ClaudeReply;
import portfolioboss.ai.StockAnalysisOutcome;
import portfolioboss.ai.StockAnalysisPipeline;
import portfolioboss.ai.StockAnalysisRun;
import portfolioboss.ai.StockToAnalyze;
import portfolioboss.calculation.marketdata.Momentum;
import portfolioboss.db.analysis.StockAnalysisEntity;
import portfolioboss.db.analysis.StockAnalysisRepository;
import portfolioboss.db.marketdata.DailyCloseRepository;
import portfolioboss.db.recommendationlists.ListedStockEntity;
import portfolioboss.db.recommendationlists.ListedStockRepository;
import portfolioboss.exceptions.AnalysisOffException;
import portfolioboss.exceptions.ListedStockNotFoundException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

/**
 * The paid analysis of one stock of the Recommendations lists from Finviz (RECOMMENDATIONS_FINVIZ_TODO.md, session 3א2):
 * the same searches and the same call to Claude as a holding's ({@link StockAnalysisPipeline}), run only from the stock's
 * Analyze button, stored as a {@code stock_analysis} row of its {@code listed_stock} row, and counting for nothing in
 * the recommendation (the user's choice of 29.11.2026). No company figures are asked for: they are in the stock's screen.
 *
 * <p>Not {@code @Transactional}, like {@code RecommendationAnalysisService}: no database connection waits on the
 * network. Tavily is sent only the symbol, and Claude the symbol, the currency and the price — nothing about the
 * portfolio.
 */
@Service
public class ListedStockAnalysisService {

    /** Finviz's stock screens are of stocks traded in the US, priced in dollars. */
    private static final String CURRENCY = "USD";

    private final AiKeys aiKeys;
    private final ListedStockRepository listedStockRepository;
    private final DailyCloseRepository dailyCloseRepository;
    private final StockAnalysisPipeline stockAnalysisPipeline;
    private final StockAnalysisRepository stockAnalysisRepository;

    public ListedStockAnalysisService(AiKeys aiKeys, ListedStockRepository listedStockRepository,
                                      DailyCloseRepository dailyCloseRepository,
                                      StockAnalysisPipeline stockAnalysisPipeline,
                                      StockAnalysisRepository stockAnalysisRepository) {
        this.aiKeys = aiKeys;
        this.listedStockRepository = listedStockRepository;
        this.dailyCloseRepository = dailyCloseRepository;
        this.stockAnalysisPipeline = stockAnalysisPipeline;
        this.stockAnalysisRepository = stockAnalysisRepository;
    }

    /**
     * Analyzes the stock and stores the analysis; a stock whose analysis failed stores nothing and keeps its previous
     * one. A missing key and an unknown stock are refused before anything is searched.
     *
     * @throws AnalysisOffException         while Tavily's or Claude's key is missing
     * @throws ListedStockNotFoundException for an id no {@code listed_stock} row has
     */
    public StockAnalysisRun analyze(long listedStockId) {
        String missingKeyName = aiKeys.findMissingKeyName();
        if (missingKeyName != null) {
            throw new AnalysisOffException("The analysis is off: " + missingKeyName + " is not set in config/local.env");
        }
        ListedStockEntity listedStock = listedStockRepository.findById(listedStockId)
                .orElseThrow(() -> new ListedStockNotFoundException(listedStockId));
        Instant analyzedAt = Instant.now();
        LocalDate today = analyzedAt.atZone(ZoneId.systemDefault()).toLocalDate();
        StockToAnalyze stockToAnalyze =
                new StockToAnalyze(listedStock.symbol(), CURRENCY, priceToAnalyzeAt(listedStock));

        StockAnalysisRun run = stockAnalysisPipeline.analyzeAll(List.of(stockToAnalyze), today);
        StockAnalysisOutcome outcome = run.outcomes().getFirst();
        if (outcome.succeeded()) {
            ClaudeReply reply = outcome.reply();
            stockAnalysisRepository.save(new StockAnalysisEntity(listedStock, analyzedAt, reply.model(),
                    reply.result(), outcome.searches(), Math.toIntExact(reply.inputTokens()),
                    Math.toIntExact(reply.outputTokens()), outcome.tavilyCredits(), reply.costUsd()));
        }
        return run;
    }

    /**
     * IB's last close when the stock's closes are stored; the screen's price otherwise — TWS hasn't found its contract
     * yet, or its closes haven't been read.
     */
    private Double priceToAnalyzeAt(ListedStockEntity listedStock) {
        Integer conId = listedStock.conId();
        if (conId != null) {
            Momentum momentum = dailyCloseRepository.dailyClosesWithSpy(Set.of(conId)).momentumOf(conId);
            if (momentum != null) {
                return momentum.lastClose();
            }
        }
        return listedStock.figures().price();
    }
}
