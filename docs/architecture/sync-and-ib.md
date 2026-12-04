# Architecture: the flow, the sync, TWS and IB

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

One flow, a few classes. The whole platform rests on a single IB call, `reqAccountUpdates`, which is
what delivers real quantity and **average cost** from the broker.

```
Main (Spring Boot: brings the web server up, then Spring runs the runner)
  └──> TwsPortfolioRunner ──> sync.SyncService.syncAtStartup() (the same sync as Sync now's syncNow())
        ├──first──> recommendationlists.RecommendationListsDownloadService ──once a trading day──> sources.finviz
        │            .FinvizScreens ──HTTPS──> Finviz (the three screens) ── sorted, cut to 40 and picked from
        │            (calculation/recommendations: RecommendationListSorter, RecommendationListPicker) ──writes──>
        │            Postgres (stock_lists_download · listed_stock, the picks with their place), then says what TWS is
        │            asked for them: the symbols without a contract (every sync), the closes (once a trading day)
        ├──then──> followedstocks.FollowedStocksSyncService.refreshWhenDue ──once a trading day──> each followed stock's
        │            row: the day's download's while in the lists, else FinvizScreens.stocksOf(symbols) ──HTTPS──>
        │            Finviz (one t= request for those that left them), and NextEarningsDateFromFinnhub ──> Finnhub
        │            ──writes──> Postgres (followed_stock), then says what TWS is asked for them on every sync: the
        │            symbols without a contract, the contracts known — their closes and Dow Jones targets
        │   SyncService ──then──> TwsReader (the one place that connects; one reading at a time)
        │        TwsReader ──> IbGateway ──owns──> PortfolioWrapper ──> Holding (+conId), PortfolioSnapshot,
        │                      (socket + reader loop)  (EWrapper callbacks,  the holdings' contract details and the
        │                                               RequestBatches)       analysts' price targets in their Dow
        │                                                                     Jones headlines (and the followed
        │                                                                     stocks'), the lists' and the followed
        │                                                                     stocks' contracts found by symbol,
        │                                                                     DailyClose (a year per holding, SPY,
        │                                                                     listed and followed stock)
        ├──after TWS, asks──> sources.SourcesInOrder (company figures) ──@Order(1)──> FinvizCompanyFigures ──HTTPS──>
        │                     Finviz (every holding in USD, one request) ──@Order(2), for the rest──> FinnhubCompanyFigures
        │                     ──> FinnhubClient ──HTTPS──> Finnhub (one stock at a time, the symbol only), then
        │                     finnhub.NextEarningsDateFromFinnhub: Finnhub's next report of every stock Finviz answered
        ├──syncs──> PortfolioSyncService ──writes──> Postgres (holding · trade · account_state · daily_close ·
        │                                                      analyst_price_target · stock)
        ├──then──> RecommendationListsDownloadService.storeContractsFound (listed_stock.con_id, closes_read_at)
        ├──then──> FollowedStocksSyncService.storeContractsFound (followed_stock.con_id)
        ├──publishes PortfolioSyncedEvent──> alerts.AlertsAfterSync ──> AlertService.checkAlerts() (alert rows) — after
        │            the lists' contracts, so a stock recommended in this sync's download has its alert in this sync
        ├──then──> tax.FlexDownloadService ──> FlexClient ──HTTPS──> IB's Flex Web Service (the days not stored yet)
        │                                  └──> FlexReportStorageService ──writes──> Postgres (flex_trade ·
        │                                                 flex_cash_transaction · flex_corporate_action · flex_report)
        ├──then──> sync.StockSplitDetectionService ──reads── flex_corporate_action · flex_trade
        │            (calculation/tax: SplitsInFlexCorporateActions) ──writes──> Postgres (stock_split: each new split once)
        ├──then──> tax.SettlementDayRatesService (the settlement days in USD: Flex's, and the typed trades' estimated)
        │            └──> exchangerates.ExchangeRateDownloadService ──asks ExchangeRateDownloadSchedule which days are
        │                   missing, then──> BankOfIsraelClient ──HTTPS──> the Bank of Israel (only those days)
        │                   └──writes──> Postgres (exchange_rate)
        ├──then──> tax.CapitalGainsTaxService ──reads── Postgres (flex_* · exchange_rate · holding · trade · investor ·
        │            stock_split) (FlexTradesAfterTheSplits, CapitalGainsTaxCalculator, OurFifoAgainstIbsFifo)
        │            ──prints── [tax] lines
        └──────────> UiLauncher ──starts──> ui/'s `npm run dev`, then opens the browser (the runner, after the sync)

SyncController ──> SyncService.syncNow() ──> TwsReader.readPortfolioUnlessBusy() — the same sync as above, then the
        ▲                                    event; 409 while another reading runs, 503 when TWS can't be read
        └──JSON── POST /api/syncs — only from the top bar's Sync now, then a reload of /api/portfolio

AlertController ──> AlertService ──reads── Postgres (the holdings, closes, stock, analyst_price_target, the latest
        ▲           (calculation/alerts:                  download's recommendations, followed_stock)
        │            HoldingAlertsCalculator,             ──writes── alert, alert_setting
        │            FollowedStockAlertsCalculator — both over StockAlertsCalculator —, AlertChangesCalculator)
        └──JSON── GET /api/alerts, POST /api/alerts/seen, PUT /api/alerts/settings — ui/'s bell and its settings drawer

tax.TaxController ──> TaxesReadService ──> CapitalGainsTaxService (the tax, as above) + tax_confirmation
        ▲             (tax/: AccountTaxWithItsConfirmations, TaxYearWithItsConfirmations, TaxYearBalance;
        │              FlexClient.hasKeys and FlexReportStorageService.lastStoredDate for the page's setup card)
        │         └─> TaxConfirmationService ──writes── tax_confirmation (only a day the calculation has an entry for)
        └──JSON── GET /api/taxes, POST /api/taxes/confirmations, PUT / DELETE /api/taxes/confirmations/{id} — ui/'s
                  Taxes page (session 5): Confirm, the pencil and Confirm the whole month, then a reload

PortfolioController ──reads── PortfolioReadService ──reads── Postgres      (independent of the flow above:
        │                     (builds api/response/*Response              driven by HTTP requests, not by TWS)
        │                      with calculation/HoldingHistory, InvestorSummaryCalculator, Momentum,
        │                      ConsensusCalculator, AnalystTrendCalculator, SignalCalculator,
        │                      AnalystTargetCalculator, RiskSignsCalculator)
        └──JSON──> ui/ (React; the dev server proxies /api to :8080)

RecommendationListsController ──reads── RecommendationListsReadService ──reads── Postgres (the latest download, its
        │                               (each list in its order — RecommendationListSorter —, stocks' closes and
        │                                its rules in words, each stock's checks — RecommendationListPicker,
        │                                FinvizScreenOfTheList —, Momentum, RiskSignsCalculator, OpenHoldingsBesideTheStocks,
        │                                ChangeSinceTheStar)                  each stock's latest analysis by symbol,
        │                                                                     followed_stock)
        └──JSON── GET /api/recommendation-lists ──> ui/'s Recommendations page (since 2026-11-30; the followed stocks
                  since 2026-12-03)

api.followedstocks.FollowedStockController ──writes── FollowedStockWriteService ──writes── Postgres (followed_stock
        ▲                                             (the price at the star: IB's last close, else the screen's)
        └──JSON── POST /api/followed-stocks {listedStockId}, DELETE /api/followed-stocks/{id} — the page's star, then a
                  reload of /api/recommendation-lists

ListedStockAnalysisController ──> recommendations.ListedStockAnalysisService ──> StockAnalysisPipeline (one stock)
        ▲                          └──writes──> Postgres (a stock_analysis row of its listed_stock; nothing on a failure)
        └──JSON── POST /api/recommendation-lists/analysis {listedStockId} — only from the page's Analyze, then a reload

AnalysisController ──> AnalysisService ──> StockAnalysisPipeline ──first, every stock──> sources.SourcesInOrder (news)
        ▲              (keys: ai/AiKeys)    (ai: the news, the        ──@Order(1), in USD──> finviz.FinvizNews ──HTTPS──>
        │                                    searches, then Claude)     Finviz (one stock a request) ──@Order(2), for the
        │                                                               rest──> ai.TavilyNews ──> TavilyClient ──> Tavily
        │                                   ──then per stock, all at once──> TavilyClient (the analysts' three searches)
        │                                                                    StockAnalyzer ──> Claude
        │                      └──writes──> Postgres (stock_analysis rows only, with the search results Claude read;
        │                                             a failed stock writes nothing)
        └──JSON── POST /api/analysis — only from ui/'s Analyze buttons (every open holding, or one), then a reload

HoldingWriteController ──writes── HoldingWriteService ──writes── Postgres  (trade rows only; never IB, never
        ▲  (api/request/*Request, @Valid;                                 a holding row created or deleted,
        │   ApiErrorHandler → ProblemDetail JSON)                         never the sector: IB's)
        └──JSON── ui/'s trade modal (ui/src/lib/apiClient.ts), then a reload of /api/portfolio

ManualPositionWriteController ──writes── ManualPositionWriteService ──writes── Postgres  (manual_position rows and
        ▲                                                                          their trades; never a holding)
        └──JSON── ui/'s Closed page (the new-position modal; a manual position's drawer: details and trades)

InvestorWriteController ──writes── InvestorWriteService ──writes── Postgres  (investor and investor_cash_movement
        ▲                                                                    rows; never the account owner's cash)
        └──JSON── ui/'s Investors page: the cards, their modals (add, rename) and each one's deposits
```

The sync-at-connection lifecycle, which is the part worth knowing:

1. `IbGateway.connect()` opens the socket and starts a **daemon** `ib-reader` thread pumping
   `EReader.processMsgs()` on each signal.
2. IB calls back `managedAccounts` → `PortfolioWrapper` takes the first account and issues
   `reqAccountUpdates(true, account)`.
3. `updatePortfolio` fires once per position, keyed by **`conId`** (IB's stable contract id, not
   `symbol` — two positions can share a symbol); zero-quantity ones are removed as closed-out.
   `updateAccountValue` picks out only `NetLiquidation` and `TotalCashValue`.
4. `accountDownloadEnd` stores a `PortfolioSnapshot` (exposed by `IbGateway.snapshot()`), prints the
   report, **unsubscribes** (`reqAccountUpdates(false, …)` — we want a snapshot, not the ~3-minute
   live updates), and counts down a `CountDownLatch`.
5. `TwsReader.readPortfolio(symbolsToFind, moreConIdsToReadClosesOf, moreConIdsToReadAnalystTargetsOf)` — or Sync
   now's `readPortfolioUnlessBusy(…)`, the same reading (`readEverythingOnOneConnection`) — is blocked on that latch with
   a 15s timeout. With a snapshot, **still connected**: `reqContractDetails` for every holding and every contract of
   `moreConIdsToReadAnalystTargetsOf` — the followed stocks', since 2026-12-03 — (`readContractDetails`; a holding's
   sector and industry, MY_HOLDINGS_TODO.md decision 11 — `holdingContractDetailsOf` keeps only the holdings' for
   `TwsReading` —, and the name every stock's headlines are read with); then half a year of every such stock's Dow Jones
   headlines (`IbGateway.requestNewsHeadlines`: `reqHistoricalNews`, provider `DJ-N`, 300 a page,
   every stock at once, round after round back in time — `ib.NewsHeadlinePaging`, at most 8 rounds of 20s; a stock
   without a company name isn't read) and the analysts' price targets in them (`ib.PriceTargetHeadlineReader`, decision
   14; `TwsReading.analystPriceTargetsByConId` — `holdingAnalystPriceTargetsByConId` until 2026-12-03); then the contracts of the Recommendations lists' stocks known
   only by their symbol, and the followed stocks' (`IbGateway.requestContractsBySymbol`: `reqContractDetails` with the symbol as IB writes it,
   `STK`, `USD`, `SMART`, request ids from 30,000 — the one on NYSE, NASDAQ or AMEX kept, a symbol with none or with two
   different ones not found —, `TwsReading.conIdsFoundBySymbol`; `[ib] contracts found for N of M symbols in Ns; not
   found: …`). Both kinds of contract details are waited for **while IB keeps answering**
   (`RequestBatch.awaitWhileIbKeepsAnswering`, 2026-12-01): until every request has ended, or none has ended for 15s
   (`CONTRACT_DETAILS_LONGEST_SILENCE`), or 3 minutes (`CONTRACT_DETAILS_LONGEST_WAIT`) — IB answers them one after
   another, at speeds far apart (204 symbols in 13s on 2026-11-26, about one a second on the morning of 2026-12-01). Then
   the daily closes: `IbGateway.requestDailyCloses` sends one `reqHistoricalData` per contract, **in rounds of at most 50**
   (IB's documented limit of historical requests open at once; a round's ids number on from the one before)
   — every holding, SPY (`ib.Benchmark.SPY_CON_ID` = 756733, IB's fixed id, requested whether or not SPY is
   held), the lists' and the followed stocks found in this reading, every followed stock known and all the lists'
   stocks when their closes are due, by conId +
   `SMART`, `"1 Y"` of `"1 day"` `TRADES` bars, regular hours, dates as
   `yyyyMMdd` — and waits up to 20s a round (`awaitDailyCloses`); late or failed contracts are just left out (`[ib] daily closes
   received for N of M contracts`). Then it disconnects and returns a `TwsReading` (the snapshot, the closes, the
   holdings' contract details, the holdings' and followed stocks' targets, the contracts found by symbol). `sync.SyncService` asks for the company figures of every holding in USD through `sources.SourcesInOrder`
   (`readCompanyFiguresOfHoldings`: Finviz first, one request for all, then Finnhub for the rest, one stock at a time on
   virtual threads; a source that fails prints why and passes its stocks on; nothing while no source is connected),
   hands both to `PortfolioSyncService.sync(reading, companyFiguresByConId)`, which upserts them into
   the database (see below), and publishes `sync.PortfolioSyncedEvent` — the alerts are checked on it, in the same
   thread, before the sync returns (a failed check prints `[alerts error]` and keeps the sync). `TwsPortfolioRunner`
   (`syncAtStartupOrExit`), synced or not, then launches the UI and returns; Tomcat's non-daemon threads keep the
   JVM alive until Ctrl+C. If the sync itself throws (a database problem, not a TWS problem) it prints
   `[db error]` and calls `System.exit(SpringApplication.exit(applicationContext, () -> 1))`: the database
   is required, TWS is not. On Sync now the same failure is only the request's error; the app goes on.

`ib.TwsReader` (a `@Service`, since 2026-10-26) is the one place that connects to TWS: it owns the host, the port and
the client id (`ApplicationArguments`: `./run.sh 7497 102`), opens a new `IbGateway` per reading and disconnects at its
end, and a `ReentrantLock` lets one reading through at a time — TWS refuses a second connection with the same client
id. `readPortfolio` (the startup) waits for the lock and answers `null` when TWS can't be read; `readPortfolioUnlessBusy`
(Sync now, 2026-11-11 — the same reading, `readEverythingOnOneConnection`, which opens and closes its own connection)
takes it only if free, else `exceptions.TwsBusyException` with
`ANOTHER_READING_RUNS` ("TWS is already being read — by a sync or the startup: try again in a moment."), and turns
any failure — no socket, refused, no portfolio in time — into `exceptions.TwsUnavailableException`,
whose message is the user's ("TWS is not reachable: open TWS and log in, then try again.") and whose `reason()` is the
console's. `api.ApiErrorHandler` answers the two with 409 and 503 (since 2026-11-11), so the services let them pass.
Until 2026-12-01 a third reading, `readScan`, served the old page's Scan again.

`TwsPortfolioRunner` is an `ApplicationRunner`, so Spring runs it once, **after the web server is
already listening** — a request that arrives while TWS is still being read (up to 15s) gets a 503 from
the controller, not an error. Since 2026-11-11 it holds no flow of its own: the sync is `sync.SyncService.syncAtStartup()`
(the lists' download, the reading, the company figures, the store, the event — what Sync now's `syncNow()` runs too); the runner
exits on a database failure and launches the UI. It is a `@Component` of its own rather than a `@Bean` method on `Main`
on purpose: Spring's test slices (`@WebMvcTest`) load everything declared on the main class and run
every `ApplicationRunner`, so a runner declared on `Main` connected to the real TWS from every test.
Slices skip plain `@Component`s.

`PortfolioWrapper extends DefaultEWrapper` so only the needed callbacks exist. IBBot's IB layer is
**not** importable here (its `IBTraderBot` *is* one giant `EWrapper`); this project writes its own
small wrapper on purpose.

Error handling note: `INFO_CODES` in `PortfolioWrapper` filters IB's informational status codes
(165 — the Historical Market Data Service's "query message", "50 out of 992 items retrieved", which ended a scan before
its rows in session 0 —, 2104, 2106, …) to
stdout; codes 502/504 mean connection failure and release the latch early so the
program reports a clear message instead of waiting out the timeout. The contract details (by contract id and by
symbol), Dow Jones's headlines and the daily closes are `ib.RequestBatch<Key, Answer>`s (one per kind: requests numbered
from 5000, 30,000, 10,000 and 1000, each answered and then ended by its end callback or an error; the headlines a new batch per round of
pages, `PortfolioWrapper.startNewsRound`, numbered from its own thousand, so that a late answer of an earlier round is
dropped, its id unknown to the current one; a second `expect` on the same batch — the daily closes' next round —
numbers on from the last id and waits for its own requests only, keeping the first ones' answers: numbered
from the start again, its ids would already count as ended and it would wait out its timeout; and since 2026-11-29 each
send counts down its own requests only — a request of an earlier send that ends late counts for its own send (the old
scan's late contract details had ended the holdings' wait before any of theirs did, the live check's "0 of 7" of
2026-11-26). `awaitAllFinished(timeout)` waits a fixed time; `awaitWhileIbKeepsAnswering(longestSilence, longestWait)`
(2026-12-01, the contract details') waits as long as a request of the batch — of any send — keeps ending
(`whenARequestLastEnded`): an earlier send's ending is IB working through its queue): an error carrying one of a batch's request ids (162, no market data
permission) ends that one request without answers (`[ib error] daily closes of contract …`) — a contract keeps the
closes of an earlier sync; an error after the request ended is dropped without a line,
and so is an answer after the end. The answers arrive on the reader thread while the startup
thread waits, so they sit in concurrent collections; `answersOfFinishedRequests()` serves only requests that have ended
(a timeout leaves a half-received one out), and a bar whose date can't be read is skipped — an exception there would stop
the reader loop's whole batch.

`ib.Holding` is a record mirroring `updatePortfolio` exactly — the broker is the source of truth, so no
field is hand-entered — plus `conId`, IB's stable contract id, its second component. Derived math
(`costBasis`, `unrealizedPnlPercent`) lives on the record. `PortfolioSnapshot`, `DailyClose` and `Benchmark` sit next to
it in `ib`, and so do `StockContractDetails` (exchange — `primaryExch`, not a scan row's `marketName`, which for many
NYSE stocks is the symbol —, name, industry, category; named after `reqContractDetails`, and not plain
`ContractDetails`, the IB class `PortfolioWrapper` reads it from) and `TwsReading` (without the scan since 2026-12-01;
the old page's `ScanRow`, `Scan`, `ScanCandidate`, `HotStockScan` and `ScanReading` were deleted then). The headlines'
(decision 14, 2026-10-29): `NewsHeadline` (IB's time, article id and text;
`TIME_FORMAT` is how IB writes a time and wants one back), `NewsHeadlinePaging` (each stock's pages back in time: a stock
is done when its page was not full, brought nothing new, came back empty or reached half a year), `PriceTargetHeadlineReader
(companyName)` (a record: `priceTargetIn(headline)`) and `AnalystPriceTarget(publishedAt, firm, priceTarget,
previousPriceTarget, headline)`, whose `MONTHS_COUNTED` (6) is both how far back the headlines are read and the half
year the median is taken over. What IB reports lives with the code that reads it, and `calculation`, `db` and `api` use only these
records, never the IB API itself. Things that are easy to break:
- IB's `reqHistoricalNews` answers with the headlines *before* `startDateTime` and ignores `endDateTime` — the opposite of
  their names (tried 2026-10-29: a start of 2025-10-29 brought headlines of 2024–2025) —, so a page back puts the oldest
  headline so far in `startDateTime`. `DJ-N` keeps about half a year; Briefing.com's `BRFUPDN` goes back years but is
  sparse and isn't read.
- Dow Jones writes a target in four forms only — "X Price Target Raised to $450.00/Share From $300.00 by Firm", "Cut to",
  "Maintained With a", "Announced at" (no "/Share" after the "From" amount) —; "Price Target Set" is only IBD's "SpaceX
  IPO Price Target Set". A new wording drops targets without an error: the `[ib] analysts' price targets` line shows it.
- A stock's feed carries other companies' headlines: a target counts only when each word of Dow Jones's name is the start
  of IB's word in the same place ("Hewlett Packard Ent" ↔ "HEWLETT PACKARD ENTERPRISE"; a leading "The" skipped). A plain
  "letters in order" match was rejected: "Apple" would have matched "APPLIED MATERIALS".

## Sync now

Sync now (MY_HOLDINGS_TODO.md session 5א, decision 14, 2026-11-11; browser-checked by him against TWS the same day):
`SyncController` / `sync.SyncService` serve `POST /api/syncs` (JSON only, `{}` — `SyncRequest`): `syncNow()` — the
lists' download when due and what TWS is asked for them (`listedStocksToRead`), `TwsReader.readPortfolioUnlessBusy`,
then `storeWithCompanyFigures` (the company figures, `PortfolioSyncService.sync`), the lists' contracts found, and
`PortfolioSyncedEvent` — and 200 with a `SyncRunResponse(syncedAt, holdingCount)`; 409 while another reading runs, 503
when TWS can't be read. The startup runs the same flow through `syncAtStartup()` (it waits for a reading already
running, and TWS off is a console line, not an error). Not `@Transactional`: no connection waits on TWS. The console
gives the contract details' times since 2026-12-01 (`[ib] contract details received for 5 of 5 holdings in 1s`), not
the whole sync's.

## UiLauncher

`UiLauncher` copies IBBot's `launchVisualizer()`: `bash -l -c "npm run dev"` in `ui/` (a login shell,
so `npm` is on the PATH), output to `ui/dev-server.log`, then macOS `open` once the port answers.
Things that are easy to break:
- It probes every address `localhost` resolves to, because Vite listens on `[::1]` only on this
  machine — a plain `127.0.0.1` probe never succeeds.
- A shutdown hook stops npm *and its child processes*; killing only npm leaves Vite holding the port.
- An already-running Vite is reused, and is neither restarted nor stopped on exit.
- Failures are logged as `[ui error]` and never stop the API.
- `TwsPortfolioRunner.UI_PORT` must match `ui/vite.config.ts` (`strictPort` is on), and `ui/` is found
  relative to the working directory — which is why `run.sh` `cd`s to the project root before
  starting Maven.
