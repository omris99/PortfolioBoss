# Architecture: the database

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

The database layer, `portfolioboss.db`, is now connected to the flow: `PortfolioSyncService.sync` runs
once per connection (called from `TwsPortfolioRunner`, step 5 above), and the API reads only from the
database, never straight from TWS. `HoldingEntity`, `TradeEntity` and `AccountStateEntity` map the tables
`holding`, `trade` and `account_state`, created by `src/main/resources/db/migration/V1__portfolio_schema.sql`.
`sync` upserts by `(account, conId)`: a holding reported by IB is created (`new HoldingEntity(account,
holding, syncedAt)`) or refreshed (`refreshFromIb` — IB's figures only, `status = OPEN`; it never touches
`trades`), and, when its contract details came, `refreshSectorAndIndustryFromIb(contractDetails)` (MY_HOLDINGS_TODO.md,
decision 11 — only the sync writes them; an empty word is `NULL`, details that didn't come keep the old ones); an open
holding IB no longer reports is marked `CLOSED` (`markClosed`), never deleted, so the trades typed in by hand survive
(and its last sector); a `CLOSED` holding that reappears is reopened
automatically. `AccountStateEntity` holds one row, replaced by a new instance (`new AccountStateEntity(snapshot)`)
on every sync. All of this runs in one `@Transactional` method, so a snapshot is stored whole or not at all.
The full sync is `sync(TwsReading reading, Map<Integer, Stock> companyFiguresByConId)`; `sync(snapshot)` and
`sync(snapshot, dailyCloses)` pass it what they don't have as empty (a `TwsReading` constructor without the holdings'
details and targets), so what is stored of those stays.
The hand-entered side is written only by `api.HoldingWriteService`, `api.ManualPositionWriteService` and
`api.InvestorWriteService` (below), through the `TradeEntity` constructors,
`changeDetails` and `changeInvestor`, `ManualPositionEntity`'s constructor and `changeDetails`, `InvestorEntity`'s
constructor and `changeName`, and `InvestorCashMovementEntity`'s constructor and `changeDetails`. `V2__closed_positions.sql` added `trade.commission`
(`NOT NULL`: a trade entered without one stores the default, `calculation.OrderCommission.defaultFor` — 1 cent a share,
at least $5 an order, IBBot's rule — worked out at write time; V2's own comment still calls it
`Utils.calculateOrderCommission`, its name then, since a migration that has run is never edited). `V3__manual_positions.sql` added `manual_position`
(`ManualPositionEntity`): a position PortfolioBoss never saw as a holding, sold before the first sync, kept apart from
`holding` because only the sync creates holdings. Its buys and sells are ordinary `trade` rows — a trade belongs to a
holding **or** a manual position (`holding_id` / `manual_position_id`, exactly one set, checked by the table) — so they
are computed and corrected the same way. V3 also turned V2's one-row-per-round-trip `manual_closed_position` into
manual positions (same ids, one buy and one sell) and dropped it. `V4__investors.sql` added `investor`
(`InvestorEntity`: a name, unique, and `is_account_owner` — at most one, the row "Me" the migration created) and
`investor_cash_movement` (`InvestorCashMovementEntity`: date, `CashMovementType` `DEPOSIT` / `WITHDRAWAL`, amount, note
— only for investors other than the owner), and made `trade.investor_id` `NOT NULL`, every trade entered before it
the owner's. `TradeEntity.investorId()` is a plain id, not a link to the entity: the computation needs only the id,
and the UI gets the names from `investors`. `V5__daily_closes.sql` added `daily_close` (`DailyCloseEntity`: `con_id`,
`bar_date`, `close_price` — an IB figure, so `DOUBLE PRECISION`; a generated `id` plus `UNIQUE (con_id, bar_date)`,
since a two-column key needs a separate key class in JPA): a year of daily closes per contract, for the momentum, keyed by
IB's contract id rather than by holding because SPY is read whether or not it is held. `sync(snapshot, dailyCloses)`
replaces in full the rows of every contract IB sent closes for — IB adjusts past prices for splits, so nothing old is
kept — and leaves the others alone; `sync(snapshot)` is the same with no closes. `V6__stock_analysis.sql` added
`stock_analysis` (`StockAnalysisEntity`): one row per holding per analysis run — `holding_id` (a plain id, like
`investorId`), `analyzed_at`, `model` (the one that actually answered), `result` (`JSONB`: Claude's answer, the
`ai.StockAnalysisResult` record, mapped with `@JdbcTypeCode(SqlTypes.JSON)` — a JSON column takes a schema change without a
migration), the tokens, Tavily's credits and `cost_usd`; every run is kept, the UI shows the latest.
`V7__stock_analysis_search_results.sql` added `stock_analysis.search_results` (`JSONB`, `NULL` before 2026-10-10): the
`ai.StockSearches` Claude read for that analysis — the four searches' results that name the stock, and the addresses of
those that didn't — so that a fact missing from an analysis can be traced to the search or to Claude (decision 22); the
API doesn't serve it, it is there for a look in SQL. `V8__trade_price_required.sql` (2026-10-13) made `trade.price`
`NOT NULL`: every trade has a price, which every calculation on the trades needs (all 40 stored then had one).
`V9__scans.sql` (2026-10-26) added `scan` (`ScanEntity`: `scanned_at`, `scan_codes` as a JSON list) and `scan_candidate`
(`ScanCandidateEntity`: `con_id`, `symbol`, `company_name`, `exchange`, `industry`, `category` — IB's words, an empty
text stored as `NULL` —, `rank_by_scan_code` as a JSON map, and `close_at_scan` / `close_date`, the stock's last close
read in the same run: the price the measurement will start from); every scan was kept.
`V10__candidate_analysis.sql` (2026-10-27, on the real database since then) let `stock_analysis` hold a scanned stock's
analysis too: `holding_id` may be `NULL`, a new `scan_candidate_id`, and the table checks that exactly one of the two is
set (`num_nonnulls`, like `trade`'s); `finnhub_stock` (`JSONB`, the plan's `company_facts` renamed — it holds the whole
`sources.Stock`, the earnings date too; `company_figures` since V21) is what Finnhub answered, `NULL` when it didn't and
for a holding's analysis. `V11__investment_recommendations.sql` (on the real database since the first full run from the
page, 2026-10-27) added `investment_recommendation` (`scan_id`, `recommended_at`, `picks` — the picked `scan_candidate`
ids in order, as a JSON list). **Since 2026-12-01 no code reads V9–V11's tables or columns**: the old page's code was
deleted, its rows stay as history (no migration dropped them). `StockAnalysisEntity` maps neither `scan_candidate_id`
nor `company_figures` any more — an old scanned stock's row still reads, its own columns simply ignored, and a new row
leaves them `NULL`, which the table's check of exactly one stock allows.
`V12__analyst_price_targets.sql` (2026-10-29, decision 14; backed up before, on the real database since that day's
`./run.sh`) added `analyst_price_target` (`AnalystPriceTargetEntity`: `con_id`, `published_at`, `firm`, `price_target`,
`previous_price_target` — `NULL` when the headline names none —, `headline`; the firm and the headline `TEXT`, so that no
length can fail a scan; an index on `con_id`, no `UNIQUE`): one row per target headline, keyed by contract id like
`daily_close`. A sync stores the holdings' (the old page's scanned stocks' too until 2026-12-01; their rows stay): a
stock whose headlines were read gets them in place of the old ones (an empty list too), one whose headlines didn't come
keeps its old ones.
`V13__stocks.sql` (MY_HOLDINGS_TODO.md, session 2, decision 10) added `stock` (`StockEntity`: `con_id` `UNIQUE`,
`symbol`, `fetched_at`, `finnhub_data` — `JSONB`, the `sources.Stock` as it is; `company_figures` since V21; the user named
the table): what Finnhub answered about each holding in USD — since V21 Finviz or Finnhub, the first that answered —,
replaced per contract by every sync that has an answer for it (`storeCompanyFigures`), kept when no source answered. `V14__holding_industry.sql` added `holding.industry`, IB's `category`
("Semiconductors"; the holding's `sector` is IB's `industry`, "Technology" — the market's names, which IB has the other
way round; `scan_candidate` keeps IB's). Both reached the real database on 2026-11-04 and 05 in runs that missed TWS,
before a backup — harmless, a table and a column added empty; the 2026-11-05 backup (14 of 14 tables equal) came before
the first run that wrote to them. `V15__alerts.sql` (MY_HOLDINGS_TODO.md session 5ב, 2026-11-11; on the real database
since that day, after `portfolioboss-2026-11-11.sql.gz`, 14 of 14 tables equal) added `alert` (`alert_type`, `con_id`,
`symbol`, `subject` — what tells two alerts of one type on one stock apart, `NULL` when nothing must —, `message`,
`created_at`, `ended_at` — `NULL` while the condition is still true: the alert is open —, `seen_at`) with a partial unique
index, `alert_one_open_per_condition` on `(alert_type, con_id, subject) NULLS NOT DISTINCT WHERE ended_at IS NULL` (one open
alert per condition even with a bug, and the index that finds the open ones), and `alert_setting` (`alert_type` the key,
`enabled`, `threshold` `NUMERIC(5,2)`, `NULL` for a type without a number; a row only for a type saved). Their entities and
repositories live in the `alerts` package (below), not in `db`. `V16__flex_reports.sql` (CAPITAL_GAINS_TAX_TODO.md
session 1, 2026-11-15; on the real database since that day, after `portfolioboss-2026-11-15.sql.gz`, 16 of 16 tables
equal) added IB's Flex reports, stored as IB wrote them, signs included: `flex_trade` (one row per execution:
`ib_trade_id` `UNIQUE`, `ib_order_id`, `con_id`, `symbol`, `asset_category` — `STK`, or `CASH` for a conversion —,
`currency`, `trade_date`, `trade_time` — New York's time as IB writes it, `TIMESTAMP` without a zone —, `settle_date` — IB's
`SettleDateTarget` —, `buy_sell`, `quantity`, `trade_price`, `ib_commission`, `ib_commission_currency`, `net_cash`,
`transaction_type`), `flex_cash_transaction` (dividends, tax withheld, Other Fees and their cancellations:
`ib_transaction_id` `UNIQUE`, `transaction_type`, `con_id` and `symbol` — `NULL` for a fee —, `currency`, `amount`,
`transaction_time`, `settle_date`, `description`) and `flex_report` (the downloads' log: `from_date` / `to_date` as IB wrote
them, `downloaded_at`, the two counts). Amounts are `NUMERIC` without a limit on their digits — the tax is computed from
them to the agora, and no value of IB's may be rounded or refused —, IB's text is `TEXT`; no account number. Their
entities and repositories live in the `tax` package (below). `V17__exchange_rates.sql` (CAPITAL_GAINS_TAX_TODO.md session
2, 2026-11-15) added `exchange_rate` (`currency` `VARCHAR(3)`, `rate_date`, `rate` `NUMERIC(12,6)` — shekels for one unit,
the Bank of Israel's up to 3 decimals —, `UNIQUE (currency, rate_date)` with a generated `id`, like `daily_close`): the
Bank of Israel's representative rates, one unbroken stretch per currency, a row never replaced. Its entity and repository
live in the `exchangerates` package (below). `V18__flex_corporate_actions_and_ib_fifo_pnl.sql` (CAPITAL_GAINS_TAX_TODO.md
session 3.0, decision 15, 2026-11-15; on the real database since that day, after `portfolioboss-2026-11-15.sql.gz`, 20 of
20 tables equal) added `flex_corporate_action` (one row per row of an action, as IB wrote it: `ib_transaction_id`
`UNIQUE`, `ib_action_id` — the rows of one action share it —, `action_type` — `RS`, `FS`, … —, `con_id`, `symbol`,
`asset_category`, `action_time`, `quantity` with IB's sign, `proceeds`, `amount`, `description`), `flex_report
.corporate_action_count` (`DEFAULT 0` for the logs before it) and `flex_trade.fifo_pnl_realized` (IB's own FIFO gain of
the execution, `NULL` for a row stored before the field was in the query, until a download of its days replaces it). Its
entity and repository live in the `tax` package too. `V19__tax_confirmation.sql` (CAPITAL_GAINS_TAX_TODO.md session 4,
decision 7, 2026-11-16; on the real database since that day, after `portfolioboss-2026-11-16.sql.gz`, 21 of 21 tables
equal) added `tax_confirmation` (`settlement_day` `DATE` `UNIQUE` — one confirmation for a day, as Phoenix nets a day into
one entry —, `tax_amount` `NUMERIC(20,2)` — shekels to the agora, positive tax to pay, negative a shield —, `confirmed_at` —
when confirmed or last corrected —, `note` `VARCHAR(500)`): only what the user entered; the calculated amount is never
stored. Its entity and repository live in the `tax` package too. `V20__stock_splits.sql` (STOCK_SPLITS_TODO.md session 1,
2026-11-22; on the real database since that day, after `portfolioboss-2026-11-22.sql.gz`, 22 of 22 tables equal) added
`stock_split` (`ib_action_id` `UNIQUE` — a split stored once, whatever number of reports bring it —, `symbol`,
`con_id_before_the_split` / `con_id_after_the_split` — equal for a split in the same contract —, `split_time` — IB's,
New York's time —, `shares_before_the_split` / `shares_after_the_split` — IB's "SPLIT 4 FOR 1" as 1 and 4, two whole
numbers since 1 for 3 has no exact decimal, each `CHECK > 0` —, `stored_at`): written only by
`sync.StockSplitDetectionService`, never changed. `StockSplitEntity` and `StockSplitRepository` (its default method
`storedStockSplits()`, a `calculation.splits.StoredStockSplits`) live in `db/splits`. `V21__stock_lists.sql` (the
Recommendations lists from Finviz, 2026-11-26) added `stock_lists_download` (`StockListsDownloadEntity`: `source` — "Finviz" —, `downloaded_at`,
`closes_read_at` — when the daily closes of its stocks were last read, `NULL` before the first reading —; every download
kept, saved with its stocks, `cascade = PERSIST`) and `listed_stock` (`ListedStockEntity`: `download_id`,
`recommendation_list` — `model.recommendations.RecommendationList` by name —, `symbol` as IB writes it, `con_id` — `NULL`
until TWS finds the symbol's contract, taken from an earlier download when it was found before —, `figures` — `JSONB`, the
`model.recommendations.ScreenedStock` —; `UNIQUE (download_id, recommendation_list, symbol)`, an index on `symbol`). **No
order is stored**: the app sorts each list itself, from the figures (the user's call) — on the download, before storing
(only the first 40 are), and again on every read, so a rule changed since applies to a stored list. V21 also renamed
`stock.finnhub_data` and `stock_analysis.finnhub_stock` to `company_figures` (their entities' `companyFigures()`): Finviz
fills them first since. Both entities and their repositories (`StockListsDownloadRepository
.findFirstByOrderByDownloadedAtDesc`, `ListedStockRepository.knownConIdBySymbol` — empty without a query for no symbol)
live in `db/recommendationlists`. `V22__listed_stock_place_among_the_recommendations.sql` (2026-11-29) added
`listed_stock.place_among_the_recommendations` (`INTEGER`, `CHECK` 1–3, `NULL` when not recommended — `INTEGER`, not
`SMALLINT`: Hibernate checks the type against the `Integer` field) and `stock_lists_download.stock_count_in_each_screen`
(`JSONB` by the list's name, `{"SLOW_GROWTH": 453, …}`: how many the screen passed before the cut to 40; read through
`stockCountInTheScreen(list)`). The recommendations are picked at the download and stored with it, so that the
measurement compares what was recommended that day with how it did. `V23__stock_analysis_of_a_listed_stock.sql`
(2026-11-29) added `stock_analysis.listed_stock_id` and made the table's rule exactly one of `holding_id` /
`scan_candidate_id` / `listed_stock_id` (`stock_analysis_of_exactly_one_stock`, in place of V10's unnamed
`stock_analysis_check`); `StockAnalysisEntity` has a constructor of a `ListedStockEntity`'s beside the holding's (the
scanned stock's went on 2026-12-01), and
`StockAnalysisRepository.findLatestOfEveryListedSymbol(symbols)` finds each symbol's latest from any download.
`V24__alert_became_a_recommendation.sql` (2026-11-30) deletes the `ENTERED_SHORT_LIST` rows of `alert` and `alert_setting`:
the kind is gone (its rule with it), and a stored name the enum no longer has can't be read; tried on a scratch copy of
the 2026-11-29 backup (62 → 59 alerts, 9 → 8 settings, every other table equal). **V21–V24 are on the real database
since 2026-11-30's first `./run.sh` with the token** (after `portfolioboss-2026-11-30.sql.gz`).
`V25__followed_stocks.sql` (2026-12-03, the Finviz plan's session 5) added `followed_stock` (`FollowedStockEntity`:
`symbol` `UNIQUE` — kept by its symbol, as IB writes it, so the star stays when the stock leaves the lists —, `con_id` —
`NULL` until TWS finds it —, `followed_at`, `price_at_the_star` — `DOUBLE PRECISION`, a price from IB or the screen, `NULL`
only when it had none —, `figures` — `JSONB`, the latest `ScreenedStock` row: the download's while in the lists, its own
request's after —, `figures_downloaded_at`, `next_earnings_date` — `JSONB`, a `sources.EarningsDate`, `NULL` when none is
known — and `refreshed_at` — once a trading day, `NULL` before the first time). One row per stock, deleted when the star
is removed; `changeConId`, `changeFigures` and `markRefreshed` are the sync's, the constructor the star's. The entity and
`FollowedStockRepository` (`findAllByOrderByFollowedAtDesc`, `existsBySymbol`) live in `db/followedstocks`; for it
`ListedStockRepository` gained `latestRowBySymbol(symbols)` (each symbol's newest row in any download, by
`listed_stock.id`: a followed stock out of the lists keeps that row's id — its Analyze runs on it — and its analysis) and
`findByDownloadIdAndSymbolIn` (the refresh's rows of the latest download), and `ListedStockEntity` `downloadedAt()`.
**V25 is on the real database since 2026-12-03** (a `./run.sh 7599` meant for the demo, after
`portfolioboss-2026-12-03.sql.gz`, 25 of 25 tables equal).
`HoldingRepository`
(also `findByStatusOrderById`, the open holdings an analysis of everything runs on), `TradeRepository`,
`ManualPositionRepository`, `InvestorRepository` (`findAllByOrderById` with the cash movements in the same query, and the
default method `accountOwner()`), `InvestorCashMovementRepository`, `AccountStateRepository`, `DailyCloseRepository`
(`findByConIdInOrderByConIdAscBarDateAsc`, its default method `dailyClosesByConId` — the same closes grouped by contract —,
`dailyClosesWithSpy(conIds)` — the same with SPY's added, as a `calculation.DailyClosesWithSpy` (`closesOf(conId)`,
`momentumOf(conId)`), what both read services and the alerts use (2026-11-11: the line that measured a stock's momentum
against SPY was written twice, and the alerts would have been a third) —, and `deleteForContracts` — a hand-written `@Modifying @Query` bulk `DELETE`,
because a derived `deleteBy…` loads every row and deletes them one at a time), `StockAnalysisRepository`
(`findLatestOfEveryHolding` — PostgreSQL's own `DISTINCT ON (holding_id)` in a `nativeQuery`, with `WHERE holding_id IS
NOT NULL`: `DISTINCT ON` would keep one of the other stocks' rows — a listed stock's, an old scanned stock's — as if it
were a holding's —, and `findLatestOfEveryListedSymbol(symbols)`), `AnalystPriceTargetRepository` (`findByConIdIn`, its default method
`analystPriceTargetsByConId` — empty for no contract —, and `deleteForContracts`, like the closes') and `StockRepository`
(`findByConIdIn`, its default method `stocksByConId` — the rows, so that the read has `StockEntity.fetchedAt()` too —,
`deleteForContracts`) are the repositories.
Things that are easy to break:
- Flyway runs the migrations at startup, and a migration that has run is never edited (Flyway checks its
  checksum): a schema change is a new `V26__….sql`.
- `db.JsonColumnMapper` (named in `application.properties`, `hibernate.type.json_format_mapper`) is how Hibernate writes
  and reads a `JSONB` column: the newer Jackson, the API's, with its own defaults. Left to itself Hibernate picked the
  older Jackson the Anthropic SDK brings and stored a date as `[2026, 10, 5]`; now it is `"2026-10-05"`. It wraps
  Hibernate's own `Jackson3JsonFormatMapper`, which is `final`.
- A daily close IB sends twice for the same date is stored once (the later value): a duplicate would break
  `daily_close`'s `UNIQUE` constraint and, with it, the whole sync — which exits the app.
- `ddl-auto=validate` makes Hibernate check the entities against the tables at startup and change nothing;
  never set it to `update` or `create`.
- Figures from IB are `DOUBLE PRECISION` columns under `Double` fields; amounts typed in by hand
  (`trade.quantity`, `price`, `commission`) are `NUMERIC` under `BigDecimal`. A `NUMERIC` column under a `Double` field
  fails validation at startup (tried).
- `HoldingEntity` (a stored row), `ib.Holding` (one IB reading) and `HoldingResponse` (what the UI gets)
  are three different things on purpose — `HoldingEntity.toIbHolding()` rebuilds a `Holding` from the stored
  row (`NULL` → `NaN`) so the derived math is never duplicated outside `Holding`.
- `scripts/backup-db.sh` dumps the database to `~/PortfolioBossBackups`, outside the repo.
- `./run.sh` applies a new migration before it knows whether TWS answers, so a run outside trading hours applies it too:
  back up before **any** `./run.sh` that brings a migration, not only before the one meant to sync (2026-11-04, V13).
- Database tests (`PortfolioSyncServiceTest`, `PortfolioReadServiceTest`, `HoldingWriteServiceTest`,
  `ManualPositionWriteServiceTest`, `InvestorWriteServiceTest`, `StockAnalysisRepositoryTest`, `AnalysisServiceTest`,
  `SyncServiceTest`,
  `alerts.AlertServiceTest`, `tax.FlexReportStorageServiceTest`, `tax.FlexDownloadServiceTest`,
  `tax.SettlementDayRatesServiceTest`, `tax.CapitalGainsTaxServiceTest`, `tax.TaxConfirmationServiceTest`,
  `tax.TaxesReadServiceTest`, `exchangerates.ExchangeRateDownloadServiceTest`, `sync.StockSplitDetectionServiceTest`,
  `recommendationlists.RecommendationListsDownloadServiceTest`, `RecommendationListsReadServiceTest`,
  `recommendations.ListedStockAnalysisServiceTest`, `followedstocks.FollowedStocksSyncServiceTest`,
  `api.followedstocks.FollowedStockWriteServiceTest`)
  are `@DataJpaTest`s
  against the real `portfolioboss_test` (see Build & run) — never PostgreSQL is mocked out.
- A migration that moves real data (V3, V4, and V24, which deletes rows) is tried first on a scratch database holding a
  copy of the real one, and
  `scripts/backup-db.sh` runs before the `./run.sh` that applies it (for V4 the backup was also restored into a scratch
  database and compared table by table first). One that only adds a table or a column (V5, V6, V7, V9, V10, V11, V12,
  V13, V14, V15, V16, V17, V18, V19, V20, V21 — whose two renamed columns keep their data —, V22, V23, V25) or
  a constraint (V8, after counting the rows it would refuse: none; V10's, which every stored row met; V23's) still gets the
  backup first, checked for the same row counts as the database (V12's: each table's `COPY` rows in the dump against a
  `count(*)`, 12 of 12 equal, 2026-10-29). `backup-db.sh` names a backup by the day, so a second backup
  the same day overwrites the first: rename the earlier one first (2026-10-27: `…-before-V10.sql.gz`). A live check that writes test data (a made-up investor) runs against a
  scratch copy too, pointed at with `SPRING_DATASOURCE_URL`: there is no way to delete an investor.
