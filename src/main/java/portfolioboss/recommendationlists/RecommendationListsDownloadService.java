package portfolioboss.recommendationlists;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import portfolioboss.calculation.recommendations.RecommendationListPicker;
import portfolioboss.calculation.recommendations.RecommendationListSorter;
import portfolioboss.calculation.recommendations.TradingDaySchedule;
import portfolioboss.db.recommendationlists.ListedStockEntity;
import portfolioboss.db.recommendationlists.ListedStockRepository;
import portfolioboss.db.recommendationlists.StockListsDownloadEntity;
import portfolioboss.db.recommendationlists.StockListsDownloadRepository;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.sources.finviz.FinvizClient;
import portfolioboss.sources.finviz.FinvizScreens;
import portfolioboss.sources.finviz.FinvizStock;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The Recommendations page's three lists (RECOMMENDATIONS_FINVIZ_TODO.md, session 2), for the sync: downloaded from
 * Finviz once a trading day, each Finviz row translated into the app's {@link ScreenedStock} — the rest of the app never
 * sees Finviz's record (decision 4) —, each list sorted and cut to its first 40 with its recommendations (session 3), and
 * stored with the IB contracts already known for their symbols; then what IB is asked for — on every sync the contracts
 * not found yet, once a trading day the daily closes —, and what it found. While
 * Finviz is off nothing is downloaded, and the closes of the lists stored before are still read (decision 10).
 *
 * <p>Not {@code @Transactional} as a whole: no database connection waits on Finviz. Each store is a transaction of its
 * own.
 */
@Service
public class RecommendationListsDownloadService {

    /** A time in the console, in the local time zone: "26.11 23:05". */
    private static final DateTimeFormatter CONSOLE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(ZoneId.systemDefault());

    private final FinvizScreens finvizScreens;
    private final StockListsDownloadRepository downloadRepository;
    private final ListedStockRepository listedStockRepository;

    public RecommendationListsDownloadService(FinvizScreens finvizScreens,
                                              StockListsDownloadRepository downloadRepository,
                                              ListedStockRepository listedStockRepository) {
        this.finvizScreens = finvizScreens;
        this.downloadRepository = downloadRepository;
        this.listedStockRepository = listedStockRepository;
    }

    /**
     * The three lists from Finviz, once a trading day: not while Finviz is off — its startup line says so —, and not when
     * the latest download came after the latest US market close ({@link TradingDaySchedule}). The three are
     * stored together or not at all: a download is the lists of one moment. Never throws: a failure is printed, nothing
     * is stored, and the next sync tries again.
     */
    public void downloadWhenDue(Instant now) {
        if (!finvizScreens.isConnected()) {
            return;
        }
        Instant lastDownloadedAt = downloadRepository.findFirstByOrderByDownloadedAtDesc()
                .map(StockListsDownloadEntity::downloadedAt)
                .orElse(null);
        if (!new TradingDaySchedule(lastDownloadedAt, now).isDue()) {
            System.out.println("[recommendationlists] Finviz skipped: the lists were downloaded at "
                    + CONSOLE_TIME_FORMAT.format(lastDownloadedAt) + ", after the latest US market close");
            return;
        }
        try {
            Map<RecommendationList, List<ScreenedStock>> stocksOfEachScreen =
                    downloadEveryList(LocalDate.ofInstant(now, ZoneId.systemDefault()));
            storeTheDownload(stocksOfEachScreen, now);
        } catch (RuntimeException e) {
            System.err.println("[recommendationlists error] the lists were not downloaded from Finviz: "
                    + e.getMessage());
        }
    }

    /**
     * What IB is asked for in this sync: the latest download's symbols without a contract — on every sync, so that a
     * symbol IB didn't answer for in time is asked again at once, not a trading day later (2026-12-01: the value list
     * had none until the next sync asked) —, and its contracts' daily closes — once a trading day, after the latest US
     * market close, whether or not Finviz is connected.
     */
    @Transactional(readOnly = true)
    public ListedStocksToRead listedStocksToRead(Instant now) {
        Optional<StockListsDownloadEntity> latestDownload = downloadRepository.findFirstByOrderByDownloadedAtDesc();
        if (latestDownload.isEmpty()) {
            return ListedStocksToRead.NOTHING;
        }
        List<ListedStockEntity> listedStocks = latestDownload.get().listedStocks();
        List<String> symbolsToFind = symbolsWithoutAContract(listedStocks);
        boolean closesAreDue = new TradingDaySchedule(latestDownload.get().closesReadAt(), now).isDue();
        if (symbolsToFind.isEmpty() && !closesAreDue) {
            return ListedStocksToRead.NOTHING;
        }
        List<Integer> conIdsToReadClosesOf = closesAreDue ? contractsKnown(listedStocks) : List.of();
        return new ListedStocksToRead(latestDownload.get().id(), symbolsToFind, conIdsToReadClosesOf, closesAreDue);
    }

    /** The symbols IB hasn't found a contract for yet, each once — a stock in two lists is one symbol. */
    private List<String> symbolsWithoutAContract(List<ListedStockEntity> listedStocks) {
        return listedStocks.stream()
                .filter(listedStock -> listedStock.conId() == null)
                .map(ListedStockEntity::symbol)
                .distinct()
                .toList();
    }

    /** The contracts already found, by this download or an earlier one, each once. */
    private List<Integer> contractsKnown(List<ListedStockEntity> listedStocks) {
        return listedStocks.stream()
                .map(ListedStockEntity::conId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    /**
     * After a sync that read them: the contracts TWS found for the download's symbols, and — when the reading read the
     * closes of every stock — when they were read: the next such reading is after the next US market close. A symbol not
     * found stays without a contract, and is asked for again on the next sync. Nothing for
     * {@link ListedStocksToRead#NOTHING}.
     *
     * @param readAt the sync's time, the one {@link #listedStocksToRead} is next asked against
     */
    @Transactional
    public void storeContractsFound(ListedStocksToRead listedStocksRead, Map<String, Integer> conIdsFoundBySymbol,
                                    Instant readAt) {
        if (listedStocksRead.isNothing()) {
            return;
        }
        StockListsDownloadEntity download = downloadRepository.findById(listedStocksRead.downloadId()).orElseThrow();
        download.listedStocks().stream()
                .filter(listedStock -> listedStock.conId() == null)
                .filter(listedStock -> conIdsFoundBySymbol.containsKey(listedStock.symbol()))
                .forEach(listedStock -> listedStock.changeConId(conIdsFoundBySymbol.get(listedStock.symbol())));
        if (listedStocksRead.readsTheClosesOfEveryStock()) {
            download.markClosesRead(readAt);
        }
        // Hibernate writes the changes at commit
    }

    /** Every list in the order of {@link RecommendationList}; a list that fails fails the download. */
    private Map<RecommendationList, List<ScreenedStock>> downloadEveryList(LocalDate today) {
        Map<RecommendationList, List<ScreenedStock>> stocksByList = new EnumMap<>(RecommendationList.class);
        for (RecommendationList list : RecommendationList.values()) {
            stocksByList.put(list,
                    screenedStocksOf(finvizScreens.stocksOf(new FinvizScreenOfTheList(list).finvizScreen(), today)));
        }
        return stocksByList;
    }

    /**
     * Each list sorted by the user's rules and cut to its first 40 — only those are stored (the user's choice,
     * 29.11.2026) —, with its recommendations, picked now so that the measurement has what was recommended that day, and
     * how many stocks its screen passed.
     */
    private void storeTheDownload(Map<RecommendationList, List<ScreenedStock>> stocksOfEachScreen,
                                  Instant downloadedAt) {
        Map<RecommendationList, List<ScreenedStock>> firstStocksOfEachList = new EnumMap<>(RecommendationList.class);
        Map<RecommendationList, List<ScreenedStock>> recommendedStocksOfEachList =
                new EnumMap<>(RecommendationList.class);
        Map<RecommendationList, Integer> stockCountInEachScreen = new EnumMap<>(RecommendationList.class);
        stocksOfEachScreen.forEach((list, stocksOfTheScreen) -> {
            List<ScreenedStock> firstStocks = new RecommendationListSorter(list, stocksOfTheScreen).firstStocksOfTheList();
            firstStocksOfEachList.put(list, firstStocks);
            recommendedStocksOfEachList.put(list, new RecommendationListPicker(list, firstStocks).recommendedStocks());
            stockCountInEachScreen.put(list, stocksOfTheScreen.size());
        });
        Set<String> symbols = firstStocksOfEachList.values().stream()
                .flatMap(List::stream)
                .map(ScreenedStock::symbol)
                .collect(Collectors.toSet());
        downloadRepository.save(new StockListsDownloadEntity(FinvizClient.SOURCE_NAME, downloadedAt,
                firstStocksOfEachList, recommendedStocksOfEachList, stockCountInEachScreen,
                listedStockRepository.knownConIdBySymbol(symbols)));
        printTheLists(firstStocksOfEachList, stockCountInEachScreen);
        printTheRecommendations(recommendedStocksOfEachList);
    }

    /** "[recommendationlists] Finviz: fast growth 40 of 40, slow growth 40 of 453, value 34 of 247 stocks". */
    private void printTheLists(Map<RecommendationList, List<ScreenedStock>> firstStocksOfEachList,
                               Map<RecommendationList, Integer> stockCountInEachScreen) {
        String counts = firstStocksOfEachList.entrySet().stream()
                .map(listAndStocks -> listAndStocks.getKey().inWords() + " " + listAndStocks.getValue().size()
                        + " of " + stockCountInEachScreen.get(listAndStocks.getKey()))
                .collect(Collectors.joining(", "));
        System.out.println("[recommendationlists] Finviz: " + counts + " stocks");
    }

    /** "[recommendationlists] recommended: fast growth FENC, DCTH, DDOG · slow growth none · value VICI". */
    private void printTheRecommendations(Map<RecommendationList, List<ScreenedStock>> recommendedStocksOfEachList) {
        String recommendations = recommendedStocksOfEachList.entrySet().stream()
                .map(listAndStocks -> listAndStocks.getKey().inWords() + " " + (listAndStocks.getValue().isEmpty()
                        ? "none"
                        : listAndStocks.getValue().stream().map(ScreenedStock::symbol)
                        .collect(Collectors.joining(", "))))
                .collect(Collectors.joining(" · "));
        System.out.println("[recommendationlists] recommended: " + recommendations);
    }

    /** In Finviz's order; a symbol Finviz sends twice is kept once, as it first came. */
    private List<ScreenedStock> screenedStocksOf(List<FinvizStock> finvizStocks) {
        Map<String, ScreenedStock> stocksBySymbol = new LinkedHashMap<>();
        finvizStocks.forEach(finvizStock -> stocksBySymbol.putIfAbsent(ibSymbolOf(finvizStock.symbol()),
                screenedStockOf(finvizStock)));
        return List.copyOf(stocksBySymbol.values());
    }

    /** Finviz's row as the app keeps it: the same figures, the symbol as IB writes it. */
    private ScreenedStock screenedStockOf(FinvizStock finvizStock) {
        return new ScreenedStock(ibSymbolOf(finvizStock.symbol()), finvizStock.companyName(), finvizStock.sector(),
                finvizStock.industry(), finvizStock.country(), finvizStock.marketCapMillions(), finvizStock.price(),
                finvizStock.pe(), finvizStock.forwardPe(), finvizStock.peg(), finvizStock.priceToSales(),
                finvizStock.priceToBook(), finvizStock.priceToFreeCashFlow(),
                finvizStock.epsGrowthPast5YearsPercent(), finvizStock.salesGrowthPast5YearsPercent(),
                finvizStock.salesGrowthQuarterOverQuarterPercent(), finvizStock.grossMarginPercent(),
                finvizStock.operatingMarginPercent(), finvizStock.netProfitMarginPercent(), finvizStock.debtToEquity(),
                finvizStock.latestOrNextEarningsDate(), finvizStock.analystTargetPrice(),
                finvizStock.analystRecommendation());
    }

    /** Finviz writes a share class with a "-" where IB writes a space: "BRK-B", "BRK B". */
    private String ibSymbolOf(String finvizSymbol) {
        return finvizSymbol.replace('-', ' ');
    }
}
