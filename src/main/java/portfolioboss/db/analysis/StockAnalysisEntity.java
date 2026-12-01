package portfolioboss.db.analysis;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import portfolioboss.ai.StockAnalysisResult;
import portfolioboss.ai.StockSearches;
import portfolioboss.db.recommendationlists.ListedStockEntity;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One row of the {@code stock_analysis} table: one stock's analysis from one run, never changed afterwards — a
 * holding's, from {@code POST /api/analysis}, or a listed stock's, from the lists of Finviz (V23). Exactly one of
 * {@code holdingId} and {@code listedStockId} is set. Both are plain ids, like {@code TradeEntity.investorId}: nothing
 * here needs the stock's own row.
 *
 * <p>The table keeps the old Recommendations page's analyses too, of the stocks its scans found (V10): their
 * {@code scan_candidate_id} and {@code company_figures} columns are history, read by no code since the page was removed,
 * and set by no new row — the table's check of exactly one stock still holds.
 *
 * <p>{@code @JdbcTypeCode(SqlTypes.JSON)} has Hibernate store {@code result} and {@code searchResults} as JSON in their
 * {@code JSONB} columns and read them back into the records.
 */
@Entity
@Table(name = "stock_analysis")
public class StockAnalysisEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** {@code null} for a listed stock's analysis. */
    private Long holdingId;
    /** The stock's row in the download of the lists it was analyzed from ({@code listed_stock}); {@code null} for a holding's. */
    private Long listedStockId;
    private Instant analyzedAt;
    private String model;

    @JdbcTypeCode(SqlTypes.JSON)
    private StockAnalysisResult result;

    /**
     * The search results Claude read — only those that name the stock — so that a fact missing from {@code result} can
     * be traced to the search or to Claude (AI_ANALYSIS_TODO.md, decision 22); {@code null} before 2026-10-10.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private StockSearches searchResults;

    private int inputTokens;
    private int outputTokens;
    private int tavilyCredits;
    private BigDecimal costUsd;

    /** Required by JPA, which creates entities by reflection. */
    protected StockAnalysisEntity() {
    }

    /**
     * A holding's analysis.
     *
     * @param model   the model that actually answered — a refusal fallback may have moved the request to another one
     * @param costUsd what Claude's tokens cost; Tavily's credits are counted, not priced
     */
    public StockAnalysisEntity(long holdingId, Instant analyzedAt, String model, StockAnalysisResult result,
                               StockSearches searchResults, int inputTokens, int outputTokens, int tavilyCredits,
                               BigDecimal costUsd) {
        this(holdingId, null, analyzedAt, model, result, searchResults, inputTokens, outputTokens, tavilyCredits,
                costUsd);
    }

    /**
     * A listed stock's analysis (RECOMMENDATIONS_FINVIZ_TODO.md, session 3א2), with no company figures: they are in its
     * screen. It takes the stored row itself, not its id, so that another kind of id can't be passed by mistake.
     */
    public StockAnalysisEntity(ListedStockEntity listedStock, Instant analyzedAt, String model,
                               StockAnalysisResult result, StockSearches searchResults, int inputTokens,
                               int outputTokens, int tavilyCredits, BigDecimal costUsd) {
        this(null, listedStock.id(), analyzedAt, model, result, searchResults, inputTokens, outputTokens,
                tavilyCredits, costUsd);
    }

    private StockAnalysisEntity(Long holdingId, Long listedStockId, Instant analyzedAt, String model,
                                StockAnalysisResult result, StockSearches searchResults, int inputTokens,
                                int outputTokens, int tavilyCredits, BigDecimal costUsd) {
        this.holdingId = holdingId;
        this.listedStockId = listedStockId;
        this.analyzedAt = analyzedAt;
        this.model = model;
        this.result = result;
        this.searchResults = searchResults;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        this.tavilyCredits = tavilyCredits;
        this.costUsd = costUsd;
    }

    public Long id() {
        return id;
    }

    /** {@code null} for a listed stock's analysis. */
    public Long holdingId() {
        return holdingId;
    }

    /** {@code null} for a holding's analysis. */
    public Long listedStockId() {
        return listedStockId;
    }

    public Instant analyzedAt() {
        return analyzedAt;
    }

    public String model() {
        return model;
    }

    public StockAnalysisResult result() {
        return result;
    }

    public StockSearches searchResults() {
        return searchResults;
    }

    public int tavilyCredits() {
        return tavilyCredits;
    }

    public BigDecimal costUsd() {
        return costUsd;
    }
}
