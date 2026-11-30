-- The Recommendations lists keep only their first 40 stocks after the app's sort (RECOMMENDATIONS_FINVIZ_TODO.md,
-- session 3, the user's rule of 29.11.2026), and each list recommends up to three of them, picked when the lists are
-- downloaded and stored with them, so that the measurement compares what was recommended that day with how it did.

-- 1, 2 or 3: the stock's place among its list's recommendations of that download; NULL when it was not recommended.
-- The price it was recommended at is the screen's, in figures; the day is the download's.
ALTER TABLE listed_stock ADD COLUMN place_among_the_recommendations INTEGER
    CHECK (place_among_the_recommendations BETWEEN 1 AND 3);

-- How many stocks each screen passed before the list was cut to 40 — the page says "40 of 453" —, as JSON:
-- {"FAST_GROWTH": 40, "SLOW_GROWTH": 453, "VALUE": 247}. NULL for a download stored before this column.
ALTER TABLE stock_lists_download ADD COLUMN stock_count_in_each_screen JSONB;
