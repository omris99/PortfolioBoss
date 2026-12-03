package portfolioboss.api.recommendations;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import portfolioboss.ai.StockAnalysisResult;
import portfolioboss.api.analysis.response.StockAnalysisResponse;
import portfolioboss.api.marketdata.response.CompanyInfoResponse;
import portfolioboss.api.marketdata.response.MomentumResponse;
import portfolioboss.api.recommendations.response.FollowedStockResponse;
import portfolioboss.api.recommendations.response.ListedStockResponse;
import portfolioboss.api.recommendations.response.RecommendationListResponse;
import portfolioboss.api.recommendations.response.RecommendationListsResponse;
import portfolioboss.calculation.analysis.AnalystTrendCalculator;
import portfolioboss.calculation.analysis.ConsensusCalculator;
import portfolioboss.calculation.followedstocks.ChangeSinceTheStar;
import portfolioboss.calculation.marketdata.DailyClosesWithSpy;
import portfolioboss.calculation.marketdata.Momentum;
import portfolioboss.calculation.marketdata.RiskSignsCalculator;
import portfolioboss.calculation.recommendations.RecommendationListPicker;
import portfolioboss.calculation.recommendations.RecommendationListSorter;
import portfolioboss.calculation.recommendations.UpsideToTheAnalystsTarget;
import portfolioboss.db.analysis.StockAnalysisEntity;
import portfolioboss.db.analysis.StockAnalysisRepository;
import portfolioboss.db.followedstocks.FollowedStockEntity;
import portfolioboss.db.followedstocks.FollowedStockRepository;
import portfolioboss.db.marketdata.DailyCloseRepository;
import portfolioboss.db.portfolio.HoldingEntity;
import portfolioboss.db.recommendationlists.ListedStockEntity;
import portfolioboss.db.recommendationlists.ListedStockRepository;
import portfolioboss.db.recommendationlists.StockListsDownloadEntity;
import portfolioboss.db.recommendationlists.StockListsDownloadRepository;
import portfolioboss.model.analysis.AnalystConsensus;
import portfolioboss.model.recommendations.RecommendationCheck;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.RuleInWords;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.recommendationlists.FinvizScreenOfTheList;
import portfolioboss.sources.CompanyFacts;
import portfolioboss.sources.EarningsDate;
import portfolioboss.sources.Stock;
import portfolioboss.sources.finviz.FinvizClient;
import portfolioboss.sources.finviz.FinvizScreens;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reads the latest download of the Recommendations page's three lists (RECOMMENDATIONS_FINVIZ_TODO.md, session 3): each
 * list in its order ({@link RecommendationListSorter}), its recommendations as the download stored them, and beside each
 * stock what is worked out on this read — its momentum from the stored closes, its company risks from the screen's
 * figures, the analysts' target against the price, who holds it already and the holdings it moves with. Then the
 * followed stocks (session 5), each as its list's row shows it, or — once it left the lists — built the same way from its
 * own latest figures. It reads only the database.
 */
@Service
public class RecommendationListsReadService {

    private final StockListsDownloadRepository downloadRepository;
    private final ListedStockRepository listedStockRepository;
    private final FollowedStockRepository followedStockRepository;
    private final OpenHoldingsBesideTheStocks openHoldingsBesideTheStocks;
    private final DailyCloseRepository dailyCloseRepository;
    private final StockAnalysisRepository stockAnalysisRepository;
    private final FinvizScreens finvizScreens;

    public RecommendationListsReadService(StockListsDownloadRepository downloadRepository,
                                          ListedStockRepository listedStockRepository,
                                          FollowedStockRepository followedStockRepository,
                                          OpenHoldingsBesideTheStocks openHoldingsBesideTheStocks,
                                          DailyCloseRepository dailyCloseRepository,
                                          StockAnalysisRepository stockAnalysisRepository,
                                          FinvizScreens finvizScreens) {
        this.downloadRepository = downloadRepository;
        this.listedStockRepository = listedStockRepository;
        this.followedStockRepository = followedStockRepository;
        this.openHoldingsBesideTheStocks = openHoldingsBesideTheStocks;
        this.dailyCloseRepository = dailyCloseRepository;
        this.stockAnalysisRepository = stockAnalysisRepository;
        this.finvizScreens = finvizScreens;
    }

    /**
     * The latest download's lists and the followed stocks; before the first download, no list and no followed stock — an
     * answer, not an error: the page then says that Finviz is not connected, or that the lists come with the next sync.
     * Built inside the transaction: with {@code open-in-view=false} that is the only place where the download's stocks
     * and the holdings' trades can be read.
     */
    @Transactional(readOnly = true)
    public RecommendationListsResponse currentLists() {
        boolean finvizConnected = finvizScreens.isConnected();
        return downloadRepository.findFirstByOrderByDownloadedAtDesc()
                .map(download -> responseOf(download, finvizConnected))
                .orElse(new RecommendationListsResponse(finvizConnected, null, List.of(),
                        RecommendationListPicker.MOST_RECOMMENDATIONS_IN_A_LIST, List.of()));
    }

    private RecommendationListsResponse responseOf(StockListsDownloadEntity download, boolean finvizConnected) {
        List<FollowedStockEntity> followedStocks = followedStockRepository.findAllByOrderByFollowedAtDesc();
        DataReadOnceForAllStocks dataReadOnce = dataReadOnceForAllStocksOf(download.listedStocks(), followedStocks);
        Map<String, List<RecommendationList>> listsOfEachSymbol = listsOfEachSymbol(download.listedStocks());
        List<RecommendationListResponse> lists = Arrays.stream(RecommendationList.values())
                .map(recommendationList -> {
                    List<ListedStockEntity> stocksOfTheList = stocksOfTheListInItsOrder(download, recommendationList);
                    List<ScreenedStock> figuresOfTheList =
                            stocksOfTheList.stream().map(ListedStockEntity::figures).toList();
                    // for the list's rules in words, and its recommendation rule checked on each stock
                    RecommendationListSorter sorter = new RecommendationListSorter(recommendationList, figuresOfTheList);
                    RecommendationListPicker picker = new RecommendationListPicker(recommendationList, figuresOfTheList);
                    return new RecommendationListResponse(recommendationList,
                            download.stockCountInTheScreen(recommendationList),
                            screenRulesOf(recommendationList, sorter),
                            sorter.orderInWords(),
                            sorter.sortedByMetric(),
                            sorter.isSortedFromTheHighest(),
                            picker.ruleInWords(),
                            stocksOfTheList.stream()
                                    .map(listedStock -> stockResponseOf(
                                            stockOfTheListBeforeTheCalculations(listedStock, download,
                                                    listsOfEachSymbol, picker),
                                            dataReadOnce))
                                    .toList());
                })
                .toList();
        return new RecommendationListsResponse(finvizConnected, download.downloadedAt(), lists,
                RecommendationListPicker.MOST_RECOMMENDATIONS_IN_A_LIST,
                followedStockResponsesOf(followedStocks, download, lists, dataReadOnce));
    }

    /**
     * The list's screen's filters in words, each with the metric it is on — Finviz's stock and the app's share the
     * metrics' names —, then the list's own rule, if it has one: the value list's P/B.
     */
    private List<RuleInWords> screenRulesOf(RecommendationList recommendationList, RecommendationListSorter sorter) {
        List<RuleInWords> screenRules = new ArrayList<>(
                new FinvizScreenOfTheList(recommendationList).finvizScreen().filters().stream()
                        .map(filter -> new RuleInWords(filter.words(), List.of(filter.metric())))
                        .toList());
        RuleInWords ownRule = sorter.ownRule();
        if (ownRule != null) {
            screenRules.add(ownRule);
        }
        return screenRules;
    }

    /**
     * What every stock of this read — a list's and a followed one's — is worked out with, read once for all of them: the
     * open holdings and who holds each, the stored closes of every stock whose contract TWS found, of every open holding
     * and SPY's, the latest paid analysis of each symbol, and each followed stock's next report.
     */
    private DataReadOnceForAllStocks dataReadOnceForAllStocksOf(List<ListedStockEntity> listedStocks,
                                                                List<FollowedStockEntity> followedStocks) {
        List<HoldingEntity> openHoldings = openHoldingsBesideTheStocks.openHoldings();
        Set<Integer> conIds = new HashSet<>();
        listedStocks.stream().map(ListedStockEntity::conId).filter(Objects::nonNull).forEach(conIds::add);
        followedStocks.stream().map(FollowedStockEntity::conId).filter(Objects::nonNull).forEach(conIds::add);
        openHoldings.forEach(holding -> conIds.add(holding.conId()));
        Set<String> symbols = new HashSet<>();
        listedStocks.forEach(listedStock -> symbols.add(listedStock.symbol()));
        followedStocks.forEach(followedStock -> symbols.add(followedStock.symbol()));
        Map<String, EarningsDate> nextEarningsDateOfEachFollowedSymbol = new HashMap<>();
        followedStocks.stream()
                .filter(followedStock -> followedStock.nextEarningsDate() != null)
                .forEach(followedStock -> nextEarningsDateOfEachFollowedSymbol.put(followedStock.symbol(),
                        followedStock.nextEarningsDate()));
        return new DataReadOnceForAllStocks(openHoldings,
                openHoldingsBesideTheStocks.investorIdsHoldingEachContract(openHoldings),
                dailyCloseRepository.dailyClosesWithSpy(conIds),
                latestAnalysisOfEachSymbol(symbols),
                nextEarningsDateOfEachFollowedSymbol);
    }

    /**
     * The latest paid analysis of each symbol, from any download: each day's download stores its stocks as new rows, and
     * a stock keeps its analysis. Two queries: the analyses, then the rows they were made from, for their symbols.
     */
    private Map<String, StockAnalysisEntity> latestAnalysisOfEachSymbol(Set<String> symbols) {
        if (symbols.isEmpty()) {
            return Map.of();
        }
        List<StockAnalysisEntity> latestAnalyses = stockAnalysisRepository.findLatestOfEveryListedSymbol(symbols);
        List<Long> analyzedListedStockIds = latestAnalyses.stream().map(StockAnalysisEntity::listedStockId).toList();
        Map<Long, String> symbolByListedStockId = listedStockRepository.findAllById(analyzedListedStockIds).stream()
                .collect(Collectors.toMap(ListedStockEntity::id, ListedStockEntity::symbol));
        return latestAnalyses.stream().collect(Collectors.toMap(
                analysis -> symbolByListedStockId.get(analysis.listedStockId()), Function.identity()));
    }

    /** The lists each symbol is in, in the lists' order. */
    private Map<String, List<RecommendationList>> listsOfEachSymbol(List<ListedStockEntity> listedStocks) {
        Map<String, Set<RecommendationList>> listsBySymbol = new HashMap<>();
        listedStocks.forEach(listedStock -> listsBySymbol
                .computeIfAbsent(listedStock.symbol(), symbol -> EnumSet.noneOf(RecommendationList.class))
                .add(listedStock.recommendationList()));
        Map<String, List<RecommendationList>> listsOfEachSymbol = new HashMap<>();
        listsBySymbol.forEach((symbol, lists) -> listsOfEachSymbol.put(symbol, List.copyOf(lists)));
        return listsOfEachSymbol;
    }

    /** The list's stored stocks, sorted again by its rules: a rule changed since the download applies to it too. */
    private List<ListedStockEntity> stocksOfTheListInItsOrder(StockListsDownloadEntity download,
                                                             RecommendationList recommendationList) {
        Map<String, ListedStockEntity> listedStockBySymbol = download.listedStocks().stream()
                .filter(listedStock -> listedStock.recommendationList() == recommendationList)
                .collect(Collectors.toMap(ListedStockEntity::symbol, Function.identity()));
        List<ScreenedStock> figuresOfEachStock = listedStockBySymbol.values().stream()
                .map(ListedStockEntity::figures)
                .toList();
        return new RecommendationListSorter(recommendationList, figuresOfEachStock).sortedStocks().stream()
                .map(stock -> listedStockBySymbol.get(stock.symbol()))
                .toList();
    }

    /**
     * @param listsOfEachSymbol the lists each symbol is in: "also in Value"
     * @param picker            the stock's list's: its recommendation rule, checked on the stock
     */
    private StockBeforeTheCalculations stockOfTheListBeforeTheCalculations(
            ListedStockEntity listedStock, StockListsDownloadEntity download,
            Map<String, List<RecommendationList>> listsOfEachSymbol, RecommendationListPicker picker) {
        return new StockBeforeTheCalculations(listedStock.id(), listedStock.conId(), listedStock.figures(),
                download.downloadedAt(), download.source(), listedStock.placeAmongTheRecommendations(),
                otherListsOf(listedStock, listsOfEachSymbol), picker.checksOf(listedStock.figures()));
    }

    /**
     * The followed stocks, the latest star first: a stock still in the lists as its first list's row shows it, one that
     * left them built the same way from its own latest figures — its latest row of any download kept for its paid
     * analysis, which is asked for by it.
     */
    private List<FollowedStockResponse> followedStockResponsesOf(List<FollowedStockEntity> followedStocks,
                                                                 StockListsDownloadEntity download,
                                                                 List<RecommendationListResponse> lists,
                                                                 DataReadOnceForAllStocks dataReadOnce) {
        Map<String, ListedStockResponse> firstListRowBySymbol = new LinkedHashMap<>();
        lists.forEach(list -> list.stocks().forEach(
                stock -> firstListRowBySymbol.putIfAbsent(stock.figures().symbol(), stock)));
        List<String> symbolsOutOfTheLists = followedStocks.stream()
                .map(FollowedStockEntity::symbol)
                .filter(symbol -> !firstListRowBySymbol.containsKey(symbol))
                .toList();
        Map<String, ListedStockEntity> latestRowBySymbol = listedStockRepository.latestRowBySymbol(symbolsOutOfTheLists);
        List<FollowedStockResponse> followedStockResponses = new ArrayList<>();
        for (FollowedStockEntity followedStock : followedStocks) {
            ListedStockResponse firstListRow = firstListRowBySymbol.get(followedStock.symbol());
            if (firstListRow != null) {
                followedStockResponses.add(followedStockResponseOf(followedStock, firstListRow, true,
                        download.downloadedAt()));
            } else if (latestRowBySymbol.containsKey(followedStock.symbol())) {
                ListedStockResponse stockOutOfTheLists = stockResponseOf(stockOutOfTheListsBeforeTheCalculations(
                        followedStock, latestRowBySymbol.get(followedStock.symbol())), dataReadOnce);
                followedStockResponses.add(followedStockResponseOf(followedStock, stockOutOfTheLists, false,
                        followedStock.figuresDownloadedAt()));
            }
        }
        return followedStockResponses;
    }

    /** A followed stock that left the lists: its own latest figures, without a place, other lists or a rule's checks. */
    private StockBeforeTheCalculations stockOutOfTheListsBeforeTheCalculations(FollowedStockEntity followedStock,
                                                                              ListedStockEntity latestRow) {
        return new StockBeforeTheCalculations(latestRow.id(), followedStock.conId(), followedStock.figures(),
                followedStock.figuresDownloadedAt(), FinvizClient.SOURCE_NAME, null, List.of(), List.of());
    }

    /** The change since the star from the price the page shows: IB's last close once read, the screen's before. */
    private FollowedStockResponse followedStockResponseOf(FollowedStockEntity followedStock, ListedStockResponse stock,
                                                          boolean inTheLists, Instant figuresDownloadedAt) {
        Double priceNow = stock.momentum() == null ? stock.figures().price() : stock.momentum().lastClose();
        return new FollowedStockResponse(followedStock.id(), followedStock.symbol(), followedStock.followedAt(),
                followedStock.priceAtTheStar(),
                new ChangeSinceTheStar(followedStock.priceAtTheStar(), priceNow).percent(),
                inTheLists, figuresDownloadedAt, stock);
    }

    /** One stock as the page shows it: its figures as stored, and what is worked out beside them on this read. */
    private ListedStockResponse stockResponseOf(StockBeforeTheCalculations stock,
                                                DataReadOnceForAllStocks dataReadOnce) {
        Integer conId = stock.conId();
        Momentum momentum = conId == null ? null : dataReadOnce.dailyCloses().momentumOf(conId);
        ScreenedStock figures = stock.figures();
        // as the analysis was told it: IB's last close once its closes are read, the screen's price before
        Double priceOfTheStock = momentum == null ? figures.price() : momentum.lastClose();
        // the day the timing note and the report date count from: the figures', not the clock's
        LocalDate figuresDay = LocalDate.ofInstant(stock.figuresDownloadedAt(), ZoneId.systemDefault());
        EarningsDate nextEarningsDateOfTheFollowedStock =
                dataReadOnce.nextEarningsDateOfEachFollowedSymbol().get(figures.symbol());
        RiskSignsCalculator riskSigns = new RiskSignsCalculator(
                companyFiguresOf(stock, figuresDay, nextEarningsDateOfTheFollowedStock), momentum);
        return new ListedStockResponse(
                stock.listedStockId(),
                conId,
                figures,
                new UpsideToTheAnalystsTarget(figures.price(), figures.analystTargetPrice()).percent(),
                stock.placeAmongTheRecommendations(),
                stock.alsoInLists(),
                conId == null ? List.of()
                        : dataReadOnce.investorIdsHoldingEachContract().getOrDefault(conId, List.of()),
                momentum == null ? null : new MomentumResponse(momentum),
                new CompanyInfoResponse(riskSigns, stock.figuresDownloadedAt(), figuresDay),
                conId == null ? List.of() : openHoldingsBesideTheStocks.correlationsWithHoldings(conId,
                        dataReadOnce.openHoldings(), dataReadOnce.dailyCloses()),
                analysisResponseOf(dataReadOnce.latestAnalysisOfEachSymbol().get(figures.symbol()), priceOfTheStock),
                stock.recommendationChecks());
    }

    /**
     * As for a holding: the analysis as stored, with the consensus and the analysts' trend worked out from it on this
     * read — the targets measured against the stock's price. Its news events go as Claude classified them: no points,
     * since the news counts for nothing in the recommendation (the user's choice of 29.11.2026).
     */
    private StockAnalysisResponse analysisResponseOf(StockAnalysisEntity latestAnalysis, Double priceOfTheStock) {
        if (latestAnalysis == null) {
            return null;
        }
        StockAnalysisResult result = latestAnalysis.result();
        AnalystConsensus consensus = new ConsensusCalculator(result.consensusBySource(), priceOfTheStock).consensus();
        return new StockAnalysisResponse(latestAnalysis, consensus, new AnalystTrendCalculator(result.recentActions()));
    }

    /**
     * The screen's four figures of the company risks, as a holding's are read from the same source
     * ({@code FinvizCompanyFigures}: the latest quarter's sales against a year before in place of the 12 months',
     * decision 12), and the next report: a followed stock's is Finnhub's (session 5, refreshed once a trading day); else
     * the screen's report date only from the figures' day on — before it, it is the latest report, not the next (session
     * 0). A stock not followed isn't asked of Finnhub: two calls a stock, for every stock of three lists.
     *
     * @param nextEarningsDateOfTheFollowedStock {@code null} for a stock not followed, or followed without a known report
     */
    private Stock companyFiguresOf(StockBeforeTheCalculations stock, LocalDate figuresDay,
                                   EarningsDate nextEarningsDateOfTheFollowedStock) {
        ScreenedStock figures = stock.figures();
        CompanyFacts companyFacts = new CompanyFacts(figures.salesGrowthQuarterOverQuarterPercent(),
                figures.netProfitMarginPercent(), figures.debtToEquity(), figures.pe());
        EarningsDate reportDate = figures.latestOrNextEarningsDate();
        EarningsDate nextEarningsDate = nextEarningsDateOfTheFollowedStock != null ? nextEarningsDateOfTheFollowedStock
                : reportDate != null && !reportDate.date().isBefore(figuresDay) ? reportDate : null;
        return new Stock(figures.symbol(), nextEarningsDate, companyFacts, stock.source());
    }

    /** The lists the stock is in besides this one, in their order: empty for a stock of one list. */
    private List<RecommendationList> otherListsOf(ListedStockEntity listedStock,
                                                  Map<String, List<RecommendationList>> listsOfEachSymbol) {
        return listsOfEachSymbol.getOrDefault(listedStock.symbol(), List.of()).stream()
                .filter(recommendationList -> recommendationList != listedStock.recommendationList())
                .toList();
    }

    /**
     * One stock of the page — a list's row, or a followed stock that left the lists — before what is worked out beside
     * it on this read.
     *
     * @param listedStockId                its {@code listed_stock} row: the paid analysis is asked for by it
     * @param conId                        {@code null} while TWS hasn't found its contract
     * @param figuresDownloadedAt          when its figures came
     * @param source                       the source of its figures, as the screens name it: "Finviz"
     * @param placeAmongTheRecommendations {@code null} when not recommended, and always out of the lists
     * @param alsoInLists                  the other lists it is in; empty out of the lists
     * @param recommendationChecks         its list's rule checked on it; empty out of the lists
     */
    private record StockBeforeTheCalculations(long listedStockId, Integer conId, ScreenedStock figures,
                                              Instant figuresDownloadedAt, String source,
                                              Integer placeAmongTheRecommendations,
                                              List<RecommendationList> alsoInLists,
                                              List<RecommendationCheck> recommendationChecks) {
    }

    /**
     * What every stock of one read is worked out with, read from the database once for all of them rather than once a
     * stock.
     *
     * @param investorIdsHoldingEachContract       who holds some of each open holding, by its contract id
     * @param dailyCloses                          of every stock whose contract TWS found, every open holding, and SPY
     * @param latestAnalysisOfEachSymbol           a symbol never analyzed is missing
     * @param nextEarningsDateOfEachFollowedSymbol a followed stock without a known next report is missing, and so is a
     *                                             stock not followed
     */
    private record DataReadOnceForAllStocks(List<HoldingEntity> openHoldings,
                                            Map<Integer, List<Long>> investorIdsHoldingEachContract,
                                            DailyClosesWithSpy dailyCloses,
                                            Map<String, StockAnalysisEntity> latestAnalysisOfEachSymbol,
                                            Map<String, EarningsDate> nextEarningsDateOfEachFollowedSymbol) {
    }
}
