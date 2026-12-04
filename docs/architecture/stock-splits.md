# Architecture: the stock splits

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

The stock splits (STOCK_SPLITS_TODO.md, session 1, 2026-11-22; the names are the user's — his word "translated",
"מתורגמת", for a trade counted in the shares of after a split; "position period" and "split-adjusted" were not clear to
him): a split is stored once, and the trades typed in stay as typed and are translated on every read. The pieces:
- `calculation.splits.StockSplit(ibActionId, symbol, conIdBeforeTheSplit, conIdAfterTheSplit, splitTime,
  sharesBeforeTheSplit, sharesAfterTheSplit)`: `isBeforeTheSplit(tradeDay)` — a trade of the split's day was before it,
  IB books it at 20:25 after the close —, `isBeforeTheSplit(tradeTime)` for an execution, `quantityAfterTheSplit` /
  `priceAfterTheSplit` (16 digits), `keepsTheSameContract()`, `ratioInIbsWords()` ("4 for 1"). `StoredStockSplits(splits)`
  (in time order): `splitsOfTheHolding(conId)` — only those that kept its contract —, `isStored(ibActionId)`.
- `calculation.tax.SplitsInFlexCorporateActions(corporateActions, flexTrades)`: `splitsUnderstood()` and
  `splitsNotUnderstood()` (`SplitNotUnderstood`, `WhySplitNotUnderstood`). Only `FS` / `RS` actions, of two kinds — one
  row in the same contract (the shares it adds, or takes away), or two rows at one time into a new contract —, without
  money, and only when IB's words ("SPLIT n FOR m", every row the same) and the shares agree: the shares held just before
  (`FlexTradesAfterTheSplits.sharesHeldJustBefore`, after the splits understood before it) times the split are the shares
  after. In `calculation/tax`, not `calculation/splits`: it needs the tax's Flex trades, and `splits` can't use `tax`.
- `sync.StockSplitDetectionService.storeNewSplits()` (`@Transactional`): every split understood and not stored yet is
  stored and printed; each not understood is printed on every sync. `SyncService` runs it after the Flex reports and
  before the rates and the tax — and at a startup that couldn't read TWS too, since it reads only what is stored (the
  first run after V20 stored the two splits already in the reports); a failure is `[db error]`, never the sync's.
- `HoldingHistory.openPositionTrades`: the trades of the current position period while it is open — the trades a split
  counts. `calculation.splits.TradesAfterTheSplits(tradesAsTyped, splitsOfTheHolding)`: `allTrades()` — for each split,
  each investor's `HoldingHistory.of(trades of the split's day or before).openPositionTrades()` translated, the commission
  as it was — and `translatedTrades()`, only those. A position sold in full before the split stays as it happened (IB
  reports no split of a stock no longer held); a part of the open position sold before it is translated with it, or the
  period wouldn't add up to IB's quantity.
- `HoldingEntity.tradesAfterTheSplits(stockSplits)`, `tradeHistory(stockSplits)` and `toPositionTrades(stockSplits)` take
  the splits as a required parameter, so that no reader of a holding's trades forgets them: `PortfolioReadService` (the
  holdings, the closed positions, the investors' cards), `AlertService` (`TRADES_DONT_MATCH_IB`),
  `RecommendationListsReadService` (who holds a listed stock, through `OpenHoldingsBesideTheStocks` — worked out once per
  read) and `CapitalGainsTaxService` (an investor's typed trades). Every reader reads the splits once (`StockSplitRepository.storedStockSplits()`). A manual
  position is never translated: no contract, sold before the first sync.
- `HoldingResponse.stockSplits` (`StockSplitResponse(splitDay, sharesBeforeTheSplit, sharesAfterTheSplit)`) and
  `HoldingResponse.translatedTrades` (`TranslatedTradeResponse(tradeId, quantity, price)`); `ui/src/types/portfolio.ts`
  mirrors them (`StockSplit`, `TranslatedTrade`).
- The UI (session 2, 2026-11-23), in `ui/src/components/stockSplits/`: `StockSplitRow` (the grey line in a holding's
  trades — "Split 4 for 1 · from IB's report", its meaning on hover from `stockSplitTexts.whatTheSplitMeans` —, after the
  trades of its own day), `TradeBeforeTheSplitRow` (the line under a translated trade: "= 10 at 400.00 before the split"),
  `stockSplitTexts.ts` (the words) and `sharesAsTheyWereThen.ts` (`isBeforeTheSplit`, `splitsAfterTheTradeDate`,
  `quantityAsItWasThen`, `priceAsItWasThen` — the one place the UI works out a split itself). In `TradesPanel.tsx`
  `tradesAndSplitsInDateOrder` places the splits among the trades, and a translated trade's row shows
  `quantityAndPriceAfterTheSplits` — the numbers IB's quantity and every figure above the table count —, the delete
  confirm both. The Closed page's read-only trades of a holding show the translation too (`ClosedPositionsPage` gets
  `holdings` for it), but no split line: a period sold in full before a split wasn't touched by it. `TradeModal`:
  `SplitsAfterTheDateNote` under the fields (`InfoBand`'s `placement="below"`) for a date on or before a split, and the
  backfill's prefill (`prefilledQuantityAndPrice`) follows the date (`updateTradeDate`) while the quantity and price are
  still what it filled in.
Things that are easy to break:
- **`TradeResponse` stays what was typed.** The edit form shows and sends only it; a translated number sent back would be
  stored, and the next read would translate it again. The translation is beside it, on the holding, by `tradeId` — not in
  `TradeResponse`, since a write endpoint answers with one trade and a trade's translation depends on the others. So the
  pencil of a row showing 40 at 100.00 opens the form with the 10 at 400.00 typed, and the note under the fields says why.
- The trade form's prefill of a holding without trades (IB's quantity and average cost) is in the shares of after the
  splits: a buy dated before a split typed from it would count twice, so `prefilledQuantityAndPrice` turns it into the
  date's shares. Never exercised in the browser — no real holding has a split and no trades.
- `sharesAsTheyWereThen.isBeforeTheSplit` copies `StockSplit.isBeforeTheSplit(tradeDay)` (the split's own day counts as
  before it): change both together.
- The alerts are checked on `PortfolioSyncedEvent`, before the Flex reports: on the sync that brings a split,
  `TRADES_DONT_MATCH_IB` may open once and end on the next sync.
- A reverse split that moves an **open holding** to a new contract isn't followed for the holdings: the sync closes the old
  holding and opens a new one without trades (out of the plan's scope); the tax follows it.
