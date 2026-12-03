package portfolioboss.followedstocks;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import portfolioboss.calculation.recommendations.TradingDaySchedule;
import portfolioboss.db.followedstocks.FollowedStockEntity;
import portfolioboss.db.followedstocks.FollowedStockRepository;
import portfolioboss.db.recommendationlists.ListedStockEntity;
import portfolioboss.db.recommendationlists.ListedStockRepository;
import portfolioboss.db.recommendationlists.StockListsDownloadEntity;
import portfolioboss.db.recommendationlists.StockListsDownloadRepository;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.recommendationlists.ScreenedStockFromFinviz;
import portfolioboss.sources.EarningsDate;
import portfolioboss.sources.Stock;
import portfolioboss.sources.finnhub.NextEarningsDateFromFinnhub;
import portfolioboss.sources.finviz.FinvizClient;
import portfolioboss.sources.finviz.FinvizScreens;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The followed stocks' part of a sync (RECOMMENDATIONS_FINVIZ_TODO.md, session 5) — a followed stock is kept up to date
 * like a holding, whether or not it is still in the lists: once a trading day, before TWS, its latest row of figures and
 * its next report; on every sync, what IB is asked for it — its contract until found, its closes and its Dow Jones
 * targets —, and the contracts found.
 *
 * <p>The refresh is not {@code @Transactional}: no database connection waits on Finviz or Finnhub. Its rows are read,
 * changed and saved back by the repository's own transactions.
 */
@Service
public class FollowedStocksSyncService {

    private final FollowedStockRepository followedStockRepository;
    private final StockListsDownloadRepository downloadRepository;
    private final ListedStockRepository listedStockRepository;
    private final FinvizScreens finvizScreens;
    private final NextEarningsDateFromFinnhub nextEarningsDateFromFinnhub;

    public FollowedStocksSyncService(FollowedStockRepository followedStockRepository,
                                     StockListsDownloadRepository downloadRepository,
                                     ListedStockRepository listedStockRepository, FinvizScreens finvizScreens,
                                     NextEarningsDateFromFinnhub nextEarningsDateFromFinnhub) {
        this.followedStockRepository = followedStockRepository;
        this.downloadRepository = downloadRepository;
        this.listedStockRepository = listedStockRepository;
        this.finvizScreens = finvizScreens;
        this.nextEarningsDateFromFinnhub = nextEarningsDateFromFinnhub;
    }

    /**
     * Once a trading day — a stock refreshed after the latest US market close is not ({@link TradingDaySchedule}) —,
     * after the lists' download: each followed stock's latest row of figures — the day's download's while it is in the
     * lists, without asking Finviz again; one request to Finviz for all those that left them — and its next report,
     * Finnhub's. Never throws: when Finviz fails, it is printed, nothing is stored, and the next sync tries again.
     */
    public void refreshWhenDue(Instant now) {
        List<FollowedStockEntity> stocksDue = followedStockRepository.findAll().stream()
                .filter(followedStock -> new TradingDaySchedule(followedStock.refreshedAt(), now).isDue())
                .toList();
        if (stocksDue.isEmpty()) {
            return;
        }
        LocalDate today = LocalDate.ofInstant(now, ZoneId.systemDefault());
        List<FollowedStockEntity> stocksOutOfTheLists = takeTheRowsOfTheLatestDownload(stocksDue);
        try {
            takeTheRowsFromFinviz(stocksOutOfTheLists, today, now);
        } catch (RuntimeException e) {
            System.err.println("[followedstocks error] Finviz could not give the rows of the followed stocks that left "
                    + "the lists: " + e.getMessage());
            return;
        }
        Map<String, EarningsDate> finnhubNextEarningsDateBySymbol = finnhubNextEarningsDatesOf(stocksDue, today);
        stocksDue.forEach(followedStock -> followedStock.markRefreshed(
                nextEarningsDateOf(followedStock, finnhubNextEarningsDateBySymbol.get(followedStock.symbol()), today),
                now));
        followedStockRepository.saveAll(stocksDue);
        System.out.printf("[followedstocks] refreshed %d followed stocks (%d out of the lists)%n", stocksDue.size(),
                stocksOutOfTheLists.size());
    }

    /** On every sync: the symbols without a contract, and the contracts known — their closes and targets. */
    @Transactional(readOnly = true)
    public FollowedStocksToRead followedStocksToRead() {
        List<FollowedStockEntity> followedStocks = followedStockRepository.findAll();
        List<String> symbolsToFind = followedStocks.stream()
                .filter(followedStock -> followedStock.conId() == null)
                .map(FollowedStockEntity::symbol)
                .toList();
        List<Integer> conIdsToRead = followedStocks.stream()
                .map(FollowedStockEntity::conId)
                .filter(Objects::nonNull)
                .toList();
        return new FollowedStocksToRead(symbolsToFind, conIdsToRead);
    }

    /** After a sync: the contracts TWS found for the followed stocks' symbols. A symbol not found is asked again. */
    @Transactional
    public void storeContractsFound(Map<String, Integer> conIdsFoundBySymbol) {
        followedStockRepository.findAll().stream()
                .filter(followedStock -> followedStock.conId() == null)
                .filter(followedStock -> conIdsFoundBySymbol.containsKey(followedStock.symbol()))
                .forEach(followedStock -> followedStock.changeConId(conIdsFoundBySymbol.get(followedStock.symbol())));
        // Hibernate writes the changes at commit
    }

    /**
     * The stocks of the latest download take its row, when it is newer than theirs — no request.
     *
     * @return the stocks the latest download doesn't have: they left the lists
     */
    private List<FollowedStockEntity> takeTheRowsOfTheLatestDownload(List<FollowedStockEntity> stocksDue) {
        Optional<StockListsDownloadEntity> latestDownload = downloadRepository.findFirstByOrderByDownloadedAtDesc();
        if (latestDownload.isEmpty()) {
            return stocksDue;
        }
        Instant downloadedAt = latestDownload.get().downloadedAt();
        List<String> symbols = stocksDue.stream().map(FollowedStockEntity::symbol).toList();
        Map<String, ScreenedStock> figuresBySymbol =
                listedStockRepository.findByDownloadIdAndSymbolIn(latestDownload.get().id(), symbols).stream()
                        .collect(Collectors.toMap(ListedStockEntity::symbol, ListedStockEntity::figures,
                                (figuresOfOneList, figuresOfTheOther) -> figuresOfOneList));
        stocksDue.stream()
                .filter(followedStock -> figuresBySymbol.containsKey(followedStock.symbol()))
                .filter(followedStock -> downloadedAt.isAfter(followedStock.figuresDownloadedAt()))
                .forEach(followedStock -> followedStock.changeFigures(figuresBySymbol.get(followedStock.symbol()),
                        downloadedAt));
        return stocksDue.stream()
                .filter(followedStock -> !figuresBySymbol.containsKey(followedStock.symbol()))
                .toList();
    }

    /**
     * One request to Finviz for the stocks that left the lists. Nothing while Finviz is off: their last rows stay, with
     * their date. A stock Finviz doesn't know keeps its last row too.
     */
    private void takeTheRowsFromFinviz(List<FollowedStockEntity> stocksOutOfTheLists, LocalDate today,
                                       Instant downloadedAt) {
        if (stocksOutOfTheLists.isEmpty() || !finvizScreens.isConnected()) {
            return;
        }
        List<String> symbols = stocksOutOfTheLists.stream().map(FollowedStockEntity::symbol).toList();
        Map<String, ScreenedStock> figuresBySymbol = finvizScreens.stocksOf(symbols, today).stream()
                .map(ScreenedStockFromFinviz::new)
                .collect(Collectors.toMap(ScreenedStockFromFinviz::ibSymbol, ScreenedStockFromFinviz::screenedStock,
                        (firstRow, secondRow) -> firstRow));
        stocksOutOfTheLists.stream()
                .filter(followedStock -> figuresBySymbol.containsKey(followedStock.symbol()))
                .forEach(followedStock -> followedStock.changeFigures(figuresBySymbol.get(followedStock.symbol()),
                        downloadedAt));
    }

    /**
     * Finnhub's next report of each stock, as a holding's: Finviz's report date is the latest one until it shows the
     * next (session 0). Empty without Finnhub's key; a stock whose call failed is missing.
     */
    private Map<String, EarningsDate> finnhubNextEarningsDatesOf(List<FollowedStockEntity> stocksDue,
                                                                 LocalDate today) {
        Map<String, Stock> stocksBySymbol = stocksDue.stream()
                .collect(Collectors.toMap(FollowedStockEntity::symbol,
                        followedStock -> new Stock(followedStock.symbol(), null, null, FinvizClient.SOURCE_NAME),
                        (firstStock, secondStock) -> firstStock, LinkedHashMap::new));
        return nextEarningsDateFromFinnhub.addToStocksAnsweredByOtherSources(stocksBySymbol, today).values().stream()
                .filter(stock -> stock.nextEarningsDate() != null)
                .collect(Collectors.toMap(Stock::symbol, Stock::nextEarningsDate));
    }

    /** Finnhub's next report; without it, the row's report date while it is still ahead; else none. */
    private EarningsDate nextEarningsDateOf(FollowedStockEntity followedStock, EarningsDate finnhubNextEarningsDate,
                                            LocalDate today) {
        if (finnhubNextEarningsDate != null) {
            return finnhubNextEarningsDate;
        }
        EarningsDate reportDateOfTheRow = followedStock.figures().latestOrNextEarningsDate();
        return reportDateOfTheRow != null && !reportDateOfTheRow.date().isBefore(today) ? reportDateOfTheRow : null;
    }
}
