# Architecture: the capital gains tax and the exchange rates

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

The capital gains tax (CAPITAL_GAINS_TAX_TODO.md) is a package of its own, `portfolioboss.tax` (console `[tax]` /
`[tax error]`), under `api` (see Conventions). Session 1 (2026-11-15) downloads **IB's Flex reports** and stores them —
the account's every execution and cash transaction as IB reported it, for the tax the later sessions compute; nothing
reads them yet, and nothing here touches `trade` or `holding`. The query is the user's, on IB's site (the plan's 1.1):
XML, Trades as executions (with `IBOrderID` and `Date/Time`), Cash Transactions, no Statement of Funds (the Cash
Transfers to and from Phoenix appear only there, decision 8, and the tax doesn't need them). The pieces:
- `FlexClient` (a `@Component`, `RestClient` like `FinnhubClient`, both keys — `hasKeys()`, the startup's `[tax] Flex off`
  line): `downloadReport(requestedPeriod)` is `SendRequest` (`t`, `q`, `fd` / `td` — the period in place of the query's
  own, at most 365 days both ends included —, `v=3`) for a reference code, then `GetStatement` by it after a 10-second
  wait, again while IB answers "Please try again shortly" (`FlexReportRequestStatus.saysTryAgainShortly()`: 1001,
  1004–1009, 1018, 1019, 1021), 12 tries at most; any other status fails at once with IB's code and words. Every failure is
  a `exceptions.FlexReportUnavailableException` whose message never holds the address (`callFlexWebService`,
  `reasonWithoutTheAddress`).
- `FlexReportReader` (Java's own DOM reader — no Jackson XML, which would have Spring read and write XML on every endpoint
  —, a `DOCTYPE` refused): `isReport` (`<FlexQueryResponse>`, against `<FlexStatementResponse>`, the service's status),
  `readReport` → `FlexReport(period, trades, cashTransactions, corporateActions)` of `FlexReportPeriod`,
  `FlexReportTrade`, `FlexReportCashTransaction` and (session 3.0) `FlexReportCorporateAction` — IB's fields under readable
  names, IB's signs; of the corporate actions only the `levelOfDetail="DETAIL"` rows —, `readRequestStatus` →
  `FlexReportRequestStatus(status, referenceCode, errorCode, errorMessage)`. A field the tax needs that is missing or
  unreadable fails the whole report naming the field and the row (`<Trade tradeID="…"> has no dateTime: is it ticked in
  the Flex query?`); an empty attribute (`conid=""` on a fee) is `null`. A trade's `fifoPnlRealized` is optional: only
  the check against IB's FIFO needs it.
- `FlexDownloadSchedule(lastStoredDate, earliestTypedTradeDate, today).periodsDue()`: up to the last weekday before today
  (`lastDayToRead`; IB prepares a report once a day), in periods of at most 365 days, oldest first, each starting and
  ending on a weekday (`firstWeekdayOnOrAfter`, `latestWeekdayOnOrBefore`) — never stored: from the first of January of
  the earliest typed trade's year (`db.TradeRepository.findEarliestTradeDate()`, the user's choice: automatic, no
  button); without a typed trade, the last 365 days; stored: from a week before the last stored day; stored up to the
  last weekday: nothing.
- `FlexReportStorageService` (`@Transactional`: `storeReport(report, downloadedAt)`, `lastStoredDate()`) and
  `FlexDownloadService.downloadWhatIsMissing(today)` (not transactional; a `ReentrantLock` lets one download through,
  the other prints `skipped`; the periods one after another, a failure stopping the rest), called by
  `sync.SyncService.downloadMissingFlexReports` after the store and the alerts of every sync that reached TWS — not at a
  startup with TWS off (the user's OK).
Things that are easy to break:
- **IB refuses a period that starts or ends on a Saturday or a Sunday** with 1003 "Statement is not available" — IB
  documents none of it. Found in the first live runs (2026-11-15: the four periods ending on a Saturday were refused, the
  five ending on a Friday went through) and confirmed by the user by hand on IB's site. Two wrong readings came first and
  were dropped: a pause between requests (60 s didn't help) and one report per sync (a period ending on a Saturday was
  refused as a sync's first request too). The market's holidays are not known: a period starting or ending on one may be
  refused as well — a 1003 with a weekday date would say so. Elsewhere 1003 is said to mean a period before the account
  opened.
- The token is in the address, and Spring's exceptions print the address: never let one of them reach a message or the
  console from `FlexClient` (`FlexClientTest` checks both failure kinds).
- A field unticked in the query fails every download from then on, with its name: tick it again, or make it optional in
  `FlexReportReader` — after deciding the tax can do without it.
- A period counts both its ends: 365 days is `fromDate.plusDays(364)`. A calendar leap year is 366, over IB's limit.
- A row IB sends twice in one report is stored once (two new rows with one IB id would break the `UNIQUE`); a trade IB
  cancels after it was stored stays stored — Flex doesn't mark a row as deleted (rare; a confirmed day keeps Phoenix's
  amount, and the calculated one beside it would show the gap).
- To download the history again (a field added to the query): delete the `flex_report` rows; the stored rows are then
  replaced by IB's id, not doubled.

Session 2 (2026-11-15) adds to `tax` only which days the tax needs a rate of — the rates themselves are the
`exchangerates` package's (below):
- `SettlementDayRatesService.downloadMissingDollarRates(today)` (not transactional), called by
  `sync.SyncService.downloadMissingDollarRates` right after the Flex reports — they bring the account's settlement days —
  of every sync that reached TWS: the settlement days in dollars of the Flex trades (buys too: a lot's cost in shekels is
  at its buy's rate, decision 11) and cash transactions (`FlexTradeRepository` / `FlexCashTransactionRepository
  .findSettleDatesInCurrency`; a fee is a tax shield), and of the typed trades (`db.TradeRepository
  .findTradeDatesInCurrency`, a holding's or a manual position's), handed to `exchangerates.ExchangeRateDownloadService`.
  Only the dollar: the Bank of Israel has no Hong Kong dollar rate in any series (checked 2026-11-15).
- `UsSettlementDayEstimate(tradeDate).estimatedSettlementDay()`: a typed trade has no settlement day, so it is estimated —
  one business day after the trade since 28.05.2024, two before, weekends skipped, US holidays unknown (it can be a day
  early). Session 3 takes the real day from the trade's twin in Flex (same contract, same day —
  `TypedTradeSettlementDays`) and this estimate only for a typed trade Flex doesn't have; the download covers both, since
  a Flex day is already among the Flex trades'.

Session 3 (2026-11-15) is the tax itself, worked out on every call from what is stored — nothing of it is stored —,
printed after every sync (`sync.SyncService.printCapitalGainsTax`, after the rates) and, since session 4, served by
`GET /api/taxes` (below). Pure records, no Spring and no database, in the order the calculation runs (the
names are the user's — `TaxCalculationTrade` for `TradeForTax`, `SharesSoldFromOneBuy` for a "lot", which he didn't
understand; "lot" appears nowhere in the code):
- `TaxCalculationTrade(tradeId, symbol, currency, tradeDate, settlementDay, side, quantity, price, commission)`: a buy or
  a sale in one shape for both sources, the quantity and commission positive. `TradesOfOneStock(conId, tradesInOrder,
  notComputedReasonOfEverySale)`: each source groups and orders its own trades.
- `FlexTradesAfterTheSplits(flexTrades, stockSplits, corporateActions).tradesOfEveryStock()` (decision 15;
  `SplitAdjustedFlexTrades` until 2026-11-22, when it began following the **stored** splits — STOCK_SPLITS_TODO.md, below):
  the account's stock executions (conversions, `CASH`, left out), by contract, ordered by IB's time and then IB's trade id
  as a number; at each stored split the trades of the account's open position — since it last held none of the stock —
  translated, the quantity times the split and the price divided by it, under the contract of after it; a position sold
  in full before it stays as IB wrote it, as on the broker's statement of its day. In memory only. A corporate action not
  stored as a split makes every sale of its contracts `CORPORATE_ACTION_NOT_SUPPORTED`. A commission in another currency
  than the trade's makes the stock's sales `COMMISSION_IN_ANOTHER_CURRENCY`. `sharesHeldJustBefore(conId, moment)` is
  what the account's trades before a moment add up to, after the splits given — the check of
  `SplitsInFlexCorporateActions`.
- `TypedTradeSettlementDays(accountStocks)`: a typed trade's settlement day is its Flex twin's — a holding's by contract
  and day, a manual position's by symbol and day, after the splits —, else `UsSettlementDayEstimate`.
- `FifoSalesCalculator(tradesInOrder).sales()` (decision 3) → `FifoSale(sale, sharesSoldFromEachBuy,
  quantitySoldBeyondTheBuys)` of `SharesSoldFromOneBuy(buy, quantity, cost, proceeds)`: each sale takes from the earliest
  buys still held; a buy's commission goes into its shares' cost and a sale's off their proceeds, by quantity. The closed
  positions stay at average cost (`calculation.HoldingHistory`, untouched).
- `TaxableGainOfSharesFromOneBuy(sharesSold, buyRate, saleRate)` (decision 11): `gainInDollarsAtTheSaleRate()`,
  `gainInShekels()`, and `taxableGain()` — the one closer to zero, 0 when their signs differ. `SaleTaxableGain(fifoSale,
  notComputedReasonOfEverySaleOfTheStock, exchangeRatesByCurrency)`: the sum over the buys, each buy and the sale at their
  own settlement day's rate (`ExchangeRates.rateForSettlementDay`), or a `SaleNotComputedReason`, the first that holds:
  `CORPORATE_ACTION_NOT_SUPPORTED`, `COMMISSION_IN_ANOTHER_CURRENCY`, `SOLD_MORE_THAN_BOUGHT`, `NO_RATE_FOR_THE_CURRENCY`
  (HKD), `RATE_NOT_PUBLISHED_YET`. A sale not computed is left out of the balance, never guessed.
- `SettlementDayEntry(settlementDay, sales, expenses, exchangeRatesByCurrency)` (decision 4): the day's computed sales and
  its `TaxDeductibleExpense`s — IB's Other Fees, with IB's sign, at the day's rate (`rateOf(expense)`,
  `inShekels(expense)`, empty while the rate isn't known) —; `taxAmount()` is 25% (decision 2) in agorot, half up:
  positive "tax to pay", negative a "tax shield".
- `TaxYearCalculator(year, entriesInDateOrder, lastSyncDay)` (decision 5): `taxableGain()`, `sales()` and `balance()` — a
  `TaxYearBalance(taxAmountBySettlementDay, lastSyncDay)` of each entry's tax amount: `monthlySettlements()` →
  `MonthlySettlement(month, entriesOfTheMonth, settlementAmount, shieldLeft, settled)` — owed so far is max(0, the year's
  amounts so far), and the settlement is that less what was paid before (positive paid, negative refunded) —,
  `taxOfTheYearSoFar()`, `shieldLeft()`. The balance is a record of its own (session 4) so that the same rule runs on the
  amounts as recorded at Phoenix. The year is the settlement day's (decision 16, `CapitalGainsTaxCalculator.taxYearOf
  (settlementDay)`).
- `CapitalGainsTaxCalculator(tradesOfEveryStock, expenses, exchangeRatesByCurrency, lastSyncDay)`: `sales()`,
  `settlementDayEntries()`, `taxYears()` — the same calculation for the account and for an investor (without expenses).
- `OurFifoAgainstIbsFifo(accountSales, ibsFifoGainByIbTradeId)`: our FIFO gain of each Flex sale against IB's
  `fifoPnlRealized`; more than a cent apart is listed (`salesWhoseGainDiffersFromIbs`).
- `CapitalGainsTaxService` (`@Transactional(readOnly = true)`): `capitalGainsTaxOfTheAccountAndInvestors()` →
  `CapitalGainsTaxOfTheAccountAndInvestors(accountTax, otherInvestorsTax, ourFifoAgainstIbsFifo)` with an
  `InvestorCapitalGainsTax(investorId, investorName, tax)` per investor other than the account owner, from their typed
  trades alone — in shekels, never converted, their cash untouched (decision 6); the owner is the account's residual, not
  computed alone. "Today" is the last sync's day; only the dollar has rates (`SettlementDayRatesService.US_DOLLAR`).
  `printCapitalGainsTax()` prints `CapitalGainsTaxConsoleLines`; a failure is `SyncService`'s `[tax error]`, never the
  sync's.
Things that are easy to break:
- **Flex's Trades section shows no corporate action**: a reverse split into a new contract leaves a stock's buys and sales
  in two contracts, and without the Corporate Actions section its sales are `SOLD_MORE_THAN_BOUGHT` (the first live run,
  before the history was downloaded again). A query without that section, or with one of its fields unticked, brings that
  back.
- IB lowers a stock's cost by a **return of capital**; our FIFO doesn't. That is the one sale of the live check whose gain
  differs from IB's (in HKD, its tax not computed anyway). Phoenix taxed the return of capital as income, so our cost is
  Phoenix's — no change; the dividends are session 7.
- Phoenix's own fees aren't in IB's reports: the tax it withholds can be lower than 25% of the same taxable gain (the 867
  of 2024) — a known gap; a day whose Phoenix amount differs is confirmed with Phoenix's amount.
- The half-up rounding of each day's entry and "a refund is never more than what was paid" are assumptions; the days the
  user confirms with another amount than the calculated one are where they would show.

Session 4 (2026-11-16) is the confirmations of decision 7 and the page's endpoints, in `tax` (the user's rules: a confirmed
amount is **final**, there is **no "matches" / "differs"**, and only a day with a calculated entry can be confirmed):
- `TaxConfirmation(id, settlementDay, taxAmount, confirmedAt, note)` — a `tax_confirmation` row (`TaxConfirmationEntity`,
  `TaxConfirmationRepository`) as the calculation reads it; public, so that `TaxConfirmationResponse` copies it.
- `SettlementDayWithItsConfirmation(entry, confirmation)`: `isConfirmed()` and `recordedTaxAmount()` — the confirmed
  amount, else the calculated one. `TaxYearWithItsConfirmations(taxYear, confirmationsOfTheYear)`: `settlementDays()` —
  every calculated day with its confirmation, and a confirmation whose day the calculation no longer has (IB changed a
  settlement day in a report downloaded again) as a day of an empty entry, so it never disappears without a word —, and
  `recordedBalance()`, the `TaxYearBalance` of the recorded amounts. `AccountTaxWithItsConfirmations(accountTax,
  confirmations).taxYears()`: each confirmation in its settlement day's year, a year with only a confirmation included.
- `TaxesReadService.taxes()` (`@Transactional(readOnly = true)`, empty before the first sync): `CapitalGainsTaxService`'s
  result and the stored confirmations in one transaction, built into `tax/response/` records in private methods (the tax's
  records are internal to the package): `TaxesResponse(lastSyncDay, accountTaxYears, otherInvestorsTax)` of
  `TaxYearResponse(year, taxableGain, taxOfTheYearSoFar, shieldLeft, settlementDays, monthlySettlements)` — the account's
  tax, shield and months as recorded, an investor's (`InvestorTaxResponse`) as calculated —, `SettlementDayResponse
  (settlementDay, sales, expenses, taxableGainOfTheDay, computedTaxAmount, confirmation)` — `confirmation` `null` while
  the day waits and always on an investor's day —, `SaleResponse` (`notComputedReason`, `SaleNotComputedReason` as it is,
  public since), `SharesSoldFromOneBuyResponse` (both ways of decision 11 per buy; the rates and shekels `null` on a sale
  not computed, its buys still listed), `TaxDeductibleExpenseResponse` (the rate and the shekels, `null` while unknown),
  `MonthlySettlementResponse` (`month` a `YearMonth`, `"2026-06"` in the JSON) and `TaxConfirmationResponse`.
- `TaxConfirmationService` (`@Transactional`): `confirm(TaxConfirmationsRequest)` — every line together or none: 400 when
  a day has no calculated entry (it asks `CapitalGainsTaxService` for the account's days), 409 when one is confirmed
  already —, `correct(id, TaxConfirmationCorrectionRequest)` (the amount and the note; `confirmed_at` becomes now) and
  `cancel(id)` (the day waits again); 404 for an unknown id; a note trimmed, blank `null`.
- `TaxController`: `GET /api/taxes` (`no-store`, 503 before the first sync), `POST /api/taxes/confirmations` (201 with
  each new confirmation), `PUT` and `DELETE /api/taxes/confirmations/{confirmationId}` (204), JSON only. The bodies:
  `TaxConfirmationsRequest(confirmations)` — `@NotEmpty`, every day once (`isEveryDayGivenOnce`, `@AssertTrue`) — of
  `TaxConfirmationRequest(settlementDay, taxAmount, note)` — `@PastOrPresent`, `@Digits(integer = 18, fraction = 2)` with
  its own message, a note of 500 at most — and `TaxConfirmationCorrectionRequest(taxAmount, note)`. `ui/src/types/taxes.ts`
  mirrors them since session 5.
Things that are easy to break:
- The console lines stay the calculation's own (`TaxYearCalculator.balance()`), confirmations not counted: they are the
  check of the rules, and the page is where the recorded amounts are.
- A confirmed day's amount wins over a calculation that changed after it — on purpose (the user's rule). A code fix that
  changes old days' amounts doesn't touch the confirmed ones.
- Two confirmations of one day at the same moment would pass the 409 check and break the `UNIQUE` (a 500): one user, so
  not guarded further.

Session 5 (2026-11-16/17, browser-checked by the user) is the Taxes page, with three additions to `/api/taxes` — keys
only added, so that the page holds no tax rule:
- `SettlementDayStatus` — each day's state, decided in Java. `SettlementDayEntry.status()` checks in this order:
  `SOLD_MORE_THAN_BOUGHT` (a sale beyond its buys), `CANNOT_BE_CALCULATED` (a sale in a currency without rates, a
  corporate action not supported, a commission in another currency — `SALE_REASONS_THAT_CANNOT_BE_CALCULATED`: the
  broker's amount has to be typed in), `WAITING_FOR_A_RATE` (a sale's or a fee's rate not published yet), then
  `CALCULATED_TO_ZERO` or `CALCULATED`. `SettlementDayWithItsConfirmation.status()` is `CONFIRMED` once confirmed, whatever
  the entry; an investor's day takes its entry's. Served as `SettlementDayResponse.status`.
- `FifoSale.costAtTheAverageCost` — what the shares sold cost at the average cost, as the Closed page counts it:
  `FifoSalesCalculator`'s private `SharesHeldAtTheAverageCost` walks the same trades beside the FIFO buys, the average
  carried from one sale to the next and a sale of every share taking all that is left (recomputing it from the buys FIFO
  still holds was the first plan, and wrong from the second sale on). `fifoCostDiffersFromTheAverageCost()` — more than a
  cent — is `SaleResponse.fifoCostDiffersFromAverageCost`, the page's "first in, first out" note. The closed positions stay
  `calculation.HoldingHistory`'s.
- `TaxesResponse.flexConnected` (`FlexClient.hasKeys()`) and `flexReportsStoredUpTo` (`FlexReportStorageService
  .lastStoredDate()`, `null` before the first download): which setup card the page shows, if any.

The page (`ui/src/pages/TaxesPage.tsx`, `/taxes`, the seventh navigation item; its pieces in `ui/src/components/taxes/`;
`ui/src/types/taxes.ts`; `useTaxes(portfolioSyncedAt)` — 503 is "nothing synced yet", and it loads again on a new `asOf`):
- The year (a `SelectInput`, the last sync's year first) and `InvestorTabs` (`taxYears.tabsOf`: Portfolio, then each
  investor besides the account owner — the owner's tab waits for the Flex-trades session); a new tab or year closes every
  opened row. `TaxSetupCard` stands in for everything while IB's report isn't connected or nothing is stored (no button:
  the history comes with the next sync).
- `TaxYearCard`: the tax of the year so far, Settled ("Paid … · Refunded …"), Not settled yet (the current month's
  settlement or the shield carried) and, on Portfolio, Checking off ("3 of 5 days confirmed", "1 of 1 day confirmed",
  "1 to type in"); on the last sync's year, a strip under it for a shield the broker won't refund on 31 December, with
  the days left — information in the accent, never a warning.
- `SettlementDaysTable`: one table per year — Settles · Sales · Taxable gain · Entry · Check (Portfolio only) —, the months
  newest first (`MonthHeadingRow`: "June 2026 · tax ₪1,279.40 → paid" — a month paid only in part says the shield
  carried from earlier months that it used, "tax ₪5,744.37 − shield ₪629.40 → paid ₪5,114.97" (his question, 2026-12-04:
  "why wasn't the whole tax paid?") —, then "2 days to confirm" with `ConfirmWholeMonthButton`, or "Checked off"). The
  Check column sits at the right, 20px from the card's edge like the month row (`CHECK_COLUMN_RIGHT_PADDING_CLASS`), so
  a day's last control ends under "Confirm the whole month". A day (`SettlementDayRows`) opens into `DaySales` — one
  white box on the opened day's grey: a line per stock (`stockSalesOfTheDay`: a sale IB reported in parts is one line, "3
  parts"), the FIFO note's "?" when the API flags it, and IB's fees —, a stock's line into `SharesSoldFromEachBuyTable`,
  as wide as the box under a hairline, no frame of its own (Bought · Shares · Cost · Sold for · Dollar way · Shekel way ·
  Counts — "In dollars" / "In shekels" until 2026-12-04, which read as amounts in dollars: each way's figure has its
  calculation in its hint, "+$6,695.20 × 3.042 (the sale’s rate)", "₪28,142.15 − ₪7,892.93 (sold for − cost)").
  `TaxCheckCell` follows `status`: Confirm and the pencil (`BrokerRecordedAmountForm`: the amount in shekels,
  Tax / Shield only when a sale wasn't calculated, a note, "Remove the confirmation"), the ✓ with its hint (when, the note,
  and "PortfolioBoss calculated ₪…" when another amount was confirmed — the user's pick), the clock, the pencil outlined,
  or nothing. Confirm and Confirm the whole month send the calculated amounts (`confirmTaxDays`), the pencil
  `confirmTaxDays` / `correctTaxConfirmation` / `cancelTaxConfirmation`, each then a reload. The words are `taxTexts.ts`'s.
- `components/HelpOnHover.tsx` was the page's "?" (and the ✓ / clock), and is the whole app's since UI_POLISH_TODO.md's
  stage ה (below: the ✓, the clock, ₪0.00 and a day's or a buy's date are `Hint`s on the item since, the "?" only by the
  longer explanations): a Radix **Tooltip**, open while the pointer or the keyboard is on it, closed by Esc or a click. It
  was a popover first, and the user's browser check found it reopening by itself: a popover gives the focus back to its
  button when it closes, and the button opened on focus. A tooltip never moves the focus.
- `components/InvestorTabs.tsx` replaced `graphs/WeightsTabs.tsx`: one tab row for the weights, the Weight tab, If I buy,
  the Averaging calculator and Taxes, each naming it (`ariaLabel`). `lib/format.ts` gained `formatShekels`,
  `formatSignedShekels`, `formatDollars`, `formatAmountInItsCurrency` and `formatExchangeRate` (3 decimals): the first page
  with two currencies side by side, every amount carries its sign.
Things that are easy to break:
- React passes a click inside a portal (a "?"'s bubble, the pencil's popover, a confirm) up to the rows around it in the
  component tree: `HelpOnHover`, `Hint` and `TaxCheckCell` stop it, or the day's row would open or close (a month's
  heading row opens nothing, so its button needs no such guard).
- `BrokerRecordedAmountForm`'s two decimals copy `TaxConfirmationRequest`'s `@Digits(fraction = 2)`, and its 500 the
  note's limit: change both together.
- `@radix-ui/react-tooltip` is pinned to 1.2.16, which shares its inner Radix parts with the installed dialog and
  popover; a newer one brings a second copy of the part that knows which open layer is on top (Esc in a drawer).

## The exchange rates

The exchange rates are a package of their own, `portfolioboss.exchangerates` (console `[exchangerates]` /
`[exchangerates error]`; the user's ask, 2026-11-15): a source of data, like Finnhub — it downloads, stores and answers
"which rate does this day take", and knows nothing of trades or the tax. The pieces:
- `BankOfIsraelClient` (a `@Component`, `RestClient`, no key): `exchangeRates(currency, period)` — the SDMX service's
  `EXR` series `RER_{currency}_ILS`, `startperiod` / `endperiod`, `format=csv` —, read by `BankOfIsraelRatesReader` into
  `BankOfIsraelRate(rateDate, rate)`s. A failure is an `exceptions.ExchangeRatesUnavailableException` with a short message
  (never the HTML page the Bank of Israel answers an error with).
- `BankOfIsraelRatesReader`: the columns found by their names (`TIME_PERIOD`, `OBS_VALUE`), not their places; a line
  with another number of fields than the header, an unreadable day or rate, a missing column or an empty answer fails the
  whole answer, naming the line.
- `ExchangeRates(currency, ratesByDate)` — a currency's stored rates in a `TreeMap` — and its rule (decision 1, 2.2):
  `rateForSettlementDay(day)` is the day's own rate, or the last one before it (`floorEntry`) when the day is inside the
  stored stretch; empty after the last stored rate (not published yet, or a holiday not yet told apart) and before the
  first. `knowsRateForSettlementDay(day)`. Session 3 converts with it. Built by `ExchangeRateRepository.storedRatesOf
  (currency)`, one query.
- `ExchangeRateDownloadSchedule(storedRates, settlementDaysNeedingARate, today).periodsToDownload()`: only the days
  really missing, checked before any call (the user's rule) — a settlement day up to today the stored rates don't know;
  a later one can't be published yet. Nothing missing: no call. Nothing stored: from two weeks before the earliest
  missing day to today. Before the first stored rate: from two weeks before it to the day before the first stored rate.
  After the last: from the day after it to today. Both: two calls, oldest first. Each call starts or ends next to the
  stored stretch, so it stays unbroken and no stored day is asked again; the two weeks bring the earliest day's "last rate
  before it".
- `ExchangeRateDownloadService.downloadMissingRates(currency, settlementDaysNeedingARate, today)` (not transactional, a
  `ReentrantLock` like Flex's): the schedule, the client, `saveAll` of what came; a failure is printed and stops the rest,
  never the sync — the next sync asks again for what is still missing.
Things that are easy to break:
- The Bank of Israel answers a period without any rate — a weekend, a holiday, today's rate before it is out (it
  publishes in the afternoon) — with **HTTP 404 and an HTML page**, not an empty CSV, and the same for a series that
  doesn't exist. So a 404 is "no rate" unless the period is longer than 14 days (`MAX_DAYS_WITHOUT_ANY_RATE`): then the
  series is gone, and it is an error naming it.
- The Bank of Israel publishes Monday to Friday, except on Israeli and international holidays (1.1, Good Friday, 25–26.12,
  …): 93 weekdays without a rate in 2020–2026, at most 7 days between two rates (`BankOfIsraelRate
  .LONGEST_GAP_BETWEEN_RATES_IN_DAYS`; Pesach 2023 and 2026). Both two-week numbers are twice it. Some of the account's
  settlement days fall on such a day: the "last rate before it" is an assumption seen in one case only (December 2025)
  — the ✓ of session 4 will check it.
- Only the edges of the stored stretch are ever extended. A gap inside it would read as a holiday and give a wrong rate —
  never store rates of a period that isn't next to the stretch.
