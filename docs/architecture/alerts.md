# Architecture: the alerts

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

The alerts (MY_HOLDINGS_TODO.md session 5ב, decisions 14–17, 2026-11-11) are a package of their own, `portfolioboss.alerts`
(console `[alerts]` / `[alerts error]`; the user's ask — "the files spread over the packages is really bad"): its data,
rules, tables, service, controller and its `request/` and `response/`. It sits **on top**: it uses `db` (since
2026-11-30 the latest download of the Recommendations lists, in place of the old page's short list through `api`),
`calculation`, `ib`, `sources` and `model`, and nothing uses it — the sync tells it through a Spring application event (`sync.PortfolioSyncedEvent`, published
by `SyncService`; `alerts.AlertsAfterSync` listens with `@EventListener`, a class of its own because a call from inside
`AlertService` to its own `@Transactional` method would skip the transaction), and the bell has its own `GET /api/alerts`
(`/api/portfolio` doesn't carry the alerts). `AlertType` holds the ten kinds — `MOMENTUM_TURNED_WEAK`,
`CLOSED_BELOW_SMA50`, `CLOSED_BELOW_SMA200` (decision 6's א, split in three), `EARNINGS_SOON` (default 7 days),
`ANALYST_CUT_TARGET` (7 days), `FAR_BELOW_AVERAGE_COST` (15%), `ABOVE_WEIGHT_LIMIT` (15%), `TRADES_DONT_MATCH_IB`,
`BECAME_A_RECOMMENDATION` (`ENTERED_SHORT_LIST` until 2026-11-30, when V24 deleted its rows — the user's picks: its old
alerts deleted, the new kind on even though he had turned the old one off), `DOWN_SINCE_THE_STAR` (15%, since 2026-12-03:
a followed stock's last close that far below its price at the star) — each with its default number and
`ThresholdUnit` (`DAYS` 1–60 whole, `PERCENT` 1–100);
`AlertSettings` is the saved `alert_setting` rows, a type never saved on and with its default. A check
(`AlertService.checkAlerts()`, after every sync and after the settings are saved) builds, for every
holding of the account, a `HoldingAlertsCalculator(holding, status, momentum, finnhubData, analystPriceTargets, warnings,
percentOfAccount, settings, today)` — today is the last sync's day — whose `conditionsTrueNow()` are `AlertCondition(key,
symbol, message)`s: the momentum `WEAK`, the close not above the 50- / 200-day average, the next report 0–N days away
(subject: its date), every target cut — the new one below the one it replaced — in the last N days, that day included
(subject: the firm and the headline's time; a rolling window, so a week without a sync misses a cut that left it), the
unrealized P&L −N% or worse (exactly N counts), more than N% of the whole account (`PortfolioWeightsCalculator`; exactly
N doesn't), and the holding's warning triangle (subject: the warning's type) — a closed holding only that last one —.
Since 2026-12-03 the four rules any stock has — the momentum, the two averages, the report, the cut — are
`calculation.alerts.StockAlertsCalculator(conId, symbol, momentum, nextEarningsDate, analystPriceTargets, settings,
today)`, which `HoldingAlertsCalculator` calls (its components unchanged) and so does
`FollowedStockAlertsCalculator(conId, symbol, momentum, priceAtTheStar, nextEarningsDate, analystPriceTargets, settings,
today)`, built by `AlertService` for every followed stock with its IB contract (from its closes, its stored next report
and its Dow Jones targets), with one rule more: `DOWN_SINCE_THE_STAR`, the last close N% or more below the price at the
star (exactly N counts; no subject; "Down 15.0% since the star at 100.00"; none without closes or a price at the star).
The followed stocks' conditions come after the holdings', so a stock held and followed has one alert of a condition —
`conditionsToAlert` keeps a key's first. And
a `BECAME_A_RECOMMENDATION` condition for every recommendation of the latest download with its IB contract, one per list
it is recommended in (subject: the list's name, `FAST_GROWTH`; its place only in the words, "Became a recommendation:
fast growth, #2", so moving from #2 to #1 is the same alert; built in `AlertService`: the rule is the stored
recommendations themselves). Then `AlertChangesCalculator(openAlertKeys, conditionsTrueNow)`: a condition with no open alert of its
`AlertKey(type, conId, subject)` becomes a new `alert` row, an open alert no longer true gets its `ended_at`; the open alerts
are the previous check's state, so the first check alerts everything already true once (24 alerts on the real data,
2026-11-11). A type turned off is left out of both sides — not checked, not shown, its open alerts left open. Messages are
English, written when the condition became true (`Locale.ROOT` numbers: "Down 17.3% from the average cost of 182.40"), in
the screens' words since UI_POLISH_TODO.md's stage ד (2026-11-25): "Momentum turned weak: 1 of 5", "Reports on
30/11/2026, in 6 days" (`HoldingAlertsCalculator.DATE_AS_THE_SCREENS_WRITE_IT`; the subject stays the ISO date, an open
alert's key), "Became a recommendation: fast growth, #2" — an alert stored earlier keeps its words.
`AlertController`: `GET /api/alerts` (`no-store`) → `AlertsResponse(alerts, settings)` — `AlertResponse(id, alertType,
conId, symbol, holdingId, message, createdAt, seenAt, group)`, the types turned on only, newest first, ended ones too
(history), `holdingId` from the latest account's holdings by `con_id` (a closed holding's too), `null` for a stock not held,
`group` the bell panel's (`model.alerts.AlertGroup`: `YOUR_HOLDINGS`, `RECOMMENDATIONS` — `SHORT_LIST` until 2026-11-30)
from `calculation.alerts.AlertGroupCalculator(alertType, stockIsHeldNow, stockIsFollowedNow).group()` — the user's rule:
a stock held now is first of all a holding (`YOUR_HOLDINGS`, followed or not); one not held is `RECOMMENDATIONS` when it
is followed now (since 2026-12-03, every kind), or the alert is `BECAME_A_RECOMMENDATION` or `DOWN_SINCE_THE_STAR` —,
`AlertSettingResponse(alertType,
enabled, threshold, defaultThreshold)` per type; `POST /api/alerts/seen` (`{}`, 204: one `UPDATE` of the shown types'
unseen rows); `PUT /api/alerts/settings` (204, `@Valid AlertSettingsRequest` — every type exactly once,
`isEveryTypeGivenOnce`, and each `AlertSettingRequest(alertType, enabled, threshold)` with `isThresholdRightForItsType`, both
`@AssertTrue` —; saves, then checks at once). `ui/src/types/alerts.ts` mirrors them. Things that are easy to break:
- The partial unique index refuses a second open alert of one key: a key found twice in one check (one firm's two
  headlines at the same minute) is made once (`conditionsToAlert` keeps the first).
- `@Id` on an enum (`AlertSettingEntity.alertType`, `@Enumerated(STRING)`) works in this Hibernate; `save` of a type
  already saved replaces its row (a merge).
- The bulk `markAsSeen` doesn't touch the entities already loaded in the same transaction — none are written back after
  it in a check, since a check changes only `ended_at` and adds rows.
- `ui/src/components/alerts/alertTexts.ts` copies `ThresholdUnit`'s ranges by hand: change both together.
- An alert is kept by IB contract (`alert.con_id` `NOT NULL`): a recommendation whose symbol TWS hasn't found has none.
  That is why `SyncService` announces the sync only after storing the contracts found for the lists' stocks
  (`announceTheStoredSync()`): announced before them, a stock new to the lists had its alert only on the next sync. A
  followed stock without its contract has no alert either; its targets come from the sync after the one that found it
  (the headlines are read before the contracts by symbol).
- No check runs when a star is pressed (the user's call: nothing would interest him a moment after it); the next sync
  checks the new followed stock, and a removed star's open alerts end at the next check.
- A kind renamed or removed from `AlertType` needs a migration for its stored rows (V24): Hibernate can't read a name the
  enum no longer has, in `alert` or `alert_setting`.
