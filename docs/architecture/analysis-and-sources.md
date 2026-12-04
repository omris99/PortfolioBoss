# Architecture: the stock analysis and the sources

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

The stock analysis (AI_ANALYSIS_TODO.md, session 2) lives in `portfolioboss.ai` (console `[ai]` / `[ai error]`).
`AiKeys` holds the two keys (`@Value("${TAVILY_API_KEY:}")` — the colon's empty default keeps a missing key from stopping
the app), says which is missing (`findMissingKeyName()`), and prints the `[ai]` line once the app is up
(`@EventListener(ApplicationReadyEvent.class)`). `TavilyClient` runs four searches (decisions 2, 19 and 21) through
Spring's `RestClient` (no SDK, 30 s each), all with `include_published_date` and `include_usage`:
`searchAnalystForecasts(symbol)` (`topic: general`, a month, `advanced`, 2 credits — forecast pages, for the consensus),
`searchMarketBeatAnalystActions(symbol)` (`news`, a month, `include_domains: marketbeat.com`, `basic`, 1 credit —
MarketBeat's articles, each listing the analysts' recent reports with both targets), `searchLatestAnalystActions(symbol)`
(`news`, a week, any site, 1 credit — the newest moves, often in roundups of many companies) and `searchNews(symbol)`
(`news`, a month since 2026-12-02 — a week before —, 1 credit; since then the news socket's second source, through
`TavilyNews`, below). The two action searches exist because a forecast page keeps one address and the search
engine's copy of it lags one to three weeks, while every analyst move is a new article the same day. A
`sources.SearchResults` (in `ai` until 2026-12-02, moved so that the news socket can answer it) is
the results (`sources.SearchResult`, read straight from Tavily's JSON — `publisher`, appended then, is Finviz's only),
the credits, `droppedUrls` and `answeredBy` ("Tavily" / "Finviz"; results stored before read as Tavily's);
`mentioning(symbol)` keeps the results that name the symbol as a whole word, in any case (decision 17), and the
addresses of the others. `StockSearches` holds the four together, with `credits()` (its `mentioning` went on
2026-12-02: the pipeline filters Tavily's three analyst searches, and the news comes from its source already about the
stock). `StockAnalyzer` is the one call to
Claude (`claude-sonnet-5-5`, effort `low`, 16,000 max tokens, 60 s, no tools): fixed instructions, and a user message of
`StockToAnalyze(symbol, currency, marketPrice)`, today's date and the four searches' results as given, each inside tags
that mark them as data (`analyst_`, `marketbeat_`, `latest_actions_`, `news_search_results` — a Finviz headline in it
with its `publisher:` line and "only the headline: the article's text is not given" in place of the text,
`describeResult`). The instructions take the
consensus from the analyst search only (so MarketBeat's pages aren't counted twice in the spread), up to 10 actions from
any results, each once, only this stock's from a roundup, a date without a year as the latest such date not after today,
each action's result date as `sourcePublishedDate` (decision 20, shown in the UI as "copy of …"), and the headlines and
the sentiment from the news search only — and (RECOMMENDATIONS_TODO.md, decisions 4 and 13, 2026-10-27) from the news
only too: `moveReason` (why the price has been moving, one sentence with the result it rests on; a result that only
reports the move is no reason) and `newsEvents` (each event once, of a fixed kind — `NOT_IN_THE_LIST` when none fits,
**never the closest kind**, the user's rule after an FDA approval came back as a partnership —, analysts' moves left to
`recentActions`, debt no share offering, magnitude only for a partnership or a contract and by what the result says:
one of the world's largest companies or an amount it calls material `HIGH`; general knowledge allowed about the other
company only, never about the stock) — since 2026-12-02 a headline without its text read for what it says, the
headlines and the sentiment "from the last month" (14 days before), the sentiment and the move reason "the newest
weighing most". It asks for structured output: the SDK derives the JSON schema from the record `ai.StockAnalysisResult`
(`consensusBySource` of `SourceConsensus` with a nested `RatingCounts`, `recentActions` of `AnalystAction`, `headlines`
of `Headline`, `sentiment`, `sentimentReason`, `moveReason` (`MoveReason`), `newsEvents` of `NewsEvent` — its compact
constructor turns the key's absence in older analyses into an empty list), the API holds Claude to it, and the SDK reads the answer back into the
record — one definition for the schema, the answer, the `JSONB` column and the JSON. Until 2026-10-09 it also held
Claude's own `analystTrend`; the analyses stored then still have the key, which Jackson 3 skips when reading (its
default for a key with no component). It also sends
`fallbacks: "default"` (beta `server-side-fallback-2026-07-01`: a refusal in the "cyber" or "frontier_llm" category is
retried on Sonnet 5). A refusal or an answer cut off at the limit fails the stock; `ClaudeReply` is the result, the model
that actually answered, the tokens and their dollars ($2 / $10 per million, constants). `ai.StockAnalysisPipeline`
(2026-10-27, taken out of `AnalysisService` at the user's ask — the name had to say what it is: the steps of a stock's
analysis in order) has one public method, `analyzeAll(stocks, today)`: first the month's news of every stock from the
news socket (`newsOfTheMonthOfEveryStock`: the stocks in dollars from every `NewsSource` in their order, the others only
from those that `knowsStocksOutsideTheUs()` — two `SourcesInOrder`, `[sources] news of 7 stocks: Finviz 6, Tavily 1`),
then every stock at once on virtual threads (Tavily's three analyst searches one after another, each `.mentioning(symbol)`,
the stock's news beside them, then Claude) — a stock no source gave the news of fails before its searches, "no source
could give the month's news" (only on a failure: Tavily answers for every stock), keeping its previous analysis —, a
failure caught as the stock's own
`StockAnalysisOutcome(symbol, reply, searches, failureMessage)` with an `[ai error]` line, and a `StockAnalysisRun` — the
outcomes **in the order of the stocks given** (the callers pair them by index) and the run's sums — whose
`[ai] analyzed N of M stocks: …, $0.2056` line it prints; it stores nothing. `api.AnalysisService` — not
`@Transactional`, so no connection waits on the network — checks the keys (503), finds the holdings (`{}` or `null`: every
open one; an unknown id 404, a closed holding 400), runs them through the pipeline and stores the ones that succeeded with
one `saveAll` — each with the very `StockSearches` Claude read (decision 22). A failed stock comes back as a
`FailedAnalysisResponse(symbol, message)`, stores nothing and keeps its previous analysis. The answer,
`AnalysisRunResponse(analyzed, failed, tavilyCredits, inputTokens, outputTokens, costUsd)` (a copy constructor from the
`StockAnalysisRun`), is the same figures as the line.

What is decided from an answer is code, derived on every read, so a change of rule applies to old analyses too:
`ConsensusCalculator(sources, marketPrice).consensus()` (decision 16) chooses **MarketBeat first** — when one of its
pages gives a target (the site in the address is `marketbeat.com`), the choice is made among MarketBeat's pages only —,
then a source with a rating breakdown and a target, then the most analysts, the later date, the address; the rating is
worked out from the breakdown on one scale (Strong Buy 1 … Strong Sell 5; up to 1.5 / 2.5 / 3.5 / 4.5), else it is the
source's own label; the spread of the targets is over every source — a `model.AnalystConsensus`.
`AnalystTrendCalculator(recentActions)` (decision 18) is the `model.AnalystTrend`, from **price-target moves only**: an
action counts when it states the target before and after — `raisedTargetCount()` against `loweredTargetCount()`; more
raised `IMPROVING`, more lowered `DETERIORATING`, as many (or targets stated and none moved) `STABLE`, no action with a
target `null`. A rating alone moves nothing, so the services that grade without a target — Zacks Rank, Weiss Ratings,
Wall Street Zen — drop out with no list of names (the user's rule). Claude decided the trend until 2026-10-09 and answered
differently from run to run (NVDA: `IMPROVING` with one raised target, then unknown with two); for a day the code also
counted upgrades and downgrades, and a Zacks downgrade made TTWO `DETERIORATING`.
`SignalCalculator(momentumLabel, analystTrend, sentiment).signal()` (decision 6) is the `model.HoldingSignal`: red for two
warning signs or more (weak momentum, deteriorating analysts, negative news), green for none, yellow for one, `null` while
fewer than two of the three are known. Things that are easy to break:
- The SDK makes a field nullable only for an annotation named `Nullable` on the field itself: `jakarta.annotation
  .Nullable` works, JSpecify's (a type annotation) would not be seen. Claude accepts at most 16 nullable fields in one
  schema (15 now, with `moveReason` and `newsEvents[].magnitude`) — that is why the five counts are one nullable
  `RatingCounts`, and why `newsEvents` is a list, empty rather than `null`.
- Removing a component from a record in `ai` is safe for the stored analyses (the old key is skipped) and so is adding
  one (the missing key reads as `null` — `SearchResults`' compact constructor turns a missing `droppedUrls` into an empty
  list); renaming one loses that field from every analysis stored before.
- The trend rests on what the searches happened to bring — up to 10 actions, from results that differ between runs (NVDA
  was `IMPROVING` at one run and `STABLE` an hour later, when Daiwa's cut came back too; `search_results` shows which) —
  and the rule is coarse on purpose: one small target cut is `DETERIORATING`, and one firm's two moves both count (INTC:
  Mizuho down on 9/3, up on 10/6 — "only each firm's latest move" is an open idea). The UI shows the counts.
- The search engine's copy of a page can be weeks old (INTC's stockanalysis.com page: 9/18, read on 10/10), so a row seen
  in an analysis may be gone from the live page; the UI shows each source's copy date. Tavily Extract (tried once on
  MarketBeat) returned the same old copy, and reading MarketBeat's pages directly is against its terms (decision 7).
- The records in `ai` *are* the schema: a new component is a new required field Claude must fill. Computation on them
  belongs in `calculation`, not on the records.
- The SDK's client checks the Jackson version when it is built, at startup (`StockAnalyzerTest` builds one); Spring Boot
  manages the SDK's Jackson 2 next to its own Jackson 3.
- Tavily doesn't return the same chunks of a page every time, so a figure in a stored analysis may not show in a later
  search of the same page.

**The sources** (2026-11-26) live in `portfolioboss.sources`, the sources layer's home for the data that has more than one
source: at its root the sockets and the records every source fills, and **a folder per source**, `sources/finviz` and
`sources/finnhub` (the user's structure; `ib`, `ai`, `flex` and `exchangerates` are to move under it too, as a step of its
own). The pieces:
- `DataSource` — what every source says about itself: `sourceName()` ("Finviz", "Finnhub") and `isConnected()` (its key
  is set) —, `StockDataSource<Answer>` — a socket for data asked by stock: `answersFor(symbols, today)`, a stock the
  source doesn't know left out, a failure thrown — and `CompanyFiguresSource`, the socket of the company figures, and
  (2026-12-02) `NewsSource`, the socket of the analysis's news (`StockDataSource<SearchResults>`, the month's news of
  each stock; `knowsStocksOutsideTheUs()` — a stock not in dollars is asked only of a source that answers `true`).
- `SearchResult` / `SearchResults` (moved from `ai` on 2026-12-02): the results a source of web text gives — a page a
  search found, or a headline of a news feed — with the credits, the addresses the symbol filter left out and
  `answeredBy`; see the stock analysis above.
- `SourcesInOrder<Answer>(kindOfData, sourcesInOrder)` — built by its caller from the `List` Spring hands it in
  `@Order`: asks the sources one after another, a source off skipped without a word, one that fails printed (`[sources
  error] Finviz could not give the company figures: …`) and its stocks passed on, the next asked only about the stocks
  still without an answer — **a whole stock moves, never one figure**. Prints `[sources] company figures of 10 stocks:
  Finviz 7, Finnhub 2, no answer 1` while a source is connected.
- `Stock(symbol, nextEarningsDate, companyFacts, answeredBy)`, `CompanyFacts`, `EarningsDate` (moved from Finnhub's old
  `stocks` package): `answeredBy` is read as "Finnhub" in an answer stored before it existed.
- `sources/finviz` (console `[finviz]`): `FinvizClient` (`FINVIZ_TOKEN`, `hasToken()`; `screenAsCsv(filters, order,
  symbols)` — the custom view 151 with the columns of `COLUMNS`, the user's `c=` plus PEG (9) and P/B (11) —; a 429 tried
  once more), `FinvizScreenerReader(today).stocksIn(csv)` → `FinvizStock`s (the CSV's column names live only here and in
  `FinvizColumn`, each column under every name it may have), `FinvizCompanyFigures` (`@Order(1)`: a screen without filters
  of only the stocks asked about, `t=`, a hundred a request; the four figures out of Finviz's columns), `FinvizScreen` (the
  three screens' filters and order, from the user's addresses) and `FinvizScreens.stocksOf(screen, today)` — and since
  2026-12-03 `stocksOf(ibSymbols, today)`, the same export of only the symbols given, without a filter (`NO_FILTERS`; IB's
  symbols in Finviz's writing; none, no request): the followed stocks that left the lists. Since
  2026-12-02 the news: `FinvizClient.newsOfOneStockAsCsv(finvizSymbol)` (`export/news`, `v=` `STOCKS_FEED` — "3", the
  stocks' feed, of the documentation's five —, `t=` one symbol) and `finvizSymbolOf(ibSymbol)` ("BRK B" → "BRK-B", in
  one place); the two exports share `exportAsCsv` (a call, and once more after a 429); `FinvizCsvLines` /
  `FinvizCsvLine` (the CSV in lines and fields — quotes, byte-order mark, blank lines, the field count —, both readers');
  `FinvizNewsReader.newsItemsIn(csv)` → `FinvizNewsItem(symbol, title, publisher, publishedAtNewYorkTime, url)`; and
  `FinvizNews` (`@Order(1)` of the news: one request a stock, one after another; the headlines of the 30 days before
  today — `DAYS_OF_NEWS`, its thirtieth day included —, each a `SearchResult` without text, with its publisher and
  "… New York time", at no credit; a stock without one left out; not through the symbol filter — tagged by the stock,
  and "Datadog launches…" doesn't write DDOG).
- `sources/finnhub` (console `[finnhub]`): `FinnhubCompanyFigures` (`@Order(2)`: each stock from its own call, all at once
  on virtual threads) over `FinnhubClient`, below.
- The news socket's second source is in `ai`: `TavilyNews` (`@Order(2)`: `TavilyClient.searchNews(symbol)
  .mentioning(symbol)`, every stock at once; an answer for every stock, none found too, so its credit and dropped
  addresses are kept; a failed search printed — `[ai error] AEVA: the news search failed: …` — and the stock left out;
  connected by the Tavily key, `knowsStocksOutsideTheUs()` true).

Finnhub (RECOMMENDATIONS_TODO.md, session 2) lives in `sources/finnhub` (until 2026-11-26 the package `stocks`, its own
rather than `ai` — the user's call, 2026-10-27: its figures don't come from Claude, and the code computes on them, the risk
signs of decision 5). `FinnhubClient` holds its own key (`@Value("${FINNHUB_API_KEY:}")`,
`hasApiKey()`, the `[finnhub] Finnhub off` line at startup) and has two public methods — `stockOrNullOnFailure(symbol,
today)` is the second, the same answer with a failed call printed as `[finnhub error] SYMBOL: why` and given as `null`,
what `FinnhubCompanyFigures` uses — and the first, `stock(symbol, today)`: two GETs
through Spring's `RestClient` (10 s each), with the key in the `X-Finnhub-Token` header, never in the address —
`/calendar/earnings` from `today` (the caller's, so the tests don't depend on the clock) to four months ahead, and
`/stock/metric?metric=all`. It returns a `Stock(symbol, nextEarningsDate, companyFacts, "Finnhub")`: an `EarningsDate(date, hour)`,
read straight from Finnhub's JSON (`hour` is `bmo` / `amc` / `dmh`, or `null`), and `CompanyFacts(revenueGrowthPercent,
netMarginPercent, debtToEquity, peRatio)`, from Finnhub's `revenueGrowthTTMYoy`, `netProfitMarginTTM`,
`totalDebt/totalEquityQuarterly` and `peTTM` (private records under Finnhub's names, the one with a "/" through
`@JsonProperty`); a figure Finnhub doesn't give is `null`. `Stock` is what Finnhub knows about a stock — not its price,
name or exchange, which come from IB (`ib.StockContractDetails`, renamed from `StockDetails` on 2026-10-27 so it isn't read
as "the details of a `Stock`"). The two are deliberately not one type: they come from different sources at different
times, and meet side by side where both are needed. The sync (since 2026-11-05, MY_HOLDINGS_TODO.md decision 10, every
open holding in USD on each `./run.sh` that reached TWS) asks for it through `SourcesInOrder`, Finviz first — that
`Stock` stored in the `stock` table's `company_figures`, read by `PortfolioReadService` (a holding's
`calculation.RiskSignsCalculator`); the old page's Analyze asked for it too, until 2026-12-01. Things that are easy to break:
- **Finviz's real CSV, read on 2026-11-29** (a screen and `t=AAPL,BRK-B,SPY`): the export is
  `https://elite.finviz.com/export/screener?type=stocks&…&auth=…` (the Elite account's documentation; `export.ashx` still
  answers, with a 301 that a client not following redirects reads as an empty answer), `type=stocks` keeps ETFs out — a
  holding that is an ETF goes to Finnhub —; 200, `text/csv`, every column by its full name ("Sales Growth Quarter Over
  Quarter"), 9 = PEG, 11 = P/B, 38 = Total Debt/Equity, 62 = Analyst Recom, 68 = Earnings Date, 69 = Target Price; the
  market cap in millions without a letter, a percent with "%", a missing value empty, no byte-order mark, a date
  "11/9/2026 8:30:00 AM"; a whole screen in one request (the slow growth screen passed 453). `FinvizScreenerReader` still
  takes the other forms of each value, and anything else fails the screen naming the column and the line.
- **Finviz's "Earnings Date" is the latest report** until Finviz shows the next one (37 of the 40 of a screen were past):
  so `FinvizCompanyFigures` gives no next report, `FinvizStock` / `ScreenedStock` call it `latestOrNextEarningsDate`, and
  the next report of a holding Finviz answered for is Finnhub's (`NextEarningsDateFromFinnhub
  .addToStocksAnsweredByOtherSources`, one calendar call a stock, from `SyncService`;
  the user's call — no socket of its own, no "from" on screen). A listed stock's next report is the screen's date only
  from the download's day on (`RecommendationListsReadService.companyFiguresOf`): Finnhub isn't asked for 120 stocks.
- Finviz writes a share class with a "-" where IB writes a space ("BRK-B", "BRK B"): `FinvizCompanyFigures` asks Finviz's
  and answers under IB's, and the lists are stored under IB's.
- **Finviz's news export, read live on 2026-12-01** (`t=DDOG,GAU,NVDA`, then `t=GAU`): **up to 100 rows a request, not
  a stock** — together NVDA took 98, DDOG and GAU 1 each; GAU alone 100, back to 2024 —, so `FinvizNews` asks one stock
  at a time. The columns Title, Source (the publisher), Date (New York's time, "2026-11-30 12:00:00"), Url, Category,
  Ticker; **a headline only, no text of the article** (Tavily gives parts of the page); the newest first; every field
  filled. 73 of the 200 links were `elite.finviz.com/news/…` pages, which open in a browser signed in to Finviz. A
  stock with no headline in the 30 days (AEVA and REPX had none in the week of 2026-12-02) goes to Tavily.
- Finviz has no revenue growth of the last 12 months: `FinvizCompanyFigures` gives its latest quarter against the same
  quarter a year before in its place (the "revenue falling" risk sign reacts sooner; the user's OK, 2026-11-29). The
  Company tab says so: "Sales this quarter against a year ago" when Finviz answered (`CompanyPanel`).
- `FinvizScreen` holds each filter as a `FinvizFilter(code, words, metric)`: the code Finviz's address takes, its words
  for the page beside it, and the name of the `FinvizStock` metric it is on — the same name `ScreenedStock` has (a test
  checks each, `FinvizScreensTest` and `RecommendationListsReadServiceTest`). A filter changed in its code is changed in
  its words in the same line.
- The units, read on AAPL (2026-10-27): the margin and the growth are **percent** (`27.62` is 27.62%), the debt to equity
  a **ratio** (`0.7844`; "twice the equity" is `2.0`), the P/E a ratio.
- The calendar is **not in date order** (AAPL's January report came before November's): the earliest is taken, not the
  first. An hour not known yet comes as `""`, read as `null` by `EarningsDate`'s compact constructor.
- An unknown symbol is a 200 with `"metric": {}` and `"earningsCalendar": []` — every figure `null` and no date —, not an
  error; a missing or wrong key is a 401, which throws.
