# History: the plans and their sessions

Moved out of CLAUDE.md on 2026-12-04, word for word, so that CLAUDE.md stays short; CLAUDE.md's map points here.

A read-only decision-support tool for a **long-term** Interactive Brokers portfolio — the calm
counterpart to the sibling IBBot intraday trading project (`~/DevProjects/IBBot`). It connects to
TWS, syncs the holdings into a local PostgreSQL database on every connection, and serves that
database to a React UI (`ui/`) of seven pages — the API always reads from the database, never straight from TWS: an
Overview (the account's figures, what needs a look, how the signals stand, how the money splits by sector and by
holding), the positions table, in which the user
enters what IB doesn't know (a holding's buy/sell trades; its sector and industry come from IB since 2026-11-05), the
Averaging calculator (buying more of several holdings at once, those below their average cost first, against the cash —
worked out in the UI only, nothing saved), the closed positions — derived from those
trades, plus the manual positions sold before PortfolioBoss saw them —, a card per investor for an account several
people's money shares (each one's cash, value and profit), all of which the UI writes to the same database through a
few JSON endpoints, Recommendations: US stocks to hold for 2–5 years, in three lists from Finviz's screens (fast
growth, slow growth, value), each with up to three recommendations picked by rules in code, and the stocks followed with
a star, kept up to date like a holding, and Taxes: the capital gains tax of every sale in the account, as the broker withholds it, to check off
against its monthly statements. Each holding also gets a momentum score from IB's daily closes and, on the press of a button, an analysis of
its analyst ratings and news (Tavily searches, Claude extracts, the code decides), stored in the same database. It is a
Maven / Spring Boot application (Java 21, Spring Boot 4.1.1).

[TODO.md](../implementation-plans/TODO.md) is the plan of record — the six product principles, the settled architecture
decisions, and the milestone breakdown. Read it before proposing features or structural changes;
a feature that doesn't trace back to one of the six principles probably belongs in IBBot, not here.
[HOLDING_DETAILS_TODO.md](../implementation-plans/HOLDING_DETAILS_TODO.md) is the session-by-session plan for the next stretch
of Milestone 1 (Postgres, trades, holding details); its sessions 0 (Maven + Spring Boot), 1
(PostgreSQL, Flyway, schema, entities), 2 (sync at connection, API reads from the database), 3
(derived buy/sell dates and holding period), 4 (write endpoints for the sector and trades), 5 (UI: the new
columns and sorting), 6 (UI: entering the sector and trades) and 7 (reconciliation warnings) are done; 8–9 are
ideas for later. [CLOSED_POSITIONS_TODO.md](../implementation-plans/CLOSED_POSITIONS_TODO.md) came next: the shares sold, with their realized
P&L — sessions 1 (the list derived from the trades already entered), 2 (commission, manual closed positions) and 3
(their UI), 4 (average cost, partial sells, manual positions with trades of their own) and 5 (its UI) are done.
[INVESTORS_TODO.md](../implementation-plans/INVESTORS_TODO.md), several investors sharing one IB account (each one's cash and profit), followed:
its sessions 1 (schema, computation, read API), 2 (write endpoints for investors, deposits and a trade's investor),
3 (UI) and 4 (each investor's part of a shared position's profit) are done; its "out of scope" list holds the ideas for
later. [AI_ANALYSIS_TODO.md](../implementation-plans/AI_ANALYSIS_TODO.md) is next: for each holding, momentum from IB's daily closes, and an
analysis of analyst ratings and news — the server searches Tavily, Claude (Sonnet 5.5, no tools) only extracts JSON, and
the code picks the consensus source, the analysts' trend and a colored signal — run only from a button. Its sessions 0
(the experiment that settled the model and the searches), 1 (momentum: a 0–5 score from IB's daily closes, in
`/api/portfolio`) and 2 (the analysis backend: `POST /api/analysis`, the `stock_analysis` table, the analysis and the dot
in `/api/portfolio`) are done; session 3 (the UI: the Signal column, the analysis box — since the redesign a holding
drawer's "Analysts & news" tab —, the Analyze buttons) is built, and its runs from the browser brought decisions 18–22: the analysts' trend worked out by the
code from price-target moves, four searches (news articles for the analysts' actions, since forecast pages lag weeks in
the search engine's copy), each source's copy date in the UI, and the search results Claude read kept with every
analysis — what is left of its check is in the plan. Its API keys go in the git-ignored `config/local.env`, which
Claude never reads or prints. The UI's redesign (begun 2026-10-11) is designed screen by screen in Claude Design from
[DESIGN_BRIEF.md](../implementation-plans/DESIGN_BRIEF.md) — every screen's content, the color meanings to keep, made-up sample data (never the
real portfolio) — and built from that design system's tokens and component specs, not its preview code. All of it is in
and browser-checked (2026-10-11): the light theme, the four pages with their addresses, the Overview, a drawer for a
holding's details (`/positions/:holdingId`) and for a closed position, a Columns menu, the Signal cell in words, a
confirm before a paid Analyze run quoting the real average cost, every form and confirm-delete in a modal, and the two
warning triangles. The Radix primitives (`@radix-ui/react-dialog`, `-popover`, `-dropdown-menu`, and since 2026-11-16
`-tooltip`, since 2026-11-25 every hint and "?" of the app) bring the focus and keyboard handling; the date fields use the browser's own picker behind a calendar button, and the first load is still a
"Loading…" box rather than the design's skeletons. Since 2026-10-13 the Overview also shows the money by sector (a ring)
and by holding with the cash (bars), with the stocks against the cash under the account's figures, and a holding's
drawer has a Weight tab that works out the shares to sell or buy for a target weight — built in the UI from figures
`/api/portfolio` already sends (see the architecture below); both have a tab per investor (Portfolio · Omri · Shay …)
that weighs that investor's own shares and cash. They were built first without Claude Design, then designed in its
second round (DESIGN_BRIEF.md §7, 2026-10-25) and rebuilt from it the same day, browser-checked: one "Weights"
card with the tabs in its header, the explanations in a small bubble (`Tip`; the app's `Hint` since 2026-11-25), the
Weight tab's result in rows. Every trade has a price since 2026-10-13 too: the API, the form and the table (V8) all
refuse one without.

[RECOMMENDATIONS_TODO.md](../implementation-plans/RECOMMENDATIONS_TODO.md) came next: a fifth page of hot US stocks — "hot" is a long
upward trend, then sorted by how far the price has stretched above its 50-day average —, a recommendation the code
picks — by weighted risk signs from Finnhub's company figures and the closes, and by a news score from the events Claude
classifies in the news and the analysts' moves (decision 13) —, and a measurement of how the picks did. Its sessions 0
(the experiment), 1 (the scan in `./run.sh`, V9, the hot-stock rule, the correlations, `GET /api/recommendations`) and 1b
(the page, designed first in Claude Design's third round — DESIGN_BRIEF.md §8, every piece marked [now] or [later] — and
the Scan again button, `POST /api/scans`) are done and were checked against TWS and in the browser on 2026-10-26: 992
stocks passed the scan's filters, the two scans found 73, all 73 on NYSE or NASDAQ by their contract details'
`primaryExch`. Session 2 (2026-10-27) added Finnhub's client, `stocks.FinnhubClient` (`sources.finnhub` since 2026-11-26). Session 3's backend (2026-10-27) is
built: `POST /api/recommendations/analysis` (the short list's analysis, Finnhub beside it, the pick, V10 and V11),
`moveReason` and `newsEvents` in every analysis, and the GET side; V10 is on the real database and one paid full run went
through (10 stocks, 38 s, $0.47) before decision 13. Session 4 (2026-10-27) built the UI — the [later] pieces of the
design, reworked where decision 13 had overtaken it: the recommendation card (none yet / the picks / none qualified, "why
not the others"), Analyze & recommend and an Analyze per stock (in its row after a confirm, in its drawer at once), a
detail line under each analyzed Hot row, and the drawer's Analysts & news, Company and If I buy tabs —, with a small API
addition (each stock's news-score parts, `riskWeight`, `score`, `canBePicked`, so the UI never holds a weight). V11 is on
the real database since the first full run from the page (2026-10-27). After that run the user kept the rule as it is (a
stock with no risk sign and no news scores 0 and can be picked), and asked for the analyst actions without a price target
to be hidden and the detail line to be one labeled line. **Claude doesn't explain the picks** (dropped: it would justify a
pick it didn't make) **nor choose them** (session 0: the same input gave two picks, then none). Then decision 14
(2026-10-29, session 4ב): two of the three picks of 27.10 were below the analysts' target, and the user wants **at least
15% upside by the analysts** — so every scan now reads each stock's **Dow Jones headlines** through IB's API (free on this
account; IB's scanner filter for it was refused, Finnhub's targets are paid), the code reads each firm's price target out
of them, and the short list is the first 10 HOT stocks whose **median** target (each firm's latest of half a year, 3
firms at least) is 15%+ above the last close. Session 4ב is built (437 tests, the UI build) and was checked live on
2026-10-29: `./run.sh` applied V12 (after a backup) and its scan read 2,022 targets for 69 of the 71 stocks found, a full
run from the page picked three, and the page was checked in the browser. Session 5 (the measurement) was to come after,
once a month of prices had passed since the first picks — the page was replaced by the Finviz lists first (below), and
its code was deleted on 2026-12-01; its tables stay as history.

[MY_HOLDINGS_TODO.md](../implementation-plans/MY_HOLDINGS_TODO.md) (2026-11-02) is the current plan: what the holdings themselves still lack
against TODO.md's six principles — in the weeks before, a scanned stock got more data than a holding. In order: how much a
stock must rise to reach its new average after a buy (the drawer's Weight tab, UI only), the earnings date, Finnhub's
figures and the Dow Jones target for the holdings too, the holdings that move together and a market drop of 20%, alerts
from a daily run, and the portfolio's return against SPY. Its session 0 (the docs) is done, and so is session 1
(2026-11-04, browser-checked): every purchase in the drawer's Weight tab shows the new average cost and how far the price
must rise to reach it (and against the average of today), and a second field buys for an amount. Session 2 (2026-11-04/05,
443 tests, checked live against TWS) gives every holding what a scanned stock has, in `/api/portfolio` — the Dow Jones
target, Finnhub's next report and four figures, the risk signs —, read on every `./run.sh` connection: the holdings'
contract details and headlines in the same rounds as the scan's, then Finnhub for each holding in USD (decision 10, the
symbol only). And (decision 11, the user's choice) a holding's **sector comes only from IB** — IB's broad word, with its
finer one as the holding's `industry` (V14) —, never typed by hand: the sector endpoint and the editable cell are gone.
Session 3 (2026-11-05/07, 444 tests) shows them: Finnhub's four fields moved into one object a holding and a scanned
stock share, `companyInfo` (with when Finnhub answered); the shared pieces left `recommendations/` for
`components/companyInfo/` and `components/AnalystTarget.tsx`; the Positions table has Analysts' target and Earnings (under
Columns), and an open holding's drawer the target first in Analysts & news and a Company tab. After the first browser
check, at his asks: the next report 0–14 days away marked with a yellow highlighter wherever the outlined timing note
was ("in 6 days" under the date in the table), "—" for no risk signs, and the drawer's row of risk signs turned into
Warning signs — the dot's three and the risk signs together; all of it browser-checked by the user. Session 3ב
(2026-11-07, put before session 4 at his ask — decision 13) is a sixth page, the **Averaging calculator** (`/averaging`):
the drawer's Weight tab plans buying more of one holding, the page plans it for several at once, every purchase added up
against the tab's cash, with a line of what to know under each holding (TODO.md's principle 2: "would you buy it today at
this price?", answered with data). Designed first in Claude Design's fourth round (DESIGN_BRIEF.md §9; his picks:
arrangement A, and "1 purchase planned" on the folded section), built the same day and browser-checked by him. The
Weight tab stays — selling to a target and an investor's first purchase exist only there, and the Overview's bars lead to
it — with a link to the page under its calculator, always shown (his ask). Session 5 (2026-11-11) came before session 4,
at his ask, and changed with decision 14: **no daily run** (the app doesn't stay open) — instead **Sync now** (5א), a
button in the top bar that reads TWS as the startup does (`POST /api/syncs`), browser-checked against TWS the same day —,
and **the alerts** (5ב) are checked on every sync, against the alerts still open: nine kinds (decisions 6 and 16), a
**bell** at the top bar's left with the number not yet seen (decision 15, the accent blue), and a settings drawer behind
its ⚙ (decision 17: each kind on or off, four numbers), all in a package of its own, `alerts` (his ask). 5ב is built (505
tests, V15 on the real database after a backup, 14 of 14 tables equal) and browser-checked by him (2026-11-13); his
first look moved the bell to the left of the name. The alerts' channel (session 6, Telegram) is a plan for later. Session 4
(holdings that move together, a market drop of 20%) waits.

[CAPITAL_GAINS_TAX_TODO.md](../implementation-plans/CAPITAL_GAINS_TAX_TODO.md) (2026-11-13/14) is the current plan: the capital gains tax of every
sale in the account, in shekels and exactly as Phoenix — the Israeli broker the account is opened through, which withholds
the tax — computes it (the settlement day's Bank of Israel rate, FIFO lot by lot, a yearly balance settled at each month's
end), each investor's part, and a ✓ against what Phoenix actually withheld, on a seventh page, Taxes, designed in Claude
Design first. Its source for the account is **IB's Flex Web Service** (decision 13): the account's every trade, the day
trades the database leaves out on purpose included, with IB's real commissions and settlement days. Session 1 (2026-11-15,
551 tests) is built: a new package, `tax`, that downloads IB's Flex reports on every sync and stores them in V16's
`flex_trade`, `flex_cash_transaction` and `flex_report` — the history from the year of the earliest trade typed in, then
only the missing days, each period starting and ending on a weekday: the first live runs found that **IB refuses a
period that starts or ends on a Saturday or a Sunday** (1003 "Statement is not available"; the user confirmed it by hand
on IB's site). V16 is on the real database since that day's `./run.sh` (after `portfolioboss-2026-11-15.sql.gz`, 16 of
16 tables equal), and the whole history is stored, 2021-01-01 to 2026-11-13, without a gap or a double. Session 2
(2026-11-15, 591 tests) is built: a package of its own, `exchangerates` (the user's ask), downloads the Bank of Israel's
dollar rates into V17's `exchange_rate` on every sync — only the days really missing, checked before any call —, and
`tax.SettlementDayRatesService` gives it the settlement days the tax needs (the Flex trades' and cash transactions', and
the typed trades' estimated). Checked against the Bank of Israel before building: it has **no Hong Kong dollar rate** in
any series (a sale in HKD stays "enter by hand", decision 10), and it publishes no rate on Israeli and international
holidays — about 15 weekdays a year, 7 days at most in a row —, which such a day's "last rate before it" (2.2) covers.
V17 is on the real database since that day's `./run.sh` (after `portfolioboss-2026-11-15.sql.gz`, 19 of 19 tables
equal; the morning's backup renamed `…-before-V16`): one request stored the dollar's rates from two weeks before the
account's earliest settlement day to 2026-11-13, every one equal to the Bank of Israel's series, and every settlement day
in dollars up to that day inside them; the next sync asked nothing. Session 3 (2026-11-15, 648 tests) is built and
checked live: the tax itself, worked out on every call from what is stored and printed after every sync — FIFO over each
stock's trades, the taxable gain per buy a sale took from (decision 11), an entry per settlement day, each year's balance
with its monthly settlements —, for the account from Flex and for each other investor from their typed trades, **in
shekels** (decision 6, changed at the user's ask: an investor's tax isn't converted to dollars and doesn't touch their
cash). Its planning found that **Flex's Trades section shows no corporate action**: a reverse split had moved a stock to
a new contract, its buys under the old one and its sale under the new. The user added the query's Corporate Actions
section and IB's own `fifoPnlRealized`, stored by V18 (decision 15), and the trades before a split are restated in the
shares of after it, in memory. On the real data (V18 since that day, after `portfolioboss-2026-11-15.sql.gz`, 20 of 20
tables equal; the history downloaded again): our FIFO equals IB's to the cent on every sale but one in HKD (IB lowered
its cost by a return of capital, which Phoenix taxed as income — no change); the 867 of 2024 has the same taxable gain to
the shekel, its tax a few tens of shekels lower (Phoenix's own fees, the user's OK); 2025 differs by the HKD sale, which
isn't computed. Session 4 (2026-11-16, 692 tests) is built and checked live: the **confirmations** — what Phoenix recorded
for a settlement day of the account, as the user confirms it on the Taxes page (V19's `tax_confirmation`) — and the
page's endpoints, `GET /api/taxes` and `POST` / `PUT` / `DELETE /api/taxes/confirmations` (`tax.TaxController`). The
user's rules: **a confirmed amount is final** — it counts in the year's tax and the monthly settlements in place of the
calculated one, even if the calculation changes later —, a day is only waiting or confirmed (**no "matches" / "differs"**:
"a number I typed is the right one"), and only a day the calculation has an entry for can be confirmed (Phoenix's own fee,
about 20 ₪ a month, isn't worth a day of its own). V19 is on the real database since that day (after
`portfolioboss-2026-11-16.sql.gz`, 21 of 21 tables equal; applied by `./run.sh 7599`), and `GET /api/taxes` agreed with
itself on every year of the real data. Session 5 (2026-11-16/17, 707 tests, browser-checked by the user) is the **Taxes
page** (`/taxes`, the seventh), built from Claude Design's fifth round after a revision round of its own (DESIGN_BRIEF.md
§10's note: no "matches" / "differs", "calculated" in every text, "Bought" for a lot): a year to choose, tabs for
Portfolio and each investor besides the account owner, the year's card, and one table of the year's settlement days by
month — a day opens into its sales, a sale into the buys it took from, both ways —, with Confirm, the pencil for the
broker's amount and "Confirm the whole month" on Portfolio only. The user's pick (option ב): it came **before** the session
he planned next — when Flex is read, offer the trades not typed in (day trades too) and split a trade between investors,
so that each one, the account owner too, pays by their own trades —, so the owner's tab and the "day trade" tag wait for
it. The API only gained keys for it: each day's status, worked out in Java, a sale's FIFO cost against the average cost,
and whether IB's report is connected and stored up to which day.

[STOCK_SPLITS_TODO.md](../implementation-plans/STOCK_SPLITS_TODO.md) (2026-11-22) is the current plan: a holding that split
showed the warning triangle — IB's quantity after the split, the trades typed in before it. The design is the user's: a
**split is stored once**, by IB's `actionID`, in V20's `stock_split`, when the sync finds it in the Flex reports' Corporate
Actions and IB's words ("SPLIT 4 FOR 1") and the shares agree; the **trades typed in stay as typed**, and on every read
each investor's open position at the split is **translated** (his word) into the shares of after it — a position sold in
full before the split stays as it happened (IB reports no split of a stock no longer held). Rejected: the sync rewriting
the stored trades (a back-dated trade typed later, whole shares in a reverse split, the sync never writes typed trades).
Session 1 (the backend, 765 tests) is built and checked live on 2026-11-22: V20 on the real database after
`portfolioboss-2026-11-22.sql.gz` (22 of 22 tables equal), the run stored both splits already in the reports. It also
fixed the tax: it knew only a reverse split into a new contract, and a split in the same contract — one row in IB's
report — had left every sale of the stock not computed. Session 2 (2026-11-23, UI only, browser-checked by the user) shows
them: the split's grey line in the drawer's trades at its date, a translated trade's row in the shares of after the split
with what was typed under it ("= 10 at 400.00 before the split" — the user's pick over the plan's "= 40 at $100 after the
split", so that the table agrees with IB's quantity), the trade form's note for a date on or before a split, and the
backfill's prefill turned into the date's shares.

[UI_POLISH_TODO.md](../implementation-plans/UI_POLISH_TODO.md) (2026-11-24) is the current plan: the UI's small details
polished for a calmer, clearer experience — **not a redesign**, no new feature —, from Claude Design's sixth round
(DESIGN_BRIEF.md §11, his rules in §11.6), checked on a **demo database** of made-up positions (`portfolioboss_demo`,
`scripts/demo/` — git-ignored since 2026-11-25, on this machine only —, run with
`SPRING_DATASOURCE_URL=…/portfolioboss_demo ./run.sh 7599`; never real data on screen). Stages
א (the top bar in `components/topBar/`, `Hint`, dates dd/mm/yyyy), ב (words instead of tags, `MomentumMark`, Positions'
columns, the drawer), ג (motion — the "Motion" block of `index.css`, `hooks/animation/useCloseAfterExitAnimation.ts` —
and the first load's skeletons, `components/firstLoad/`), ד (the alerts panel in two groups and the settings drawer;
the alerts' words and group in Java; the top bar sticky) and ה (one way to explain on hover: `Hint` in place of every
`title`, one "?" — see the hover explanations below) are built and browser-checked (2026-11-24/25); ו (the rest of the
findings) is under way: the Averaging calculator's rows (the box of what to know, fixed columns, the amount's 7 digits)
and the bell right of Sync now are built (2026-11-25/26), and its Recommendations items are on hold (his call,
2026-11-26). On 2026-12-04 the Overview, Taxes and small items followed, browser-checked by him: the Weights card 5 : 7
with the ring over its legend; the Taxes Check column under the month's button, an opened day in one frame, "1 of 1 day
confirmed", and — from his two questions — the buys' "Dollar way" / "Shekel way" with each calculation in its hint and
the shield a month used in its heading; the Columns menu without a focus ring around it (A1 left out, his call; T5 and
E3 were already so); and, his ask, **the page never narrower than 1200px** — a narrower window scrolls sideways rather
than squeezing words into each other. Left in ו: Closed, Investors, the forms. Its file is the record of each stage's
pieces and decisions.

The **Recommendations page is rebuilt on Finviz** (2026-11-26 – 11-30; the user's plan is kept outside git, his ask —
never name its file in a tracked file): Hot / Too hot / Correcting are now three lists of long-term investments — **fast
growth, slow growth and value** —, each one of Finviz Elite's screens (IB's scanner refuses every fundamental filter on
this account). And **a socket (interface) per kind of data, Finviz first** (his ask: "if one day there is no Finviz
subscription, the app must not lose its value"): each source of a kind of data implements its socket, marked `@Order(1)`
(Finviz) or `@Order(2)` (today's source), and `sources.SourcesInOrder` asks them in that order, a whole stock moving to
the next source when one is off, fails or doesn't know it. Session 1 (2026-11-26) built the `sources` package (below), the
company figures from Finviz first and Finnhub after it; session 2 (2026-11-26, the TWS part checked live on a scratch
copy) the three lists downloaded once a trading day before TWS (`recommendationlists.RecommendationListsDownloadService`,
V21), their stocks' contracts found by symbol on the same connection, their closes read once a trading day whether Finviz
is connected or not, every sync's closes in rounds of 50. **The subscription was bought on 2026-11-29**: the real export
read without an error (its address fixed, below), and Finviz's "Earnings Date" turned out to be the *latest* report until
the next is shown — so the next report is always Finnhub's (`sources.finnhub.NextEarningsDateFromFinnhub`). Then, all on
2026-11-29/30 and not checked live yet: each list **sorted by the user's rules** (`calculation.recommendations
.RecommendationListSorter`: fast growth and value by sales growth over 5 years, highest first, slow growth by PEG, lowest
first; a value stock without a P/B or over 1.2 leaves; a stock without the sort's metric at the end; **no averages of
places**, he rejected them) and **only its first 40 stored**; **up to 3 recommendations per list**, picked at the download
and stored with their place (V22) — down the list, the first stocks that pass its own threshold (fast growth: gross margin
70%+; slow growth: sales 5Y 30%+ and a forward P/E below the P/E; value: P/B up to 1.0) and Finviz's analysts' target 15%+
above the price (`RecommendationListPicker`); **the momentum and the company risks are shown, never counted** (his choice,
over "momentum counts in the pick"), a stock held or in two lists can be recommended; `GET /api/recommendation-lists`; the
paid analysis of a listed stock (V23, `POST /api/recommendation-lists/analysis`), counting for nothing in the pick; the
alert `BECAME_A_RECOMMENDATION` in place of the short list's (V24); and the page with its drawer, drawn in Claude Design
first and browser-checked by him on the demo database. The first `./run.sh` with the token (2026-11-30, after the backup
`portfolioboss-2026-11-30.sql.gz`) applied V21–V24 — **the real database is on V24** — and he checked the page on the real
lists. Its contracts by symbol came short: 40 of 112 in that run, and on the morning of **2026-12-01** 29 of 72 — the
value list none, the holdings' contract details none: IB answered contract details about one a second that morning,
one after another, and the old scan's 73 were queued first (a manual check without them found 112 of 113 in 18
seconds). So, the same day (his OK): **a symbol without a contract is asked for on every sync**, not once a trading day
(`ListedStocksToRead.readsTheClosesOfEveryStock` — the closes of every stock stay once a trading day), **the contract
details are waited for while IB keeps answering** (`RequestBatch.awaitWhileIbKeepsAnswering`: until every request has
ended, or none has for 15 seconds, or 3 minutes), and **the cleanup** — the old page's whole Java deleted, the scan for
hot stocks in the sync, `GET /api/recommendations`, `POST /api/recommendations/analysis` and `POST /api/scans` with it
(his words: no dead code); its tables (`scan`, `scan_candidate`, `investment_recommendation`, the analyses of scanned
stocks) stay as history, unmapped, and `ScanSchedule` became `TradingDaySchedule`. Not checked live yet.

Then (2026-12-01/02, the plan's session 4) **the analysis's news through a socket of its own, Finviz first**: Analyze on
DDOG and GAU had come back with the news "unknown" — Tavily's news search brought other companies' results, or none. The
news of each stock is now asked of `sources.NewsSource`s in their order — `sources.finviz.FinvizNews` (`@Order(1)`: its
stocks' feed, tagged by the stock; **headlines only, without the article's text**, the user's call) then
`ai.TavilyNews` (`@Order(2)`: the search of before) —, once for every stock before the analysis; a stock not in dollars
only of a source that knows stocks outside the US (Tavily), and the analysis never names a source (the user's rule:
**outside the lists nothing may require Finviz** — without its token, or when it fails, every stock's news is Tavily's).
Two live calls on 2026-12-01 (his OK) showed **Finviz's 100 rows are a request's, not a stock's** (NVDA took 98 of 100
asked with DDOG and GAU), so each stock is a request of its own. And (his call, 2026-12-02) **the news is the month's**,
not the week's — 30 days of Finviz's headlines, Tavily's `time_range: month`, Claude's headlines and sentiment "from the
last month", the newest weighing most. The first live run, on the week: Finviz answered for 7 of the 8 holdings, at 4
Tavily credits a stock instead of 5; the month is not checked live yet.

Then (2026-12-03, the plan's session 5) **Following: a star beside a stock of the Recommendations page** — in a list's
row, beside a recommendation and in the drawer's header — follows it (`POST /api/followed-stocks`, V25's
`followed_stock`, kept by its symbol, with its price at the star: IB's last close, or the screen's price before its closes
are read); a second press asks first, then stops following it (`DELETE /api/followed-stocks/{id}`). A card, **Following**,
between the recommendations and the lists, shows each followed stock exactly as its drawer's header does, plus "Starred
30/11/2026 at 170.86 · +8.2% since the star", and its drawer opens even after it left the lists (the user's choices: the
drawer's header as it is, no new drawing, the least code and the most reuse). **A followed stock is kept up to date like
a holding, in the lists or not** (`followedstocks.FollowedStocksSyncService`): once a trading day, after the lists'
download, its row of figures — the download's while it is in the lists; for those that left them, one Finviz request
(`t=`) for all; without Finviz the last row stays, with its date, and Finnhub is never asked for the figures — and
Finnhub's next report; on every sync, its contract until TWS finds it, its closes and its Dow Jones targets. Its alerts
are a holding's that need no position — the momentum, the two averages, the report soon, an analyst's cut
(`calculation.alerts.StockAlertsCalculator`, taken out of `HoldingAlertsCalculator`) — and a tenth kind,
`DOWN_SINCE_THE_STAR` (15% by default), in the bell's Recommendations group while the stock isn't held. Built on
2026-12-03 (906 tests, the UI build) and browser-checked by the user on the demo database; V25 reached the real database
the same day, through a `./run.sh 7599` without the demo's address, after the backup `portfolioboss-2026-12-03.sql.gz`
(25 of 25 tables equal). Not checked live against TWS yet.

## The milestone direction (from the Conventions)

- Milestone 1 direction: Maven, Spring Boot REST, the PostgreSQL schema and entities, the sync at connection,
  deriving buy/sell dates and holding period from `trade` rows, the write endpoints for the sector and trades,
  the UI to show and enter them, the reconciliation warnings, the closed positions (commissions, average cost,
  manual positions) and the investors sharing the account are in, and so are the momentum score and the analysis of
  AI_ANALYSIS_TODO.md, backend and UI; the API reads only from the database. From Milestone 3, the weight of each holding
  and sector (TODO.md's principle 3) and a target-weight calculator — with the new average after a purchase since
  MY_HOLDINGS_TODO.md's session 1 — are in — of the whole account and of each investor's
  own money —, in the UI only. RECOMMENDATIONS_TODO.md's scan, hot-stock lists and page (sessions 1 and 1b), Finnhub's
  client (session 2), the analysis and recommendation's backend (session 3), their UI (session 4) and session 4ב (the
  analysts' target from Dow Jones, decision 14) were built and checked live; the page was replaced by the Finviz lists
  and its code deleted on 2026-12-01 (Finnhub's client and the Dow Jones target stay, for the holdings), its measurement
  never built. MY_HOLDINGS_TODO.md is the current plan: its sessions 1 (the
  new average in the Weight tab) and 2 (the holdings' analysts' target, Finnhub's figures and risk signs in the API, the
  sector and industry from IB — V13, V14 —, checked live 2026-11-05) and 3 (their UI, with `companyInfo` shared by a
  holding and, then, a scanned stock) are in, and so is session 3ב (the Averaging calculator, a sixth page, UI only); session 5
  came before 4 (2026-11-11): Sync now (5א, browser-checked) and the alerts with their bell and settings drawer (5ב, V15,
  browser-checked — his first look moved the bell to the left of the name), with no daily run (decision 14)
  and the alerts' channel left for later; session 4 (holdings that move together, a market drop of 20%) waits.
  CAPITAL_GAINS_TAX_TODO.md is the current plan (TODO.md's "nice-to-have" tax, brought in by the user): session 1, IB's
  Flex reports downloaded and stored on every sync (`tax`, V16), and session 2, the Bank of Israel's dollar rates of the
  settlement days (`exchangerates`, V17), are built, and so is session 3, the calculation — FIFO, the taxable gain, the
  yearly balance, the corporate actions (V18) —, checked live against IB's FIFO and the 867s of 2024 and 2025, and so is
  session 4, the confirmations and the page's endpoints (V19, `/api/taxes`, checked live), and so is session 5, the Taxes
  page (browser-checked), built before the session still to plan — the Flex trades not typed in, offered and split between
  investors (the user's idea), which brings the owner's tab and the "day trade" tag. STOCK_SPLITS_TODO.md is the current
  plan: session 1, the splits stored from the Flex reports (V20) and the trades translated on every read, is built and
  checked live (2026-11-22); session 2, its UI, is built and browser-checked (2026-11-23). The Recommendations page's
  move to Finviz (its plan outside git) is built up to its page — the lists, their sort and picks, the paid analysis of a
  listed stock, the alert and the page with its drawer (V21–V24, browser-checked on the demo, 2026-11-30) —, run on the
  real database since 2026-11-30, and the old page's Java cleaned up on 2026-12-01 (with a symbol without a contract asked
  for on every sync, and the contract details waited for while IB keeps answering — not checked live yet); its session 4,
  the news socket — Finviz's headlines first, Tavily's search after them, a month of news —, is built (2026-12-02, checked
  live on the week's news, not yet on the month's); and its session 5, the star — Following, V25 —, is built and
  browser-checked on the demo (2026-12-03, V25 on the real database, not checked live against TWS yet); after it the plan
  holds only ideas, each when the user picks it. HOLDING_DETAILS_TODO.md's sessions 8–9 (detected-change trade drafts, a stale-data banner) are optional
  ideas. There is **no written thesis per holding** (decided 2026-10-06: data, not text): the product is the data on
  each holding that helps decide whether to stay in it — not the IB reader.
