package portfolioboss.db.followedstocks;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.sources.EarningsDate;

import java.time.Instant;

/**
 * One row of the {@code followed_stock} table: a stock the user follows, marked with a star on the Recommendations page
 * (RECOMMENDATIONS_FINVIZ_TODO.md, session 5). Kept by its symbol, not by a download's row: the lists change every
 * trading day, and the star stays when the stock leaves them. Written when the star is pressed; afterwards its contract,
 * once TWS finds it, and once a trading day its latest figures and next report.
 *
 * <p>{@code @JdbcTypeCode(SqlTypes.JSON)} has Hibernate store {@code figures} and {@code nextEarningsDate} as JSON in
 * their {@code JSONB} columns and read them back into the records, as in {@code ListedStockEntity}.
 */
@Entity
@Table(name = "followed_stock")
public class FollowedStockEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String symbol;
    private Integer conId;
    private Instant followedAt;
    private Double priceAtTheStar;

    @JdbcTypeCode(SqlTypes.JSON)
    private ScreenedStock figures;

    private Instant figuresDownloadedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    private EarningsDate nextEarningsDate;

    private Instant refreshedAt;

    /** Required by JPA, which creates entities by reflection. */
    protected FollowedStockEntity() {
    }

    /**
     * The star pressed on a stock of the lists.
     *
     * @param conId               its IB contract; {@code null} while TWS hasn't found the symbol
     * @param figures             its row of the download the star was pressed on
     * @param figuresDownloadedAt when that download came
     * @param priceAtTheStar      IB's last close once its closes were read, the screen's price before; {@code null} when
     *                            it had none
     */
    public FollowedStockEntity(String symbol, Integer conId, ScreenedStock figures, Instant figuresDownloadedAt,
                               Double priceAtTheStar, Instant followedAt) {
        this.symbol = symbol;
        this.conId = conId;
        this.followedAt = followedAt;
        this.priceAtTheStar = priceAtTheStar;
        this.figures = figures;
        this.figuresDownloadedAt = figuresDownloadedAt;
    }

    public Long id() {
        return id;
    }

    /** As IB writes it: "BRK B". */
    public String symbol() {
        return symbol;
    }

    /** {@code null} while TWS hasn't found the symbol's contract. */
    public Integer conId() {
        return conId;
    }

    public Instant followedAt() {
        return followedAt;
    }

    /** {@code null} when the stock had no price when the star was pressed. */
    public Double priceAtTheStar() {
        return priceAtTheStar;
    }

    /** The latest row of the stock from the source: the lists' download's while it is in them, its own after. */
    public ScreenedStock figures() {
        return figures;
    }

    public Instant figuresDownloadedAt() {
        return figuresDownloadedAt;
    }

    /** {@code null} when no next report is known. */
    public EarningsDate nextEarningsDate() {
        return nextEarningsDate;
    }

    /** {@code null} before the first refresh. */
    public Instant refreshedAt() {
        return refreshedAt;
    }

    /** TWS found the symbol's contract. */
    public void changeConId(int conId) {
        this.conId = conId;
    }

    /** A newer row of the stock from the source. */
    public void changeFigures(ScreenedStock figures, Instant downloadedAt) {
        this.figures = figures;
        this.figuresDownloadedAt = downloadedAt;
    }

    /** The day's refresh is done: the next report it found — {@code null} for none —, and when. */
    public void markRefreshed(EarningsDate nextEarningsDate, Instant refreshedAt) {
        this.nextEarningsDate = nextEarningsDate;
        this.refreshedAt = refreshedAt;
    }
}
