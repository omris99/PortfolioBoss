-- The stocks the user follows from the Recommendations page, each marked with a star (RECOMMENDATIONS_FINVIZ_TODO.md,
-- session 5): one row per stock, kept by its symbol, so that the star stays when the stock leaves the lists. symbol as IB
-- writes it ("BRK B"); con_id its IB contract — NULL until TWS finds it —; followed_at when the star was pressed;
-- price_at_the_star the stock's price then — IB's last close once its closes were read, the screen's price before —,
-- NULL only when it had none. figures is the latest row of the stock from the source (model.recommendations
-- .ScreenedStock, as JSON) — the lists' download's while it is in them, its own request once it left them —, and
-- figures_downloaded_at when that row came. next_earnings_date the next report (sources.EarningsDate, as JSON), NULL
-- when none is known; refreshed_at when the figures and the next report were last refreshed — once a trading day —,
-- NULL before the first time.
CREATE TABLE followed_stock (
    id                     BIGSERIAL         PRIMARY KEY,
    symbol                 TEXT              NOT NULL UNIQUE,
    con_id                 INTEGER,
    followed_at            TIMESTAMPTZ       NOT NULL,
    price_at_the_star      DOUBLE PRECISION,
    figures                JSONB             NOT NULL,
    figures_downloaded_at  TIMESTAMPTZ       NOT NULL,
    next_earnings_date     JSONB,
    refreshed_at           TIMESTAMPTZ
);
