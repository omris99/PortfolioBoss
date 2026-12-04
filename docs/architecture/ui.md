# Architecture: the UI's pages and shared pieces

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

The Overview's weight graphs and the holding drawer's Weight tab (2026-10-13) are worked out in the UI from what
`/api/portfolio` already sends — no endpoint, nothing stored. Both show a row of tabs (`components/InvestorTabs.tsx` —
`graphs/WeightsTabs.tsx` until the Taxes page shared it —, hidden with a single investor): **Portfolio**, then each
investor, the account owner first. A tab is an `InvestmentsAndCash` (`ui/src/components/graphs/investmentsAndCash.ts`,
`weightsTabsOf`): its `Investment`s — a holding as the tab weighs it:
all of it on Portfolio (IB's quantity, market value, average cost), one investor's `investorQuantities` part on their
tab (their quantity, `sharesValue`, `sharesCost` ÷ quantity), only the holdings they hold some of — its cash (IB's
`totalCashValue`, or the investor's card's `cash`), and its wording ("the whole account" / "all of Shay's money", "the
money in stocks" / "Shay's money in stocks", the cash's hint, "IB's average cost" / "the average cost of Shay's shares").
The parts follow the investors' cards' rule, so the investors' tabs add up to Portfolio's.
`ui/src/components/graphs/portfolioWeights.ts` weighs one tab (`portfolioWeightsOf`): each sector's and each holding's
share of the money in stocks and of "the whole account" — the stocks weighed plus the tab's cash (`wholeAccountOf`),
**not** `netLiquidation` (a hair more: it also counts accrued interest and dividends), so the holdings and the cash add up
to exactly 100% and, on Portfolio, agree with the Account summary's stocks-and-cash bar (which stays the account's). A
holding in another currency (the API has no exchange rate yet), with no market value, or worth 0 or less is left out and
named under the graphs. The sector ring (`DonutChart`, hand-drawn SVG — no chart library) is "of the money in stocks"
and colors the four heaviest sectors, the rest folded into "Other" — IB's sectors since 2026-11-05, so the outlined "No
sector" slice is now the holdings IB gives none for (an ETF: "1 holding IB gives no sector for") —; "By holding" is "of the whole account": the ten
heaviest holdings, the rest as "n more", then the cash, and a holding's bar opens its drawer on the Weight tab of the
same investor (the link's state, `HoldingDrawer.OpenOnTab` with `weightsInvestorId`). The tab's arithmetic is
`ui/src/components/weightCalculator/targetWeight.ts` (`holdingInAccountOf(holding, tab)`): the whole shares to sell
(rounded up, so it lands at the target or just under) or buy (rounded down), the weight after, the default commission
and, for a sale, the realized P&L at the tab's average cost — on the same whole account, which a sale or a purchase
doesn't change (cash and shares trade places). On the tab of an investor who holds none of the holding it starts from 0
shares, so only buying is worked out (`investmentIn`). Since MY_HOLDINGS_TODO.md's session 1 (2026-11-04) the tab has a
second field, "Or buy for an amount" (`buildPurchasePlanForAmount`: the whole shares the amount buys at IB's last price,
`calculateWholeSharesForAmount`, shared with If I buy; typing in one field empties the other; since 2026-11-25, his rule,
every amount field — this one, the Averaging calculator's and If I buy's — refuses a key or a paste past 7 digits of
dollars or 2 of cents, commas not counted: `isAmountWithinDigitLimit` in `ifIBuy.ts`, through `NumberInputWithUnit`'s
`isTypedTextAllowed`; a longer amount ran the calculator's figures past their columns), and every purchase —
from the target or the amount, one `buildPurchasePlan` — carries an `AverageCostAfterPurchase`
(`calculateAverageCostAfterPurchase`): the new average = (shares held × the tab's average cost + shares bought × the
price + the commission) ÷ every share after — the commission counted in, as IB counts it in its average cost —, and how
far the price must rise to reach it, against today's average (decision 2's example: 100 shares at 50, the price 40, 50
more for a commission of 5 — 46.70, +16.75% against +25%). At or above the average the row says "Already reached: the
price is 4.0% above the average"; without an average cost, or on the tab of an investor who holds none, there is no
average to change and the rows are left out. Since the design's second round (2026-10-25) the two graphs are
the halves of one "Weights" card (`graphs/WeightGraphs.tsx`) whose header holds the tab row — since UI_POLISH_TODO.md's
stage ו (2026-12-04) 5 : 7, the ring (168px) centred over its legend, 20px between, the legend as wide as its half, the
holdings' bars in the wider one (the first load's grey ring alike) —; every row of the legend and
of the bars can be reached with the keyboard and explains itself in a `Hint` on the row itself (`wrapInSpan={false}`; a
`Tip` of its own until UI_POLISH_TODO.md's stage ה) — a slice of the ring lights its legend row without a bubble (the
user's choice) —, and the bars are drawn to scale by amount.
Things that are easy to break:
- `ui/src/lib/orderCommission.ts` copies `calculation.OrderCommission`'s rule (1¢ a share, at least $5) by hand: change
  both together.
- The ring's color order in `index.css` (`--color-chart-1` … `-4`) puts blue and violet, the pair hardest to tell apart,
  2nd and 4th, which never touch in a ring; a color-blindness palette validator checked it — check again after a change.
  `chart-3` is the design system's darker pink, `#db6898` (the first, `#ec7fa9`, was 2.6:1 on white, under the 3:1 a
  mark needs). The validator (2026-10-25) passes the four colors and every pair that touches but one: the grey "Other"
  next to the teal 1st sector, where the ring closes on itself when there is no "No sector" slice — known, not fixed.

The Averaging calculator (`ui/src/pages/AveragingCalculatorPage.tsx`, `/averaging`, the third navigation item;
MY_HOLDINGS_TODO.md session 3ב, decision 13; built from Claude Design's fourth round, DESIGN_BRIEF.md §9, arrangement A)
plans buying more of several holdings at once, worked out in the UI from `/api/portfolio` only — no endpoint, nothing
stored or sent. Its tabs are the weights' (`weightsTabsOf`, `InvestorTabs`), and each tab is a plan of its own: the page's
state keeps what is typed by tab and by holding (`TypedTexts`, gone when the page is left), and it opens on Portfolio or
on the tab a link asked for — `averagingCalculator/AveragingCalculatorLink.tsx`, shown under the drawer's Weight tab
calculator whatever is typed, carries the investor, and `investorIdToOpenOn(state)` reads it. The arithmetic is
`components/averagingCalculator/averagingPlan.ts`, over `targetWeight.ts` unchanged:
`splitHoldingsByAverage(tab)` turns the tab's holdings — on an investor's tab only those they hold some of: buying one
they hold none of is a new purchase, not averaging down — into `AveragingRow`s below the average cost (the farthest below
first, `calculateRiseNeededToReachAveragePercent`) and at or above it (the closest first,
`calculatePriceAboveAveragePercent`; both exported from `targetWeight.ts`, the second also used inside
`calculateAverageCostAfterPurchase`), and `LeftOutHolding`s with the Weight tab's own reasons plus "No average to bring
down: … is unknown."; `calculateRowResult(row, typedTexts)` gives a `RowResult` — `nothingTyped`, `purchase` (the Weight
tab's `PurchasePlan`, from `weightPlanOf` or `buildPurchasePlanForAmount`), `unusable` (which field, and why),
`atOrAboveTarget` (the page only buys; selling stays in the Weight tab) or `alreadyAtTarget` —; and
`calculatePlanTotal(rowResults, cash)` adds up the rows that buy into a `PlanTotal` (count, amount, commissions, total,
`cashLeft`). The purchases don't change one another: a purchase turns cash into shares, so each row's weight after is as
if it were the only one, and the one thing they share is the cash. The pieces, in `components/averagingCalculator/`:
`AveragingCashCard` (sticky at the top of the screen: the cash with its hint, the plan's sum and Clear, or the real
warning "626.60 short: …"), `AveragingSection` (the heading and its count; the second section folds, with "1 purchase
planned" while folded), `AveragingTable` (eleven columns in one row under Now · Plan a purchase · After the purchase, the
two fields `NumberInputWithUnit` — exported from `WeightCalculatorPanel.tsx` with a `widthClass` and an `ariaLabel` —, the
row's message above its line; no edge marks a row that buys since round 6; since 2026-11-25 every column's width is
**fixed** — `table-fixed` and a `<colgroup>` from `COLUMNS`' `widthClass`, 150 · 54 · 122 · 96 · 54 · 107 · 144 · 155 · 74
· 108 · 70 = the table's 1134px at 1280–1440, the same proportions wider —: measured, the empty Buy column was 40px and a
purchase made it 147px, taken from every other column, so the row moved while typing, and the two sections' tables came
out of different widths; a six-digit amount wraps after the "≈"; a weight after over 100% — only a purchase bigger than
the whole account, which the cash card already says — reads ">100%"), `WhatToKnowLine` (under each row, five stacked
slots since UI_POLISH_TODO.md's stage ב: `SignalWords`, `HoldingCompanyRisks`, `MomentumMark`, `MedianTargetWithUpside`
from `AnalystTarget.tsx`, and `NextEarningsDate`; since 2026-11-25, his note "no separation between the row's two parts",
in a box of its own — `rounded-md`, a grey from top to bottom, `bg-gradient-to-b from-what-to-know-top to-what-to-know-bottom`
(the app's one gradient, lighter than the table's head so it doesn't read as another header row), Company risks the widest
slot (1 · 1.5 · 0.8 · 1.2 · 0.9), the Signal's warning signs and the company risks each on a line of its own (`stacked` on
`SignalWords` and `HoldingCompanyRisks` → `RiskSigns` → `RiskSignTagList`; everywhere else they stay one line with a "·")
— a departure from the design's bare line, his pick of five looks) and `NotOnThisPage`. Three deliberate departures from
the design (his OK): the highlighter on "in 5 days" as everywhere else, not on the date; the Weight tab's own sentences in
"Not on this page"; 32px fields like every other. (A fourth, the cash's hint in `title`, ended with stage ה: its `Hint`
opens below "Cash", since the card sticks to the top.)

The Recommendations page (`ui/src/pages/RecommendationsPage.tsx`, `/recommendations`, the sixth navigation item;
rebuilt on 2026-11-30 for the Finviz lists, from the approved drawings of 2026-11-29 (the page) and 2026-11-30 (the drawer)
on the Claude Design canvas "Recommendations from Finviz"; its pieces in `ui/src/components/recommendationLists/`,
`ui/src/types/recommendationLists.ts` mirroring `GET /api/recommendation-lists`; the old page's
`components/recommendations/`, its hooks and types were deleted then). App passes it the portfolio snapshot (the cost
estimate, and for If I buy the holdings and the cash); `useRecommendationLists(portfolioSyncedAt)` loads the lists and
again on a new `asOf`. From the top: `DownloadCard` — "From Finviz 30/11/2026 11:17 · 40 fast growth · 453 slow growth · 247
value" (how many each screen passed), "Finviz is not connected." with the lists' date, or "No lists yet." — and
`FreeCash` under it; `RecommendationsCard` — "Recommendations 9 up to 3 from each list, from the latest screens", the
"?" with each list's rule in the API's words, a column per list (its rule under its name; each pick numbered with the
symbol — which opens its drawer —, the company, "held", a reason line written from the stock's checks — "2nd in the list
· gross margin 85.0% · target +29.1% · also recommended in Value" —, and its momentum and company risks: shown, never
counted), "None of the list's 40 passes its rule" for an empty one; then a `ListCard` per list — the heading ("Slow
growth 40 of 453", its meaning, the "?" with the screen's filters, the order and the rule, all the API's words, and
"Sorted by PEG, lowest first" at the right), the table (`listColumns.tsx`, `COLUMNS_OF_EACH_LIST`, cells on two lines:
Symbol with "held", the company, "also in Value" and the company risks under it; Finviz's sector and industry; the price
and the market cap; the metrics of the list's screen and rule — the arrow on the column of `sortedByMetric`, down for
highest first —; the upside to Finviz's target with the target under it, in the text's color — not the user's P&L —;
the momentum, "—" with why for a stock IB hasn't found; and the Analyze icon), **a recommended row bold on the pale
yellow** (`bg-recommended`, the color role `recommended` = the highlighter at a quarter, `rgba(255, 233, 77, 0.25)` — the
user's pick), the first 10 rows until "Show all 40". `metricTexts.ts` (`METRIC_WORDS`, `metricText`, `metricsText`,
`namedMetricsText`) writes every metric the same way in a column, a check and a reason; which metric a rule checks is
the API's. A row, or a pick's symbol, opens `ListedStockDrawer` at **`/recommendations/:symbol`** (the user's pick:
stable across downloads, so the bell's alert of a stock not held opens it — `encodeURIComponent`, "BRK B"), **one drawer
for a stock in two lists**: the header's tags — a list's, on the pale yellow with "recommended #2" when it is —, "In the
portfolio: …", five key figures (last close — IB's, or the screen's price before its closes are read —, the analysts'
target, the market cap, the momentum, the year), the company risks with the timing note (`RiskSignsLine`); tabs Summary
(`ListedStockSummary`: a part per list — its place, "Sorted by PEG, lowest first: 0.61", the band "Recommended #2 · …"
on the pale yellow or "Not recommended · it fails 2 of the rule's 3 checks" / "· it passes the rule, but the list's
recommendations come before it: …" on grey, the rule's checks with ✓ / ✗ and the stock's metric, the screen's filters
with its metric each —, then the stock and `MovesWithYourHoldings`), Momentum (`MomentumPanel`), Analysts & news
(`FinvizTargetSection` — Finviz's average target and rating, in place of Dow Jones's —, then the shared `AnalysisPanel`
with `DrawerAnalyzeListedStockButton` and `NewsEvents`: the week's events without points), Company (`CompanyPanel` with
the latest report the screen showed when it is past, and "For the recommendation": the risks shown, not counted) and If
I buy (`IfIBuyPanel`, which takes a `StockToBuy` since — price and its words, contract, the source's sector words). ‹ ›
step through the page's symbols, each once. `AnalyzeListedStock.tsx`: `RowAnalyzeListedStockButton` (the icon, a confirm
toward the left, the spinner, a triangle with the reason; its clicks never open the row) and the drawer's at once;
`useListedStockAnalysis(reload)` holds the page's one run, by symbol (`analyzeListedStock(listedStockId)`). The demo
database's lists are `scripts/demo/demo-recommendation-lists.sql` (git-ignored): made-up stocks whose stored places agree
with the rules.
The star (2026-12-03, the Finviz plan's session 5; no drawing — the drawer's header as it is, the user's call):
`FollowStar` (empty, or filled in the accent once followed; its `Hint` "Follow DDOG" / "Stop following DDOG"; the spinner
while the follow is saved; its clicks never open the row) is first in every list row (`ListCard`'s `starOf`, a 48px
column whose header is a screen reader's "Follow"), beside each recommendation's symbol (`RecommendationsCard`) and in
the drawer's header (`ListedStockDrawer`'s `star`, in `DrawerFrame`'s `dot`). The page builds it (`starOf`) with
`hooks/useFollowing.ts` (`follow` → `followStock(listedStockId)` then the lists' reload, so the star fills only once the
stock is in Following; a refusal in a `FormError` under the download card); a full star opens `ConfirmDialog` ("Stop
following DDOG?", the item "DDOG · starred 30/11/2026 at 170.86", "The star’s date and price will be forgotten.", the
button "Stop following" / "Stopping…" — `ConfirmDialog` took `confirmLabel` and `confirmingLabel` for it, "Delete" /
"Deleting…" by default), then `stopFollowingStock(followedStockId)` and the reload. `FollowingCard`, between
`RecommendationsCard` and the lists, hidden while nothing is followed ("Following 3 stocks you marked with a star, kept up
to date whether or not they stay in the lists"): each followed stock, the latest star first, as its drawer's header
shows it — the star, the symbol (opens the drawer), `ListedStockTags` (each list's, or "No longer in the lists", and "In
the portfolio: …"), company · sector · industry, `ListedStockKeyFigures`, `RiskSignsLine` — exported from
`ListedStockDrawer.tsx` for it —, plus `StarredLine`: "Starred 30/11/2026 at 170.86 · +8.2% since the star" (the price's
change, in the text's color) and, out of the lists, "· Finviz’s figures of 02/12/2026". A followed stock out of the lists
has its drawer too (`stockInEachList` empty: the Summary tab says "Not in the latest download’s lists. You follow it since
30/11/2026."), and ‹ › go through the followed stocks first, then the lists.
`useReadingFromTws(readFromTws, reloadAfterReading)` (2026-11-11, in place of `useScanAgain`) is every button that reads
TWS — Sync now in the top bar since the old page's Scan again left: it runs the call then the reload, and tells 409
(another reading runs, "busy") from a failure by `ApiError.status`; it draws `ReadingFromTwsButton` (↻, a spinner and the
running text while it runs). `lib/drawerAddress.ts` (`idFromAddress`, `OPENED_FROM_TABLE`) is shared with Positions.

The top bar (`components/topBar/TopBar.tsx` since UI_POLISH_TODO.md's stage א; `AppShell.tsx` until then): the
"PortfolioBoss" wordmark, the tabs, and on the right the sync in words, Sync now and, last, **the alerts bell, 16px right
of Sync now** (his place since 2026-11-26, after right of Sync now, right of the name, then left of it) — the stage's file
has the rest. Since stage
ד (2026-11-25, his ask) it is **sticky** (`sticky top-0 z-30`): scrolled down, a drawer opened under a bar that had
scrolled away "hung in the air"; `html`'s `scroll-padding-top` keeps what the keyboard reaches out from under it, and the
Averaging cash card sticks 8px under it. A Sync now that fails or finds another reading running shows the shared
`ErrorBanner` with the server's words, "The figures below are from the last sync." and Try again.
**The page is never narrower than 1200px** (his call, 2026-12-04: a narrower window squeezed the top bar's words into
each other): `AppShell`'s `min-w-page` — top bar, content and footer — is the content column at its narrowest, one
`NARROWEST_CONTENT_WIDTH` in `tailwind.config.js` shared with `max-w-content`'s clamp (1200px up to a 1500px screen, 80%
of the screen after, up to 1536px). A narrower window scrolls sideways; the sticky bar scrolls sideways with the page, and
the drawers and dialogs, fixed to the window, open over it as before. Checked on every page at 1200: nothing squeezes —
the Closed table scrolls inside its card there (1244px of 1134), one Recommendations table by 3px.
`components/alerts/` (decision 17; redesigned in Claude Design's sixth round, stage ד): `AlertsBell` (`useAlerts
(portfolioSyncedAt)` — `GET /api/alerts` on mount and on every new `asOf` —; a Radix popover opening 8px under the bar
— `PANEL_OFFSET_UNDER_THE_BELL` —, centred under the bell and never closer than 16px to the screen's edge
(`collisionPadding`; at 1280–1440 that edge decides), the "Alerts" hint from the bell's right edge; opening focuses the
panel itself, not its ⚙ (`onOpenAutoFocus`) — the ⚙'s hint "Alert settings" showed on every opening; the badge is the
unseen count in the accent blue, not red —
red is loss and the signal's tones only, his pick; opening marks the shown alerts seen at once (`markAlertsAsSeen`, then a
reload), and the ones new at the opening stay new while the panel is open), `AlertsPanel` (in place of `AlertList`:
"Alerts · 36 new · ⚙", then the server's two groups — `alertGroups.ts`: Your holdings, then Recommendations (The short
list until 2026-11-30) — each with its
count, its five newest rows and "Show 22 more" in place, at most `min(600px, 100vh − 80px)` with only the groups
scrolling; a row is two lines, the symbol and `alertTime.ts`'s "17:15" / "Yesterday" / date, then the message, a link to
the holding's drawer or, for a stock not held, to its drawer on the Recommendations page, `/recommendations/<symbol>`) and `AlertSettingsDrawer` (`DrawerShell width="narrow"`, 440px, around
`AlertSettingsForm`: "Checked on every sync · 9 of 9 on", the kinds in the sentence-case groups of `alertTexts.ts` as
hairline lists, `AlertKindRow` — `SwitchNamedBy` (`Switch.tsx`: named by its sentence, which holds the field) and the
52 × 26 `ThresholdField` inside the sentence, the unit in the words after it, "Default: 7 days" under a changed number —,
Save checks the ranges first, then `saveAlertSettings`, a reload and `useCloseDrawer()`).
`DrawerShell` (2026-11-11, taken out of `DrawerFrame`) is every drawer's frame — the Radix dialog, 640px (or `narrow`)
from the right under the top bar, the veil, Esc not while typing, `DrawerTitle`, `DrawerCloseButton` —, and since stage ג
its motion: it leaves with its exit (`useCloseAfterExitAnimation`: `open` turns false, Radix plays the exit, `onClose`
runs on the element's own `animationend`), and gives what is inside `useCloseDrawer()` for a Cancel or a Save. **The
pages hold the shell** (Positions, Closed, Recommendations; each drawer exports its label — `holdingDrawerLabelOf`, …)
and key only the drawer inside it per item, so ‹ › fade the next item in rather than sliding the drawer in again;
`DrawerFrame` (a holding's, a closed position's, a listed stock's) is the inside — the header, the tabs
(`navigation: DrawerNavigation | null`, ‹ › disabled while the first load runs), the panel keyed by its tab. `Modal` does
the same: its `onSubmit` answers whether the form saved, and the modal then closes itself with its exit — a form never
calls `onClose` after a save. The first load (stage ג): `OverviewPage` and `PositionsPage` take `snapshot | null` and show
skeletons beside their cards (`AccountSummarySkeleton`, `PositionsTableSkeleton` with each column's
`barWidthsWhileLoading`, `HoldingDrawerSkeleton`, …, on `components/firstLoad/SkeletonBar.tsx`), the other pages nothing
until the data comes; `EmptyBox` is a plain card — dashed means "add".

The hover explanations (UI_POLISH_TODO.md's stage ה, 2026-11-25, browser-checked by him): **no `title` anywhere** — the
browser's own tooltip shows in no screenshot —, only two ways, both Radix tooltips (drawn over the page, so no
card or scrolling table cuts them, and never moving the focus; one `HintsProvider` around the app in `main.tsx`: 400ms,
and no skipping the delay after a hint closes). **One sentence about one thing is a `Hint` on the thing**
(`components/Hint.tsx`): after 400ms of hover, at once on keyboard focus, gone on leaving or Esc; `placement` (`above` /
`below`), `align`, `term` (the dotted underline — only a term in running text: "Cash", "7 in no list", never a figure in a
table), `focusable` (false on a button or a link, which is its own stop), `wrapInSpan={false}` (the hint on the element
itself: a weights row, and text that must stay inline to wrap — the highlighted timing note, a company risk, "Why it
moves"), `disabled` (the bell while its panel is open; `ConfirmBeforeRun`'s `triggerHint` while its confirm is open). An
icon button keeps its `aria-label` and gets a `Hint` with the same words (the drawer's ‹ › ✕, the bell, ⚙, edit and
delete). **Two sentences or more, a list, or how a heading's figures are worked out is the one "?"**, `HelpOnHover` (20px,
opens at once — the user's choice over the design's click-to-pin popover; `HelpPopover.tsx` and the weights' `Tip.tsx`
are gone), 4px after the words it explains, never at a card's far edge: `CardHeading`'s, `ListHeading`'s and the tax
year card's `YearCardCell`'s `help`. **A table row the keyboard reaches as a whole** (Positions, Closed, the
Recommendations lists with their detail line, a tax day) wraps itself in `RowReachedAsAWhole`: its hints are no Tab stops
of their own (the user's choice; ten rows would be some sixty stops) — the same figures are stops in a drawer or a card.
`ShortenedText` is a text cut with "…", whole in its hint (a note, the Averaging sector, IB's company name);
`WarnMark` takes a `label` (its aria-label) and goes inside a `Hint` for its message.
Things that are easy to break:
- A disabled button gets no pointer events, so its hint — often the reason it is disabled — would never open: `Hint`'s
  span lets the pointer through (`[&_button:disabled]:pointer-events-none`).
- A `Hint` around a Radix trigger (a popover's, a dialog's) goes outside it, never as its `asChild` child: Radix's `Slot`
  hands its props to the child, and a component that drops them breaks the trigger (`ConfirmBeforeRun` puts the `Hint`
  around `Popover.Trigger`).
- Radix keeps a bubble open while the pointer is on its way to it and checks that only on the next pointer move: a test
  that jumps the pointer in one step sees a bubble stay open and the next one not open — move in steps
  (`page.mouse.move(x, y, { steps: 15 })`).
- The focus ring is a `box-shadow` (`:focus-visible` in `index.css`), so it replaces the focused element's own shadow. A
  Radix menu opened with the mouse focuses its content itself (with the keyboard, its first item): the ring framed the
  whole Columns menu and took its shadow away (UI_POLISH_TODO.md's K1) — `ColumnsMenu`'s content keeps
  `focus-visible:shadow-raised`; its items keep the ring.

What a holding and a stock of the Recommendations lists both show (MY_HOLDINGS_TODO.md session 3, 2026-11-05/07 — then
for the old page's scanned stock) is outside the page's folder, each piece taking only the part of a stock it shows —
never a whole `ListedStock` or `Holding`, whose same-named fields can mean different things.
`components/companyInfo/` takes a `CompanyInfo`: `RiskSigns.tsx` (`RiskSignTag`, `RecoveringTag`, `RiskSignTagList` — the
tags only, so another row can hold them —, `RiskSigns` — the tags, "—" or "Not checked" —, `RiskSignsLine` — a listed
stock's drawer —, `NotCheckedHints` — the words, per kind of stock, for the two ways the signs go unchecked, Finnhub never
answered or gave no figure; `notCheckedHintOf` picks one), `TimingNote.tsx` (`earningsText`, `TimingNoteWhenDue` — the
whole note with the highlighter —, `NextEarnings` — the Company tab's words —, `NextEarningsDate({companyInfo,
markPlacement})` — the date with "in 6 days" `below` it in a table cell or `beside` it in a line; `bmo` / `amc` / `dmh`
are Finnhub's codes for before the open / after the close / during the session) and `CompanyPanel.tsx` (the Company tab:
"From Finviz, answered …", the next report and the four figures with their rules, `CompanyRow` — the revenue row
"Sales this quarter against a year ago" with a line under the list when Finviz answered, since its figure is the
quarter's —; the reason in place of it when no source answered; `children` after it). `components/AnalystTarget.tsx` takes an `AnalystTarget`
(`TargetUpside`, `TargetCell`, `AnalystTargetSection({analystTarget, ruleText})` — Dow Jones's, now only a holding's: the
rule line `TARGET_RULE_FOR_A_HOLDING` in `HoldingDrawer.tsx`). The holding's side:
the Positions table's Analysts' target (`TargetCell`) and Earnings (`NextEarningsDate`, below) — under Columns, "—" on a
closed holding —, and an open holding's drawer: the line under the key figures — since UI_POLISH_TODO.md's stage ב
`HoldingSignsAndRisks` (`components/HoldingWarningSigns.tsx`): "Signal" with the dot's three in words (`SignalWords`, from
`warningSignsOf`) and "Company risks" (`HoldingCompanyRisks`, shared with the Averaging calculator: each with its figure,
"No company risks", or "Not checked" with `HOLDING_NOT_CHECKED_HINTS`' reason) — the user's two names, so that they can't
be confused; the dot still counts its three —, then the timing note, `AnalystTargetSection` first in Analysts & news, and a Company tab
(`CompanyPanel`, no children); a closed holding gets none of them, its company info and targets no longer read.

The drawers' "Analysts & news" tab is one `AnalysisPanel` for a holding and a listed stock (`HoldingAnalysisPanel` adds
the holding's button, open holdings only, and the dot's "?"): under the news, "Why it moves" (`moveReason`), and in the
analysts' list only the actions that state a price target — the rule the trend and the news score count by; the others
(a rating service's letter or rank, Weiss, Zacks; a rating kept without a target) count for nothing and are left out, with
a faint "n actions without a price target are not shown" (the user's call, 2026-10-27, after Weiss showed as DOWNGRADED).
Beside the "News" heading `NewsAnsweredBy` writes the news' source in grey — "from Finviz", "from Tavily" (2026-12-02;
nothing for an analysis older than its search results) —, and the empty states read "No recent news." and "No
headlines."; a Finviz headline's link opens the article, on the publisher's site or a Finviz page.
`ConfirmBeforeRun` (in `AnalyzeControls.tsx`) is every paid run's confirm popover; the Positions toolbar's Analyze uses it
too.
