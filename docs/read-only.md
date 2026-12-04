# Hard invariant: read-only (the full text)

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

PortfolioBoss reads the account and **never places, modifies, or cancels an order**. `IbGateway`
deliberately exposes no order-placement method, and `PortfolioWrapper` overrides only the
account-reading callbacks, for the momentum the daily-bar ones (`historicalData` / `historicalDataEnd`), and the
contract details' (`contractDetails` / `contractDetailsEnd`) and Dow Jones's headlines' (`historicalNews` /
`historicalNewsEnd`) — reads too: `IbGateway` sends `reqContractDetails` and `reqHistoricalNews`. (The old
Recommendations page's scanner — `reqScannerSubscription`, `cancelScannerSubscription` and its two callbacks — was
deleted on 2026-12-01.) Do not add `placeOrder`, `cancelOrder`, or order-related `EWrapper`
callbacks — if a task seems to need them, it is the wrong project. The drawer's Weight tab and the Averaging calculator
say how many shares to sell or buy, and that is all they do: calculations on screen that send nothing anywhere and save
nothing. Likewise
"recommended" means picked by rules in code, not a price forecast, and nothing is bought.

The local API never touches the IB account either. It writes only to PortfolioBoss's own database — the
trades the user enters, through `HoldingWriteController`, the manual positions with their trades,
through `ManualPositionWriteController`, the investors with their deposits and withdrawals, through
`InvestorWriteController`, the stock analyses (`stock_analysis` rows), through `AnalysisController` and
`ListedStockAnalysisController` (a stock of the Recommendations lists, since 2026-11-29), a sync (what the startup
writes, the splits it finds in the Flex reports among it — `stock_split` —, and the Recommendations lists it downloads
from Finviz with their recommendations and their stocks' contracts — `stock_lists_download`, `listed_stock` —, and the
followed stocks' rows, next reports and contracts — `followed_stock`), through `SyncController`, the alerts' "seen" and their settings (`alert`, `alert_setting`), through
`alerts.AlertController`, the stars of the Recommendations page (`followed_stock`, since 2026-12-03), through
`api.followedstocks.FollowedStockController`, and the confirmations of the capital gains tax (`tax_confirmation`), through
`tax.TaxController` — and never creates or deletes a holding (only the sync does). `AnalysisController` and
`ListedStockAnalysisController` are the two endpoints that reach outside the
machine: they send each stock's symbol to Tavily — and, since 2026-12-02, each stock in dollars' symbol, with the
token, to Finviz for its news (`sources.finviz.FinvizNews`, while `FINVIZ_TOKEN` is set) —, and the symbol, currency,
the price (IB's, or a listed stock's — IB's last close, the screen's before its closes are read), today's date and the
search results to Claude — **never** a quantity, a cost, an
investor or the account number (AI_ANALYSIS_TODO.md, decision 8), and nothing about the portfolio
(RECOMMENDATIONS_TODO.md, decision 6) — and they run only when the user presses the button. The company figures come
through their socket (`sources.SourcesInOrder` of `CompanyFiguresSource`s), Finviz first: `sources.finviz.FinvizClient`
sends Finviz Elite only its token, a screen's filters and order and the symbols asked about, and
`sources.finnhub.FinnhubClient` sends Finnhub only a symbol (RECOMMENDATIONS_TODO.md, decision 8) — from one caller,
`sync.SyncService` (until 2026-12-01 the old page's analysis too), for each open holding in USD (MY_HOLDINGS_TODO.md, decision 10:
on a foreign exchange IB's symbol is not theirs and may be another company's) — **without a button press** on every
`./run.sh` that reached TWS, and on Sync now. The sync also downloads Finviz's three screens of the Recommendations
lists once a trading day (`recommendationlists.RecommendationListsDownloadService`), before TWS — filters only, nothing
about the portfolio — and, for every stock Finviz gave the company figures of, Finnhub's calendar is asked for the next
report (`NextEarningsDateFromFinnhub`, the symbol only). Once a trading day it also refreshes the followed stocks
(`followedstocks.FollowedStocksSyncService`, since 2026-12-03): one Finviz request of only the symbols of those that left
the lists, and Finnhub's calendar for each followed stock — the symbol only. Finviz takes the token in the address
(`https://elite.finviz.com/export/screener?type=stocks&…&auth=…`, from the Elite account's documentation, 2026-11-29;
`export.ashx` answers with a redirect), so no error of `FinvizClient` prints the address (`FinvizClientTest` checks the
token is in none). `tax.FlexClient` (CAPITAL_GAINS_TAX_TODO.md, session 1) downloads reports from IB's Flex Web Service, over
HTTPS — read only: the service gives reports and nothing else, no way to trade or move money — and sends it only the
token, the query's number and the two dates of a period, nothing about the portfolio; **without a button press**, from
`sync.SyncService` after every sync that reached TWS, and only for the days not stored yet (none after a day's first sync).
IB takes the token only in the address (`t=`), so no error of the client may print the address (`FlexClient` turns each
failure into a message of its own; `FlexClientTest` checks the token is in none). The account number in IB's reports is
never stored. `exchangerates.BankOfIsraelClient` (CAPITAL_GAINS_TAX_TODO.md, session 2) downloads the Bank of Israel's
representative rates from its public SDMX service (`edge.boi.gov.il`), over HTTPS, without a key, and sends it only the
series' name — the currency's code, `RER_USD_ILS` — and the two dates of a period, nothing about the portfolio;
**without a button press**, from `sync.SyncService` (through `tax.SettlementDayRatesService`) after every sync that reached
TWS, and only when a settlement day's rate is really missing (none on most syncs). One endpoint reads TWS, read-only and
free, through the same `ib.TwsReader` as `./run.sh`: `SyncController` (`POST /api/syncs`, Sync now: the startup's whole
reading). The alerts send nothing out of the machine (their channel is a plan for later).
`PortfolioController` and `RecommendationListsController` (`GET /api/recommendation-lists`)
stay GET-only, and `GET /api/alerts` is `AlertController`'s one
read, as `GET /api/taxes` is `TaxController`'s (Spring answers 405 to every other method). The server binds to the loopback interface only (`server.address=127.0.0.1` in
`application.properties`), there is **no CORS configuration**, and every write endpoint with a body accepts
JSON only: a page on another site can make the browser send a request to localhost without asking first
only as text or a form (415 here), while JSON, PUT and DELETE need a CORS preflight that nothing grants —
`POST /api/analysis` takes a JSON body even to analyze everything (`{}`), and
`POST /api/recommendation-lists/analysis` one with the listed stock's id (`ListedStockAnalysisRequest`), so no other site
can start a paid run, and `POST /api/syncs` and `POST /api/alerts/seen` take `{}`
(`SyncRequest`, `AlertsSeenRequest`, records with nothing in them) for the same reason — and `POST /api/followed-stocks`
one with the listed stock's id (`FollowStockRequest`). Don't add CORS
configuration, don't add an endpoint that writes anything other than PortfolioBoss's own data (what the user enters, the
analyses, a sync — the Recommendations lists, the Flex reports and the exchange rates it downloads, the followed stocks'
rows it refreshes, and the splits it stores, too —, the alerts with their settings, and the stars), and don't expose the API beyond localhost (the connection to TWS and the API are both
unencrypted, which is fine only while local).
