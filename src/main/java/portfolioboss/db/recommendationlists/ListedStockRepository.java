package portfolioboss.db.recommendationlists;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public interface ListedStockRepository extends JpaRepository<ListedStockEntity, Long> {

    /** Every row of these symbols whose IB contract was found, in any download. */
    List<ListedStockEntity> findBySymbolInAndConIdIsNotNull(Collection<String> symbols);

    /** Every row of these symbols, in any download. */
    List<ListedStockEntity> findBySymbolIn(Collection<String> symbols);

    /** The rows of these symbols in one download — a stock in two lists has two. */
    List<ListedStockEntity> findByDownloadIdAndSymbolIn(Long downloadId, Collection<String> symbols);

    /**
     * The latest row of each of these symbols, from any download: a followed stock that left the lists keeps the row of
     * the last download it was in — its paid analysis is asked for by it. Empty for no symbol, without a query.
     */
    default Map<String, ListedStockEntity> latestRowBySymbol(Collection<String> symbols) {
        if (symbols.isEmpty()) {
            return Map.of();
        }
        Map<String, ListedStockEntity> latestRowBySymbol = new HashMap<>();
        findBySymbolIn(symbols).stream()
                .sorted((first, second) -> Long.compare(first.id(), second.id()))
                .forEach(listedStock -> latestRowBySymbol.put(listedStock.symbol(), listedStock));
        return latestRowBySymbol;
    }

    /**
     * The IB contract found for each of these symbols in an earlier download — the latest, should a symbol ever have been
     * found as two contracts. Empty for no symbol, without a query.
     */
    default Map<String, Integer> knownConIdBySymbol(Collection<String> symbols) {
        if (symbols.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> conIdBySymbol = new HashMap<>();
        findBySymbolInAndConIdIsNotNull(symbols).stream()
                .sorted((first, second) -> Long.compare(first.id(), second.id()))
                .forEach(listedStock -> conIdBySymbol.put(listedStock.symbol(), listedStock.conId()));
        return conIdBySymbol;
    }
}
