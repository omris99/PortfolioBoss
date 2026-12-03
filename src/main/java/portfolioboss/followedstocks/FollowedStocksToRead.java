package portfolioboss.followedstocks;

import java.util.List;

/**
 * What a sync asks IB for, for the followed stocks (RECOMMENDATIONS_FINVIZ_TODO.md, session 5) — as for a holding, on
 * every sync: the symbols whose contracts haven't been found yet, and for the contracts known their daily closes and the
 * analysts' targets in their Dow Jones headlines. A symbol found gets its closes in the same sync: the reading reads the
 * closes of every contract it finds.
 *
 * @param symbolsToFind as IB writes them: "BRK B"
 * @param conIdsToRead  the contracts found before: their closes and their analysts' targets are read
 */
public record FollowedStocksToRead(List<String> symbolsToFind, List<Integer> conIdsToRead) {
}
