# Build & run (the full text)

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

Maven build ([pom.xml](../pom.xml)): Java 21, Spring Boot 4.1.1 (`spring-boot-starter-webmvc` — Spring
Boot 4's name, not `-web`), JUnit 5. [run.sh](../run.sh) is a thin wrapper around `mvn -q spring-boot:run`
(Maven from `brew install maven`); its arguments reach the app as Spring's non-option arguments:

```bash
./run.sh              # 127.0.0.1:7496 (live TWS), clientId 101
./run.sh 7497         # paper-trading port
./run.sh 7496 102     # custom clientId
```

`./run.sh` first downloads the Recommendations lists from Finviz when a download is due (once a US trading day: only when
the market has closed since the last download, `calculation.recommendations.TradingDaySchedule` —
`[recommendationlists] Finviz: fast growth 40 of 40, slow growth 40 of 453, value 34 of 247 stocks`, then
`[recommendationlists] recommended: fast growth …, …`) and refreshes the followed stocks by the same rule (`[followedstocks]
refreshed 3 followed stocks (1 out of the lists)`), then reads the portfolio from TWS once, prints it, reads the
holdings' contract details (their sector and industry) and Dow Jones targets — the followed stocks' targets too —, the
contracts of the lists' and the followed stocks' symbols not found yet (on every sync), the followed stocks' closes (on
every sync) and the lists' stocks' (once a trading day, by the same rule), asks Finviz then Finnhub for the company figures of the holdings in USD once
TWS is disconnected (and Finnhub for the next report of those Finviz answered), syncs it all into PostgreSQL, stores the
contracts found for the lists' stocks and the followed ones, checks the alerts (`[alerts] checked: 2 new
(ABCD, WXYZ), 1 no longer true`), downloads the days of IB's Flex reports not stored yet (`[tax] Flex: 41 trades, 6 cash
transactions, 0 corporate actions (2026-11-03 – 2026-11-13)`, or `[tax] Flex skipped: already read up to 13.11`), stores
the splits they brought (`[db] stored a stock split: ABCD 4 for 1 on 2026-03-10`; nothing when none is new — this step
runs at a startup without TWS too), then the Bank of Israel's dollar rates of the settlement days that have none yet (`[exchangerates] Bank of Israel: stored 3 USD
rates (2026-11-12 – 2026-11-16)`, or `[exchangerates] Bank of Israel skipped: every settlement day up to 16.11 has its USD
rate`), prints the capital gains tax of every year and our FIFO against IB's (`[tax] capital gains tax 2026: 1,234.56 ILS
on a taxable gain of 4,938.24 ILS (12 sales)`, `[tax] our FIFO against IB's: 75 of 75 sales match`), and then keeps
running: it serves the database at `http://localhost:8080/api/portfolio`, starts the UI's dev server,
and opens `http://localhost:5174` in the browser (stop everything with Ctrl+C). If TWS could not be
read this run, it serves whatever the previous sync stored instead (see "Running requires TWS" below).
The UI is a separate Vite app (Node 20.19+ — which is why react-router stays on 7.x: 8.x needs Node 22) whose
dependencies must be installed once:

```bash
cd ui && npm install     # first time only
npm run dev              # manual alternative to the auto-start; proxies /api to :8080
npm run build            # tsc -b && vite build; the type check is the only UI check for now
```

A change to `ui/tailwind.config.js` (a new color role, say) reaches a running dev server only after a restart — stop
the app and run it again: the CSS variables in `index.css` reload, but the classes built from the config don't (the
sector ring came up black on 2026-10-13, its fill classes missing; on 2026-11-05 the new highlighter showed no yellow
until the restart). Likewise a change to the Java code reaches nothing until `./run.sh` runs again, while the dev server
reloads the UI at once — a UI that reads a renamed key then gets `undefined` from the old server (2026-11-26: the
Company tab showed "From , answered NaN/NaN/NaN" until the restart).

The UI shows the portfolio as of the last sync. It reloads `/api/portfolio` after every write (trades,
manual positions, investors, deposits) and after every analysis run; new figures from IB come with a new `run.sh` or
the top bar's **Sync now** (since 2026-11-11: the startup's whole reading on demand, `POST /api/syncs`, then a reload —
the Recommendations page, the alerts bell and the Taxes page load again when the portfolio's `asOf` changes). Sync now
needs TWS open. The Recommendations page reloads `/api/recommendation-lists` after a stock's analysis. The
Taxes page reloads `/api/taxes` after every confirmation, correction or cancel.

## Settings, keys, the TWS jar, TWS and PostgreSQL

Spring's own settings are in `src/main/resources/application.properties` (loopback address, port 8080,
startup banner off so it doesn't mix with the `[ib]` lines, the database connection, `ddl-auto=validate`,
`open-in-view=false`, Hibernate's JSON column mapper — see the analysis below — and
`spring.config.import=optional:file:config/local.env[.properties]`). The database user and password come from
`PORTFOLIOBOSS_DB_USER` / `PORTFOLIOBOSS_DB_PASSWORD`; unset, it is your macOS user with no password, which Homebrew's
PostgreSQL accepts.

**The analysis needs two API keys**, `TAVILY_API_KEY` and `ANTHROPIC_API_KEY`, as `KEY=VALUE` lines in the git-ignored
`config/local.env` — Spring reads it like `application.properties` (`optional:`, so the app starts without it), and an
environment variable of the same name wins. A missing key turns only the analysis off: the app starts as usual, prints
`[ai] analysis off: TAVILY_API_KEY is not set (config/local.env)` instead of `[ai] analysis ready`, and `POST
/api/analysis` answers 503 with that name. Claude never reads or prints the file — only checks a key's name and length.
Tavily's free plan has 1,000 credits a month; a full run of 7 stocks is 35 credits and about $0.30 of Claude, so a run
every day would pass the free plan and a few a week would not — 4 credits a stock since 2026-12-02 when Finviz gives
its news (the 8 holdings' run of that day: 33). **Finnhub's key**, `FINNHUB_API_KEY`, goes in the same
file and is optional too: without it the app prints `[finnhub] Finnhub off: FINNHUB_API_KEY is not set (config/local.env)`
and only Finnhub's part is off — a holding's figures Finviz didn't give and its next report, on every `./run.sh` (their
stored answers stay). Its free plan allows 60 calls a minute; a stock is 2, so a portfolio of 10 holdings is 20 calls a run.
**Finviz Elite's token**, `FINVIZ_TOKEN`, goes in the same file and is optional too: without it the app prints
`[finviz] Finviz off: FINVIZ_TOKEN is not set (config/local.env)`, the company figures come from Finnhub alone, the
analysis's news from Tavily alone, and no
Recommendations list is downloaded (the lists stored before stay, their closes still read). Elite allows 10 requests in 5
seconds (a 429 is tried once more after its `Retry-After`); the holdings are one request, the three lists three, and an
analysis one request a stock in dollars, one after another.
**IB's Flex Web Service** (CAPITAL_GAINS_TAX_TODO.md, session 1) needs `FLEX_TOKEN` (made in IB's Client Portal under
Flex Web Service, valid up to a year, can be locked to the home IP address) and `FLEX_QUERY_ID` (the number of the
Activity Flex Query — XML, Trades as executions with `fifoPnlRealized`, Cash Transactions and Corporate Actions, its
fields in sessions 1.1 and 3.0 of the plan) in the same
file; without either the app prints `[tax] Flex off: FLEX_TOKEN is not set (config/local.env)` and downloads no report.
The Bank of Israel's rates (session 2) need no key.

**External dependency not in the repo:** the TWS API jar at `~/DevTools/twsapi/TwsApi.jar` (shared
with IBBot). It is not on Maven Central, so `run.sh` registers it once in the local Maven repository
(`~/.m2/repository/com/interactivebrokers/tws-api/local`, this machine only) and the `pom.xml`
depends on `com.interactivebrokers:tws-api:local` (`local` is just a label). After replacing the jar
with a newer TWS API, delete that `local` directory so the next `run.sh` registers it again; plain
`mvn` works only after `run.sh` has registered the jar once. `protobuf-java` is an ordinary Maven
dependency now, so `~/DevTools/google-proto-buf/` is no longer used.

**Running requires TWS/Gateway to be logged in** with *Configure → API → Enable ActiveX and Socket
Clients* on for a fresh sync. Without it (or if TWS is silent), `TwsReader` prints the
connection error, `TwsPortfolioRunner` skips the sync, and the app comes up anyway serving whatever the last successful sync
stored — an empty database (nothing has ever synced) still answers 503, same as before any sync.
The app itself never exits over TWS being unreachable; expect the stale-data case when running
outside the user's trading hours rather than treating it as a code bug.

**Running also requires PostgreSQL 17** (`brew install postgresql@17`, kept running with `brew services
start postgresql@17`) with two databases, `portfolioboss` and `portfolioboss_test` (tests only — never
point tests at the real one). The formula is keg-only, so `psql`, `createdb` and `pg_dump` are in
`/opt/homebrew/opt/postgresql@17/bin`, not on the PATH. Spring connects and runs the Flyway migrations
*before* `TwsPortfolioRunner` starts, so with PostgreSQL down the app exits with code 1 within seconds
(`Connection to localhost:5432 refused`, inside a long Spring stack trace) without touching TWS. Unlike a
TWS that is simply off, a stopped PostgreSQL is something to fix — a sync failure (a `DataAccessException`
or `TransactionException` from `PortfolioSyncService.sync`) is the only thing that still exits the app
(code 1, `[db error] ...`), because the database is required and TWS is not. To check the database side
without a live TWS run `./run.sh 7599`: nothing listens there, so it gets through Flyway and schema
validation and then serves whatever is already in the database (or 503 on a database that has never
synced) instead of exiting — stop it with Ctrl+C.

**Client id 101 is deliberate.** IBBot connects as client id `0`; TWS rejects duplicate ids, so
PortfolioBoss must keep a distinct one for both to be connected at once.
