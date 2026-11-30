package portfolioboss.api.recommendations;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import portfolioboss.ai.StockAnalysisResult;
import portfolioboss.api.analysis.response.StockAnalysisResponse;
import portfolioboss.api.marketdata.response.CompanyInfoResponse;
import portfolioboss.api.marketdata.response.MomentumResponse;
import portfolioboss.api.recommendations.response.ListedStockResponse;
import portfolioboss.api.recommendations.response.RecommendationListResponse;
import portfolioboss.api.recommendations.response.RecommendationListsResponse;
import portfolioboss.calculation.analysis.AnalystTrendCalculator;
import portfolioboss.calculation.analysis.ConsensusCalculator;
import portfolioboss.calculation.marketdata.DailyClosesWithSpy;
import portfolioboss.calculation.marketdata.Momentum;
import portfolioboss.calculation.marketdata.RiskSignsCalculator;
import portfolioboss.calculation.recommendations.RecommendationListPicker;
import portfolioboss.calculation.recommendations.RecommendationListSorter;
import portfolioboss.calculation.recommendations.UpsideToTheAnalystsTarget;
import portfolioboss.db.analysis.StockAnalysisEntity;
import portfolioboss.db.analysis.StockAnalysisRepository;
import portfolioboss.db.marketdata.DailyCloseRepository;
import portfolioboss.db.portfolio.HoldingEntity;
import portfolioboss.db.recommendationlists.ListedStockEntity;
import portfolioboss.db.recommendationlists.ListedStockRepository;
import portfolioboss.db.recommendationlists.StockListsDownloadEntity;
import portfolioboss.db.recommendationlists.StockListsDownloadRepository;
import portfolioboss.model.analysis.AnalystConsensus;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.RuleInWords;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.recommendationlists.FinvizScreenOfTheList;
import portfolioboss.sources.CompanyFacts;
import portfolioboss.sources.EarningsDate;
import portfolioboss.sources.Stock;
import portfolioboss.sources.finviz.FinvizScreens;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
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
 * figures, the analysts' target against the price, who holds it already and the holdings it moves with. It reads only
 * the database; the old page's scan is {@link RecommendationsReadService}'s.
 */
@Service
public class RecommendationListsReadService {

    private final StockListsDownloadRepository downloadRepository;
    private final ListedStockRepository listedStockRepository;
    private final OpenHoldingsBesideTheStocks openHoldingsBesideTheStocks;
    private final DailyCloseRepository dailyCloseRepository;
    private final StockAnalysisRepository stockAnalysisRepository;
    private final FinvizScreens finvizScreens;

    public RecommendationListsReadService(StockListsDownloadRepository downloadRepository,
                                          ListedStockRepository listedStockRepository,
                                          OpenHoldingsBesideTheStocks openHoldingsBesideTheStocks,
                                          DailyCloseRepository dailyCloseRepository,
                                          StockAnalysisRepository stockAnalysisRepository,
                                          FinvizScreens finvizScreens) {
        this.downloadRepository = downloadRepository;
        this.listedStockRepository = listedStockRepository;
        this.openHoldingsBesideTheStocks = openHoldingsBesideTheStocks;
        this.dailyCloseRepository = dailyCloseRepository;
        this.stockAnalysisRepository = stockAnalysisRepository;
        this.finvizScreens = finvizScreens;
    }

    /**
     * The latest download's lists; before the first one, no list — an answer, not an error: the page then says that
     * Finviz is not connected, or that the lists come with the next sync. Built inside the transaction: with
     * {@code open-in-view=false} that is the only place where the download's stocks and the holdings' trades can be read.
     */
    @Transactional(readOnly = true)
    public RecommendationListsResponse currentLists() {
        boolean finvizConnected = finvizScreens.isConnected();
        return downloadRepository.findFirstByOrderByDownloadedAtDesc()
                .map(download -> responseOf(download, finvizConnected))
                .orElse(new RecommendationListsResponse(finvizConnected, null, List.of(),
                        RecommendationListPicker.MOST_RECOMMENDATIONS_IN_A_LIST));
    }

    private RecommendationListsResponse responseOf(StockListsDownloadEntity download, boolean finvizConnected) {
        List<HoldingEntity> openHoldings = openHoldingsBesideTheStocks.openHoldings();
        Map<Integer, List<Long>> investorIdsHoldingEachContract =
                openHoldingsBesideTheStocks.investorIdsHoldingEachContract(openHoldings);
        DailyClosesWithSpy dailyCloses = dailyClosesWithSpyOf(download.listedStocks(), openHoldings);
        Map<String, List<RecommendationList>> listsOfEachSymbol = listsOfEachSymbol(download.listedStocks());
        Map<String, StockAnalysisEntity> latestAnalysisOfEachSymbol =
                latestAnalysisOfEachSymbol(download.listedStocks());
        // the day the timing note and the report date count from: the download's, not the clock's
        LocalDate downloadDay = LocalDate.ofInstant(download.downloadedAt(), ZoneId.systemDefault());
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
                                    .map(listedStock -> listedStockResponseOf(listedStock, download, downloadDay,
                                            openHoldings, investorIdsHoldingEachContract, dailyCloses,
                                            listsOfEachSymbol, latestAnalysisOfEachSymbol.get(listedStock.symbol()),
                                            picker))
                                    .toList());
                })
                .toList();
        return new RecommendationListsResponse(finvizConnected, download.downloadedAt(), lists,
                RecommendationListPicker.MOST_RECOMMENDATIONS_IN_A_LIST);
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

    /** The stored closes of every listed stock whose contract TWS found, of every open holding, and SPY's. */
    private DailyClosesWithSpy dailyClosesWithSpyOf(List<ListedStockEntity> listedStocks,
                                                    List<HoldingEntity> openHoldings) {
        Set<Integer> conIds = new HashSet<>();
        listedStocks.stream()
                .map(ListedStockEntity::conId)
                .filter(Objects::nonNull)
                .forEach(conIds::add);
        openHoldings.forEach(holding -> conIds.add(holding.conId()));
        return dailyCloseRepository.dailyClosesWithSpy(conIds);
    }

    /**
     * The latest paid analysis of each of the download's symbols, from any download: each day's download stores its
     * stocks as new rows, and a stock keeps its analysis. Two queries: the analyses, then the rows they were made from,
     * for their symbols.
     */
    private Map<String, StockAnalysisEntity> latestAnalysisOfEachSymbol(List<ListedStockEntity> listedStocks) {
        Set<String> symbols = listedStocks.stream().map(ListedStockEntity::symbol).collect(Collectors.toSet());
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
     * @param investorIdsHoldingEachContract who holds some of each open holding, by its contract id
     * @param listsOfEachSymbol              the lists each symbol is in: "also in Value"
     * @param latestAnalysis                 {@code null} while the stock has never been analyzed
     * @param picker                         the stock's list's: its recommendation rule, checked on the stock
     */
    private ListedStockResponse listedStockResponseOf(ListedStockEntity listedStock,
                                                      StockListsDownloadEntity download, LocalDate downloadDay,
                                                      List<HoldingEntity> openHoldings,
                                                      Map<Integer, List<Long>> investorIdsHoldingEachContract,
                                                      DailyClosesWithSpy dailyCloses,
                                                      Map<String, List<RecommendationList>> listsOfEachSymbol,
                                                      StockAnalysisEntity latestAnalysis,
                                                      RecommendationListPicker picker) {
        Integer conId = listedStock.conId();
        Momentum momentum = conId == null ? null : dailyCloses.momentumOf(conId);
        ScreenedStock figures = listedStock.figures();
        // as the analysis was told it: IB's last close once its closes are read, the screen's price before
        Double priceOfTheStock = momentum == null ? figures.price() : momentum.lastClose();
        RiskSignsCalculator riskSigns = new RiskSignsCalculator(companyFiguresOf(figures, download, downloadDay),
                momentum);
        return new ListedStockResponse(
                listedStock.id(),
                conId,
                figures,
                new UpsideToTheAnalystsTarget(figures.price(), figures.analystTargetPrice()).percent(),
                listedStock.placeAmongTheRecommendations(),
                otherListsOf(listedStock, listsOfEachSymbol),
                conId == null ? List.of() : investorIdsHoldingEachContract.getOrDefault(conId, List.of()),
                momentum == null ? null : new MomentumResponse(momentum),
                new CompanyInfoResponse(riskSigns, download.downloadedAt(), downloadDay),
                conId == null ? List.of()
                        : openHoldingsBesideTheStocks.correlationsWithHoldings(conId, openHoldings, dailyCloses),
                analysisResponseOf(latestAnalysis, priceOfTheStock),
                picker.checksOf(figures));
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
     * decision 12), and the screen's report date only from the download's day on — before it, it is the latest report,
     * not the next (session 0). Not asked of Finnhub: two calls a stock, for every stock of three lists.
     */
    private Stock companyFiguresOf(ScreenedStock figures, StockListsDownloadEntity download, LocalDate downloadDay) {
        CompanyFacts companyFacts = new CompanyFacts(figures.salesGrowthQuarterOverQuarterPercent(),
                figures.netProfitMarginPercent(), figures.debtToEquity(), figures.pe());
        EarningsDate reportDate = figures.latestOrNextEarningsDate();
        EarningsDate nextEarningsDate =
                reportDate != null && !reportDate.date().isBefore(downloadDay) ? reportDate : null;
        return new Stock(figures.symbol(), nextEarningsDate, companyFacts, download.source());
    }

    /** The lists the stock is in besides this one, in their order: empty for a stock of one list. */
    private List<RecommendationList> otherListsOf(ListedStockEntity listedStock,
                                                  Map<String, List<RecommendationList>> listsOfEachSymbol) {
        return listsOfEachSymbol.getOrDefault(listedStock.symbol(), List.of()).stream()
                .filter(recommendationList -> recommendationList != listedStock.recommendationList())
                .toList();
    }
}
