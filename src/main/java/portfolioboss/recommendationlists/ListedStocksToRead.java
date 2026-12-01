package portfolioboss.recommendationlists;

import java.util.List;

/**
 * What a sync asks IB for, for the Recommendations page's lists (RECOMMENDATIONS_FINVIZ_TODO.md, session 2): the symbols
 * of the latest download whose contracts haven't been found yet — on every sync, until IB finds them —, and, once a
 * trading day, the daily closes of the contracts already known. A symbol found gets its closes in the same sync: the
 * reading reads the closes of every contract it finds. {@link #NOTHING} before the first download, and when every symbol
 * has its contract and the closes were read after the latest US market close.
 *
 * @param downloadId                 the download the stocks belong to; {@code null} for nothing to read
 * @param symbolsToFind              as IB writes them: "BRK B"
 * @param conIdsToReadClosesOf       the contracts found before, by this download or an earlier one; empty when their
 *                                   closes were read after the latest US market close
 * @param readsTheClosesOfEveryStock the closes of every stock are due, once a trading day: when this reading is stored,
 *                                   the download notes that they were read
 */
public record ListedStocksToRead(Long downloadId, List<String> symbolsToFind, List<Integer> conIdsToReadClosesOf,
                                 boolean readsTheClosesOfEveryStock) {

    public static final ListedStocksToRead NOTHING = new ListedStocksToRead(null, List.of(), List.of(), false);

    public boolean isNothing() {
        return downloadId == null;
    }
}
