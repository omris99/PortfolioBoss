---
name: commit
description: Stage and commit PortfolioBoss changes with a clear, descriptive commit message. No Co-Authored-By footer.
allowed-tools: Bash(git add *), Bash(git commit *), Bash(git status), Bash(git diff *)
---

# PortfolioBoss Commit Skill

Stage and commit the current changes.

## Process

1. Run `git status` to see all modified/untracked files
2. Run `git diff --stat` to understand what changed
3. Stage only relevant source files (never build output or local config — see Rules)
4. Write a clear commit message — see format below
5. Commit with `git commit -m`

## Commit Message Format

```
<type>(<scope>): <short description>

<body — what changed and why, in plain language. Multiple lines OK.>
```

**Types:** `feat`, `fix`, `refactor`, `docs`, `chore`

**Scopes.** The scope is optional — omit it for changes that span the whole project
(`docs: ...`, `chore: ...`). Never invent a scope that isn't on this list; if nothing
fits, leave it out.

*In the code today (Milestone 1: Maven + Spring Boot, PostgreSQL, sync at connection — with each holding's sector and
industry from IB's contract details, its Dow Jones target and Finnhub's figures, served with its risk signs as the
company info a listed stock has too, and shown in the Positions table and the holding drawer —, derived
buy/sell dates, write endpoints for the trades, the UI that shows the positions and enters the trades, the
reconciliation warnings, the closed positions — commissions, average cost, and manual positions with their own
trades — several investors sharing the account, with their deposits, the momentum score from IB's daily closes, and the
stock analysis — Tavily's searches (kept with each analysis), Claude's extraction, the consensus, the analysts' trend
from price-target moves and the colored dot — behind `POST /api/analysis` and in the UI's Signal column, a holding
drawer's "Analysts & news" tab and the Analyze buttons — the UI's light redesign: four pages, a drawer per holding
and per closed position, a Columns menu, forms in modals —, worked out in the UI only, the Overview's weight graphs
by sector and by holding with the cash, and the drawer's target-weight calculator, with the new average after a
purchase and a purchase for an amount, and the Averaging calculator page, which plans such purchases for several
holdings at once against the cash — the analysts' target from Dow Jones's headlines, the median of the firms' targets —
Sync now, the startup's reading on demand (`POST /api/syncs`) — the
alerts: checked on every sync, a bell in the top bar and a settings drawer behind its ⚙ — and the capital gains tax's
first part: IB's Flex reports, downloaded on every sync and stored — its second: the Bank of Israel's dollar rates of
the settlement days — and its third: the tax itself, FIFO, the taxable gain, each year's balance and the corporate
actions, worked out from what is stored and printed after every sync — and its fourth: the confirmations of what
Phoenix recorded, and the Taxes page's endpoints under `/api/taxes` — and its fifth: the Taxes page itself, each day's
status and the FIFO-against-average-cost flag worked out in Java — and the stock splits: found in the Flex reports and
stored once by the sync, a holding's trades typed in translated through them on every read, the tax's Flex trades too,
and shown in a holding's trades — the split's line, a translated trade with what was typed under it, the trade form's
note — and the UI's polish of its small details (UI_POLISH_TODO.md): the top bar, dates dd/mm/yyyy, words in place of
tags, motion and the first load's skeletons, the alerts panel in two groups and its settings drawer, one way to explain
on hover in place of the browser's tooltip, on a demo database — and the Recommendations page's move to Finviz, built
before the subscription: a socket per kind of data, the company figures from Finviz first and Finnhub after it, Finviz's
client, CSV reader and three screens, and the three lists downloaded once a trading day with their stocks' contracts
found by symbol in TWS and their closes read once a trading day — then, once subscribed: the next report always
Finnhub's, each list sorted by the user's rules and cut to its first 40, up to three recommendations per list picked at
the download and stored, `GET /api/recommendation-lists` with the rules in words written in Java, the paid analysis of a
listed stock (`POST /api/recommendation-lists/analysis`), the alert "Became a recommendation", and the new page with a
drawer per stock by its symbol — then the old page deleted, its UI on 2026-11-30 and its Java with the scan for hot
stocks in the sync on 2026-12-01 (its tables kept as history), a symbol without a contract asked for on every sync, and
the contract details waited for while IB keeps answering — and the analysis's news through a socket of its own, Finviz's
headlines of a stock first and Tavily's search after them, a month of it — and the star: a stock of the Recommendations
page followed, kept up to date like a holding in the lists or not, with its alerts and a card of its own, Following):*

| Scope | Covers |
|---|---|
| `ib` | `IbGateway`, `PortfolioWrapper`, `RequestBatch` (since 2026-12-01 also its wait while IB keeps answering, `awaitWhileIbKeepsAnswering`), `TwsReader` (the one class that connects to TWS: the startup's reading and Sync now's), `TwsPortfolioRunner` (the startup: a sync through `sync.SyncService`, then the UI) — socket, reader loop, EWrapper callbacks (the portfolio's, the contract details' — by contract id, and since 2026-11-26 by symbol —, Dow Jones's headlines' and the daily closes', asked in rounds of 50) — `NewsHeadlinePaging` and `PriceTargetHeadlineReader` (the headlines page by page, and the targets in them), and what IB reports, as records (`Holding`, `PortfolioSnapshot`, `DailyClose`, `Benchmark`, `StockContractDetails`, `NewsHeadline`, `AnalystPriceTarget`, `TwsReading`); the old page's scan (`HotStockScan`, `ScanRow`, `ScanCandidate`, `Scan`, `ScanReading`) was deleted on 2026-12-01 |
| `report` | the console snapshot report and its formatting |
| `api` | the local Spring MVC API, which always reads from the database: `PortfolioController` + `PortfolioReadService` (`GET /api/portfolio`, which the service puts together), `HoldingWriteController` + `HoldingWriteService` (trade writes; the sector is IB's since 2026-11-05), `ManualPositionWriteController` + `ManualPositionWriteService` (manual positions and their trades), `InvestorWriteController` + `InvestorWriteService` (investors and their deposits/withdrawals), `AnalysisController` + `AnalysisService` (`POST /api/analysis`: runs the holdings' analysis and stores it), since 2026-11-29 `RecommendationListsController` + `RecommendationListsReadService` (`GET /api/recommendation-lists`), `ListedStockAnalysisController` + `recommendations.ListedStockAnalysisService` (`POST /api/recommendation-lists/analysis`) and `OpenHoldingsBesideTheStocks` (who holds a stock, the holdings it moves with), `SyncController` + `sync.SyncService` (since 2026-11-11: the sync from TWS, the startup's and Sync now's `POST /api/syncs`; it publishes `PortfolioSyncedEvent`, then downloads the Flex reports and the rates and prints the capital gains tax), `ApiErrorHandler` (also TWS's 409 / 503), and the `api/request/` and `api/response/` records; the old Recommendations page's endpoints (`GET /api/recommendations`, `POST /api/recommendations/analysis`, `POST /api/scans`) were deleted on 2026-12-01 |
| `alerts` | `portfolioboss.alerts` (since 2026-11-11) — the whole feature in one package: `AlertType`, `ThresholdUnit`, `AlertKey`, `AlertCondition`, `AlertSetting(s)`, the rules (`HoldingAlertsCalculator`, `AlertChangesCalculator`), the `alert` and `alert_setting` tables (`AlertEntity`, `AlertSettingEntity` + repositories), `AlertService`, `AlertsAfterSync` (checks after every sync), `AlertController` (`GET /api/alerts`, `POST /api/alerts/seen`, `PUT /api/alerts/settings`), and its `request/` and `response/` records; since 2026-11-25 `AlertGroup` and `AlertGroupCalculator` (the bell panel's two groups); since 2026-12-03 `StockAlertsCalculator` (the rules any stock has, which the holding's and the followed stock's calculators share) and the kind `DOWN_SINCE_THE_STAR` |
| `tax` | `portfolioboss.tax` (since 2026-11-15, CAPITAL_GAINS_TAX_TODO.md) — the capital gains tax in one package, under `api`: so far IB's Flex reports — `FlexClient` (IB's Flex Web Service, `FLEX_TOKEN` / `FLEX_QUERY_ID` from `config/local.env`), `FlexReportReader` and the records of a report (`FlexReport`, `FlexReportPeriod`, `FlexReportTrade`, `FlexReportCashTransaction`, `FlexReportRequestStatus`), `FlexDownloadSchedule` (which periods are due, weekdays only), the `flex_trade`, `flex_cash_transaction` and `flex_report` tables (`FlexTradeEntity`, `FlexCashTransactionEntity`, `FlexReportEntity` + repositories), `FlexReportStorageService` and `FlexDownloadService` (called by `api.SyncService` on every sync); since session 2 also which settlement days need an exchange rate — `SettlementDayRatesService` (called by `api.SyncService` after the Flex reports) and `UsSettlementDayEstimate` (a typed trade's settlement day); since session 3 the corporate actions (`FlexReportCorporateAction`, the `flex_corporate_action` table — `FlexCorporateActionEntity` + repository) and the tax itself — `TaxCalculationTrade`, `TradesOfOneStock`, `FlexTradesAfterTheSplits` (`SplitAdjustedFlexTrades` until 2026-11-22), `SplitsInFlexCorporateActions` / `SplitNotUnderstood` / `WhySplitNotUnderstood` (which corporate actions are splits), `TypedTradeSettlementDays`, `FifoSalesCalculator` / `FifoSale` / `SharesSoldFromOneBuy`, `TaxableGainOfSharesFromOneBuy`, `SaleTaxableGain` / `SaleNotComputedReason`, `TaxDeductibleExpense`, `SettlementDayEntry`, `TaxYearCalculator` / `MonthlySettlement`, `CapitalGainsTaxCalculator`, `OurFifoAgainstIbsFifo`, `CapitalGainsTaxService` (called by `api.SyncService` after the rates) with `CapitalGainsTaxOfTheAccountAndInvestors` / `InvestorCapitalGainsTax`, and `CapitalGainsTaxConsoleLines`; since session 4 the year's balance as a record of its own (`TaxYearBalance`), the confirmations — `TaxConfirmation`, `SettlementDayWithItsConfirmation`, `TaxYearWithItsConfirmations`, `AccountTaxWithItsConfirmations`, the `tax_confirmation` table (`TaxConfirmationEntity` + repository), `TaxConfirmationService` — and the page's endpoints, `TaxesReadService` + `TaxController` (`GET /api/taxes`, `POST` / `PUT` / `DELETE /api/taxes/confirmations`), with its `request/` and `response/` records; since session 5 `SettlementDayStatus` (each day's state, for the Taxes page) |
| `exchangerates` | `portfolioboss.exchangerates` (since 2026-11-15, CAPITAL_GAINS_TAX_TODO.md session 2) — the Bank of Israel's representative rates, under `tax`: `BankOfIsraelClient` (its public SDMX service, no key) and `BankOfIsraelRatesReader` (its CSV) with `BankOfIsraelRate`, `ExchangeRateDownloadPeriod`, `ExchangeRateDownloadSchedule` (only the days really missing), the `exchange_rate` table (`ExchangeRateEntity` + `ExchangeRateRepository`), `ExchangeRates` (which rate a settlement day takes) and `ExchangeRateDownloadService` |
| `ai` | `portfolioboss.ai` — `AiKeys` (the two API keys from `config/local.env`), `TavilyClient` + `StockSearches` (the four searches and what is kept with an analysis; `SearchResult` / `SearchResults` moved to `sources` on 2026-12-02), `TavilyNews` (since 2026-12-02: Tavily's news search as the news socket's second source), `StockAnalyzer` + `StockToAnalyze` / `ClaudeReply` (the call to Claude), `StockAnalysisPipeline` + `StockAnalysisOutcome` / `StockAnalysisRun` (the month's news from the news socket, then Tavily's searches about the analysts, then Claude, every stock at once — shared by both Analyze runs), and the shape of Claude's answer (`StockAnalysisResult`, `SourceConsensus`, `RatingCounts`, `AnalystAction`, `Headline`, `MoveReason`, `NewsEvent`, `AnalystRating`, `AnalystActionType`, `Sentiment`, `NewsEventType`, `EventMagnitude`), which is also its JSON schema |
| `sources` | `portfolioboss.sources` (since 2026-11-26, in place of `stocks`) — the sockets of the data that has more than one source and the records they share (`DataSource`, `StockDataSource`, `CompanyFiguresSource`, `SourcesInOrder`, `Stock`, `EarningsDate`, `CompanyFacts`; since 2026-12-02 the news socket, `NewsSource`, with `SearchResult` / `SearchResults` — the results a source of web text gives, and the symbol filter), and a folder per source: `sources/finviz` (`FinvizClient` with `FINVIZ_TOKEN` from `config/local.env` — a screen's export and, since 2026-12-02, a stock's news —, `FinvizCsvLines` / `FinvizCsvLine` — the CSV in lines, both readers' —, `FinvizScreenerReader` + `FinvizColumn` + `FinvizStock`, `FinvizCompanyFigures`, `FinvizScreen` with its `FinvizFilter`s — each filter's words beside its code —, `FinvizScreens`, and `FinvizNews` + `FinvizNewsReader` + `FinvizNewsItem` — the news socket's first source) and `sources/finnhub` (`FinnhubClient` with `FINNHUB_API_KEY`, `FinnhubCompanyFigures`, `NextEarningsDateFromFinnhub` — the next report of a stock Finviz answered for) |
| `recommendationlists` | `portfolioboss.recommendationlists` (since 2026-11-26) — the Recommendations page's three lists from Finviz, under `sync`: `RecommendationListsDownloadService` (the download once a trading day — sorted, cut to 40 and picked from before it is stored —, what TWS is asked for them, what it found), `ListedStocksToRead`, `FinvizScreenOfTheList` (which screen each list is) and, since 2026-12-03, `ScreenedStockFromFinviz` (a Finviz row under IB's symbol, the followed stocks' too); their tables are in `db/recommendationlists` (`StockListsDownloadEntity`, `ListedStockEntity` + repositories, scope `db`) |
| `followedstocks` | the stocks followed with a star (since 2026-12-03), a `followedstocks` folder in each layer it touches: the flow `portfolioboss.followedstocks` (`FollowedStocksSyncService` — the refresh once a trading day, what TWS is asked for them, the contracts found — and `FollowedStocksToRead`, under `sync`), `api/followedstocks` (`FollowedStockController` + `FollowedStockWriteService`: `POST /api/followed-stocks`, `DELETE /api/followed-stocks/{id}`, with its `request/` and `response/`), `db/followedstocks` (the `followed_stock` table, V25: `FollowedStockEntity` + `FollowedStockRepository`), `calculation/followedstocks` (`ChangeSinceTheStar`), and `calculation/alerts`' `FollowedStockAlertsCalculator`; the UI's star and Following card take the scope `ui` |
| `db` | `portfolioboss.db` (entities, repositories, `PortfolioSyncService`, the sync at connection, `JsonColumnMapper` for the `JSONB` column; since 2026-11-22 `db/splits` — the `stock_split` table, `StockSplitEntity` + `StockSplitRepository` — and `sync.StockSplitDetectionService`, which stores each new split of the Flex reports once; since 2026-11-26 `db/recommendationlists` — the `stock_lists_download` and `listed_stock` tables), the Flyway migrations in `src/main/resources/db/migration/`, `scripts/backup-db.sh` |
| `model` | `portfolioboss.model` (since 2026-10-09) — the values the whole app shares, with no computation: the enums stored by name (`TradeSide`, `HoldingStatus`, `CashMovementType`), the warnings (`HoldingWarning`, `HoldingWarningType`, `InvestorWarning`, `InvestorWarningType`), the labels (`MomentumLabel`, `AnalystTrend`, `HoldingSignal`, `RiskSign`), `AnalystConsensus`, and since 2026-11-26 the Recommendations lists' `RecommendationList` and `ScreenedStock`, since 2026-11-30 their rules in words, `RuleInWords` and `RecommendationCheck` |
| `calculation` | `portfolioboss.calculation` (until 2026-10-08 the scopes `domain` and `model`; since 2026-10-09 only what computes) — `HoldingHistory`, `ClosedPosition`, `TradeFact`, `PositionTrades`, `InvestorPart`, `CashMovementFact`, `InvestorSummary`, `InvestorSummaryCalculator`, `Momentum`, `ConsensusCalculator`, `AnalystTrendCalculator`, `SignalCalculator`, `ReturnsCorrelation`, `TradingDaySchedule` (`ScanSchedule` until 2026-12-01), `AnalystTargetCalculator`, `RiskSignsCalculator`, `OrderCommission`, `DailyClosesWithSpy`, `PortfolioWeightsCalculator` (both 2026-11-11), and since 2026-11-22 the splits' `calculation/splits` — `StockSplit`, `StoredStockSplits`, `TradesAfterTheSplits` (a holding's typed trades translated through its splits), and since 2026-11-29 the Recommendations lists' `RecommendationListSorter`, `RecommendationListPicker` and `UpsideToTheAnalystsTarget` (each list's order, its recommendations, Finviz's target against the price): derived dates, closed positions and realized P&L, reconciliation warnings, each investor's cash and profit, the momentum score and the year's figures, the analysts' consensus and trend and the dot, the correlations, what is due once a trading day, the analysts' target from Dow Jones, the risk signs and the timing note (a holding's and a listed stock's), the default commission, a stock's momentum against SPY from the stored closes, a holding's share of the whole account — no Spring, no database |
| `exceptions` | `portfolioboss.exceptions` (since 2026-10-26) — the app's own exceptions (`TwsUnavailableException`, `TwsBusyException`, `FlexReportUnavailableException`, `ExchangeRatesUnavailableException`, `ListedStockNotFoundException`, …) |
| `ui` | the React app in `ui/` (with its Vite/Tailwind/TypeScript config) — its pages, the Recommendations page's pieces in `components/recommendationLists/` (`components/recommendations/` until 2026-11-30), the Averaging calculator's in `components/averagingCalculator/`, the alerts bell, its panel and settings drawer in `components/alerts/`, the Taxes page's in `components/taxes/`, the stock splits' in `components/stockSplits/`, the top bar's in `components/topBar/`, the first load's skeleton bars in `components/firstLoad/`, the motion's hook in `hooks/animation/`, and what a holding and a listed stock both show in `components/companyInfo/` and `components/AnalystTarget.tsx` — and `UiLauncher`, which starts it and opens the browser |
| `config` | `run.sh`, `pom.xml`, `application.properties`, build setup, `.claude/`, tooling (`scripts/demo/` is git-ignored: the demo database's script and data and the Playwright tools stay on this machine) |

Tests (`src/test/`) take the scope of the code they cover.

*Planned — add as each milestone lands (see [TODO.md](../../../implementation-plans/TODO.md)):*

| Scope | Arrives |
|---|---|
| `analytics` | M3 — correlated clusters, TWR, SPY benchmark (the weight of each holding and sector is already in the UI, scope `ui`) |
| `averaging` | M3 — the averaging-down calculator's verdict ladder (its weight part and the new average after a purchase — the drawer's Weight tab — and the Averaging calculator page are in the UI, scope `ui`) |
| `journal` | M4 — decision journal |

**Examples:**
- `feat(ui): add a Company tab to the holding drawer`
- `fix(ib): unsubscribe from account updates before disconnecting`
- `refactor(report): extract money formatting out of PortfolioWrapper`
- `docs: add CLAUDE.md project guide`

## Rules

- **Always** show the drafted commit message to the user and wait for approval before running `git commit`
- **Never** add `Co-Authored-By:`, `Generated with`, or any trailer lines to the commit message
- **Never** commit `out/`, `target/`, `*.class`, `ui/node_modules/`, `ui/dist/`, `ui/dev-server.log`,
  `scripts/demo/` (git-ignored, his choice), `config/local.env`, or `.claude/settings.local.json` unless the user explicitly asks
- **Never** commit a screenshot, a recording or anything else showing the real portfolio; the demo's come from
  `portfolioboss_demo` only, and a `.docx` at the repo root is his own draft — ask before staging it
- Keep the subject line under 72 characters
- The body should explain *what* and *why*, not restate the diff line by line
- This project is **read-only toward IB by design** — a commit that adds `placeOrder`, `cancelOrder`, any
  order-related callback, an API endpoint that writes anything other than PortfolioBoss's own data (the hand-entered
  trades, manual positions, investors and their deposits, the stock analyses, a sync —
  with the Flex reports, the exchange rates and the Recommendations lists it downloads, the followed stocks' rows it
  refreshes, and the splits it stores —, the alerts with their settings, the stars of the followed stocks, and the tax
  confirmations), a sync that rewrites the trades typed in (a split translates them on every
  read instead),
  CORS configuration, a
  write endpoint that accepts something other than JSON, binding beyond localhost, a second place that connects to TWS
  besides `ib.TwsReader`, or sending a quantity, a cost, an investor or the account number to Tavily or Claude — or
  anything but a symbol to Finnhub, or anything but the token, a screen's filters and order and symbols to Finviz, or
  anything but the token, the query's number and two dates to IB's Flex Web Service, or printing an address
  `FlexClient` or `FinvizClient` called (the token is in it), or anything but a currency's series and two dates to the
  Bank of Israel — is a signal something is wrong; flag it
  instead of committing
- If `$ARGUMENTS` is provided, use it as the commit message (skip analysis)

## Arguments

If the user passes arguments after `/commit`, treat them as the full commit message and skip drafting.
