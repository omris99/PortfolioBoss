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
import portfolioboss.db.recommendations.ScanCandidateEntity;
import portfolioboss.sources.Stock;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One row of the {@code stock_analysis} table: one stock's analysis from one run, never changed afterwards — a
 * holding's, from {@code POST /api/analysis}, a scanned stock's, from the old Recommendations page (V10), or a listed
 * stock's, from the lists of Finviz (V23). Exactly one of {@code holdingId}, {@code scanCandidateId} and
 * {@code listedStockId} is set, which the table checks. All are plain ids, like {@code TradeEntity.investorId}: nothing
 * here needs the stock's own row.
 *
 * <p>{@code @JdbcTypeCode(SqlTypes.JSON)} has Hibernate store {@code result}, {@code searchResults} and
 * {@code companyFigures} as JSON in their {@code JSONB} columns and read them back into the records.
 */
@Entity
@Table(name = "stock_analysis")
public class StockAnalysisEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** {@code null} for a scanned or a listed stock's analysis. */
    private Long holdingId;
    /** The stock's row in the scan it was analyzed from ({@code scan_candidate}); {@code null} for the others. */
    private Long scanCandidateId;
    /** The stock's row in the download of the lists it was analyzed from ({@code listed_stock}); {@code null} for the others. */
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

    /**
     * A scanned stock's company figures — its next earnings date and four of the company's figures
     * (RECOMMENDATIONS_TODO.md, decision 8), from Finviz or Finnhub, the first that answered
     * (RECOMMENDATIONS_FINVIZ_TODO.md, decision 9); {@code null} when no source answered, and for a holding's analysis.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private Stock companyFigures;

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
        this(holdingId, null, null, null, analyzedAt, model, result, searchResults, inputTokens, outputTokens,
                tavilyCredits, costUsd);
    }

    /**
     * A scanned stock's analysis. It takes the stored row itself, not its id, so that a holding's id can't be passed
     * by mistake.
     *
     * @param companyFigures {@code null} when no source of the company figures answered
     */
    public StockAnalysisEntity(ScanCandidateEntity candidate, Stock companyFigures, Instant analyzedAt, String model,
                               StockAnalysisResult result, StockSearches searchResults, int inputTokens,
                               int outputTokens, int tavilyCredits, BigDecimal costUsd) {
        this(null, candidate.id(), null, companyFigures, analyzedAt, model, result, searchResults, inputTokens,
                outputTokens, tavilyCredits, costUsd);
    }

    /**
     * A listed stock's analysis (RECOMMENDATIONS_FINVIZ_TODO.md, session 3א2), with no company figures: they are in its
     * screen. It takes the stored row itself, not its id, so that another kind of id can't be passed by mistake.
     */
    public StockAnalysisEntity(ListedStockEntity listedStock, Instant analyzedAt, String model,
                               StockAnalysisResult result, StockSearches searchResults, int inputTokens,
                               int outputTokens, int tavilyCredits, BigDecimal costUsd) {
        this(null, null, listedStock.id(), null, analyzedAt, model, result, searchResults, inputTokens, outputTokens,
                tavilyCredits, costUsd);
    }

    private StockAnalysisEntity(Long holdingId, Long scanCandidateId, Long listedStockId, Stock companyFigures,
                                Instant analyzedAt, String model, StockAnalysisResult result,
                                StockSearches searchResults, int inputTokens, int outputTokens, int tavilyCredits,
                                BigDecimal costUsd) {
        this.holdingId = holdingId;
        this.scanCandidateId = scanCandidateId;
        this.listedStockId = listedStockId;
        this.companyFigures = companyFigures;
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

    /** {@code null} for a scanned stock's analysis. */
    public Long holdingId() {
        return holdingId;
    }

    /** {@code null} for a holding's or a listed stock's analysis. */
    public Long scanCandidateId() {
        return scanCandidateId;
    }

    /** {@code null} for a holding's or a scanned stock's analysis. */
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

    public Stock companyFigures() {
        return companyFigures;
    }

    public int tavilyCredits() {
        return tavilyCredits;
    }

    public BigDecimal costUsd() {
        return costUsd;
    }
}
