package portfolioboss;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Application identity: name, version and a per-run id. The changelog below the class has one
 * entry per VERSION, newest first (see the conventions in CLAUDE.md).
 */
public final class AppMetadata {

    public static final String VERSION = "0.46.1";
    public static final String APP_NAME = "PortfolioBoss";

    private static final String STARTUP_TIME = LocalDateTime.now().format(DateTimeFormatter.ofPattern("ddMMyyyyHHmm"));

    /** For example {@code PortfolioBoss v0.2.0 (RunID: 190920261035)}; identifies one run in the output. */
    public static String getSignature() {
        return String.format("%s v%s (RunID: %s)", APP_NAME, VERSION, STARTUP_TIME);
    }

    public static String getVersion() {
        return VERSION;
    }

    private AppMetadata() {
    }
}


/*
 * Changelog:
 * VERSION 0.46.1: [Weights and Taxes tidied, the page's narrowest width]
 * Weights card: its halves 5 : 7, and the sector ring centred over its legend instead of beside it, so the legend's names and figures have the half's whole width.
 * Taxes, Check column: its heading and each day's controls at the column's right, so a day's last button ends right under the month's "Confirm the whole month".
 * Taxes, an opened day: one frame — the buys' table no longer has a border and inset of its own, only a hairline above its head, as wide as the day's box.
 * Taxes, the buys' table: "In dollars" / "In shekels" renamed "Dollar way" / "Shekel way" (both are in shekels), each figure's hint showing its calculation.
 * Taxes, a month's heading: a tax paid only in part names the shield from earlier months that covered the rest ("tax X − shield Y → paid Z"), not "→ paid Z" alone.
 * Taxes, the year's card: "1 of 1 day confirmed", not "1 of 1 days confirmed".
 * Columns menu: opened with the mouse, it keeps its own shadow instead of a focus ring framing the whole menu; its items keep their ring.
 * The page is never narrower than 1200px (min-w-page): a narrower window scrolls sideways instead of squeezing words into each other.
 *
 * VERSION 0.46.0: [Following: stocks followed with a star]
 * Star added on the Recommendations page: in a list's row, beside a recommendation and in the drawer's header it follows the stock; a full star asks before it stops following it.
 * FollowedStockController added: POST /api/followed-stocks with the listed stock's id (201, 404, 409) and DELETE /api/followed-stocks/{id}, writing only PortfolioBoss's own table.
 * followed_stock table (V25): one row per symbol, so the star stays after the stock leaves the lists — its contract, the star's time and price, its latest figures and next report.
 * FollowedStocksSyncService added: once a trading day a followed stock takes the download's row, or one Finviz request for those that left the lists, and Finnhub's next report.
 * Sync: a followed stock's contract is found by its symbol, and its closes and Dow Jones targets are read on every sync, like a holding's; without Finviz its last row stays, with its date.
 * GET /api/recommendation-lists: followedStocks appended — each with the star's day and price, its change since the star, whether it is still in the lists, and the stock as a list row.
 * FollowingCard added: between the recommendations and the lists, each followed stock as its drawer's header shows it, with "Starred 30/11/2026 at 170.86 · +8.2% since the star".
 * ListedStockDrawer: opens for a followed stock that left the lists too, tagged "No longer in the lists"; the drawer's arrows go through the followed stocks first.
 * Alerts: a followed stock gets the rules any stock has (StockAlertsCalculator, taken out of the holding's) — momentum, the two averages, the report, a cut —; held and followed, one alert.
 * DOWN_SINCE_THE_STAR added: a followed stock 15% or more below its price at the star, a setting of its own; every alert of a followed stock not held is in the bell's Recommendations group.
 * ConfirmDialog: its button's words can be set — "Stop following" for a star, "Delete" by default.
 * Console: "[followedstocks] refreshed 3 followed stocks (1 out of the lists)"; the [ib] lines of the contract details and Dow Jones headlines count stocks, not only holdings.
 *
 * VERSION 0.45.0: [The analysis's news from Finviz first, a month of it]
 * NewsSource added: a socket for the analysis's news, asked once for every stock before the analysis — Finviz's headlines first, Tavily's news search for the stocks Finviz has none of.
 * FinvizNews added: a stock's feed from Finviz's news export, one request a stock (its 100 rows are a request's), headlines only with their publisher, and no Tavily credit spent.
 * TavilyNews added: Tavily's news search as the second source; a stock not in dollars is asked only of it, and without Finviz's token or when Finviz fails every stock's news is Tavily's.
 * News: a month instead of a week, from both sources and in Claude's instructions — headlines and sentiment from the last month, the newest weighing most; small companies had none in a week.
 * StockAnalyzer: a news result may be a headline without its text, sent with its publisher and marked "only the headline", and Claude reads it for what it says.
 * StockAnalysisPipeline: a stock no news source answered for fails before its other searches and keeps its previous analysis, as a failed news search did before.
 * SearchResult and SearchResults moved from ai to sources, with who answered (results stored before read as Tavily's) and a result's publisher.
 * StockAnalysisResponse: newsAnsweredBy appended, "Finviz" or "Tavily"; the drawers' Analysts & news tab writes "from Finviz" beside the News heading.
 * FinvizCsvLines added: the CSV in lines and fields, shared by the screen's reader and the news reader.
 * Console: "[sources] news of 8 stocks: Finviz 7, Tavily 1" before each analysis run.
 *
 * VERSION 0.44.0: [Old Recommendations page removed, the lists' contracts found reliably]
 * Sync: no longer scans for hot stocks; the scan's contract details queued ahead of the holdings' and the lists' and, on a slow IB morning, left both without answers.
 * Old Recommendations page's Java removed: GET /api/recommendations, POST /api/recommendations/analysis and POST /api/scans, with their services, rules and tests.
 * IbGateway, PortfolioWrapper, TwsReader: no IB scanner subscription any more; a reading is the portfolio, the holdings' details and headlines, the lists' contracts, the closes.
 * Database: scan, scan_candidate and investment_recommendation stay as history, no longer mapped; StockAnalysisEntity no longer maps a scanned stock's columns.
 * RecommendationListsDownloadService: a symbol without an IB contract is asked for on every sync, not once a trading day; every stock's closes stay once a trading day.
 * RequestBatch: contract details are waited for while IB keeps answering, until 15 s of silence or 3 minutes, in place of a fixed 15 s that cut slow answers short.
 * Console: the contract details' lines give the seconds they took, and a wait that ends early says after how long.
 * TradingDaySchedule replaces ScanSchedule: once a trading day by the New York close, now for the lists' download and their closes.
 * ReadingFromTwsButton: one size, Sync now's; TWS's busy message names only a sync or the startup.
 *
 * VERSION 0.43.0: [Recommendations from Finviz's three lists]
 * FinvizClient: exports from the address of Finviz Elite's documentation, export/screener with type=stocks; export.ashx answered with a redirect, read as empty.
 * NextEarningsDateFromFinnhub: Finviz's Earnings Date is the latest report until it shows the next, so a stock Finviz answered for gets its next report from Finnhub's calendar.
 * RecommendationListSorter: each list in the user's order, sales growth over 5 years highest first, slow growth by PEG lowest first; a value stock without a P/B or above 1.2 leaves.
 * RecommendationListPicker: up to three recommendations per list, the first down its order that pass its own threshold and Finviz's analysts' target 15% or more above the price.
 * RecommendationListsDownloadService: stores only each list's first 40 after the sort, and its recommendations with their place, so the measurement knows what was recommended that day.
 * V22 and V23: listed_stock's place among the recommendations, each screen's stock count, and stock_analysis.listed_stock_id, exactly one stock per analysis.
 * GET /api/recommendation-lists: the latest lists, each stock with its momentum, company risks, analysts' upside, who holds it and the holdings it moves with.
 * Rules in words: each list's screen filters, order and recommendation rule are written in Java beside their numbers (FinvizFilter, RuleInWords), each stock with its checks.
 * POST /api/recommendation-lists/analysis: the paid analysis of one listed stock, Tavily and Claude, stored with its row and counting for nothing in the recommendation.
 * Alerts: BECAME_A_RECOMMENDATION replaces ENTERED_SHORT_LIST, one per list a stock is recommended in; V24 deletes the old kind's rows; the bell's group is Recommendations.
 * SyncService: announces the sync after the lists' contracts are stored, so a stock recommended in this sync's download gets its alert in the same sync, not the next.
 * Recommendations page: rebuilt on the three lists, a download line, a card of up to three picks per list, and each list's table with its picks bold on pale yellow and Analyze per row.
 * Listed stock drawer at /recommendations/<symbol>: a part per list with the place, the recommendation and its checks, then Momentum, Analysts and news, Company and If I buy.
 * The old Recommendations page's UI is removed: Hot, Too hot, Correcting, Scan again and Analyze and recommend; their endpoints stay until a cleanup.
 * CompanyPanel: when Finviz answered, the revenue row reads "Sales this quarter against a year ago", since Finviz has no growth over 12 months.
 * RequestBatch: each send counts its own requests, so a late answer of an earlier send no longer ends the next send's wait early (the holdings' "0 of 7").
 *
 * VERSION 0.42.0: [Finviz first, a socket per kind of data]
 * sources: a new package of sockets (DataSource, StockDataSource, CompanyFiguresSource) and a folder per source, sources/finviz and sources/finnhub, in place of stocks.
 * SourcesInOrder: asks the sources of one kind of data in their @Order, Finviz first; one that is off, fails or doesn't know a stock passes it on, a whole stock at a time.
 * Company figures: the holdings' on every sync and the recommendation analysis' come from Finviz first, Finnhub for the rest; without FINVIZ_TOKEN nothing changes.
 * FinvizClient: Finviz Elite's screen export with FINVIZ_TOKEN from config/local.env; a 429 is tried once more, and no error prints the address that holds the token.
 * FinvizScreenerReader: reads a screen's CSV by column names, in either known form of each value; anything else fails the screen naming the column and the line.
 * FinvizScreen and FinvizScreens: the three screens of the new Recommendations lists, fast growth, slow growth and value, with the user's filters, PEG and P/B among the columns.
 * RecommendationListsDownloadService: once a trading day, before TWS, the sync downloads the three lists under IB's symbols; one list failing stores none and never fails the sync.
 * TwsReader: finds the lists' stocks' contracts by symbol on the same connection (NYSE, NASDAQ, AMEX), and reads their closes once a trading day, Finviz connected or not.
 * TwsReader: daily closes are asked in rounds of at most 50, IB's documented limit of open historical requests; the console says how many rounds.
 * V21: the stock_lists_download and listed_stock tables; stock.finnhub_data and stock_analysis.finnhub_stock renamed company_figures, since Finviz fills them first.
 * CompanyInfoResponse: answeredBy says which source answered and answeredAt replaces finnhubAnsweredAt; the Company tab reads "From Finviz, answered …" or "From Finnhub".
 * Console: Finnhub's lines start with [finnhub] instead of [stocks]; new [finviz], [sources] and [recommendationlists] lines.
 *
 * VERSION 0.41.1: [Steadier Averaging rows, the bell on the right]
 * WhatToKnowLine: the line under each Averaging row is a box of its own, a light grey from top to bottom, so it no longer reads as a second header row of the table.
 * WhatToKnowLine: Company risks has the widest slot, and each company risk and each Signal warning sign has a line of its own, so none breaks mid-phrase.
 * AveragingTable: every column has a fixed width, so typing an amount no longer moves the columns, and the two sections' columns now line up.
 * AveragingTable: a six-digit purchase wraps after the "≈" in Buy, and a weight after above 100% (a purchase larger than the whole account) reads ">100%".
 * Amount fields: the Averaging calculator, the Weight tab and If I buy refuse more than 7 digits of dollars or 2 of cents, typed or pasted.
 * AlertsBell: moved to the right end of the top bar, after Sync now; its panel opens centred under it and keeps 16px from the screen's edge.
 * AlertsBell: opening the panel focuses the panel itself, so the "Alert settings" hint no longer pops up on every opening.
 *
 * VERSION 0.41.0: [One way to explain on hover]
 * Hint everywhere: the browser's own tooltip is gone from every screen; figures, marks, notes, dates and icon buttons explain themselves in the app's bubble.
 * HelpOnHover is the app's one "?": it opens on hover or keyboard focus, 4px after the words it explains; HelpPopover and the weights' Tip are removed.
 * RowReachedAsAWhole: in a table row the keyboard reaches as one stop (Positions, Closed, Recommendations, a tax day) the hints are no Tab stops, so Tab still goes row by row.
 * Taxes page: the check mark, the clock, a zero gain and a day's or a buy's date carry their one-line explanation themselves; a "?" stays only by the longer ones.
 * Weights card: each legend and bar row explains itself in a Hint; a slice of the ring lights its row without opening a bubble.
 * Hint: a dotted underline only for a term in running text, no longer under figures in tables; a disabled button's hint still opens with the reason.
 * ShortenedText added: a note, a sector or IB's company name cut with an ellipsis shows the whole text in its hint.
 *
 * VERSION 0.40.0: [A calmer, clearer UI]
 * TopBar added: the bell left of the name with its count clear of the mark, a "P" mark, seven tabs that never wrap, the sync in words; it stays on screen while the page scrolls.
 * Hint added: one hover explanation, a bubble after 400ms or at once on keyboard focus, used in the top bar so far; every page names the browser tab ("NVDA · Positions · PortfolioBoss").
 * AppShell: a white error band in place of the pink one, a read-only footer, every page a line under its title, and the content column widening up to 1536px on wide screens.
 * Dates: every date shows as dd/mm/yyyy, and a date field is typed that way, in place of yyyy-MM-dd.
 * The signal, the momentum and the company risks are words in their tone in place of pastel tags; MomentumMark adds five rising bars; "Risk signs" are now "Company risks".
 * PositionsTable rewritten: Sector second, a Momentum column, one Unrealized P&L column (the amount over its percent), pairs of figures in one column; all twelve columns fit a 1280px screen.
 * Holding drawer: a calmer header, key figures of equal width, the signal and the company risks in one labeled line; the drawer takes the focus itself and draws no ring around it.
 * Averaging calculator: five labeled slots under each holding (Signal, Company risks, Momentum, Analysts' target, Earnings); the analysts' upside is grey everywhere.
 * Motion added: drawers slide in and out from the right, modals rise in and shrink out, popovers drop in, a tab's content fades in; only fades under reduce motion; Sync now's icon turns.
 * Drawers: the page keeps one drawer open and ‹ › change only what is inside it, so the next item fades in; a modal closes itself with its exit once a save succeeds.
 * First load: the Overview, Positions and a drawer opened from its address show their frames with grey bars in place of the dashed "Loading the portfolio…" box, then the data fades in.
 * AlertsPanel replaces AlertList: Your holdings then The short list, five rows each with "Show N more", "17:15" / "Yesterday" / a date, opening 8px under the bar instead of over it.
 * AlertGroup and AlertGroupCalculator added: the server sends each alert's group; a stock held now stays in Your holdings even when it entered the short list.
 * Alert messages in the screens' words: "Momentum turned weak", report dates as 30/11/2026, "Entered the short list: hot, target 31.8% above the price"; stored alerts keep theirs.
 * Alert settings drawer: 440px, each number inside its sentence, sentence-case groups as hairline lists, a note under a number changed from its default; Save and Cancel leave with its exit.
 * Averaging calculator: "Not enough cash: …" replaces "96.15 short", which read as selling short; its cash card sticks under the top bar.
 * scripts/demo added: a sample database of made-up positions on real market data, and Playwright tools for screenshots, dates left in ISO and columns that don't fit.
 *
 * VERSION 0.39.0: [Stock splits in the trades]
 * StockSplitRow added: a holding's trades show each split at its date as a grey line, "Split 4 for 1 · from IB's report", after the trades of its own day, its meaning on hover.
 * TradesPanel: a trade a split translated shows its quantity and price after the split, as IB's quantity counts them, with what was typed under it: "= 10 at 400.00 before the split".
 * The delete confirm shows both; the pencil still opens the form with what was typed, the only numbers ever sent back, so no trade is translated twice.
 * Closed page: a holding's sold period shows its translated trades the same way, without the split's line, since a period sold in full before a split wasn't touched by it.
 * TradeModal: a date on or before a split brings a note under the fields: type the shares and price as they were then.
 * TradeModal: a holding without trades starts with IB's position and average cost in the shares of the date chosen, so a backfilled buy before a split isn't counted twice.
 *
 * VERSION 0.38.0: [Stock splits]
 * StockSplitDetectionService added: after the Flex reports of every sync, and at a startup without TWS, each split IB reports is stored once, by IB's action id, in stock_split (V20).
 * SplitsInFlexCorporateActions added: a split in the same contract (one row adding shares) or into a new contract (two rows) is understood only when IB's "SPLIT n FOR m" and the shares agree.
 * A split not understood is printed on every sync with its reason and never stored — nothing is guessed; "[db] stored a stock split: …" names each new one.
 * TradesAfterTheSplits added: the trades typed in stay as typed, and each investor's open position at a split counts in the shares of after it; a position sold in full before it stays as it happened.
 * A holding that split no longer shows the trades-don't-match-IB triangle: its dates, investors' parts, closed positions, the investors' cards, the alert and who holds a scanned stock count the trades so.
 * HoldingResponse: stockSplits and translatedTrades added — the holding's splits, and the trades a split translated with their quantity and price after it, by trade id.
 * FlexTradesAfterTheSplits (was SplitAdjustedFlexTrades): the tax follows the stored splits; a split in the same contract, one row in IB's report, had left every sale of the stock not computed.
 * FlexTradesAfterTheSplits: only the account's open position at a split is translated, so an older sale keeps the quantities of the broker's statement; an investor's typed trades go through the same splits.
 * ArchitectureTest added: the packages — layers by kind, a folder per feature in each — are checked on every mvn test, so a class in the wrong place fails the build with its file and line.
 *
 * VERSION 0.37.0: [The Taxes page]
 * TaxesPage added (/taxes, the seventh page): each year's capital gains tax in shekels, as the broker withholds it — a tab for Portfolio and for each investor besides the account owner.
 * TaxYearCard added: the year's tax so far, what the broker paid and refunded at each month's end, what the current month will settle, and how far the checking off has come.
 * TaxYearCard: a shield the broker won't refund on December 31 is shown with the days left, as information for a decision, never as a warning.
 * SettlementDaysTable added: one table per year, the newest month first; a day opens into its sales, a stock's line into the buys it took from, with the gain both ways and the one that counts.
 * TaxCheckCell and BrokerRecordedAmountForm added: Confirm takes the calculated amount as the broker's, the pencil types another with a note, and Confirm the whole month does a month at once.
 * TaxCheckCell: a confirmed day's ✓ shows when it was confirmed and its note, and the calculated amount too when the broker recorded another; investors' tabs are read only.
 * TaxSetupCard added: in place of the page while IB's Flex report isn't connected (its two keys missing) or its history isn't downloaded yet (it comes with the next sync).
 * SettlementDayStatus added: each day's state decided in Java — calculated, confirmed, calculated to 0, waiting for a rate, can't be calculated (type the broker's amount), sold more than bought.
 * FifoSale.costAtTheAverageCost added: the shares' cost at the Closed page's average cost, carried from sale to sale; a sale whose FIFO cost differs by more than a cent gets the page's note.
 * TaxesResponse: flexConnected and flexReportsStoredUpTo added — whether IB's Flex keys are set and up to which day its reports are stored, for the page's setup card.
 * HelpOnHover added: the Taxes page's "?", a Radix tooltip that opens on hover or keyboard focus and never moves the focus, so it can't reopen itself or swallow the next click.
 * InvestorTabs added in place of WeightsTabs: one tab row shared by the weights, the Weight tab, If I buy, the Averaging calculator and the Taxes page.
 * format: shekels, dollars and exchange rates (three decimals) added — the first page with two currencies side by side, so every amount carries its currency's sign.
 *
 * VERSION 0.36.0: [The tax confirmations, and /api/taxes]
 * V19 tax_confirmation: what Phoenix recorded for one of the account's settlement days, as the user confirmed it — one per day, in shekels to the agora; the calculated amount is never stored.
 * TaxYearWithItsConfirmations added: a confirmed amount is final — it counts in the year's tax and monthly settlements in place of the calculated one, even if the calculation changes later.
 * TaxYearWithItsConfirmations: a day is waiting or confirmed, with no "matches" or "differs" — a number the user typed is the right one.
 * TaxYearBalance added: the year's tax, shield and monthly settlements taken out of TaxYearCalculator, so that the same rule runs on the calculated amounts and on the recorded ones.
 * AccountTaxWithItsConfirmations added: each confirmation goes to its settlement day's year; one whose day the calculation no longer has is kept as a day calculated as 0, never dropped.
 * GET /api/taxes added (TaxesReadService, TaxController): the account's years as recorded, each other investor's as calculated — each day's sales with their buys and both ways of the gain.
 * POST /api/taxes/confirmations added (TaxConfirmationService): one day or a whole month in one request, stored together or not at all; 409 for a day confirmed already, 400 for a day without a calculated entry.
 * PUT and DELETE /api/taxes/confirmations/{id} added: a confirmation's amount and note corrected, or the confirmation cancelled so the day waits again; JSON only, like every write.
 *
 * VERSION 0.35.0: [The capital gains tax, computed]
 * CapitalGainsTaxCalculator added: the tax of the account or of one investor — FIFO, each sale's taxable gain, an entry per settlement day, each tax year with its monthly settlements.
 * FifoSalesCalculator added: each sale takes its shares from the earliest buys still held (SharesSoldFromOneBuy), commissions spread by quantity; the closed positions stay at average cost.
 * TaxableGainOfSharesFromOneBuy added: the gain in dollars at the sale's rate and in shekels at both rates — the one closer to zero is taxed, 0 when one gains and the other loses.
 * SaleTaxableGain added: a sale's taxable gain over its buys, each at its settlement day's rate, or why it isn't computed — HKD, a rate not out yet, an over-sale, a corporate action not followed.
 * SettlementDayEntry and TaxYearCalculator added: a day's sales and IB fees net into 25% to pay or a shield; a month settles as a payment, a refund or a kept shield; the year is the settlement day's.
 * SplitAdjustedFlexTrades added: Flex's trades show no split, so the trades before a reverse split or a split are restated in the shares of after it, in memory; any other corporate action is not followed.
 * FlexReportReader and FlexReportStorageService: the Corporate Actions section (its detail rows) and each trade's fifoPnlRealized, IB's own FIFO gain, are read and stored.
 * V18: flex_corporate_action, flex_report.corporate_action_count and flex_trade.fifo_pnl_realized; deleting the flex_report rows downloads the history again with them.
 * OurFifoAgainstIbsFifo added: every Flex sale's FIFO gain checked against IB's own, to the cent.
 * CapitalGainsTaxService added: the account's tax from Flex with IB's fees, each other investor's from their typed trades at their Flex twins' settlement days — in shekels, their cash untouched.
 * SyncService: after the rates, every sync that reached TWS prints the tax; a failure prints [tax error] and never fails the sync.
 * Console: [tax] capital gains tax 2025: … ILS on a taxable gain of … ILS (N sales), per investor too, then [tax] our FIFO against IB's: N of N sales match; Flex lines count corporate actions.
 *
 * VERSION 0.34.0: [The Bank of Israel's exchange rates for the tax]
 * exchangerates package added: the Bank of Israel's representative rates, under tax — a source of data like stocks that downloads, stores and says which rate a day takes, knowing nothing of trades.
 * BankOfIsraelClient added: the Bank of Israel's SDMX service — a currency's rates of a period as CSV, no key (none for the Hong Kong dollar); a 404 is "no rate in these days" unless over 14 days.
 * BankOfIsraelRatesReader added: the CSV's columns found by name (TIME_PERIOD, OBS_VALUE); a line with another number of fields or an unreadable value fails the answer, naming the line.
 * V17 exchange_rate: a row per currency and day the Bank of Israel published a rate, one unbroken stretch, never replaced — a published rate is final.
 * ExchangeRates added: the rate a settlement day takes — its own, or the last one before it on a day the Bank of Israel published none (a holiday); none after the last stored rate.
 * ExchangeRateDownloadSchedule added: only the days really missing are asked for, before or after the stored stretch, never a stored day; a holiday inside the stretch is never asked again.
 * SettlementDayRatesService added: the dollar settlement days of the Flex trades and cash transactions, and the typed trades' estimated by UsSettlementDayEstimate (T+1 since 28.05.2024, T+2 before).
 * SyncService: after the Flex reports, every sync that reached TWS downloads the dollar rates still missing; a failure prints [exchangerates error] and never fails the sync.
 * Console: [exchangerates] Bank of Israel: asking for the USD rates of …, stored N USD rates (…), no USD rate published in … and skipped: every settlement day up to 16.11 has its USD rate.
 *
 * VERSION 0.33.0: [IB's Flex reports for the capital gains tax]
 * tax package added: the capital gains tax's own package, under api; its first part stores every trade and cash transaction of the account from IB's Flex reports, day trades included.
 * FlexClient added: IB's Flex Web Service — SendRequest for a period, then GetStatement until the report is ready —, with FLEX_TOKEN and FLEX_QUERY_ID from config/local.env; read only.
 * FlexClient: no error prints the address it called, which holds the token; a refusal fails at once with IB's code and words, "please try again shortly" is tried again for two minutes.
 * FlexReportReader added: the report's XML into FlexReport, FlexReportTrade and FlexReportCashTransaction with IB's signs; a missing field fails the report by name, a DOCTYPE is refused.
 * V16 flex_trade, flex_cash_transaction and flex_report: each execution and cash transaction as IB wrote it, replaced by IB's id so a second download adds nothing, and a log of the downloads.
 * FlexDownloadSchedule added: the days not stored yet, in periods of at most 365 days — first from January 1 of the earliest typed trade's year, then from a week before the last day stored.
 * FlexDownloadSchedule: a period starts and ends on a weekday, since IB refuses one that starts or ends on a Saturday or a Sunday with 1003 "Statement is not available".
 * SyncService: after the store and the alerts, every sync that reached TWS downloads the Flex reports not stored yet; a failure prints [tax error] and never fails the sync.
 * TradeRepository.findEarliestTradeDate added: where the first download of the Flex reports starts.
 * Console: [tax] Flex off when a key is missing, then [tax] Flex: asking IB for …, [tax] Flex: N trades, M cash transactions (…) and [tax] Flex skipped: already read up to 13.11.
 *
 * VERSION 0.32.0: [Sync now and the alerts]
 * Sync now added: a button in the top bar that reads TWS as the startup does — the portfolio, a scan when due, the holdings' details and targets, Finnhub — through POST /api/syncs, then reloads the page.
 * Sync now: while another reading runs, or when TWS can't be read, a banner gives the server's words over the last sync's figures, with Try again.
 * SyncService added: the startup's sync and Sync now's are one flow — whether a scan is due, the reading, Finnhub, the store — that announces every stored sync with PortfolioSyncedEvent; TwsPortfolioRunner only exits on a database failure and starts the UI.
 * ApiErrorHandler: TwsBusyException is 409 and TwsUnavailableException 503, with the user's message, for every endpoint that reads TWS; ScanService no longer turns them into its own errors.
 * Alerts added, in a package of their own (alerts): nine kinds — momentum turned weak, a close below the 50- or 200-day average, a report soon, an analyst cutting a target, far below the average cost, above the weight limit, trades that don't match IB, a stock entering the short list.
 * Alerts: checked after every sync against the alerts still open — a condition true for the first time is a new alert, one no longer true ends it; nothing leaves the machine.
 * V15 alert and alert_setting: one open alert per condition, guarded by a partial unique index, the ended ones kept as history; a kind's settings stored only once saved.
 * Alerts bell: at the top bar's left, before the name, with the number not yet seen in the accent blue; opening it marks them seen and lists them newest first, each a link to its holding's drawer or to Recommendations.
 * Alert settings drawer: behind the bell's ⚙, each kind on or off and four numbers — days before a report, days back for a target cut, the drop from the average cost, the weight limit —; saving checks the alerts again at once.
 * DailyClosesWithSpy added: a stock's momentum against SPY from the stored closes, shared by both read services and the alerts instead of written in each; PortfolioWeightsCalculator: a holding's share of the whole account, the UI's rule in Java.
 * Momentum: aboveSma200() beside aboveSma50(), for the alerts; the score is unchanged.
 * DrawerShell taken out of DrawerFrame as every drawer's frame, the alert settings' too; useReadingFromTws and ReadingFromTwsButton replace useScanAgain, shared by Scan again and Sync now.
 * Console: [alerts] checked: N new (ABCD, WXYZ), M no longer true after every sync and every save of the settings, and [alerts error] when a check after a sync fails.
 *
 * VERSION 0.31.0: [The Averaging calculator]
 * Averaging calculator added: a new page, /averaging, third in the navigation, that plans buying more of several holdings at once, each with the Weight tab's purchase for a target weight or an amount.
 * Averaging calculator: the weights' tabs, each a plan of its own; the holdings below their average cost first, the farthest below first, the rest folded with "1 purchase planned" while folded.
 * Averaging calculator cash card: every purchase typed on the tab added up with its commissions against the tab's cash — "Cash left", or an orange "… short" —, kept in view, with Clear.
 * Averaging calculator: under each holding, what to know before buying more — warning signs, momentum, the analysts' target and the next report; a calculation only, nothing sent or saved.
 * Weight tab: "Buying more of several holdings? Averaging calculator →" under the calculator, whatever is typed, opens the page on the same investor's tab.
 * TavilyClient: the three searches on any site leave out tavily.com, whose company pages, titled with the symbol, had taken the place of real articles (INTC: 3 of 5 news results).
 *
 * VERSION 0.30.0: [The holdings' figures on screen]
 * CompanyInfoResponse added: Finnhub's four fields of a holding and of a scanned stock moved into one companyInfo object, with when Finnhub answered; null while it never answered.
 * Positions table: Analysts' target (the upside, the firms under it) and Earnings (the date, "in 6 days" under it within 14 days) can be turned on in the Columns menu.
 * Holding drawer: a Warning signs row under the key figures — the Signal dot's warning signs and the risk signs together, each risk sign with its figure, then the timing note.
 * Holding drawer: Analysts & news opens with the analysts' target from Dow Jones, and a new Company tab shows Finnhub's next report and four figures with their rules; open holdings only.
 * Timing note: run over with a yellow highlighter (the new color highlight) instead of the outlined box with a calendar icon, everywhere a report 0–14 days away shows.
 * Risk signs: "—" for a stock that has none, instead of "No risk signs"; "Not checked" explains on hover whether Finnhub never answered or gave none of the figures.
 * Scanned stock's Company tab: "From Finnhub, answered …" instead of "with the analysis of …"; when Finnhub didn't answer, the reason replaces the list of dashes.
 *
 * VERSION 0.29.0: [The holdings get what a scanned stock has]
 * Sector from IB: every sync takes a holding's sector (IB's broad word, "Technology") and its new industry ("Semiconductors") from its contract details; before, the sector was typed by hand.
 * PUT /api/holdings/{id}/sector removed with SectorRequest; the Positions table's sector cell is text now, the sector over the industry, and the drawer shows "Technology / Semiconductors".
 * TwsReader: every ./run.sh also reads the holdings' contract details and Dow Jones headlines, in the same rounds as the scan's, so a holding the scan found too is read once.
 * RequestBatch: a second request of the same kind on one connection numbers on from the first, instead of reusing ids that had already ended and waiting out its timeout.
 * Finnhub for the holdings: after TWS disconnects, every holding in USD is asked about at once, the symbol only, without a button; a failed call prints [stocks error] and keeps what was stored.
 * V13 stock: what Finnhub answered about each holding (finnhub_data), replaced per contract on every sync; V14 adds holding.industry.
 * GET /api/portfolio: each holding also carries its analysts' target from Dow Jones, the next earnings date, Finnhub's four figures, its risk signs, the 14-day timing note and its industry.
 * RiskSignsCalculator added: the risk signs and the timing note taken out of RecommendationCandidate unchanged, so a holding is judged by the same rules as a scanned stock.
 * Weights ring: the "No sector" slice is now the holdings IB gives no sector for, "1 holding IB gives no sector for"; before, it said to add the sector in Positions.
 * Console: [ib] contract details received for N of M holdings, the holdings' price targets, [stocks] Finnhub answered for N of M holdings in dollars, and [db] stored Finnhub's data.
 *
 * VERSION 0.28.0: [The new average after a purchase in the Weight tab]
 * Weight tab: every purchase shows the new average cost, the commission counted in as IB counts it, and how far the price must rise to reach it, beside today's average.
 * Weight tab: at or above the average a purchase says "Already reached: the price is X% above the average" instead of a rise to reach.
 * Weight tab: a second field, "Or buy for an amount", buys whole shares at IB's last price; typing in one field empties the other.
 * calculateWholeSharesForAmount added: the whole shares an amount buys, shared by the Weight tab and the Recommendations page's If I buy.
 *
 * VERSION 0.27.0: [The analysts' target from Dow Jones in the recommendation]
 * Scan: every scan also reads half a year of each stock's Dow Jones headlines through IB (reqHistoricalNews, read-only, free), page by page, and the analysts' price targets in them.
 * PriceTargetHeadlineReader added: reads a firm's target from Dow Jones's four headline forms, only for the stock's own company by IB's name; NewsHeadlinePaging pages back half a year.
 * V12 analyst_price_target: one row per target headline by contract id, replaced for every stock whose headlines a scan read; a stock whose headlines didn't come keeps its old ones.
 * AnalystTargetCalculator added: the median of each firm's latest target of the half year, 3 firms at least, against the last close; a median, since a split leaves stale targets far too high.
 * Recommendation: a stock is picked only when the analysts' median target is at least 15% above its price; before, the target was only shown beside a pick.
 * Short list: the first 10 hot stocks with that upside instead of the first 10 hot stocks; when none has it, nothing is paid for and "no recommendation" is stored.
 * GET /api/recommendations: each stock also carries its analysts' target with every firm's, whether it is on the short list and the reasons it can't be picked; each pick its upside.
 * Recommendations page: an Analysts' target column in the three lists, the firms' targets first in the drawer's Analysts & news tab, and "Why not the others" grouped by reason.
 * Hot list's detail line: the analysts' part shows the rating and the trend only; MarketBeat's upside moved to the drawer, since the row's column is Dow Jones's.
 * Tests: the test profile caps each context's database pool at 3, so the suite no longer runs out of PostgreSQL connections while the app runs.
 *
 * VERSION 0.26.0: [The recommendation and the analysis on the Recommendations page]
 * RecommendationCard added: the code's latest picks above the lists, each with its risk signs, a line from the figures, its score and news, or none qualified, and why the others weren't picked.
 * Analyze & recommend added: the short list's paid run after a confirm quoting its cost; Analyze for one stock from its row (after a confirm) or its drawer; one run at a time on the page.
 * Hot list: a line under each analyzed stock with its risk signs, the analysts, the earnings date (outlined within 14 days) and the news score, and why it moves in full under it.
 * Stock drawer: new Analysts & news (with the news score's parts), Company (Finnhub's figures and the signs they raise) and If I buy (shares, commission, the stock's and sector's weights after) tabs.
 * GET /api/recommendations: each stock also carries its news score's parts with their points, its risk signs' weight, its score and whether it can be picked, so the page holds no weight.
 * Analysts & news: actions without a price target (rating services' letters) are no longer listed, since they count for nothing; "Why it moves" shows under the news, for holdings too.
 * RiskSignTag shows the figure that raised a sign ("Expensive · P/E 52"); TimingNote added for a report within 14 days, outlined, never in the warning tone.
 *
 * VERSION 0.25.0: [Analysis and recommendation of hot stocks]
 * POST /api/recommendations/analysis added: analyzes the Recommendations short list (the first 10 Hot) or one stock with Tavily, Claude and Finnhub, then the code picks up to 3.
 * RecommendationCalculator added: picks stocks with Finnhub's figures whose risk signs weigh 2 at most, ordered by the news score less the risks; Claude never picks.
 * RiskSign and RecommendationCandidate added: loses money, high debt, expensive, revenue falling, recovering, each with its own weight; a figure Finnhub didn't give raises no sign.
 * NewsScoreCalculator added: weighs the week's news events (deals by size, outlook, earnings, approvals, offerings, lawsuits) and the analysts' up/downgrades with a target from 30 days.
 * StockAnalysisResult: Claude also reports moveReason (why the price moved, with its headline) and newsEvents (kind, size for deals only, NOT_IN_THE_LIST when no kind fits).
 * StockAnalysisPipeline added: the four searches and Claude for every stock at once, shared by the holdings' Analyze and the Recommendations page's.
 * V10: stock_analysis also holds a scanned stock's analysis, with Finnhub's answer; V11: investment_recommendation keeps every full run's picks for the measurement, none too.
 * GET /api/recommendations: each stock's latest analysis by contract id from any scan, Finnhub's figures, risk signs, news score and timing note, and the latest recommendation.
 * Console: "[ai] recommended …" or "[ai] no recommendation: …" after a full run, and "[stocks error] SYMBOL: why" when a call to Finnhub fails.
 *
 * VERSION 0.24.0: [Earnings dates and company figures from Finnhub]
 * FinnhubClient added (new package stocks): a stock's next earnings date and four company figures from Finnhub's free plan, sending only the symbol; nothing calls it yet, the analysis will.
 * Stock added: what Finnhub knows about a stock — its next EarningsDate (the day, before the open or after the close) and CompanyFacts (revenue growth %, net margin %, debt to equity, P/E).
 * FINNHUB_API_KEY: optional, in config/local.env; without it the app starts as usual and prints "[stocks] Finnhub off: FINNHUB_API_KEY is not set (config/local.env)".
 *
 * VERSION 0.23.0: [Hot stocks from IB's scan]
 * RecommendationsPage added: a fifth page lists the US stocks IB's scan finds in a long upward trend, as Hot, Too hot and Correcting, with each investor's free cash above them.
 * CandidateDrawer added: a scanned stock's drawer with why it is in its list, its year, IB's sector and exchange, the holdings it moves with, and its momentum checks.
 * Scan for hot stocks: ./run.sh asks IB for the stocks that rose most over 3 and 6 months (above $15, $2B, a million shares a day), then their contract details, NYSE and NASDAQ only.
 * ScanSchedule added: ./run.sh scans once a US trading day, only when the market has closed since the last scan by the New York clock, and says why when it skips.
 * Scan again added (POST /api/scans): a new scan on demand from the page, free and read-only; 503 with a clear message when TWS can't be read, 409 while another reading runs.
 * TwsReader added: the one place that connects to TWS, for the startup and Scan again alike, one reading at a time; TwsPortfolioRunner now decides, stores and opens the UI.
 * HotStockCalculator added: a long trend (above the 200-day average, the 50-day above it), then Hot 0–15% above the 50-day, Too hot above, Correcting below; Pulled back and Recovering marks.
 * ReturnsCorrelation added: how closely a scanned stock moves with each holding, from daily returns on shared dates; the page shows the top 3 and "Moves together" from 0.7.
 * GET /api/recommendations added: the latest scan's three lists in the page's order, each stock with its momentum, stretch, marks, correlations and the investors who hold it.
 * V9__scans: the scan and scan_candidate tables keep every scan with each stock's last close, the base of a later measurement; the stocks' daily closes go into daily_close.
 * Momentum: the year's figures — highest close, return since IB's first close with the months it covers, biggest fall — are added to every holding's momentum in the JSON.
 * PortfolioWrapper: IB's code 165 ("50 out of 992 items retrieved") is information, not an error; an answer or an error after its request has ended is dropped.
 * Colors: the neutrals are a cool slate (Claude Design's scheme "A · Slate") in place of the warm cream; every text still passes WCAG AA on its ground.
 *
 * VERSION 0.22.1: [Weights from the design system]
 * WeightGraphs: the two weight graphs are now the halves of one "Weights" card with the investor tabs in its header, so a tab clearly switches both; the left-out note sits inside it.
 * Tip added: a small bubble from the design system that explains a weight on hover or keyboard focus, in place of the browser's tooltip; only the weight graphs use it for now.
 * SectorWeightsCard: legend rows can be reached with the keyboard and open their Tip; the ring is thinner and the other slices fade more; "Other" names its sectors and counts their holdings.
 * HoldingWeightsCard: bars sit on a grey track and are scaled by amount, so they show even when IB reports no cash; every row, the cash too, can be reached with the keyboard and opens its Tip.
 * WeightsTabs: names in sentence case instead of the BUY/SELL capitals; only the selected tab is in the Tab order, and the left and right arrow keys move to the previous or next tab.
 * StocksAndCashBar: "Stocks" and "Cash" with their percents now sit on a line above a thinner bar; cash below zero gets an info icon.
 * WeightCalculatorPanel: the result is a box of rows on hairlines with the P&L's basis under it; a target that can't be used turns the field red; "already at the target" and "can't calculate" get grey boxes.
 * Chart colors: the pink sector color is darker (#db6898, from the design system), so it reaches the 3:1 contrast a mark needs on white; the old one was 2.6:1.
 *
 * VERSION 0.22.0: [Weights per investor, trades need a price]
 * WeightsTabs added: the Overview's weight graphs and the drawer's Weight tab get tabs — Portfolio, then each investor, the owner first; hidden with one investor.
 * investmentsAndCash added: an investor's tab weighs their own shares of each holding and their own cash, by their card's rule, so their weights add up to 100% of their money.
 * HoldingWeightsCard: a bar on an investor's tab opens the drawer on Weight with that investor's tab; captions and hints name the tab's money ("all of Shay's money").
 * WeightCalculatorPanel: on an investor's tab it uses their quantity, cash and own average cost; for an investor holding none of the stock it works out the shares to buy.
 * TradeRequest: the price is now required (400 "price: must not be null"), and the trade form's Price field is no longer optional — every calculation on the trades needs it.
 * V8__trade_price_required: trade.price is NOT NULL, so the database refuses a trade without a price too; every trade stored already had one.
 * Trades without a price are gone from the calculations: an investor's cash is always known, TRADES_WITHOUT_PRICE and "(n without prices)" are removed; only an over-sell has no realized P&L.
 *
 * VERSION 0.21.0: [Portfolio weights]
 * SectorWeightsCard added: the Overview shows the money in stocks by sector as a ring, a legend beside it with each sector's percent and value; the four heaviest in color, the rest as "Other".
 * HoldingWeightsCard added: each holding's share of the whole account as a bar, heaviest first, then the cash, adding up to 100%; a bar opens that holding's drawer on its Weight tab.
 * StocksAndCashBar added: under the account's four figures, one bar splits the stocks and the cash ("Stocks 82.4% · Cash 17.6%"); cash below zero is said in words instead.
 * portfolioWeights: the whole account is the stocks plus IB's cash, not the net liquidation, so the parts add up exactly; a holding not in USD or without a market value is left out and named.
 * WeightCalculatorPanel added: a Weight tab in an open holding's drawer — type a target percent, get the whole shares to sell or buy, the weight after, the commission and the realized P&L.
 * targetWeight: a sale rounds up so the weight lands at the target or just under it, a purchase rounds down and says whether the cash covers it; a calculation only, nothing reaches IB.
 * Chart colors added: four sector colors that mean nothing else in the app (no green, red, yellow or orange), ordered so the two hardest to tell apart never touch in the ring.
 *
 * VERSION 0.20.0: [Drawers and modals]
 * HoldingDrawer added: /positions/12 opens holding 12 in a panel from the right — Summary, Momentum, Analysts & news, Trades, By investor; ‹ › step through the rows; was a row expanding in the table.
 * Summary tab: why the dot has its colour ("Signal YELLOW: news negative"), then momentum, analysts and news side by side, each linking to its own tab.
 * SignalCell: the dot, the warning signs in words ("Momentum weak · Analysts down") and the momentum score; was "M 4/5 A N". A "?" in the column header explains it.
 * ColumnsMenu added: eight columns by default, Avg cost, Last, Bought and Last sold on demand, remembered in the browser; closed holdings now always sit below the open ones.
 * GET /api/portfolio: estimatedAnalysisCost added, the average dollars and Tavily credits of each holding's latest analysis, quoted by the Analyze buttons (was a hand-written $0.04 and 5 credits).
 * AnalyzeControls: the toolbar's Analyze first asks "Analyze 7 open holdings? About $0.29 and 35 search credits…"; "Analyze MSFT" in the drawer runs at once.
 * Modal and ConfirmDialog added (Radix dialog): every form opens in a modal — trade, closed position, investor, deposit — and every delete asks first; the API's refusal shows as it comes.
 * TradeModal: the date typed as yyyy-MM-dd with a calendar button; a grey note says when it starts as a BUY of the whole position at IB's average cost (was the inline TradeForm).
 * ClosedDrawer added: a closed row opens a drawer — a holding's period shows its trades read-only with "Correct them in Positions", a manual position its details, trades and By investor.
 * ClosedSummary: realized P&L per currency in its own card with "(n to check)" and "(n without prices)", and each investor's totals on a second line.
 * InvestorCard: each investor as a short statement, in the same order on every card; rename and deposits open modals, the deposits listed behind "Deposits (n)".
 * WarnMark added: a minor warning is a yellow outlined triangle, a real one a solid orange triangle — told apart by shape and lightness, not hue alone; the drawer shows the sentence in a band.
 * Tests: PortfolioReadServiceTest averages only the latest analysis per holding (null before the first); PortfolioControllerTest pins estimatedAnalysisCost's JSON keys.
 *
 * VERSION 0.19.0: [Light theme and pages]
 * UI theme: light, from the Claude Design system — colors by role only (CSS variables named in tailwind.config.js), IBM Plex Sans, a focus ring; was a dark slate theme with raw Tailwind colors.
 * UI pages with their own addresses (react-router): / Overview, /positions, /closed, /investors, under a top bar with the account, the last sync and the load status; was one long page.
 * OverviewPage added: the account's four figures, "Needs attention" (real warnings, RED signals, holdings never analyzed; minor warnings counted) and "Signal at a glance" with a "?" legend.
 * InvestorsStrip added on the Overview: each investor's total value and total P&L, linking to the Investors page; shown only with more than one investor.
 * PositionsPage: /positions/12 opens holding 12's row and scrolls to it, Back closes it, a closed holding's address shows the closed ones; the Overview and the closed positions link there.
 * InvestorsPage: with the account owner alone it explains what an investor is and offers "Add investor" (was a small link above the positions).
 * styles.ts added: one look for every button, field, panel, table and tag; BUY/SELL and deposit/withdrawal turn grey, green and red are left to profit and loss.
 * Numbers: the real minus sign (−) for negatives, tabular digits instead of a monospace font, and times read "2026-10-10 16:05".
 * AnalyzeButton hint: about $0.04 and 5 Tavily credits a stock (was $0.03 and 3, from before the four searches).
 *
 * VERSION 0.18.0: [Fresher analyst actions, kept search results]
 * AnalystTrendCalculator: only price-target moves count, an action stating the target before and after; a rating alone (Zacks Rank, Weiss, Wall Street Zen) moves nothing (was every upgrade and downgrade too).
 * GET /api/portfolio: upActionCount / downActionCount renamed raisedTargetCount / loweredTargetCount; the UI shows "Trend IMPROVING · 3 targets raised, 0 lowered", or why there is no trend.
 * TavilyClient: two news searches for analysts' actions, MarketBeat's articles of the month and the week's news on any site, since forecast pages lag weeks in the search engine's copy; 35 credits a run.
 * StockAnalyzer: up to 10 actions (was 5), each once, only this stock's from a multi-company roundup, a date without a year read as the latest not after today; headlines from the news search only.
 * AnalystAction.sourcePublishedDate: the search engine's date for the page an action came from; the UI shows "copy of 2026-09-18" next to each action and the consensus source.
 * V7 migration: stock_analysis.search_results keeps the search results Claude read and the addresses the symbol filter left out, so a missing action can be traced to the search or to Claude.
 * StockSearches added: one stock's four searches; AnalysisService filters them by symbol once, sends that to Claude and stores the same object.
 * Tests: StockSearchesTest, the four searches in TavilyClientTest, the stored search results in AnalysisServiceTest, analyses of earlier shapes in StockAnalysisRepositoryTest.
 *
 * VERSION 0.17.0: [The analysis in the UI]
 * SignalCell (UI): the Signal column shows the colored dot, "M 4/5", and "A" (analysts' trend) and "N" (news), each green when good, amber in between, rose for a warning sign; details on hover.
 * Signal column sorting: green, then yellow, then red, by momentum score within a color, then holdings not yet analyzed by score alone (was the momentum score only).
 * AnalysisDetails (UI): an "Analysts and news" box in a holding's expanded row — consensus, target and upside, the spread across sources, the trend, recent actions, the news sentiment and headlines, all linked.
 * Links from search results open only when they are http(s) pages; any other address (javascript:, say) is shown as plain text.
 * AnalyzeButton (UI): "Analyze" above the table runs every open holding, "Analyze SYMBOL" in the box one stock; then "Analyzed 7 · 21 credits · $0.21" and any failed stocks, or the API's reason (a missing key).
 * AnalystTrendCalculator added: the code decides the analysts' trend from the recent actions — more upgrades and raised targets IMPROVING, more downgrades and cuts DETERIORATING, as many STABLE, none unknown.
 * Claude no longer answers a trend: it left it unknown in 4 of 7 stocks even with deciding actions (NVDA, two raised targets); analyses stored before get the new rule when read.
 * GET /api/portfolio: analysis.analystTrend is now the code's, with upActionCount and downActionCount, shown as "Trend IMPROVING · 2 up, 0 down".
 * Analyst actions read in plain words: RATING KEPT (was REITERATE), NEW COVERAGE (was INITIATE), UPGRADED, DOWNGRADED, TARGET RAISED, TARGET LOWERED.
 * Tests: AnalystTrendCalculatorTest (NVDA, INTC and TTWO of the first run from the UI), and StockAnalysisRepositoryTest reads an analysis stored with Claude's old trend.
 *
 * VERSION 0.16.0: [Analyst ratings and news analysis]
 * POST /api/analysis added: for each open holding, or the ids given, two Tavily searches and one call to Claude, every stock at once; it runs only when asked, never on a schedule.
 * TavilyClient: the analysts' forecast pages of the last month and the week's news; only the symbol goes to Tavily, and only results that name it go on to Claude.
 * StockAnalyzer: Claude Sonnet 5.5 at low effort, no tools, through Anthropic's Java SDK (anthropic-java); it hears only the symbol, currency, IB price, today's date and the results.
 * StockAnalysisResult: each source's consensus (analysts, rating breakdown, average target), the analysts' trend, recent actions, headlines and the news sentiment — null where the results say nothing.
 * Claude answers in a JSON schema derived from StockAnalysisResult, so the same record is the schema, the stored answer and the JSON; a refusal or a cut-off answer fails the stock.
 * V6 migration: stock_analysis keeps every run per holding — Claude's answer as JSONB, the model, tokens, Tavily credits and the cost in dollars; a failed stock stores nothing and keeps its last analysis.
 * ConsensusCalculator added: the code, not Claude, picks the consensus — MarketBeat first, then a source with a breakdown and a target and the most analysts — with the spread of every source's target.
 * The consensus rating comes from the breakdown on one scale (Strong Buy 1 … Strong Sell 5), so every source is rated the same way; without a breakdown it is the source's own label.
 * SignalCalculator added: a colored dot from weak momentum, deteriorating analysts and negative news — red for two or more, green for none, yellow for one, none while fewer than two are known.
 * GET /api/portfolio: each holding gains analysis (the latest, with the consensus against IB's price) and signal, worked out on every read so a change of rule applies to old analyses too.
 * AiKeys: the Tavily and Anthropic keys come from the git-ignored config/local.env or the environment; a missing one turns only the analysis off, with "[ai] analysis off: …" and a 503.
 * Console: "[ai] analysis ready" at startup, "[ai] analyzed N of M stocks: credits, tokens, $cost" per run, and "[ai error] SYMBOL: reason" for a stock that failed.
 * POST /api/analysis takes a JSON body even to analyze everything ({}), so a page on another site can't start a paid run; an unknown id is 404, a closed holding 400.
 * JsonColumnMapper: the JSONB column is written with the API's Jackson, so a date is stored as "2026-10-05" rather than [2026, 10, 5].
 * Tests: ConsensusCalculatorTest, SignalCalculatorTest, SearchResultsTest, TavilyClientTest (a fake Tavily), StockAnalyzerTest, StockAnalysisRepositoryTest, AnalysisServiceTest, AnalysisControllerTest — none calls Tavily or Claude.
 *
 * VERSION 0.15.0: [Momentum score from IB's daily closes]
 * V5 migration: daily_close, a year of daily closing prices per contract (every holding, and SPY as the benchmark), keyed by IB's contract id since SPY is read whether or not it is held.
 * IbGateway / PortfolioWrapper: after the portfolio and still connected, one historical-data request per holding plus SPY (a year of daily bars), waiting up to 20s; reads only, never an order.
 * A contract whose closes fail (error 162) or come late is left out and keeps its stored ones, never holding up the sync: "[ib] daily closes received for N of M contracts".
 * PortfolioSyncService.sync(snapshot, dailyCloses): in the same transaction, each contract that sent closes gets its year replaced in full (IB adjusts past prices for splits); a date sent twice is stored once.
 * Momentum added: a 0–5 score, a point each for a close above SMA 20, above SMA 50, SMA 50 above SMA 200, at most 10% below the 20-day high, and beating SPY over the month; STRONG 4–5, NEUTRAL 2–3, WEAK 0–1.
 * A figure without enough closes (under 200 for SMA 200, no SPY) is null, and so are the checks that need it; the score and label exist only when all five checks do — never a guess.
 * GET /api/portfolio: each holding gains momentum (the figures, the five checks, percentBelowHigh, score and label), derived on every read from the stored closes; null while none are stored.
 * PositionsTable (UI): a Signal column with the score ("M 4/5", emerald STRONG / amber NEUTRAL / rose WEAK), sorted strongest first, and a momentum box at the top of a holding's expanded row.
 * MomentumDetails: the five checks with ✓/✗ and their figures ("11.7% below 127.39", "+4.30% vs SPY +1.20%"), the date of the closes, and a legend of what each label suggests.
 * Tests: MomentumTest (with decision 5's two-day-drop example), daily closes in PortfolioWrapperTest and PortfolioSyncServiceTest, momentum in the JSON in PortfolioReadServiceTest and PortfolioControllerTest.
 *
 * VERSION 0.14.0: [Each investor's share of a shared position]
 * InvestorPart added (domain): one investor's part of one holding — quantity, value at IB's price, cost at average cost — with its unrealized P&L and percent; null when a price is unknown.
 * PositionTrades.partsByInvestor: the account owner's part is IB's value and cost minus the others', so the parts add up to IB's row for the holding and, over every holding, to each card.
 * GET /api/portfolio: each entry of a holding's investorQuantities gains sharesValue, sharesCost, unrealizedPnl and unrealizedPnlPercent.
 * InvestorSplitTable added (UI): "By investor" in a holding's expanded row — each investor's Qty, Cost, Value, unrealized and realized P&L, and a Total row with IB's own figures.
 * A manual position's expanded row shows the same table with realized P&L only; both appear only once an investor other than the owner has something in the position.
 * An investor whose closed position there has no realized P&L (a missing price, an over-sell) shows "—" in the table, never a partial sum.
 * RealizedPnlTotals: with more than one investor, a line under the totals with each one's realized P&L per currency ("Me +18,000.00 USD +950.00 HKD · Avi +1,180.00 USD").
 * Tests: PositionTradesTest (each investor's value, cost and profit; the owner as IB minus the others; a missing price), InvestorSummaryCalculatorTest (the parts over every holding = the card).
 *
 * VERSION 0.13.0: [Several investors in one account]
 * V4 migration: investor (one account owner, "Me", created by the migration), investor_cash_movement for deposits and withdrawals, and trade.investor_id; every trade entered before is the owner's.
 * InvestorSummaryCalculator added (domain): each investor's cash, shares value, total value, cost and P&L; the owner gets IB's figures minus the others', so the cards always add up to IB.
 * Another investor's cash = deposits − withdrawals − buys + sells − commissions, derived on every read; their cost is at average cost (HoldingHistory.heldCost); a missing price gives null, never a guess.
 * Profit is from the shares only, the same for everyone: unrealized in USD, realized per currency; dividends and interest stay in IB's cash, so they land on the account owner.
 * InvestorWarning added: trades without a price, trades not in USD, negative cash, more shares than IB reports, closed positions with no P&L to count — shown on the card, never blocking.
 * Closed positions are now per investor (PositionTrades splits a position's trades by investor): one investor selling out of a holding the other still holds is a closed position of their own.
 * GET /api/portfolio gains investors (the cards, with deposits and warnings), investorQuantities on each holding, and investorId on every trade and closed position.
 * InvestorWriteController added: POST/PUT /api/investors (a name already taken, ignoring case, is 409) and POST/PUT/DELETE for deposits; a deposit for the account owner is 400, their cash comes from IB.
 * TradeRequest and NewManualPositionRequest gain an optional investorId: a new trade without one is the owner's, a correction without one keeps its investor, an unknown id is 400.
 * InvestorsSummary added (UI): a card per investor under the account summary, rename, "+ Add investor" and a deposits panel; with the owner alone only "+ Add investor" shows.
 * With more than one investor: Qty in Positions reads "39 (15 · 24)" with names on hover, an Investor column in the trades and closed positions tables, and an Investor field in the trade forms.
 * New tests: InvestorSummaryCalculatorTest (with INVESTORS_TODO.md's worked example), PositionTradesTest, InvestorWriteControllerTest, InvestorWriteServiceTest; heldCost in HoldingHistoryTest.
 *
 * VERSION 0.12.0: [Average cost, partial sells and manual positions]
 * HoldingHistory: a period still held after a partial sell is now a closed position of the shares sold; before, only a sell back to zero counted. Tagged "partial · still holding N".
 * ClosedPosition: the shares sold are measured at average cost (each costs the average of the shares held then, with its part of the buy commissions); a closed period adds up exactly.
 * ClosedPositionResponse: quantity is now the shares sold, not bought; gains remainingQuantity and trades (the period's own trades); manualClosedPositionId becomes manualPositionId.
 * V3 migration: manual_position replaces manual_closed_position; its buys and sells are trade rows (of a holding or a manual position, never both); each old row became one buy and one sell.
 * ManualPositionWriteController replaces ClosedPositionWriteController: POST/PUT/DELETE /api/manual-positions and POST /api/manual-positions/{id}/trades; symbol and currency stored in capitals.
 * HoldingWriteService: PUT/DELETE /api/trades/{id} also correct a manual position's trades; its last sell can be corrected but not deleted or turned into a buy (409), so the position never vanishes.
 * Trade quantity must be a whole number: TradeRequest and NewManualPositionRequest reject 2.5 ("must be a whole number"), and the forms take whole numbers only; before, 6 decimal places passed.
 * ClosedPositionsTable: a chevron opens each row's trades, read-only for a holding and editable for a manual position (details, delete, add/edit/delete trades); the row's own edit/delete are gone.
 * NewManualPositionForm replaces ManualClosedPositionForm, with a commission for the buy and for the sell; TradeForm and TradesPanel now serve a holding or a manual position alike.
 * New tests: ManualPositionWriteControllerTest and ManualPositionWriteServiceTest replace the ClosedPositionWrite tests; average cost and partial sells in ClosedPositionTest and HoldingHistoryTest.
 *
 * VERSION 0.11.0: [Commissions and manual closed positions]
 * Trades gain a commission: optional when entered; without one the default for an order is stored, 1 cent a share with a $5 minimum (Utils.calculateOrderCommission, IBBot's rule).
 * V2 migration adds trade.commission and gives the trades entered before it the same default, so the column is never empty.
 * ClosedPosition: the realized P&L and its % now subtract the commissions of every buy and sell in the period; before, commissions were ignored. ClosedPositionResponse gains commissions.
 * Manual closed positions added: table manual_closed_position and POST/PUT/DELETE /api/manual-closed-positions, for a round trip sold before the first sync; JSON only, sell date never before buy date.
 * GET /api/portfolio serves them in closedPositions with source MANUAL, their id and note (holdingId null); one entered without a commission is charged the default for both orders.
 * TradeForm gains a Commission field (empty = the default, hint on hover) and TradesPanel a Commission column.
 * ClosedPositionsSection: an "Add closed position" form, and edit and delete for the rows entered by hand, tagged "manual"; a derived row says it is corrected through its holding's trades.
 * ClosedPositionsTable gains Commission and Note columns and the currency next to each realized P&L ("+40.00 USD"); percentages now show two decimals instead of one, in Positions too.
 * New tests: UtilsTest for the default commission, ClosedPositionWriteControllerTest and ClosedPositionWriteServiceTest; commissions in ClosedPositionTest, HoldingHistoryTest and the HoldingWrite tests.
 *
 * VERSION 0.10.1: [Over-sold closed positions]
 * ClosedPosition: a period that sold more shares than it bought no longer shows a realized P&L; the extra shares' proceeds counted as pure profit (+1,400 instead of +200). It is "—" now.
 * ClosedPosition: the average sell price is taken over the shares sold instead of the shares bought, so it is always a price the sells could have had (118, not 196.67).
 * ClosedPositionResponse gains warning: "Sold 25 shares but bought 15…", shown in an orange row under the position, always visible; the header counts "(n to check)" apart from "(n without prices)".
 * New test: ClosedPositionTest for a period sold beyond what it bought; HoldingHistoryTest, PortfolioControllerTest and PortfolioReadServiceTest cover the quantity sold and the warning.
 *
 * VERSION 0.10.0: [Closed positions]
 * ClosedPosition added (domain): a position bought and sold back to zero; it keeps the raw totals and derives the average prices, realized P&L and its %, null when a trade has no price.
 * HoldingHistory now splits the trades into position periods (formerly "episodes") and lists every closed one in closedPositions, including one that ended inside a holding still open today.
 * HoldingHistory: a sell that takes the quantity below zero now closes the period; before, the quantity stayed negative and the next buy did not start a new one. The quantity warning still points at it.
 * GET /api/portfolio gains closedPositions (ClosedPositionResponse): symbol, sector, dates, days held, quantity, average prices and realized P&L of every closed position, open and closed holdings alike.
 * ClosedPositionsTable added (UI): a "Closed positions" section below Positions, newest sale first, with the realized P&L totaled per currency and "—" plus a hint where prices are missing.
 * New tests: ClosedPositionTest for the math, HoldingHistoryTest for the split into periods, PortfolioReadServiceTest and PortfolioControllerTest for closedPositions in the JSON.
 *
 * VERSION 0.9.0: [Reconciliation warnings]
 * HoldingHistory.warnings added: checks the trades entered against IB and returns the one gap to fix first — no buy entered, a closed holding with no sell, or a quantity other than IB's (0.0001 tolerance).
 * HoldingWarning / HoldingWarningType added (domain): sent as they are in a new warnings list on each holding in GET /api/portfolio; a warning never blocks a write, IB stays the source of truth.
 * HoldingHistory.netQuantity now sums every trade entered, including a sell while flat that the dates ignore; before, it was the episode's running quantity, so such a sell never showed up as a gap.
 * HoldingWarnings added (UI): a triangle next to the symbol with the message on hover, and the same message at the top of the trades panel; "no buy entered yet" in yellow, the other two in orange.
 * App shows "n holdings need attention" under the Positions title, counting closed holdings too and noting "(n closed, hidden)", since a closed holding with no sell is hidden by default.
 * New tests: HoldingHistoryTest for each warning, their order, the decimal tolerance and a sell the dates ignore; PortfolioControllerTest and PortfolioReadServiceTest for warnings in the JSON.
 *
 * VERSION 0.8.0: [Sector and trades in the UI]
 * PositionsTable gains Sector, Bought, Last sold and Held columns; sorting keeps empty values ("—") last in both directions, and rows are keyed by holding id, so two holdings sharing a symbol no longer collide.
 * The UI types IB figures as number | null and shows a missing one as "—"; before, a price IB did not report rendered as 0.00, which looked like a real zero.
 * Held shows the holding period in its two largest units ("1y 1m", a month counted as 30 days), with the exact number of days on hover.
 * SectorCell added: the sector is edited in the table — Enter or leaving the field saves, Esc cancels, an empty field clears it — and the sectors already entered are offered as you type.
 * TradesPanel / TradeForm added: a chevron opens a holding's trades to add, correct or delete them; a holding with no trades starts as a BUY of the whole position at IB's average cost.
 * TradeForm rounds that prefilled average cost to 4 decimal places: IB's figure (188.2990476) has more than the 6 the API accepts, so the first prefilled trade was rejected.
 * apiClient added: the four write calls, named like the backend; a failed write shows the API's own reason, and every write reloads the portfolio (usePortfolio's retry is now reload).
 * App shows only open holdings, with a "Show closed (n)" toggle that adds the closed ones dimmed and tagged; the summary always totals open holdings; the API-unreachable message no longer mentions TWS.
 * HoldingHistory.holdingDays is never negative: a buy dated after the last sync (entered today while an older sync is served) counts as 0 days instead of -3.
 * TradeRequest: too many digits now reads "must have at most 6 decimal places (and 14 digits before the point)" instead of Hibernate Validator's "numeric value out of bounds".
 * New tests: HoldingHistoryTest for a buy dated after the last sync, and HoldingWriteControllerTest for a price with too many decimal places — the case the prefill hit.
 *
 * VERSION 0.7.0: [Write endpoints for the sector and trades]
 * HoldingWriteController added: PUT /api/holdings/{id}/sector, POST /api/holdings/{id}/trades, PUT and DELETE /api/trades/{id}; the API was GET-only, now it also writes hand-entered data, never anything at IB.
 * HoldingWriteService added: one transaction per write; the sector and note are trimmed and blank becomes null; holdings are never created or deleted here, only by the sync.
 * SectorRequest / TradeRequest added (api/request): checked by @Valid before the endpoint runs — date not in the future, positive quantity, limits matching the NUMERIC(20,6) and VARCHAR columns.
 * pom.xml: spring-boot-starter-validation added; without Hibernate Validator @Valid is silently ignored and invalid trades would reach the database.
 * ApiErrorHandler added: API errors are ProblemDetail JSON; a failed validation names the fields ("quantity: must be greater than 0") instead of Spring's generic text; an unknown id is 404.
 * Write endpoints accept JSON only and there is no CORS configuration, so another website can't make the browser write to the local API: text or form posts get 415, JSON needs a preflight nothing grants.
 * TradeRepository added; HoldingEntity.changeSector, the new TradeEntity constructor and TradeEntity.changeDetails are the only code that writes the hand-entered columns.
 * New tests: HoldingWriteControllerTest (status codes, messages, 415, no CORS) and HoldingWriteServiceTest (what is stored, against portfolioboss_test, incl. sector and trades surviving a re-sync).
 *
 * VERSION 0.6.0: [Derived buy/sell dates and holding period]
 * HoldingHistory and TradeFact added (portfolioboss.domain, pure computation, no Spring): derive a holding's buy/sell dates and holding period from its trade rows instead of storing them.
 * The derivation resets on every full sell followed by a rebuy of the same holding (a new "episode"), so a stock sold and bought again later doesn't inherit an unrelated first-buy date.
 * A sell entered with nothing left to sell is ignored rather than rejected, on the assumption the matching buy just hasn't been entered yet.
 * HoldingRepository.findByAccountOrderById now loads a holding's trades in the same query (@EntityGraph) instead of one extra query per holding.
 * TradeResponse added; HoldingResponse gains firstBuyDate, lastSellDate, holdingDays and trades — the UI does not read them yet.
 * New tests: HoldingHistoryTest (pure, no Spring or database) and two PortfolioReadServiceTest scenarios that insert real trade rows and check the derived fields end to end.
 *
 * VERSION 0.5.0: [Sync at connection; the API reads from the database]
 * PortfolioSyncService added (portfolioboss.db): on every TWS connection, upserts holdings by (account, conId), refreshing IB's figures without touching sector or trades.
 * A holding TWS no longer reports is marked CLOSED instead of deleted (reversible if it reappears), so manually-entered sector and trades survive; one account_state row is replaced per sync.
 * Holding gains conId, IB's stable contract id, as its second field; PortfolioWrapper now keys holdings by conId instead of symbol, so two positions sharing a symbol no longer collide.
 * PortfolioReadService added; PortfolioController now serves GET /api/portfolio from it instead of from SnapshotStore (deleted): the API always reads the database, never TWS directly.
 * HoldingResponse gains id, conId, sector and status; the UI does not read them yet.
 * TwsPortfolioRunner no longer exits when TWS is unreachable: it skips the sync and serves the last sync's data instead, printing [db]; only a database write failure still exits.
 * portfolioboss.utils.Utils added (finiteOrNull, nanIfNull), replacing JsonNumbers: the same NaN-to-null rule now serves both the JSON responses and the stored database figures.
 * AccountStateRepository, SyncResult, PortfolioSyncServiceTest and PortfolioReadServiceTest added: the sync and read path are tested against the real portfolioboss_test database.
 *
 * VERSION 0.4.0: [PostgreSQL, Flyway and the database schema]
 * pom.xml / application.properties: JPA, Flyway and the PostgreSQL driver added; at startup the app now connects to the portfolioboss database, and exits with code 1 before reading TWS if PostgreSQL is down.
 * V1__portfolio_schema.sql added: the holding, trade and account_state tables, created by Flyway at startup; a migration that has run is never edited, a later change is a new V2__ file.
 * HoldingEntity / TradeEntity / AccountStateEntity added (portfolioboss.db): JPA mappings that Hibernate checks against the schema at startup; IB figures are DOUBLE PRECISION, hand-entered trade amounts NUMERIC.
 * HoldingRepository added: finds a holding by account and IB contract id, or by account and status; nothing reads or writes the tables yet, so the API and the console report are unchanged.
 * scripts/backup-db.sh added: dumps the database to ~/PortfolioBossBackups, outside the repo, through a .partial file so a failed dump never leaves a file that looks like a good backup.
 *
 * VERSION 0.3.0: [Maven and Spring Boot: Spring MVC API, first tests]
 * pom.xml added: Maven build (Java 21, Spring Boot 4.1.1, JUnit 5) replaces the javac build; protobuf-java is now an ordinary dependency instead of a jar directory on the classpath.
 * run.sh now wraps mvn spring-boot:run and registers the TWS API jar in the local Maven repository once, since the jar is not on Maven Central; usage (./run.sh 7497 102) is unchanged.
 * Main is now a Spring Boot application: TwsPortfolioRunner reads TWS after the web server is up, then stores the snapshot and opens the UI; it still exits at once when TWS is unreachable or silent.
 * PortfolioController / SnapshotStore replace ApiServer / PortfolioJson (deleted): Spring MVC serves the same GET /api/portfolio, now answering 503 until the snapshot has been read from TWS.
 * application.properties added: the API stays bound to 127.0.0.1:8080 and Spring's startup banner is turned off so it does not mix with the [ib] console lines.
 * PortfolioResponse / HoldingResponse added: Jackson writes the same JSON field names as before, so the UI is unchanged; JsonNumbers turns IB's NaN and infinity into null rather than the string NaN.
 * HoldingTest / PortfolioControllerTest added: the first JUnit tests — derived cost basis and P&L percent, and the UI's JSON contract (field names, null figures, 503, GET only); no TWS needed.
 *
 * VERSION 0.2.0: [First UI slice: local API, positions table, automatic launch]
 * PortfolioSnapshot added: account, timestamp, net liquidation, cash and holdings of one IB download; PortfolioWrapper stores it and IbGateway.snapshot() exposes it.
 * ApiServer / PortfolioJson added: GET /api/portfolio on the loopback interface only (JDK HttpServer, hand-written JSON, NaN becomes null); one read-only endpoint, other methods get 405.
 * Main no longer exits after printing: it disconnects, serves the snapshot through ApiServer until Ctrl+C, and still exits at once when TWS is unreachable or silent.
 * ui/ added: React 19 + Vite + Tailwind app in IBBot's dark style — account summary and a sortable positions table (same columns as the console) with loading, empty and error states.
 * The UI shows a static snapshot taken when Main starts; there is no refresh yet (re-run to update).
 * UiLauncher added, modeled on IBBot's launchVisualizer(): starts npm run dev, opens http://localhost:5174 once it answers, stops Vite with the JVM, reuses one that is already running.
 * UiLauncher readiness probe tries every address localhost resolves to, because Vite listens on IPv6 ([::1]) only on this machine and a 127.0.0.1 probe never succeeds.
 * run.sh now cd's to the project root so ui/ resolves from any directory; ui/vite.config.ts uses strictPort so the browser always opens the port the launcher expects.
 * AppMetadata added (copied from IBBot): VERSION, APP_NAME and a per-run RunID printed as the startup signature; this changelog lives below the class, newest entry first.
 *
 * VERSION 0.1.0: [Milestone 0: read-only portfolio reader]
 * IbGateway, PortfolioWrapper, Holding and Main added: read-only TWS connection that prints holdings with average cost, net liquidation and cash via reqAccountUpdates, then exits.
 */
