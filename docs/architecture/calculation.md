# Architecture: the calculation

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

`portfolioboss.calculation` holds only the computation — split on 2026-10-09 at the user's request, since most of its
files were not calculations: `HoldingHistory`, `ClosedPosition`, `TradeFact`, for the investors `PositionTrades`,
`InvestorPart`, `CashMovementFact`, `InvestorSummary`, `InvestorSummaryCalculator`, for the momentum `Momentum`, for the
analysis `ConsensusCalculator`, `AnalystTrendCalculator` and `SignalCalculator`, `ReturnsCorrelation`,
`AnalystTargetCalculator`, `RiskSignsCalculator` (the risk signs and the timing note, a holding's and a listed stock's),
for the Recommendations lists `TradingDaySchedule` (`ScanSchedule` until 2026-12-01), `RecommendationListSorter`,
`RecommendationListPicker` and `UpsideToTheAnalystsTarget`, `OrderCommission` (the default commission), and since 2026-11-11 `DailyClosesWithSpy`
(stored closes with SPY's: a stock's momentum) and `PortfolioWeightsCalculator(openHoldings, cash)` (a holding's share of
the whole account — the dollar holdings worth more than 0 plus IB's cash, not `netLiquidation` —, the twin of
`wholeAccountOf` in `ui/src/components/graphs/portfolioWeights.ts`: change both together) — pure Java, no
Spring and no database, so it is unit tested directly. What it computes on comes from four packages of plain data:
`ib` (what IB reports, above), `ai` (Claude's answer, below), `sources` (the company figures, Finviz's or Finnhub's) and
**`model`** — the values the
whole app shares: the enums the entities and the JSON share with the computation (`TradeSide`, `HoldingStatus`,
`CashMovementType`), the warnings (`HoldingWarning`, `HoldingWarningType`, `InvestorWarning`, `InvestorWarningType`), the
labels (`MomentumLabel`, `AnalystTrend`, `HoldingSignal`, `RiskSign`), `AnalystConsensus`, and the Recommendations
lists' `RecommendationList`, `ScreenedStock`, `RuleInWords` and `RecommendationCheck` (the old page's `HotStockLabel`,
`NotPickableReason`, `WeighedNewsEvent` and `WeighedAnalystMove` were deleted on 2026-12-01) (see
Conventions for which package uses which).
A holding's
`firstBuyDate`, `lastSellDate`, `holdingDays` and closed positions are derived from its `trade` rows, never stored:
`HoldingHistory.of(List<TradeFact>)` walks them in chronological order (a buy before a sell on the same date) tracking
a running quantity, and splits them into **position periods** (the private record `PositionPeriod`): a buy while flat
opens one, and the sell that brings the quantity back to (near) zero — or below it, an over-sell the quantity check
then points at — closes it. A long-term holding is often sold in full and bought again later, and without this the
first-ever buy date would belong to an unrelated stretch of ownership. The dates come from the last period; every
period that **has a sell** — closed, or still open after a partial sell — becomes a `ClosedPosition` in
`HoldingHistory.closedPositions`: the shares sold so far, at **average cost** (chosen over FIFO in CLOSED_POSITIONS_TODO.md). The private
`AverageCostCalculator` walks the period's trades: each share sold costs the average of the shares held at that
moment and takes the same share of the buy commissions with it, and the sell back to zero takes whatever is left, so
a closed period adds up exactly. `ClosedPosition` keeps raw totals — dates, `boughtQuantity`, `soldQuantity`,
`soldCost`, `sellProceeds`, `commissions` (every sell's, plus the buys' part that left with the shares sold),
`remainingQuantity` (0 once closed) and `tradeIds` — from which it derives the average prices (buy over the shares
sold, sell over the shares sold) and `realizedPnl` with its percent of `soldCost`. Every trade has a price (V8), so the
only period with no realized P&L is one that sold more than it bought (an over-sell) — the extra shares' proceeds
would count as pure profit — and `ClosedPosition.warning()` says so in English. A sell entered while already flat is treated as a data-entry mistake and silently ignored, never rejected. `holdingDays` counts to `lastSellDate` when `CLOSED`, or to the last sync's date (`account_state.as_of`,
not the system clock, so the number doesn't drift between page loads) when `OPEN` — and is never negative: a
buy dated after that sync (entered today while serving an older sync, e.g. with TWS off) counts as 0 days. `HoldingRepository
.findByAccountOrderById`'s `@EntityGraph(attributePaths = "trades")` loads a holding's trades in the same
query instead of one extra query per holding (`ManualPositionRepository.findAllByOrderById` does the same);
`TradeEntity.toTradeFact()` reduces a row to what the computation needs (id, investor, date, side, quantity, price,
commission). `HoldingEntity.tradeHistory()` is the history of all of a holding's trades together — its dates and
warnings in `HoldingResponse`. `toPositionTrades()`, on `HoldingEntity` and `ManualPositionEntity` alike, builds a
`PositionTrades` (symbol, currency, the IB figures or `null` for a manual position, every trade) that splits them by
investor: `historyOf(investorId)` runs `HoldingHistory.of` on one investor's trades only, so the **closed positions are
per investor** (one investor can sell out of a holding the other still holds), and `quantitiesByInvestor` gives each
other investor the sum of their trades and the account owner IB's position minus those. `partsByInvestor` turns that
into an `InvestorPart` per investor (`quantity`, `sharesValue`, `sharesCost`, derived `unrealizedPnl` and its percent),
worked out the same way as the cards — another investor's value is their quantity × IB's market price and their cost
`heldCost`, the owner's are IB's value and cost minus the others' — so the parts add up to IB's row for the holding and,
over every holding, to each investor's card: `InvestorSummaryCalculator` sums the same `sharesValueOf` / `sharesCostOf`.

The investors (INVESTORS_TODO.md): the **account owner is the residual** — the owner's cash, total value and shares cost
are IB's minus the other investors', so the cards always add up to exactly what IB reports, missing trades or not.
Another investor's cash = deposits − withdrawals − buys + sells − commissions (`TradeFact.cashFlow()`,
`CashMovementFact`), derived on every read and never stored; their shares value is their quantity × IB's market price,
their cost `HoldingHistory.heldCost` (the average cost of the shares still held, from the same `AverageCostCalculator`).
Profit is from the shares only, the same for everyone: unrealized = value − cost, realized = their closed positions,
**per currency** (`realizedPnlByCurrency`); everything else is USD only. `InvestorSummaryCalculator` (its inputs as
record components: the owner's id, the investor ids, every `PositionTrades`, the cash movements, IB's cash and NAV)
returns an `InvestorSummary` per investor (`depositsMinusWithdrawals` — `null` for the owner —, `cash`, `sharesValue`,
`totalValue`, `sharesCost`, `realizedPnlByCurrency`, `warnings`; derived `unrealizedPnl`, its percent and `totalPnl`).
Another investor's cash is always known, since every trade has a price; a figure IB did not report (a market price, the
cash) makes what depends on it `null`, never a guess. `InvestorWarning(type, message)` — several at once, shown, never
blocking: `TRADES_NOT_IN_USD` (left out of the cash), `NEGATIVE_CASH`, `MORE_SHARES_THAN_IB`,
`CLOSED_POSITIONS_NOT_COUNTED` (an over-sell: no realized P&L to add). `TRADES_WITHOUT_PRICE` was removed with V8. Dividends, interest and IB's own fees
are in IB's cash, so they land on the owner; they count toward no one's profit.

`HoldingHistory.warnings(status, ibPosition)` checks the trades entered against IB, which stays the source of truth
for the quantity — a gap is shown next to the holding, never a reason to reject a trade. It returns **at most one**
`HoldingWarning(type, message)`, the one to fix first: `NO_TRADES_LOGGED` (no buy at all), else `CLOSED_WITHOUT_SELL`
(a `CLOSED` holding whose current position period no sell ends), else `QUANTITY_MISMATCH` (`netQuantity` more than `0.0001`
from IB's `position`). Without that order a holding with no trades would also be a mismatch, the same gap twice.
Things that are easy to break:
- `netQuantity` is the plain sum of **every** trade (`TradeFact.signedQuantity()`), including a sell entered while
  flat that the dates ignore — so the quantity check still points at it.
- A `NaN` IB position skips the quantity check: `BigDecimal.valueOf(NaN)` throws, which would be a 500.
- Prices and average cost are never compared: IB's average cost includes commissions and would never match.

The momentum (AI_ANALYSIS_TODO.md, decision 5) is derived on every read from the stored daily closes, never stored:
`Momentum.of(closes, spyCloses)` (`null` without a single close) keeps the raw figures as record components — `asOf`,
`lastClose`, `sma20` / `sma50` / `sma200` (simple averages of the last 20 / 50 / 200 closes), `high20` (the highest of
the last 20), `oneMonthReturnPercent` and SPY's over the same calendar month (from the last close on or before the same
day a month earlier, so a weekend takes the Friday) — and derives five checks, a point each: `aboveSma20`, `aboveSma50`,
`sma50AboveSma200`, `nearHigh` (at most 10% below `high20`, inclusive) and `beatsSpy`; `score()` counts them and
`label()` maps it (`MomentumLabel`: `STRONG` 4–5, `NEUTRAL` 2–3, `WEAK` 0–1). A figure there are not enough closes for
is `null`, so is every check that needs it, and the score and label exist only when all five checks do — never a
guess. Appended for the Recommendations page (and in every holding's `MomentumResponse` too): the year's figures over
every close given — a year, what IB sends —, `firstCloseDate`, `high52Weeks`, `yearReturnPercent` (the last close against
the first) and `maxDrawdownPercent` (the biggest fall from a close to a later, lower one), and derived `monthsInMarket()`
and `percentBelowHigh52Weeks()`. Appended for the alerts (2026-11-11): `aboveSma200()`, beside `aboveSma50()` — not one
of the five checks, so the score doesn't change. The private record `DailyCloses` sorts one contract's closes once and
computes the figures from them, so only `of` is static. Things that are easy to break:
- `beatsSpy` is a strict "greater than", so SPY itself can never score more than 4/5.
- The 20-day average and the one-month comparison react fast on purpose (an early warning after a drop): the label
  changes far more often than a 200-day rule would.
- IB's `"1 Y"` starts the trading day after the same date a year earlier (in the real database: 17.10.2025 for a sync on
  16.10.2026), so a "close on or before a year ago" never exists: the year's return is from the first close, and
  `monthsInMarket()` is 12 when that close is at most a week after a year back — otherwise the whole months a young stock
  has traded (the user chose that over "unknown"). IB sends no more than a year, so a ten-year-old stock shows 12 too.

Two rules the Recommendations lists keep from the old page (RECOMMENDATIONS_TODO.md, decisions 1 and 3; its hot-stock
rule, `HotStockCalculator`, was deleted with it on 2026-12-01). `ReturnsCorrelation(closes, otherCloses)`:
`coefficient()`, Pearson's correlation of the daily returns on the dates both have a close (each return from the previous
shared date, so a missing date is left out of both), `null` under 100 shared dates or when a price never moved;
`movesTogether()` from 0.7 — a listed stock's holdings it moves with. `TradingDaySchedule(lastDoneAt, now)`
(`ScanSchedule(lastScannedAt, now)` until 2026-12-01, when the scan it was named after left): `isDue()` — before the first
time, or when the latest New York close (`latestMarketClose()`, 16:00 on a weekday, holidays unknown) came after the last
time: once a trading day, measured in New York because the market closes late in the evening here — the lists' download
and their stocks' closes. The thresholds (0.7, 100 days) are opening numbers.

The analysts' target (RECOMMENDATIONS_TODO.md, decision 14, session 4ב, 2026-10-29) is derived on every read too, from the
stored Dow Jones targets: `AnalystTargetCalculator(targets, lastClose, scanDate)` — `latestTargetOfEachFirm()` (each
firm's latest target of the half year before the day counted from, that day's first one included — `AnalystPriceTarget
.MONTHS_COUNTED` —, the newest first), `firmCount()`, `medianTarget()` (the middle one, or the average of the two in the
middle; `null` under **3 firms** — an opinion, not a target, the user's rule), `upsidePercent()` against the last close,
and `hasEnoughUpside()` — **15%** or more, exactly 15% included through a `ROUNDING_TOLERANCE` ($115 against $100 is
14.999999999999991%). Since 2026-12-01 only a holding's (`HoldingResponse.analystTarget`, counted back from the last
sync's day — the parameter is still named `scanDate`); the old page's short list — the first 10 HOT stocks with enough
upside — went with it. Things that are easy to break:
- The **median, not the average** (the user's choice after it was found): a target is in the price terms of its own day,
  and CRWD split 1:4 in July 2026 — its firms' targets $600–825 before, $230–300 after, IB's closes already adjusted. With
  some firms not updated since, the average came out +4.8%, the median −5.8%. A limit on a target's distance from its
  day's close doesn't separate them: real targets reached 2.85 times the close (ASST, NIQ), the pre-split ones began at 2.3.
- On the old page's 41 HOT stocks of 2026-10-27: 7 with enough upside (SNOW, PRCH, ADPT, PLTR, PENG, ASST, HPE), and on the 11 that had
  a MarketBeat consensus too, the two on the same side of 15% every time (decision 14 has the comparison with Tavily: 47
  of its 59 moves with a target found in Dow Jones the same, none contradicting).

The risk signs (RECOMMENDATIONS_TODO.md, decision 5) are worked out on every read by `RiskSignsCalculator(stock,
momentum)` (MY_HOLDINGS_TODO.md, session 2: taken out of the old page's pick so that a holding has them too — the
company figures and the closes are all they need; `momentum` may be `null`, a holding without closes), for a holding and
a listed stock alike: `riskSigns()` (`model.RiskSign`, in its order: `LOSES_MONEY` net margin below 0, `HIGH_DEBT` debt
more than twice the equity, `EXPENSIVE` P/E above 50, `REVENUE_FALLING` growth below 0, `RECOVERING` from
`Momentum.lowerThanAYearAgo()` — the year's return below 0; a figure the source didn't give raises no sign — a
loss-making company has no P/E), `hasCompanyFacts()` (at least one of the four figures: without any, "no sign" only means
"not checked") and `reportsWithin14Days(today)` (the timing note: a report 0–14 days ahead, not a sign). **Shown, never
counted**: the lists' recommendations don't weigh them (the user's choice). The old page's pick — the signs weighed, a
news score from Claude's events (`NewsScoreCalculator`), `RecommendationCandidate`, `RecommendationCalculator`,
`NotPickableReason` — was deleted with it on 2026-12-01; Claude's `newsEvents` and `moveReason` stay in every analysis,
shown in the drawers.
