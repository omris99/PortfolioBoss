package portfolioboss.db.recommendationlists;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.ScreenedStock;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One row of the {@code stock_lists_download} table: one download of the Recommendations page's three lists
 * (RECOMMENDATIONS_FINVIZ_TODO.md, session 2), saved together with its stocks ({@code cascade = PERSIST}). Every download
 * is kept; afterwards only when its stocks' daily closes were last read changes.
 */
@Entity
@Table(name = "stock_lists_download")
public class StockListsDownloadEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String source;
    private Instant downloadedAt;
    private Instant closesReadAt;

    /**
     * By the list's name — {@code {"SLOW_GROWTH": 453, …}}: a JSON object's keys are text, so the enum's name, read
     * through {@link #stockCountInTheScreen}.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Integer> stockCountInEachScreen;

    @OneToMany(mappedBy = "download", cascade = CascadeType.PERSIST)
    @OrderBy("id")
    private List<ListedStockEntity> listedStocks = new ArrayList<>();

    /** Required by JPA, which creates entities by reflection. */
    protected StockListsDownloadEntity() {
    }

    /**
     * Every list's first stocks, saved in the order given — the list's own; the app sorts each list again when it reads
     * it (decision 13) —, each recommended one with its place.
     *
     * @param source                      the source's name, as the screens show it: "Finviz"
     * @param firstStocksOfEachList       each list's stocks as it keeps them: its first 40 after the sort
     * @param recommendedStocksOfEachList each list's recommendations, the first first: some of its first stocks
     * @param stockCountInEachScreen      how many stocks each screen passed before the list was cut to 40
     * @param knownConIdBySymbol          the IB contracts earlier downloads found, by symbol: a stock of one of them gets
     *                                    its contract at once, without asking TWS again
     */
    public StockListsDownloadEntity(String source, Instant downloadedAt,
                                    Map<RecommendationList, List<ScreenedStock>> firstStocksOfEachList,
                                    Map<RecommendationList, List<ScreenedStock>> recommendedStocksOfEachList,
                                    Map<RecommendationList, Integer> stockCountInEachScreen,
                                    Map<String, Integer> knownConIdBySymbol) {
        this.source = source;
        this.downloadedAt = downloadedAt;
        this.stockCountInEachScreen = new HashMap<>();
        stockCountInEachScreen.forEach((recommendationList, stockCount) ->
                this.stockCountInEachScreen.put(recommendationList.name(), stockCount));
        firstStocksOfEachList.forEach((recommendationList, stocks) -> {
            List<ScreenedStock> recommendedStocks =
                    recommendedStocksOfEachList.getOrDefault(recommendationList, List.of());
            stocks.forEach(stock -> listedStocks.add(new ListedStockEntity(this, recommendationList, stock,
                    knownConIdBySymbol.get(stock.symbol()), placeAmongTheRecommendationsOf(stock, recommendedStocks))));
        });
    }

    /** 1 for the list's first recommendation; {@code null} for a stock not recommended. */
    private Integer placeAmongTheRecommendationsOf(ScreenedStock stock, List<ScreenedStock> recommendedStocks) {
        int index = recommendedStocks.indexOf(stock);
        return index < 0 ? null : index + 1;
    }

    public Long id() {
        return id;
    }

    public String source() {
        return source;
    }

    public Instant downloadedAt() {
        return downloadedAt;
    }

    /**
     * How many stocks the list's screen passed before the list was cut to 40 ("40 of 453"); {@code null} for a download
     * stored before the count was.
     */
    public Integer stockCountInTheScreen(RecommendationList recommendationList) {
        return stockCountInEachScreen == null ? null : stockCountInEachScreen.get(recommendationList.name());
    }

    /** {@code null} until the closes of the download's stocks are read for the first time. */
    public Instant closesReadAt() {
        return closesReadAt;
    }

    /** Every list's stocks, in the order they were saved: the lists one after another, each in the source's order. */
    public List<ListedStockEntity> listedStocks() {
        return listedStocks;
    }

    /** The daily closes of the download's stocks were read from IB at {@code readAt}. */
    public void markClosesRead(Instant readAt) {
        this.closesReadAt = readAt;
    }
}
