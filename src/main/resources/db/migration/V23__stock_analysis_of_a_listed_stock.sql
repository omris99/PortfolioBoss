-- The paid analysis (Tavily and Claude) of a stock of the Recommendations lists from Finviz (RECOMMENDATIONS_FINVIZ_TODO.md,
-- session 3א2): run from its Analyze button, shown in its drawer, counting for nothing in the recommendation. An analysis
-- is now a holding's, a scanned stock's (the old page's) or a listed stock's — exactly one of the three.
ALTER TABLE stock_analysis ADD COLUMN listed_stock_id BIGINT REFERENCES listed_stock (id);

-- V10's check, unnamed, which PostgreSQL named stock_analysis_check (checked in both databases, 29.11.2026).
ALTER TABLE stock_analysis DROP CONSTRAINT stock_analysis_check;
ALTER TABLE stock_analysis ADD CONSTRAINT stock_analysis_of_exactly_one_stock
    CHECK (num_nonnulls(holding_id, scan_candidate_id, listed_stock_id) = 1);

-- The latest analysis of a listed stock is looked up through its row.
CREATE INDEX stock_analysis_listed_stock_latest ON stock_analysis (listed_stock_id, analyzed_at DESC);
