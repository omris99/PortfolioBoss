# Tests: what each test covers

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

Tests: `mvn -q test` (JUnit 5; no TWS, but the database tests need `portfolioboss_test` running — see
above). `PortfolioControllerTest` (`@WebMvcTest` + `MockMvc` + `@MockitoBean` on `PortfolioReadService`)
pins the JSON contract the UI depends on with made-up responses, no database needed; `HoldingTest` covers
the derived math; `PortfolioWrapperTest` feeds `PortfolioWrapper` IB callbacks directly, no socket — the portfolio's,
code 165 not ending a request, the contract details' (a second send on the same connection numbered on, the first one's
answers kept, a late end of the first send not ending the second's wait) and the daily closes' (an error ending one
request, a request still running at
the timeout, an unreadable bar date), Dow Jones's headlines (each contract's with their time, a late headline of an
earlier round dropped, an unreadable time skipped), and the contracts asked for by symbol (the one on a US stock exchange
kept with its own conId, one over the counter left out, an unknown symbol's error 200 ending it, a request by contract id
and one by symbol kept apart); `RequestBatchTest` (2026-12-01) the wait while IB keeps answering — at once when every
request has ended, on while requests keep ending, ended by a silence and by the longest wait, an earlier send's requests
ending counting as IB answering (the morning's queue) —, on made-up requests ended by a thread of the test;
`PriceTargetHeadlineReaderTest` the four forms of
a target headline (copied from the real feed), a thousands separator and an `&amp;`, the company matched by the start of
each word of IB's name (HPE's "Ent", "The Trade Desk"), another company's target left out (Asset Entities in ASST's feed,
Apple against APPLIED MATERIALS) and what isn't a target; `NewsHeadlinePagingTest` the pages back (a full page asks for
the one before it; a short, empty, repeated or half-year-old one ends the stock);
`MomentumTest` covers the momentum score on made-up series of closes (decision 5's two-day-drop example among them) and
the year's figures (IB's year starting a day late still a full year, a young stock's months).
`ReturnsCorrelationTest` (1 and −1, 99 shared days, a date missing from one), `TradingDayScheduleTest` (`ScanScheduleTest`
until 2026-12-01: a morning run, the weekend, New York's clock change), `RiskSignsCalculatorTest` (each risk sign at its
limit, a missing figure raising none, no Finnhub figures at all, a holding without closes, the 14 / 15 days of the timing
note) and `AnalystTargetCalculatorTest` (each firm's latest target, the half year's first day counted, the median of an
odd and an even count, a pre-split target not moving it, under three firms no target, exactly 15% enough). The old
page's rules and their tests (`HotStockCalculatorTest`, `RecommendationCandidateTest`, `NewsScoreCalculatorTest`,
`RecommendationCalculatorTest`, `ScanTest`) were deleted with it on 2026-12-01.
`PortfolioSyncServiceTest` (since MY_HOLDINGS_TODO.md's session 2 also: the sector and industry from the contract
details — empty words none, no details the old ones kept —, the holdings' targets replaced per stock, Finnhub's data
replaced per contract), `PortfolioReadServiceTest` (and each holding's analysts'
target and company info — with when Finnhub answered, `null` without an answer, `riskSigns` `null` for an answer with no
figure), `HoldingWriteServiceTest`,
`ManualPositionWriteServiceTest` and `InvestorWriteServiceTest` are `@DataJpaTest`s against the real
`portfolioboss_test` database (`src/test/resources/application-test.properties`, `@ActiveProfiles("test")`), each test
rolled back automatically. The test profile caps each context's pool at 3 connections: Spring keeps every test context
it builds, and ten database test classes at the default 10, with a running `./run.sh`'s 10, passed PostgreSQL's 100
("too many clients already", 2026-10-29). The write endpoints are tested in the same two halves: `HoldingWriteControllerTest`,
`ManualPositionWriteControllerTest` and `InvestorWriteControllerTest` (`@WebMvcTest`, service mocked) for status
codes, validation messages and the JSON-only rule, the `*WriteServiceTest`s for what is stored. `ClosedPositionTest`
and `HoldingHistoryTest` cover the average-cost math, `InvestorSummaryCalculatorTest` (INVESTORS_TODO.md's worked
example among them) and `PositionTradesTest` the split between investors, `OrderCommissionTest` the default commission,
`UtilsTest` the trimming of typed text. The analysis: **no test calls Tavily, Claude, Finviz or Finnhub** (it costs money
or credits and needs the network). `ConsensusCalculatorTest` (AAPL and TTWO of the live check, MarketBeat first, the 1–5 scale's limits),
`AnalystTrendCalculatorTest` (price-target moves only, on NVDA, INTC and TTWO of the first run from the UI) and
`SignalCalculatorTest` cover the decisions; `sources.SearchResultsTest` the symbol filter and the addresses it leaves
out (a headline without its text kept by its title, who answered kept, results stored before it Tavily's),
`StockSearchesTest` the four together's credits (Finviz's news none); `TavilyClientTest` the four searches
against a fake Tavily (`MockRestServiceServer`; the news search a month since 2026-12-02); `TavilyNewsTest` (only the
results that name the stock, a stock without one answered with its credit, a failed search leaving its stock out);
`StockAnalyzerTest` the request to Claude built without sending it — the
whole user message (nothing about the holding but symbol, currency and price; a Finviz headline with its publisher and
"only the headline"), the model and effort, and the schema
derived from `StockAnalysisResult` (`null` allowed exactly where it says `@Nullable`, at most 16 such fields), plus that
the SDK's client builds with the Jackson in use, and the instructions' rules (the move reason from the news only, the news
events each once, magnitude only for a partnership or a contract, `NOT_IN_THE_LIST` never the closest type; a headline
read for what it says; the month's news, the newest weighing most);
`StockAnalysisRepositoryTest` (`@DataJpaTest`) the JSONB round trip of the result
and the search results (the news a Finviz headline with its publisher and no text), analyses stored in earlier shapes
still read (Claude's old `analystTrend`, no copy dates, no
search results, no dropped addresses, no source or publisher — Tavily's —, no move reason or news events), the latest
analysis per holding leaving out the
old page's scanned stocks' (rows written in SQL — history the entity no longer maps, still read without an error), a
listed stock's latest by symbol, and the table refusing a row of two stocks or of none; `AnalysisServiceTest`
(`@DataJpaTest`, Tavily, Finviz's client and Claude `@MockitoBean`s, the two news sources the real ones) a run, a failed
stock, the search results stored exactly as Claude read them, 404 / 400 / 503, and the news (2026-12-02): Finviz's with
its token and Tavily's news search not asked, Tavily's without it or when Finviz fails, a stock without a Finviz headline
of the month Tavily's, a stock in HKD never asked of Finviz, a stock no source gave the news of failing before its other
searches; `AnalysisControllerTest` the status codes and the JSON-only rule.
The old Recommendations page's tests (`RecommendationsReadServiceTest`, `RecommendationAnalysisServiceTest`,
`RecommendationAnalysisControllerTest`, `RecommendationsControllerTest`, `ScanServiceTest`, `ScanControllerTest`) were
deleted with it on 2026-12-01. `SyncServiceTest` (`@DataJpaTest`,
`TwsReader` — **no test connects to TWS** —, `FinvizClient`, `FinnhubClient` and `FinvizScreens` `@MockitoBean`s — the two sources of the company figures
the real ones, in their order —, `@RecordApplicationEvents`) Sync now storing the holdings with Finnhub's answer, only the
holdings in USD asked about, no key no Finnhub, with Finviz's token Finviz answering first and Finnhub not asked, busy
and unreachable storing nothing, the startup's sync and TWS off at startup,
`PortfolioSyncedEvent` published once per stored sync and never for a failed one, and the Recommendations lists:
downloaded before TWS is read and their stocks found on the same connection, the stored lists' closes read while Finviz
is off, a Finviz that fails not failing the sync, TWS off at startup leaving their closes to read; since 2026-11-30 the
sync announced only once the lists' stocks have their contracts — Sync now's and the startup's (a listener of the test
notes what it sees); since 2026-12-01 Sync now later the same evening asking IB only for the symbols not found, the
closes' time kept; since 2026-12-03 the followed stocks read on every sync — the symbol without a contract asked for, the
contract known read for its closes and targets, the contract found stored (`FollowedStocksSyncService` the real one);
`SyncControllerTest` 200, 415, 503, 409, 405. The sources (package `sources`; **no test calls Finviz or Finnhub**):
`SourcesInOrderTest` (made-up sources: the first answers and the second is asked only about the rest, a source off never
asked, one that fails sending every stock to the next, a stock no source knows left out, the answers in the symbols'
order, the console line), `FinvizScreenerReaderTest` (made-up stocks: every column of the export read by its name, the
screen's short names in another order, a percent with or without "%", a thousands separator, a market cap in millions or
with its letter, "-" never 0, the earnings date with its time — before, during and after the session —, without it, and
the screen's "Nov 20/a" in the year nearest the download, quotes and commas in a company's name, a byte-order mark and
carriage returns, an empty screen, a needed column missing, a value that isn't a figure or a date, a line of another
length, a web page, an empty answer), `FinvizClientTest` (a fake Finviz: the filters, order, columns and token sent, the
symbols in `t=` with no filter or order, a refused token, a 429 tried once more after its `Retry-After` and twice failing,
another status, no answer — the token in no message —, a token of spaces; since 2026-12-02 the news export of one stock
— `v=3`, `t=`, the token —, its 429 twice failing without the token, a symbol as Finviz writes it),
`FinvizCompanyFiguresTest` (one request for
every stock, IB's "BRK B" asked as "BRK-B" and answered under IB's symbol, the four figures out of Finviz's columns, a stock
without a row left out, 150 stocks in two requests), `FinvizScreensTest` (each screen's filters and order — the user's —,
its rows read), the news (2026-12-02, made-up rows in the real export's shape): `FinvizCsvLinesTest` (the header and
each line with its number, a quoted field with commas and doubled quotes, a byte-order mark, carriage returns and a blank
line, a line of another length, an empty answer), `FinvizNewsReaderTest` (every headline with its publisher, New York
time and address, the columns by their names in any order and case, none for a stock without news, a missing column, a
web page, an empty field, an unreadable date) and `FinvizNewsTest` (each stock alone by Finviz's symbol and answered by
IB's, a headline as a result without text at no credit, the month before today — its thirtieth day included —, a stock
without a headline of the month left out, a failure passed on) — the tests that replace `FinvizClient` run its
`finvizSymbolOf` as written (`willCallRealMethod`) —, and `FinnhubCompanyFiguresTest` (each stock from its own call, a
failed one left out); the lists (package
`recommendationlists`): `RecommendationListsDownloadServiceTest` (`@DataJpaTest`, `FinvizScreens` a `@MockitoBean`: the
three lists stored under IB's symbols, a stock sent twice stored once, nothing asked while Finviz is off, once a trading
day, a list that fails storing none, nothing to read before the first download, every symbol to find after one, the
contracts found stored and the closes read once a trading day, a symbol found before getting its contract at once; since
2026-11-29 only the first 40 of a list after its sort stored, a value stock with a P/B above 1.2 not stored, each list's
recommendations stored with their place; since 2026-12-01 a symbol not found asked for again by the next sync the same
evening, and one found then stored without marking the closes read). The lists' rules (2026-11-29/30, made-up stocks): `RecommendationListSorterTest`
(each list's order, a stock without the metric at the end by symbol, a PEG of 0 or less with them, the value list's P/B,
the first 40; the order in words, the metric it is sorted by and which way, the value list's own rule),
`RecommendationListPickerTest` (each list's threshold at its limit, exactly 15% above the target enough and 14.9% not, at
most three in the list's order; the rule in words with its numbers and metrics, each check on a stock ✓ or ✗ — HLDR of
the drawing —, a missing metric failing its check), `UpsideToTheAnalystsTargetTest`; `RecommendationListsReadServiceTest`
(`@DataJpaTest`: no list before the first download, each list in its order with its screen's count, a recommended stock's
place and every stock's upside, a stock in two lists naming the other and a held stock who holds it, the momentum and the
correlations from the stored closes, the company risks from the screen's figures and only a report ahead as the next, a
stock keeping its analysis from an earlier download, the stored lists without Finviz; since 3ג each list's rules in words
and each stock's checks, and every metric a rule names one the page has; since 2026-12-03 a followed stock still in the
lists as its first list's row, one that left them built from its own figures — no place, no other list, no checks —, its
next report the stored one even in its list's row, the latest star first, none without a star) and
`RecommendationListsControllerTest` (its JSON — `followedStocks` too —, no list before the first download, 405); the
followed stocks (2026-12-03, made-up stocks): `FollowedStocksSyncServiceTest` (`@DataJpaTest`, `FinvizScreens` and
`NextEarningsDateFromFinnhub` `@MockitoBean`s: a stock still in the lists taking the download's row without a request,
those that left them asked of Finviz in one request, the last row kept while Finviz is off, nothing marked refreshed when
Finviz fails, the next report Finnhub's, without Finnhub's key the row's report date only while it is ahead, once a trading
day, the symbols without a contract and the contracts known, the contracts found stored), `FollowedStockWriteServiceTest`
(`@DataJpaTest`: followed at IB's last close, or at the screen's price without closes, a stock followed already 409, an
unknown stock of the lists 404, stopping forgets the star, an unknown followed stock 404), `FollowedStockControllerTest`
(201 with the id, no stock 400, 409 and 404 with their reasons, a text POST 415, 204, 404, 405) and
`ChangeSinceTheStarTest` (a rise, a fall, the same price, no price at the star or now none); `ListedStockAnalysisServiceTest` (`@DataJpaTest`, Tavily, Finviz's client
and Claude `@MockitoBean`s: the analysis stored as the listed stock's own, Claude told the screen's price before the closes and IB's
last close after, a failed analysis storing nothing, an unknown stock refused before anything is searched, no key nothing
searched; since 2026-12-02 the news Finviz's with its token, Tavily's without it and when Finviz fails) and `ListedStockAnalysisControllerTest` (the run's figures, a missing stock 400, an unknown one 404, no key 503,
415, 405); `NextEarningsDateFromFinnhubTest` (a stock Finviz answered for gets Finnhub's next report and keeps its
figures and source, one Finnhub answered for not asked again, a failed call leaving its stock without one, no report in
the calendar, no key nothing asked); `FinvizScreensTest` since 3ג each filter's words and each filter on a metric of
`FinvizStock`. The alerts (package `alerts`):
`HoldingAlertsCalculatorTest` each rule at its limit (a report in 7 days counts, 8 doesn't, today counts, past doesn't, the
settings' number of days; a cut 7 days back counts, 8 doesn't, a raise and a target without an earlier one don't, two
firms two conditions; exactly −15% counts, −14.9% doesn't; exactly the 15% weight limit doesn't, 15.1% does, a limit of
20 from the settings; a warning with its type as the subject; a closed holding has only its warning checked; a type
turned off), `AlertChangesCalculatorTest` (true twice in a row one alert, no longer true ends, back again a new alert, two
firms two alerts, a key twice in one check one alert), `PortfolioWeightsCalculatorTest` (the dollar holdings and the
cash; another currency, no market value, 0 or less left out; no cash, nothing), `AlertServiceTest` (`@DataJpaTest`:
nothing before the first sync, the first check, a second check adding nothing, ended and back, a holding's warning, a
type off neither checked nor shown and its open alert left open, saving the settings checks again, the newest first with
each holding's id, "seen" and a later unseen alert; since 2026-11-30, on stored downloads of made-up stocks, a
recommendation of the latest download an alert without a holding, a stock recommended in two lists two alerts, one
without a contract none, one moving from #2 to #1 still one alert, one no longer recommended ended; since 2026-12-03 a
followed stock that fell since its star an alert, a stock held and followed one alert of a condition, a stock no longer
followed ending its alerts, one without a contract none), `FollowedStockAlertsCalculatorTest` (a followed stock has the
rules of any stock; exactly 15% below the price at the star counts, 14.9% doesn't, the settings' number, a type turned
off, no closes or no price at the star no fall),
`AlertGroupCalculatorTest` (the bell's two groups: a recommendation of a stock not held, one held, every other kind held or
not; since 2026-12-03 a fall since the star of a stock not held, every alert of a followed stock not held in
Recommendations, every alert of a held stock in Your holdings, followed or not), `AlertsReadServiceTest` (`@DataJpaTest`: the newest first with each holding's id, a stock not held without one, the
groups — a held stock's recommendation alert in Your holdings, a sold one's in Recommendations, a sold holding's warning
still a holding's, a followed stock not held's in Recommendations —, a type off not shown, each type's setting) and `AlertControllerTest` (the JSON — `group` too — and
`no-store`, 204, a number out of range or for a type without one, days not
whole, a type missing — 400 naming the line —, 415, 405); `sources.finnhub.FinnhubClientTest` Finnhub's two calls against a fake Finnhub (`MockRestServiceServer`,
shortened copies of its real answers): the earliest report of a calendar out of order, an hour not known yet, a missing
figure, an unknown symbol, a refused call, a key of spaces. The Flex reports (package `tax`; **no test calls IB**):
`FlexReportReaderTest` (a report of the real query's shape, made-up values, no account: a sale and a buy with IB's signs, a
conversion to HKD with its commission in dollars, a dividend and its tax, a fee with no stock and its cancellation, the
period IB wrote, empty sections, the three request statuses, a missing field and an unreadable one named, a `DOCTYPE`
refused, an answer that isn't XML; since session 3 IB's `fifoPnlRealized` and a trade without it, and a reverse split's
two detail rows read and a summary row skipped), `FlexClientTest` (a fake service, `MockRestServiceServer`: fetched once prepared, 1018
tried again, a refused request or report not tried again, 12 tries and still not ready, no answer and an HTTP error —
neither message holding the token —, the keys), `FlexDownloadScheduleTest` (the first download from the earliest typed
trade's year in periods of 365 days — 2024, a leap year, ends on 30 December —, a first of January on a Saturday moved
to the Monday, every period starting and ending on a weekday, the last 365 days without a trade, an update a week back,
an update on a Sunday ending on the Friday — the period IB refused in the live run —, nothing once the last weekday is
stored, a gap of more than a year, the first of January), `FlexReportStorageServiceTest` (`@DataJpaTest`: stored and
logged, the same days again add no row, a changed row replaced, a row sent twice in one report stored once, the last
stored date, IB's FIFO gain stored, a corporate action's rows stored and counted once) and `FlexDownloadServiceTest` (`@DataJpaTest`, `FlexClient` a `@MockitoBean`: no keys nothing asked, the
history oldest first, a failed period stopping the rest without an exception, an update, nothing once up to date);
`SyncServiceTest` has `FlexDownloadService` as a `@MockitoBean` (a stored
sync downloads up to its day, one that read nothing doesn't). The exchange rates (package `exchangerates`; **no test
calls the Bank of Israel**): `BankOfIsraelRatesReaderTest` (the real answer's shape — public rates around Yom Kippur 2025
—, the columns found by their names in another order, a header alone, a line with more fields than the header, a rate or
a day that can't be read and the column missing — each naming the line —, an empty answer), `BankOfIsraelClientTest` (a
fake server: the address in full, a weekend's 404 no rate, 15 days of 404 an error naming the series, an HTTP 500 without
the page, no answer), `ExchangeRatesTest` (the day's own rate, Yom Kippur and a Sunday the last before, after the last
stored and before the first none, nothing stored), `ExchangeRateDownloadScheduleTest` (nothing stored: two weeks before the
earliest day to today; every day known nothing; a holiday inside the stored stretch never asked again; a day after it from
the day after the last stored rate, one before it up to the day before the first, both two requests; a settlement day
after today not asked) and `ExchangeRateDownloadServiceTest` (`@DataJpaTest`, `BankOfIsraelClient` a `@MockitoBean`: the
first download stored, only the days after the stored ones asked, nothing asked when every day is known, a rate not
published yet asked again on the next sync, a failure printed and nothing stored); in `tax`, `UsSettlementDayEstimateTest`
(two weekdays before 28.05.2024, one from that day, a Friday's on Monday) and `SettlementDayRatesServiceTest`
(`@DataJpaTest`, `ExchangeRateDownloadService` a `@MockitoBean`: the Flex trades' and cash transactions' own settlement days
in dollars, the typed trades' estimated ones — a holding's and a manual position's —, HKD left out); `SyncServiceTest` has
`SettlementDayRatesService` as a `@MockitoBean` too (after the Flex reports, up to the sync's day; not when TWS wasn't
read). The tax itself (package `tax`, session 3; made-up trades, most at a rate of 1 through the helper `TaxTestData`):
`TaxableGainOfSharesFromOneBuyTest` (the four rows of decision 11's table), `FifoSalesCalculatorTest` (decision 3's
example — 150, not average cost's 100 —, a sale from two buys, a buy shared by two sales, the commissions spread by
quantity, a sale of more than was bought; since session 5 the average cost beside it — decision 3's example differs, the
average carried from one sale to the next, a sale of every share and a single buy the same as FIFO), `SaleTaxableGainTest` (per buy, not over the whole sale; a buy settled on a day
without a rate takes the one before; HKD, a rate not published yet and an over-sale not computed; a reason of the whole
stock first), `SettlementDayEntryTest` (six sales of a day one entry, a fee at its rate and its cancellation, a fee
without its rate left out, a sale not computed left out, agorot rounded half up; since session 5 the day's status — a tax
or a shield calculated, a 0, a sale or a fee waiting for its rate, a currency without rates, "can't be calculated" before
"waiting", an over-sale first), `TaxYearBalanceTest` (the plan's
example 2 month by month, the year's tax never below 0, a shield beyond what was paid, two days of a month settled
together, the month of the last sync not settled), `TaxYearCalculatorTest` (the balance from each entry's tax amount, the
year's taxable gain, its sales in order),
`CapitalGainsTaxCalculatorTest` (the plan's example 1: the account 2,000, the investor 2,500; the account's FIFO over every
investor's trades; a partial sale in 2025 and the rest in 2026 two years; a sale of 31 December settled in January the
new year's; a fee on a day without a sale), `FlexTradesAfterTheSplitsTest` (`SplitAdjustedFlexTradesTest` until
2026-11-22: a reverse split into a new contract translating the earlier trades, a split in the same contract translating
the open position, a position sold in full before the split untouched, a part of the open position sold before it
translated with it, IB's signs turned into the calculation's, a trade after it untouched, two splits in a row, an action
not stored as a split not followed, the shares held just before a moment, conversions left out, executions of one second
in the order of IB's ids as numbers, a commission in another currency), `SplitsInFlexCorporateActionsTest` (one row
adding the shares, two rows into a new contract, the words and the shares disagreeing, a trade missing, a stock not held,
words without "SPLIT n FOR m", money in the action, rows of another kind, a spin-off neither understood nor reported, a
later split checked against the shares an earlier one left), `OurFifoAgainstIbsFifoTest` (within a cent, more
than a cent, no gain of IB's, only sales), `CapitalGainsTaxConsoleLinesTest` (the lines of the account's years, an
investor's and the comparison, a sale that differs) and `CapitalGainsTaxServiceTest` (`@DataJpaTest`: nothing before the
first sync, the account's tax with a fee, another investor's at their Flex twins' settlement days, a typed trade without
a twin estimated, a stored reverse split followed — stored through `StockSplitDetectionService` —, an investor's trades
held through a stored split translated, a split not stored not followed); `SyncServiceTest` has `CapitalGainsTaxService`
as a `@MockitoBean` (printed after the rates, a failure not failing the sync, none when TWS wasn't read). The splits
(STOCK_SPLITS_TODO.md, session 1; made-up splits of 4 for 1 and 1 for 10): `StockSplitTest` (the arithmetic, a sale's
sign, 1 for 3 kept to 16 digits, a trade of the split's day before it and of the next day not, IB's time, the ratio in
IB's words), `StoredStockSplitsTest` (in time order; a holding's only those that kept its contract; `isStored`),
`TradesAfterTheSplitsTest` (before, on and after the split's day, a position sold in full before it untouched even when
bought again, a part sold before it translated, two investors, two splits, the commission as it was, no split nothing),
`HoldingHistoryTest` (`openPositionTrades`), `StockSplitDetectionServiceTest` (`@DataJpaTest`: stored, not stored again,
one not understood not stored, nothing without an action), `SyncServiceTest` (`StockSplitDetectionService` a
`@MockitoBean`: after the Flex reports and before the tax, at a startup without TWS too, a failure not failing the sync),
`PortfolioReadServiceTest` (no triangle after a split, each investor's quantity, the trades as typed with their
translation beside them, a position sold in full before it as it happened), `AlertServiceTest` (no `TRADES_DONT_MATCH_IB`)
and `PortfolioControllerTest` (`stockSplits`, `translatedTrades`). The confirmations (session 4):
`SettlementDayWithItsConfirmationTest` (waiting counts its calculated amount, confirmed its confirmed one — another
amount, a shield; the status the entry's while waiting, `CONFIRMED` once confirmed — an HKD day too), `TaxYearWithItsConfirmationsTest` (each day with its confirmation, example 2 with April confirmed as
−300 — the recorded balance moves, the calculated doesn't —, a confirmation whose day is no longer calculated kept as a
day of 0), `AccountTaxWithItsConfirmationsTest` (each confirmation in its settlement day's year, a year with only a
confirmation), `TaxConfirmationServiceTest` (`@DataJpaTest`: a day confirmed with its note trimmed, several days in one
request, a day confirmed already 409 with nothing of the request stored, a day without a calculated entry 400, none before
the first sync, a correction, a cancel, 404), `TaxesReadServiceTest` (`@DataJpaTest`: nothing before the first sync, the
days waiting with their calculated amounts, the months and a fee's rate, a sale's buys with both ways of its gain, a
confirmed amount counting in the year, a confirmed day keeping its amount when IB's report changes the calculation, an
investor's years never confirmed; since session 5 each day's status, and IB's report connected and stored up to its last
day — `FlexClient` a `@MockitoBean` — or not connected) and `TaxControllerTest` (`@WebMvcTest`: the JSON — `month` as
`"2026-06"`, a sale not computed without its shekels, since session 5 `flexConnected`, `flexReportsStoredUpTo`, the
statuses and the FIFO-against-average flag — and `no-store`, 503, 201, each 400 message, the service's 409 passed on, 204,
404, 415, 405). The three tax tests on the database share `TaxTestDataInTheDatabase` (an `@Import`ed helper: the synced holding,
IB's Flex rows, the rates and an investor's typed trades — one made-up year whose figures its comment works out). After a
change that tests depend on, prefer `mvn -q clean test`: a plain `mvn test` once skipped recompiling stale tests. There is no whole-app `@SpringBootTest`: it
would run `TwsPortfolioRunner` and connect to TWS. Trust `mvn`'s exit code, not the log: `-q` is silent on success, and
`target/surefire-reports/` keeps the reports of tests that have since been deleted.
