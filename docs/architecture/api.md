# Architecture: the API

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

## Reading: /api/portfolio

`PortfolioController` (Spring MVC) serves `GET /api/portfolio` through `PortfolioReadService`
(`@Transactional(readOnly = true)`, since `open-in-view=false` means entities must be read inside the
transaction): 503 until a sync has ever stored an `account_state` row, then 200 with `Cache-Control:
no-store` and a `PortfolioResponse` built from the latest sync — including closed holdings, which the UI
filters. `PortfolioReadService` puts the whole response together: its private methods build each holding
(`holdingResponseOf`), the closed positions and the investors' cards. The response records only hold the result — at
most a constructor that copies fields from one entity or one computed object (`TradeResponse(TradeEntity)`,
`MomentumResponse(Momentum)`, `InvestorResponse(InvestorEntity, InvestorSummary)`, …). They live in
`api/response/`; Jackson
turns them into JSON, so their component names **are** the JSON keys (`ui/src/types/portfolio.ts` mirrors them, by
hand: nothing checks that the two agree, and a key the UI no longer finds is `undefined`, not an error) — a key is
renamed or removed only together with `ui/src/types` and every reader of it, in the same change (MY_HOLDINGS_TODO.md
session 3 moved four so, into `companyInfo`); otherwise add fields. Beyond the original IB
fields, `HoldingResponse` also carries `id`, `conId`, `sector` (IB's since 2026-11-05, see below), `status`, and — derived via
`calculation.HoldingHistory`, see above — `firstBuyDate`, `lastSellDate`, `holdingDays` and `trades`
(a `List<TradeResponse>`, one entry per `trade` row), and `warnings` (a `List<model.HoldingWarning>`, see above);
the UI reads all of them. `HoldingWarning` and its enum go into the JSON as they are, with no `*Response` copy — the
same as `HoldingStatus` and `TradeSide` — so their names are JSON keys and values too.
`PortfolioResponse.closedPositions` (at the top level) is every holding's and then every manual position's closed
positions, each investor's apart, as `ClosedPositionResponse`s (`holdingId`, `symbol`, `currency`, `sector`, the
dates, `holdingDays`, `quantity` — the shares **sold** —, the average prices, `realizedPnl`, `realizedPnlPercent`,
`warning` — `null`, or the over-sell message, which the UI shows as it is in an orange row under the position —,
`commissions`, `source` (`ClosedPositionSource`: `TRADES` for a holding, `MANUAL`), `manualPositionId`, `note` (the
manual position's), `remainingQuantity`, `trades` — the period's own `TradeResponse`s, picked by `tradeIds` — and
`investorId`) — from open holdings as well as closed ones, since a holding still open today may have been sold in full
or in part before. The UI sums the realized P&L per currency — in all, per investor, and per position for its "By
investor" table (no endpoint does it). `PortfolioResponse.investors` (added after it) is one
`InvestorResponse` per investor, the account owner first: `id`, `name`, `accountOwner`, the `InvestorSummary` figures
and its derived ones, `realizedPnlByCurrency` (a `{"HKD": 950, "USD": 500}` map), `cashMovements`
(`CashMovementResponse`s) and `warnings` (`model.InvestorWarning`, as it is). `HoldingResponse.investorQuantities`
(`InvestorQuantityResponse(investorId, quantity, sharesValue, sharesCost, unrealizedPnl, unrealizedPnlPercent)` — one
`InvestorPart` each, only investors holding some of it; the four figures were appended in INVESTORS_TODO.md session 4)
and `TradeResponse.investorId` were appended for the split. `HoldingResponse.momentum` (appended last) is a
`MomentumResponse` — `Momentum`'s figures, its five checks, `percentBelowHigh`, `score` and `label` (`MomentumLabel` goes
into the JSON as it is), then (appended 2026-10-26) the year's figures, `monthsInMarket` and `percentBelowHigh52Weeks` —
or `null` while no closes are stored for the holding: `PortfolioReadService` loads the closes of
every holding and of SPY in one query, and hands each holding's, with SPY's, to `Momentum.of`. `HoldingResponse.analysis`
and `signal` (appended after it) are the latest analysis and the dot: a `StockAnalysisResponse` — `analyzedAt`, `model`,
`consensus` (`model.AnalystConsensus` as it is, chosen on this read against IB's latest price; `null` without any source),
`analystTrend` (the code's since decision 18, under the key that carried Claude's) with `raisedTargetCount` /
`loweredTargetCount` (appended), and the rest of `StockAnalysisResult` as it is (each action with its
`sourcePublishedDate`; `moveReason` and `newsEvents` appended at the end on 2026-10-27 — the drawers show the move reason
under the news, the events only in a listed stock's drawer, without points —, and `newsAnsweredBy` after them on
2026-12-02: the stored news' `answeredBy`, "Finviz" or "Tavily", `null` for an analysis without its search results,
before 2026-10-10) — or `null`
while the holding has never been analyzed, and the
`HoldingSignal`, `null` without an analysis; `PortfolioReadService` loads the latest analysis of every holding in one
query. Appended after them (MY_HOLDINGS_TODO.md, session 2, 2026-11-04/05), what the old page's scanned stock had, shown
only — none of it changes the dot: `analystTarget` (an `AnalystTargetResponse`, from the holding's
stored Dow Jones targets against IB's latest price, counted back from the last sync's day — `account_state.as_of`),
`companyInfo` and `industry` (IB's `category`; `sector` is IB's `industry` — the market's names, decision 11). A
`CompanyInfoResponse(answeredBy, answeredAt, nextEarningsDate, reportsWithin14Days, companyFacts, riskSigns)` (session 3,
the same record a listed stock's `ListedStockResponse` has; `answeredBy` — "Finviz" or "Finnhub", the Company tab's "From Finviz, answered
…" — and `answeredAt` in place of `finnhubAnsweredAt` since 2026-11-26) is what the first source answered — its records
as they are — with the risk signs and the
timing note worked out on this read, built once, by its copy constructor from a `RiskSignsCalculator` (which holds
the source's answer and the closes; the calculator knows nothing of the response), the answer's time and the day the
note counts from; `riskSigns` is `null` when the source gave none of the four figures (not checked, which `[]` would
hide — an ETF), and `companyInfo` itself `null` while no source ever answered for the holding (not in USD, no key, every
call failed). For a holding, `answeredAt` is the `stock` row's `fetched_at` and the note counts from the last sync's
day (`PortfolioReadService.companyInfoOf`). Two more queries: the stored targets and the `stock` rows of every holding. `PortfolioResponse.estimatedAnalysisCost` (appended last, at the top level) is what the Analyze buttons quote
before a paid run, in place of a figure written by hand: an `EstimatedAnalysisCostResponse(costUsdPerStock,
tavilyCreditsPerStock, basedOnAnalyses)` — the average over those same latest analyses (`StockAnalysisEntity.costUsd()` /
`tavilyCredits()`), so the older, cheaper runs of fewer searches don't count; `BigDecimal`s to 4 places — or `null`
before the first analysis. `asOf` is an ISO-8601 string. `portfolioboss.utils.Utils.finiteOrNull` turns IB's `NaN` / infinity into
`null` for both JSON and the database (`nanIfNull` is the reverse, used by `toIbHolding()`); without it
Jackson writes the *string* `"NaN"`, which breaks the UI's `number | null` types. The port is `server.port`
in `application.properties`; `ui/vite.config.ts` proxies `/api` to it.

## Writing: trades, manual positions, investors

`HoldingWriteController` serves the writes through `HoldingWriteService` (`@Transactional`, the write-side
twin of `PortfolioReadService`): `POST
/api/holdings/{holdingId}/trades` (201 + the new trade as a `TradeResponse`), `PUT /api/trades/{tradeId}`
(200 + the trade) and `DELETE /api/trades/{tradeId}` (204) — the last two for any trade, a manual position's too.
`PUT /api/holdings/{holdingId}/sector` and its `SectorRequest` were removed on 2026-11-04 (MY_HOLDINGS_TODO.md,
decision 11: a holding's sector comes only from IB; the request now answers 404, `HoldingWriteControllerTest` pins it).
`ManualPositionWriteController` / `ManualPositionWriteService` (same pattern) serve `POST /api/manual-positions`
(201 + a `ManualPositionResponse` with the id; the body, `NewManualPositionRequest`, carries the details plus a first
buy and first sell of the same quantity, so the position always has a sell to show — its cross-field rule, sell date
not before buy date, is an `@AssertTrue` private method), `PUT /api/manual-positions/{id}` (204, details only:
`ManualPositionRequest`), `DELETE /api/manual-positions/{id}` (204, its trades deleted with it) and `POST
/api/manual-positions/{id}/trades` (201, a `TradeRequest`). The symbol and currency of a manual position are stored in
capitals. A manual position's **last sell** can be corrected but not deleted or turned into a buy — it would vanish
from the closed positions — so `HoldingWriteService` answers that with 409 Conflict. `InvestorWriteController` /
`InvestorWriteService` serve `POST /api/investors` (201 + an `AddedInvestorResponse`) and `PUT
/api/investors/{investorId}` (204, a rename — the owner too) with an `InvestorRequest(name)`; a name already taken,
ignoring case, is 409, and the account owner is created only by V4, never by the API. `POST
/api/investors/{investorId}/cash-movements` (201), `PUT /api/cash-movements/{movementId}` (200) and `DELETE
/api/cash-movements/{movementId}` (204) take a `CashMovementRequest(movementDate, type, amount, note)`; a deposit for the
account owner is 400 — the owner's cash comes from IB. `TradeRequest` and `NewManualPositionRequest` gained an optional
`investorId`: a new trade without one is the account owner's, a **correction without one keeps the trade's investor**,
and an id that doesn't exist is 400 (`InvestorWriteService.investorOfTrade`, used by both trade services). After a
write the UI reloads all of `/api/portfolio`, so the endpoints stay small. The bodies are the `api/request/` records
(`TradeRequest`, `NewManualPositionRequest`, `ManualPositionRequest`, `InvestorRequest`,
`CashMovementRequest`), checked by `@Valid` before the method runs, with
limits that mirror the columns (`@Digits(integer = 14, fraction = 6)` for a price or commission in `NUMERIC(20,6)`,
with its own readable message; a quantity is a **whole number** of shares, `@Digits(integer = 14, fraction = 0)` —
"must be a whole number (at most 14 digits)", which also rejects a raw `10.0` since it counts the decimals as
written; `@Size` for the `VARCHAR`s, `@PastOrPresent` dates). A trade's price is required (`@NotNull`, since
2026-10-13 — "price: must not be null"; the table refuses it too, V8), and 0 is a price. A commission left empty stores
the default (`OrderCommission.orDefault`); 0 is a commission too. A manual position's sector and a note are trimmed,
and blank becomes `null`.
An unknown id is a `ResponseStatusException` with 404. `ApiErrorHandler` (`@RestControllerAdvice extends
ResponseEntityExceptionHandler`) makes every error a `ProblemDetail` JSON body (`status`, `title`, `detail`)
and overrides only the validation case, so that `detail` names the fields — `"quantity: must be greater than
0"`, sorted, in English (Hibernate Validator ships no Hebrew messages). The UI shows that `detail` as it is;
its write calls are all in `ui/src/lib/apiClient.ts`, named after the service's methods.
Things that are easy to break:
- `spring-boot-starter-validation` must stay in `pom.xml`: without it `@Valid` is silently ignored — no
  startup error, invalid input just reaches the database.
- IB's average cost spreads the commissions over every share, so it has more decimal places than the 6
  `@Digits` allows (`188.2990476`, found in the live check): the UI's `TradeModal` rounds it to 4 places when it
  prefills a price. Anything else that sends an IB figure as a trade amount has to round it too.
- `consumes = APPLICATION_JSON_VALUE` states the JSON-only rule, but it is not the only guard: a
  `@RequestBody` record can only be read from JSON, so another `Content-Type` gets 415 even without it (tried).
