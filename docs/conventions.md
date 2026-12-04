# Conventions (the full text)

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

- Console output uses `[ib]` prefixes for connection lifecycle, `[ib error]` for real errors, `[api]`
  for the local API, `[ui]` / `[ui error]` for the UI launcher, and `[db]` / `[db error]` for the sync
  (`[db] synced N holdings (N new, M updated, K closed)` on success, then `[db] stored N daily closes for M contracts`;
  `[db] TWS unreachable; serving the portfolio from the last sync, if any` when TWS could not be read; `[db error]` only
  when the sync itself fails, which is also the only case that still exits the app). The daily closes print
  `[ib] requesting a year of daily closes for N contracts` and `[ib] daily closes received for N of M contracts`. The
  holdings (MY_HOLDINGS_TODO.md, session 2) print `[ib] requesting the contract details of N stocks`, `[ib] contract
  details received for N of M holdings in Ns`, `[ib] requesting half a year of Dow Jones headlines for N holdings`,
  `[ib] Dow Jones headlines still missing after 20s; keeping what arrived` when a round runs late, `[ib] analysts' price
  targets of the holdings: N in the Dow Jones headlines of M of K holdings`, then `[sources] company figures of N stocks:
  Finviz 7, Finnhub 2, no answer 1`, `[db] stored N analysts' price targets for M stocks` and `[db] stored the company
  figures of N holdings`. A wait for contract details that ends before every request did — IB silent for 15s, or 3
  minutes passed — prints `[ib] contract details still missing after 47s; keeping what arrived` (`contracts` for the
  lists' symbols). The old page's scan lines (`[ib] scanning for hot stocks`, `[ib] scan skipped`, `[db] stored a scan`)
  are gone since 2026-12-01. The Recommendations lists print, before TWS,
  `[recommendationlists] Finviz: fast growth 40 of 40, slow growth 40 of 453, value 34 of 247 stocks` (each list's first
  40 after its sort, of what its screen passed) and `[recommendationlists] recommended: fast growth FENC, DCTH, DDOG · slow
  growth none · value VICI`, or `[recommendationlists] Finviz
  skipped: the lists were downloaded at 26.11 23:05, after the latest US market close`, or `[recommendationlists error]
  the lists were not downloaded from Finviz: …` (the sync goes on); in the reading `[ib] requesting the contracts of N
  stocks by their symbols` and `[ib] contracts found for N of M symbols in Ns; not found: XYZ, …`; and every sync's closes
  `[ib] requesting a year of daily closes for N contracts, in R rounds of up to 50`.
  The
  analysis prints `[ai] analysis ready` (or `[ai] analysis off: … is not set`) at startup, `[ai] analyzed N of M stocks:
  N Tavily credits, N input and N output tokens, $N` per run, and `[ai error] SYMBOL: why` for a stock that failed;
  before it, since 2026-12-02, the news socket's `[sources] news of 8 stocks: Finviz 7, Tavily 1` (a second line for the
  stocks not in dollars), `[sources error] Finviz could not give the news: …` when Finviz fails, `[ai error] AEVA: the
  news search failed: …` for Tavily, and `[ai error] AEVA: no source could give the month's news`. Finnhub prints `[finnhub] Finnhub off: FINNHUB_API_KEY is not set (config/local.env)` at startup
  when its key is missing, and nothing when it is set; `[finnhub error] SYMBOL: why` when a call fails during a run.
  Finviz prints `[finviz] Finviz off: FINVIZ_TOKEN is not set (config/local.env)` at startup without its token; a source
  that fails as a whole, `[sources error] Finviz could not give the company figures: …`.
  The alerts print `[alerts] checked: 2 new (ABCD, WXYZ), 1 no longer true` (or `checked: nothing new, 0 no longer true`)
  after every sync and every save of the settings, and `[alerts error] could not check the alerts: …` when a check after a
  sync fails (the sync stays stored). The Flex reports print `[tax] Flex off: FLEX_TOKEN is not set (config/local.env)`
  at startup without a key; on a sync `[tax] Flex: asking IB for 2026-11-03 – 2026-11-13`, then `[tax] Flex: 41 trades, 6
  cash transactions, 0 corporate actions (2026-11-03 – 2026-11-13)` per period; `[tax] Flex skipped: already read up to
  13.11` (or `another download is running`), and `[tax error] Flex: IB refused the request: 1012 Token has expired.` when it
  fails (the sync stays stored). The tax prints, after the rates of every sync that reached TWS, a line per tax year of the
  account — `[tax] capital gains tax 2025: 1,234.56 ILS on a taxable gain of 4,938.24 ILS (12 sales; not computed: 1 in a
  currency without exchange rates)`, with `, a shield of 300.00 ILS left` when there is one — and per year of each other
  investor (`[tax] capital gains tax of Avi 2026: …`), then `[tax] our FIFO against IB's: 75 of 76 sales match` and each
  sale that doesn't (`… ABCD sold on 2026-03-02 (IB trade 1000000001): ours 50.00 USD, IB's 47.50 USD`, the first
  ten); `[tax error] could not compute the capital gains tax: …` when it fails (the sync stays stored). The exchange rates print, on a sync that misses some, `[exchangerates] Bank of Israel: asking for
  the USD rates of 2026-11-14 – 2026-11-16`, then `[exchangerates] Bank of Israel: stored 3 USD rates (2026-11-12 –
  2026-11-16)` or `[exchangerates] Bank of Israel: no USD rate published in 2026-11-14 – 2026-11-16`; `[exchangerates]
  Bank of Israel skipped: every settlement day up to 16.11 has its USD rate` (or `another download is running`); and
  `[exchangerates error] no answer from the Bank of Israel (Read timed out)` when it fails (the sync stays stored).
  The splits print, after the Flex reports, `[db] stored a stock split: ABCD 4 for 1 on 2026-03-10` per new split (with
  `, into a new contract` when it moved the stock), `[db] a stock split not understood: ABCD on 2026-03-10: …` per split
  not understood, on every sync, and `[db error] could not store the stock splits: …` when the step fails (the sync stays
  stored).
  The followed stocks print, before TWS once a trading day, `[followedstocks] refreshed 3 followed stocks (1 out of the
  lists)`, or `[followedstocks error] Finviz could not give the rows of the followed stocks that left the lists: …` (nothing
  marked refreshed, the next sync tries again), and `[db error] could not store the contracts of the followed stocks: …`
  when that step fails (the sync goes on).
- Packages are named after their area, and where the area prints to the console its name is the prefix:
  `ib` / `[ib]`, `api` / `[api]`, `ui` / `[ui]`, `db` / `[db]`, `ai` / `[ai]`, `sources` / `[sources]` — and its folders
  `finviz` / `[finviz]`, `finnhub` / `[finnhub]` —, `recommendationlists` / `[recommendationlists]`, `followedstocks` /
  `[followedstocks]`, `alerts` / `[alerts]`, `tax` / `[tax]`, `exchangerates` / `[exchangerates]`. `calculation`, `model`, `utils` and `exceptions`
  print nothing.
- A feature of several files gets a package of its own, named after it, holding all of it — data, rules, entities,
  service, controller, `request/`, `response/` — rather than a file in each layer's package (`alerts`, 2026-11-11, the
  user's call: "the files spread over the packages is really bad"); only what is general (`PortfolioWeightsCalculator`,
  `DailyClosesWithSpy`) goes to `calculation`.
- Package dependencies point one way, with no cycle: `utils ← ai ← model ← calculation ← db ← api`, and `ib` — which
  uses none of them — is used by `calculation`, `db` and `api`. `exceptions` (2026-10-26, the user's request: the app's
  own exceptions in one package — `TwsUnavailableException`, `TwsBusyException`) uses nothing and is used by `ib`,
  `api`, `tax` and `exchangerates`. `sources` (2026-11-26, in place of `stocks`, Finnhub's package since 2026-10-27: the
  sockets and their records at its root, a folder per source — `finviz`, `finnhub` —, each folder using the root and
  `exceptions` and `utils`, never another folder: `ArchitectureTest` checks its folders for cycles) is a source of data like
  `ib`, used by `calculation`, `db`, `model` and the flows — and since 2026-12-02 by `ai` (the news socket: `ai.TavilyNews`
  implements `sources.NewsSource`, and the pipeline asks it), which is why `SearchResult` / `SearchResults` moved from `ai`
  to `sources`: `sources` must never use `ai` (a cycle, which `ArchitectureTest` fails). `recommendationlists` (2026-11-26, the Recommendations lists'
  download) is a flow **under** `sync`, like `tax`: `sync.SyncService` calls it, so it must never use `sync` (it was
  kept out of `recommendations` because that package used `sync` then, through the old page's `ScanService`); it uses
  `db`, `model`, `calculation` (`TradingDaySchedule`, `calculation.recommendations`' sorter and picker) and
  `sources.finviz`, and `api.recommendations`
  uses its `FinvizScreenOfTheList` (the API may use a flow). `followedstocks` (2026-12-03, the followed stocks' part of a
  sync, `FollowedStocksSyncService`) is a flow under `sync` too, and uses `recommendationlists` (`ScreenedStockFromFinviz`,
  a Finviz row turned into a `ScreenedStock` under IB's symbol — taken out of the download for it), never the other way
  (`ArchitectureTest` counts it among the flows); the feature has a `followedstocks` folder in each layer it touches (the
  user's call): `api/followedstocks` (the star's endpoints), `db/followedstocks` (the table), `calculation/followedstocks`
  (`ChangeSinceTheStar`), its alert rule in `calculation/alerts`, and its response in `api/recommendations/response`
  (`FollowedStockResponse`, beside the `ListedStockResponse` it holds: in `api/followedstocks` it would use
  `api/recommendations`' record while `api/recommendations` builds it — the two folders using each other, a cycle). `alerts` (2026-11-11) sits on top of them all: it uses `db`
  (the latest download's recommendations, since 2026-11-30; the followed stocks, since 2026-12-03), `calculation`, `ib`, `sources` and `model`, and no package
  uses it — `api.SyncService` announces a sync with `PortfolioSyncedEvent` instead of calling it. `tax` (2026-11-15, the
  capital gains tax) is the other way round, **under** `api`: `api.SyncService` calls `tax.FlexDownloadService` and
  `tax.CapitalGainsTaxService` directly, so it must never use `api` (a cycle) — which is why its endpoints are its own
  `tax.TaxController` (session 4), with `tax.request` and `tax.response`, like `alerts`; it uses `db` (`TradeRepository`, and since session 3 the holdings, manual positions, investors and the account
  state), `model` (`TradeSide`), `exchangerates`, `exceptions` (`FlexReportUnavailableException`) and `utils`. `exchangerates`
  (2026-11-15, the Bank of Israel's rates) is **under** `tax`: a source of data like `sources`, it uses only `exceptions`
  (`ExchangeRatesUnavailableException`), is told which days need a rate (`tax.SettlementDayRatesService`), and must never
  use `tax` or `api` (a cycle: `tax` converts with its `ExchangeRates`). `TwsPortfolioRunner`
  (the root package) uses `api.SyncService`. `calculation` holds only what computes; the
  data it computes on lives where it comes from — IB's readings in `ib`, Claude's answer in `ai`, the company figures in
  `sources` —
  or, when the whole app shares
  it (an enum both an entity and the computation need, like `TradeSide`; a warning; a label), in `model`. `calculation`
  uses nothing of Spring, the database or the IB API — only those packages' records. Before 2026-10-08 three enums sat
  in `db` and the two packages depended on each other; until 2026-10-09 `calculation` also held all the data. The
  records in `api.response` only hold the JSON's shape; putting them together is `PortfolioReadService`'s job, as
  private methods, not static factories on the records.
- Readability over brevity, in Java and TypeScript alike: descriptive names (`holding`,
  `sortState`, `response`), never one-letter variables (the conventional `e` in a `catch` is fine),
  and small functions/components with a single job instead of long inline expressions.
- The UI's colors are the design system's roles only: `ui/tailwind.config.js` defines no raw Tailwind color
  (`slate-500` simply doesn't exist), the values are CSS variables in `ui/src/index.css`, and the recurring pieces —
  buttons, fields, tables, tags, chips — are shared classes in `ui/src/lib/styles.ts`. Green and red are for profit
  and loss and the signal's tones only (BUY/SELL are grey); the two warning levels are told apart by shape and lightness
  (`WarnMark`: a yellow outlined triangle for minor, a solid orange one for real), and the only red fill is the confirm
  dialog's Delete. The one set of colors that only tells things apart is the sector ring's `chart-1` … `chart-4` (with
  the grey `chart-rest`): none of them green, red, yellow or orange, which already mean something. The stocks and the
  cash keep one color each wherever they appear side by side (`STOCKS_COLOR_CLASS`, `CASH_COLOR_CLASS`). One yellow is
  not a warning: `highlight` (#ffe94d, `HIGHLIGHTER_CLASS`), a highlighter over a date to look at — the next report 0–14
  days away (MY_HOLDINGS_TODO.md session 3, the user's choice) —, brighter and more saturated than the minor warning's
  pale band so the two read apart. The UI is flat but for one gradient, the Averaging calculator's box of what to know
  (`what-to-know-top` #f5f7fa → `what-to-know-bottom` #fcfdfe, 2026-11-25, his pick): a new color role there too.
- One entry point: `Main` starts the Spring Boot app, and `TwsPortfolioRunner` runs the startup (its sync is
  `sync.SyncService`'s, shared with Sync now). `ib.TwsReader` owns the TWS host/port/client id and opens each `IbGateway`,
  one at a time — the startup and Sync now both read through it. Don't add a second entry point or
  a second place that connects to TWS.
- API response types go in `portfolioboss.api.response`, request bodies in `portfolioboss.api.request` (a feature
  package keeps its own: `alerts.request`, `alerts.response`, `tax.request`, `tax.response`); the
  accessors, derived-math and write methods another package needs (`Holding.costBasis()`,
  `HoldingEntity.id()`/`sector()`/`industry()`/`trades()`/`toIbHolding()`, `TradeEntity`'s constructors and
  `changeDetails()`/`changeInvestor()`, `ManualPositionEntity`'s constructor and `changeDetails()`, `InvestorEntity`'s
  constructor and `changeName()`, `toPositionTrades()`, `TradeResponse(TradeEntity)` — built by the write services in
  `api` —, the other response records' copy constructors, which `PortfolioReadService` calls, …) are
  `public`. Everything internal to a class's own package — `HoldingEntity`'s and `AccountStateEntity`'s
  from-a-snapshot constructors, `refreshFromIb`, `refreshSectorAndIndustryFromIb`, `markClosed`, `StockEntity`'s
  constructor, the `PortfolioWrapper` methods `IbGateway` calls,
  `HoldingHistory.QUANTITY_TOLERANCE` — is marked `protected` rather than
  left as the unmarked package-private default: an explicit keyword is easier to spot while reading than the
  *absence* of one. (On a `record`, always `final`, or on a package-private top-level class, `protected` is
  exactly as reachable as package-private in practice — nothing outside the package can subclass either — so
  this is a readability choice, not a wider one.) What only Spring calls, by reflection, is `private`: the
  controllers' constructors and endpoint methods, and `TwsPortfolioRunner`'s constructor. JPA entities' empty
  constructors stay `protected`: Hibernate's lazy-loading stand-in subclass calls them (`private` broke tests). `static`
  only with a real reason — `main`, helper classes with a private constructor (`Utils`, `AppMetadata`, `Benchmark`,
  `OrderCommission`), a factory that has to compute before the record exists (`HoldingHistory.of`,
  `Momentum.of`) — and constants stay `static final`; a helper that doesn't touch fields is still an instance method, and
  a factory that only copies fields is a constructor. A computation with several inputs is a record of those inputs with
  ordinary methods (`InvestorSummaryCalculator`, `ConsensusCalculator(sources, marketPrice).consensus()`,
  `SignalCalculator`, `TradingDaySchedule(lastDoneAt, now).isDue()`), not a
  static method — the user's stated preference (repeated 2026-10-26: avoid static methods as far as possible). He also
  asked for long, meaningful names over short ones, and rejected constructs he found unreadable — a generic method's
  `private <K>` (so `RequestBatch` numbers its own requests and names its type parameters `<Key, Answer>`), and a class
  named after a rule (`ScanSchedule` — `TradingDaySchedule` since 2026-12-01 —, not `ScanOncePerTradingDay`): explain an
  unfamiliar Java construct before using it.
  A helper used by more than one layer —
  `portfolioboss.utils.Utils`, shared by `api`, `db`, `ai` and `calculation` — is the one exception to "narrow package,"
  and lives in its own package rather than being duplicated per layer.
- Changelog: a notable change bumps `AppMetadata.VERSION` and adds an entry at the top of the
  changelog comment below the class in `AppMetadata.java` (copied from IBBot). Format:
  `VERSION x.y.z: [short title]`, then one ` * ` line per cohesive change — lead with the
  class/feature name, say what changed and why, no dates, no sub-bullets — and a blank ` *` line
  before the previous version. `Main` prints `AppMetadata.getSignature()` on start. Write entries
  with the `/changelog` skill, which also reads new untracked files; it is user-invoked only and
  deliberately not part of the end-of-session updates.
- Reuse from IBBot happens by **copying self-contained pieces** (the Finnhub `NewsProvider`
  abstraction, its `ui/` React stack), not by shared modules — see the architecture decisions in
  TODO.md.
