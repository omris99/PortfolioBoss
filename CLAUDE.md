# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

It holds the rules and a map. The detail — every area's design, its decisions and its "things that are easy to break"
— is in `docs/` (moved there word for word on 2026-12-04, when this file had grown to 268KB). **Before working on an
area, read its file in the map below.**

## What this is

A read-only decision-support tool for a **long-term** Interactive Brokers portfolio — the calm counterpart to the
sibling IBBot intraday trading project (`~/DevProjects/IBBot`). A Maven / Spring Boot application (Java 21, Spring Boot
4.1.1) connects to TWS, syncs the holdings into a local PostgreSQL database on every connection (`./run.sh`) and on the
top bar's **Sync now**, and serves that database — the API always reads from the database, never straight from TWS — to
a React UI (`ui/`) of seven pages:

- **Overview** — the account's figures, what needs a look, the signals, the weights by sector and by holding (a tab per
  investor: Portfolio · Omri · Shay …).
- **Positions** — the holdings, a drawer per holding (`/positions/:holdingId`); the user enters what IB doesn't know, a
  holding's buy/sell trades (its sector and industry come from IB).
- **Averaging** calculator (`/averaging`) — buying more of several holdings at once against the cash; UI only, nothing
  saved.
- **Closed** — the closed positions, derived from the trades, plus manual positions sold before PortfolioBoss saw them.
- **Investors** — a card per investor sharing the account (cash, value, profit); the account owner is IB's residual.
- **Recommendations** (`/recommendations`) — three lists from Finviz Elite's screens (fast growth, slow growth, value),
  up to three recommendations each picked by rules in code, and the stocks followed with a star (Following).
- **Taxes** (`/taxes`) — the capital gains tax of every sale, in shekels, exactly as the Israeli broker (Phoenix)
  withholds it, to check off against its statements.

Each holding also has a momentum score from IB's daily closes, the analysts' price target from IB's Dow Jones headlines,
company figures (Finviz first, Finnhub after), alerts checked on every sync (the bell), and — only on the press of
Analyze, which costs money — an analysis of analyst ratings and news (the news from Finviz or Tavily, Claude only
extracts JSON, the code decides).

**The plans.** Every plan lives in `implementation-plans/` (the repository's root holds only README.md and CLAUDE.md).
[TODO.md](implementation-plans/TODO.md) is the plan of record — the six product principles, the settled architecture
decisions, the milestones: read it before proposing features or structural changes; a feature that doesn't trace back
to one of the six principles probably belongs in IBBot, not here. Each `*_TODO.md` holds one feature's sessions and
decisions, and [DESIGN_BRIEF.md](implementation-plans/DESIGN_BRIEF.md) the UI's design rounds (made-up sample data
only, never the real portfolio). The Recommendations page's Finviz plan is kept outside git (the user's ask) — never
name its file in a tracked file.

**Where things stand (2026-12-04).** Done: HOLDING_DETAILS_TODO.md (sessions 0–7; 8–9 are ideas), CLOSED_POSITIONS,
INVESTORS, AI_ANALYSIS, MY_HOLDINGS (sessions 1, 2, 3, 3ב and 5; session 4 — holdings that move together, a market drop
of 20% — waits; the alerts' channel is for later), CAPITAL_GAINS_TAX (sessions 1–5; still to plan: the Flex trades not
typed in, offered and split between investors), STOCK_SPLITS. The old Recommendations page (RECOMMENDATIONS_TODO.md)
was replaced by the Finviz lists and its code deleted on 2026-12-01 (its tables stay as history, unmapped); the Finviz
plan's sessions 1–5 are built, the real database is on V25, and three pieces are not yet checked live against TWS: the
contract details waited for while IB keeps answering, the month of news, the star. UI_POLISH_TODO.md (a polish, not a
redesign) is at its stage ו (left: Closed, Investors, the forms), checked on the demo database `portfolioboss_demo`. There is **no written thesis per
holding** (decided 2026-10-06: data, not text). The whole story, plan by plan: [docs/history.md](docs/history.md).

## The map: read before working on…

| Working on | Read |
|---|---|
| What was decided when, and why; a plan's state | [docs/history.md](docs/history.md) |
| Anything that sends data out, a new endpoint, a write | [docs/read-only.md](docs/read-only.md) (the full invariant) |
| Running, the keys, TWS, PostgreSQL, the jar | [docs/build-and-run.md](docs/build-and-run.md) |
| A test, or what a test class covers | [docs/tests.md](docs/tests.md) |
| Console lines, packages, naming, access modifiers, colors, changelog | [docs/conventions.md](docs/conventions.md) |
| The startup, Sync now, `TwsReader`, `IbGateway`, `PortfolioWrapper`, `RequestBatch`, the headlines, `UiLauncher` | [docs/architecture/sync-and-ib.md](docs/architecture/sync-and-ib.md) |
| A table, an entity, a repository, a migration (V1–V25) | [docs/architecture/database.md](docs/architecture/database.md) |
| `calculation`: trades' history, average cost, investors, warnings, momentum, the analysts' target, risk signs | [docs/architecture/calculation.md](docs/architecture/calculation.md) |
| The stock analysis (`ai`, Tavily, Claude), the sources (`sources`, Finviz, Finnhub) | [docs/architecture/analysis-and-sources.md](docs/architecture/analysis-and-sources.md) |
| `/api/portfolio`, the response records, the write endpoints, `ApiErrorHandler` | [docs/architecture/api.md](docs/architecture/api.md) |
| The alerts (`alerts`, the bell, its settings) | [docs/architecture/alerts.md](docs/architecture/alerts.md) |
| The capital gains tax (`tax`, Flex, the Taxes page), the exchange rates (`exchangerates`) | [docs/architecture/tax.md](docs/architecture/tax.md) |
| The stock splits | [docs/architecture/stock-splits.md](docs/architecture/stock-splits.md) |
| The UI's pages and shared pieces: weights, Weight tab, Averaging, Recommendations, top bar, drawers, hints | [docs/architecture/ui.md](docs/architecture/ui.md) |

A file in `docs/` can be long: search it (`grep`) or read the part needed rather than all of it.

## Hard invariant: read-only

- PortfolioBoss reads the account and **never places, modifies, or cancels an order**. `IbGateway` deliberately exposes
  no order method, and `PortfolioWrapper` overrides only reading callbacks (the account's, `historicalData` /
  `historicalDataEnd`, `contractDetails` / `contractDetailsEnd`, `historicalNews` / `historicalNewsEnd`). Do not add
  `placeOrder`, `cancelOrder`, or order-related `EWrapper` callbacks — if a task seems to need them, it is the wrong
  project. The Weight tab and the Averaging calculator only say how many shares to sell or buy, on screen; "recommended"
  means picked by rules in code, not a price forecast, and nothing is bought.
- The local API never touches the IB account. It writes only PortfolioBoss's own data: what the user enters (trades,
  manual positions, investors and their deposits, the stars, the tax confirmations, the alerts' "seen" and settings),
  the analyses, and a sync (what the startup writes, and the Recommendations lists, the followed stocks' rows, IB's Flex
  reports, the exchange rates and the stock splits it downloads or finds). It never creates or deletes a holding — only
  the sync does.
- What leaves the machine, and nothing more:
  - **Tavily and Claude**, only when the user presses Analyze (`AnalysisController`, `ListedStockAnalysisController`):
    the symbol, currency, price, today's date and the search results — **never** a quantity, a cost, an investor, the
    account number or anything about the portfolio.
  - **Finviz Elite** (`sources.finviz.FinvizClient`): only its token, a screen's filters and order, and the symbols asked
    about — the holdings' company figures on every sync, the three lists and the followed stocks once a trading day, and
    each stock's news for an analysis. **Nothing outside the lists may require Finviz**: without its token, or when it
    fails, every other piece falls back (Finnhub, Tavily).
  - **Finnhub**: a symbol only, for each open holding in USD (on a foreign exchange IB's symbol may be another company).
  - **IB's Flex Web Service** (`tax.FlexClient`): the token, the query's number and a period's two dates — after a sync
    that reached TWS, only for the days not stored yet.
  - **The Bank of Israel** (`exchangerates.BankOfIsraelClient`, no key): the series' name and a period — only when a
    settlement day's rate is really missing.
  - The alerts send nothing out.
- Finviz and Flex take their token in the address: no error of their clients may print the address (each turns a
  failure into a message of its own; `FinvizClientTest` and `FlexClientTest` check it).
- The server binds to the loopback interface only (`server.address=127.0.0.1`), there is **no CORS configuration**, and
  every write endpoint with a body accepts JSON only — even when there is nothing to send (`{}` for `POST /api/analysis`,
  `/api/syncs`, `/api/alerts/seen`) — so no page on another site can start a write or a paid run (a text or form POST
  is 415; JSON, PUT and DELETE need a CORS preflight nothing grants). The read controllers stay GET-only. Don't add CORS
  configuration, an endpoint that writes anything other than PortfolioBoss's own data, or exposure beyond localhost (the
  connection to TWS and the API are unencrypted, fine only while local).
- The API keys are in the git-ignored `config/local.env`. **Claude never reads or prints that file** — at most it checks
  a key's name and length.

## Build & run

```bash
./run.sh              # 127.0.0.1:7496 (live TWS), clientId 101
./run.sh 7497         # paper-trading port
./run.sh 7496 102     # custom clientId
./run.sh 7599         # nothing listens there: checks the database side, serves the last sync
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/portfolioboss_demo ./run.sh 7599   # the demo database
```

`./run.sh` wraps `mvn -q spring-boot:run`. It downloads the Recommendations lists when due (once a US trading day),
reads TWS once, syncs everything into PostgreSQL, checks the alerts, downloads the missing Flex days and exchange rates,
prints the tax, then serves the API on `http://localhost:8080` (loopback), starts the UI's dev server and opens
`http://localhost:5174`. Ctrl+C stops everything. The order and every console line: docs/build-and-run.md and
docs/architecture/sync-and-ib.md.

```bash
cd ui && npm install     # first time only (Node 20.19+, which is why react-router stays on 7.x)
npm run dev              # manual alternative to the auto-start; proxies /api to :8080
npm run build            # tsc -b && vite build — the UI's only check
mvn -q test              # prefer `mvn -q clean test` after a change tests depend on
```

What it needs:
- **TWS or Gateway logged in**, with *Configure → API → Enable ActiveX and Socket Clients*. Without it the app still
  comes up and serves the last sync (503 only on a database that has never synced) — expected outside trading hours,
  not a bug. **Client id 101** is deliberate: IBBot uses 0, and TWS refuses a duplicate id.
- **The TWS API jar** at `~/DevTools/twsapi/TwsApi.jar` (not on Maven Central): `run.sh` registers it once as
  `com.interactivebrokers:tws-api:local` in `~/.m2`; after replacing the jar, delete that `local` directory. Plain `mvn`
  works only after `run.sh` registered it.
- **PostgreSQL 17** (`brew install postgresql@17`, a brew service; keg-only — `psql`, `createdb` and `pg_dump` are in
  `/opt/homebrew/opt/postgresql@17/bin`) with `portfolioboss` and `portfolioboss_test` (tests only — never point tests
  at the real one). With PostgreSQL down the app exits with code 1 within seconds: unlike TWS, the database is required,
  and a failed sync write is the one thing that exits the app (`[db error]`).
- **Optional keys** in `config/local.env` (`KEY=VALUE`; an environment variable of the same name wins): `TAVILY_API_KEY`
  and `ANTHROPIC_API_KEY` (the analysis), `FINNHUB_API_KEY`, `FINVIZ_TOKEN`, `FLEX_TOKEN` and `FLEX_QUERY_ID`. A missing
  key turns off only its part, with a startup line (`[ai] analysis off: TAVILY_API_KEY is not set (config/local.env)`).
- A change to `ui/tailwind.config.js` reaches a running dev server only after a restart, and a Java change only after
  `./run.sh` runs again — while the dev server reloads the UI at once, so a UI reading a renamed key gets `undefined`
  from the old server.

Tests (detail: docs/tests.md):
- **No test connects to TWS or calls Tavily, Claude, Finviz, Finnhub, IB's Flex service or the Bank of Israel** (money,
  credits, the network): fake servers (`MockRestServiceServer`) and `@MockitoBean`s stand in.
- Database tests are `@DataJpaTest`s against the real `portfolioboss_test` (`@ActiveProfiles("test")`), each rolled
  back — PostgreSQL is never mocked. The test profile caps each context's pool at 3 connections (ten classes at the
  default 10, with a running app, passed PostgreSQL's 100).
- Controllers are `@WebMvcTest`s with the service mocked (status codes, messages, the JSON-only rule). There is no
  whole-app `@SpringBootTest`: it would run `TwsPortfolioRunner` and connect to TWS.
- Trust `mvn`'s exit code, not the log: `-q` is silent on success, and `target/surefire-reports/` keeps reports of
  deleted tests. `ArchitectureTest` (ArchUnit) checks the package dependencies.
- Fixtures in the shape of the user's real reports get every value made up.

## Architecture in brief

**One flow.** `Main` starts Spring Boot; `TwsPortfolioRunner` (an `ApplicationRunner`, a `@Component` of its own so test
slices skip it) runs `sync.SyncService.syncAtStartup()` once the web server listens, then `UiLauncher`. Sync now
(`POST /api/syncs`) runs the same flow, `syncNow()`. The flow: the lists' download and the followed stocks' refresh
(Finviz, once a trading day) → `ib.TwsReader` reads TWS on one connection (the portfolio from `reqAccountUpdates`, which
gives the real quantity and **average cost**; contract details; Dow Jones headlines; contracts by symbol; daily closes)
→ the company figures through `sources.SourcesInOrder` (Finviz, then Finnhub) → `db.PortfolioSyncService` stores it in
one transaction → `PortfolioSyncedEvent` → the alerts → the Flex reports → the stock splits → the Bank of Israel's rates
→ the tax printed. `ib.TwsReader` is **the one place that connects to TWS** (one reading at a time; another while one
runs is 409, TWS unreachable 503); don't add a second entry point or a second place that connects. Detail:
docs/architecture/sync-and-ib.md.

**The packages** (`portfolioboss.*`):

| Package | Holds |
|---|---|
| `ib` | What IB reports (`Holding`, `PortfolioSnapshot`, `DailyClose`, `TwsReading`, …) and the code that reads it |
| `sources` | The sockets (`CompanyFiguresSource`, `NewsSource`) and their records; a folder per source: `finviz`, `finnhub` |
| `ai` | The analysis: `TavilyClient`, `TavilyNews`, `StockAnalyzer` (Claude), `StockAnalysisPipeline`; Claude's answer's records *are* its JSON schema |
| `model` | Values the whole app shares: enums, warnings, labels |
| `calculation` | Only computation — pure Java, no Spring, database or IB API; unit tested directly |
| `db` | Entities and repositories (a folder per feature) |
| `api` | Controllers, read and write services, `api.request` / `api.response` |
| `sync` | `SyncService`, `PortfolioSyncedEvent`, `StockSplitDetectionService` |
| `recommendationlists`, `followedstocks` | Flows under `sync`: the lists' download, the followed stocks' refresh |
| `alerts` | The alerts, whole: data, rules' use, tables, service, controller, `request/`, `response/` |
| `tax` | The capital gains tax, whole: Flex, the calculation's service, confirmations, `TaxController` |
| `exchangerates` | The Bank of Israel's rates |
| `exceptions`, `utils` | The app's own exceptions; the one helper shared by several layers (`Utils`) |

Dependencies point one way, without a cycle: `utils ← ai ← model ← calculation ← db ← api`; `ib` uses none of them and
is used by `calculation`, `db` and `api`; `sources` is a source of data like `ib`, used by `ai` too — so `sources` never
uses `ai`; `recommendationlists` and `followedstocks` are under `sync` and never use it (`followedstocks` uses
`recommendationlists`, never the reverse); `tax` is under `sync` and never uses `api` (hence its own controller);
`exchangerates` is under `tax` and uses only `exceptions`; `alerts` sits on top and nothing uses it — the sync announces
itself with `PortfolioSyncedEvent`. `calculation` holds only what computes; the data lives where it comes from (`ib`,
`ai`, `sources`) or, when shared, in `model`. Detail: docs/conventions.md.

**The database.** Flyway migrations in `src/main/resources/db/migration/` (V1–V25); `ddl-auto=validate`, never `update`
or `create`. Easy to break, everywhere:
- A migration that has run is never edited (Flyway checks its checksum): a change is a new `V26__….sql`.
- `./run.sh` applies a new migration before it knows whether TWS answers: **back up before any `./run.sh` that brings a
  migration** (`scripts/backup-db.sh`, to `~/PortfolioBossBackups`, named by the day — rename an earlier backup of the
  same day first), and check the dump's row counts against the database. A migration that moves or deletes real data is
  tried first on a scratch copy of the real database; a live check that writes test data runs on a scratch copy too
  (`SPRING_DATASOURCE_URL`).
- Figures from IB are `DOUBLE PRECISION` under `Double`; amounts typed by hand are `NUMERIC` under `BigDecimal` (a
  `NUMERIC` column under a `Double` field fails validation at startup).
- `JSONB` columns go through `db.JsonColumnMapper` (the API's Jackson: a date as `"2026-10-05"`).
- `HoldingEntity` (a stored row), `ib.Holding` (one IB reading) and `HoldingResponse` (what the UI gets) are three
  different things on purpose; the derived math lives on `ib.Holding` only.
Detail: docs/architecture/database.md.

**The API's JSON.** The response records live in `api.response` (a feature package keeps its own) and only hold the
shape; their component names **are** the JSON keys, which `ui/src/types/` mirrors by hand — nothing checks the two
agree. A key is renamed or removed only together with `ui/src/types` and every reader of it, in the same change;
otherwise add fields. `Utils.finiteOrNull` turns IB's `NaN` into `null` (Jackson would write the string `"NaN"`).
Request bodies are records in `api.request`, checked by `@Valid` (`spring-boot-starter-validation` must stay in
`pom.xml`, or `@Valid` is silently ignored); `ApiErrorHandler` makes every error a `ProblemDetail` whose `detail` the UI
shows as it is. After every write the UI reloads all of `/api/portfolio`. Detail: docs/architecture/api.md.

**The UI.** Vite on port 5174 (`strictPort`; `TwsPortfolioRunner.UI_PORT` must match), proxying `/api` to 8080; React,
Tailwind, Radix primitives for focus and keyboard (dialog, popover, dropdown menu, tooltip — only the tooltip pinned, to
1.2.16, which shares its inner Radix parts with the installed dialog and popover). Its rules:
- Colors are the design system's roles only (`ui/tailwind.config.js` defines no raw color; the values are CSS variables
  in `ui/src/index.css`; the recurring pieces are classes in `ui/src/lib/styles.ts`). Green and red mean profit and
  loss and the signal's tones only; the two warning levels differ by shape and lightness (`WarnMark`); the only red fill
  is the confirm dialog's Delete; `chart-1` … `chart-4` only tell sectors apart; `highlight` (#ffe94d) marks a date to
  look at; the one gradient is the Averaging calculator's box of what to know.
- No `title` anywhere: one sentence about one thing is a `Hint` on the thing; longer explanations are the one "?"
  (`HelpOnHover`). Dates are dd/mm/yyyy everywhere. Words, not generic tags.
- The page is never narrower than 1200px (`min-w-page`, the content column at its narrowest): a narrower window scrolls
  sideways, nothing squeezes — so a new piece must fit a 1200px window without words running into each other.
- Rules the UI copies from Java by hand — change both together: `lib/orderCommission.ts` ↔
  `calculation.OrderCommission`; `wholeAccountOf` in `graphs/portfolioWeights.ts` ↔ `PortfolioWeightsCalculator`;
  `alerts/alertTexts.ts`' ranges ↔ `ThresholdUnit`; `stockSplits/sharesAsTheyWereThen.isBeforeTheSplit` ↔
  `StockSplit.isBeforeTheSplit`; `BrokerRecordedAmountForm`'s digits and note length ↔ `TaxConfirmationRequest`.
- Never real portfolio data in a screenshot: the demo database only. Don't press Analyze to check something (it costs).
Detail: docs/architecture/ui.md.

## Conventions

The full text, with every console line: [docs/conventions.md](docs/conventions.md).
- **Console prefixes** are the package's name: `[ib]`, `[db]`, `[ai]`, `[sources]`, `[finviz]`, `[finnhub]`,
  `[recommendationlists]`, `[followedstocks]`, `[alerts]`, `[tax]`, `[exchangerates]`, `[api]`, `[ui]`, each with its
  `… error`. `calculation`, `model`, `utils` and `exceptions` print nothing.
- **A feature of several files gets a package of its own**, named after it, holding all of it (the user's call: files
  spread over the layers' packages are "really bad"); only what is general goes to `calculation`.
- **Readability over brevity**, in Java and TypeScript: descriptive names, never one-letter variables (`e` in a `catch`
  is fine), small functions and components with a single job. Long, meaningful names in the user's own words; explain an
  unfamiliar Java construct before using it (he rejected a generic method's `private <K>`, and a class named after a
  rule).
- **Explicit access modifiers** in `src/main`: `public` for what another package needs; `protected`, not the unmarked
  package-private default, for what is internal to the package; `private` for what only Spring calls (controllers'
  constructors and endpoint methods, `TwsPortfolioRunner`'s constructor); JPA entities' empty constructors stay
  `protected`.
- **`static` only with a real reason** (`main`, helper classes with a private constructor, a factory that computes
  before the record exists); constants stay `static final`. A computation with several inputs is a record of those
  inputs with ordinary methods (`ConsensusCalculator(sources, marketPrice).consensus()`), not a static method.
- **Changelog**: a notable change bumps `AppMetadata.VERSION` and adds an entry at the top of the changelog comment
  below the class (`VERSION x.y.z: [short title]`, then one ` * ` line per cohesive change). It is written with the
  `/changelog` skill, which only the user invokes.
- **Reuse from IBBot** is by copying self-contained pieces, never shared modules.

## Keeping the docs up to date

When a change lands, update the file of its area in `docs/` (and `docs/history.md` for a plan's progress). Change this
file only when a rule, the state in "Where things stand", or the map changes — keep it short: detail goes to `docs/`.
