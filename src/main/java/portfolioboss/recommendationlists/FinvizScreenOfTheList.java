package portfolioboss.recommendationlists;

import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.sources.finviz.FinvizScreen;

/**
 * Which Finviz screen each of the Recommendations lists is (RECOMMENDATIONS_FINVIZ_TODO.md, decision 12): for the
 * download, which asks Finviz for it, and for the page, which shows its filters in words (session 3ג). Here, not in
 * {@code sources.finviz}, since Finviz knows nothing of the app's lists.
 *
 * @param recommendationList the list
 */
public record FinvizScreenOfTheList(RecommendationList recommendationList) {

    /** A new list without a screen doesn't compile. */
    public FinvizScreen finvizScreen() {
        return switch (recommendationList) {
            case FAST_GROWTH -> FinvizScreen.FAST_GROWTH;
            case SLOW_GROWTH -> FinvizScreen.SLOW_GROWTH;
            case VALUE -> FinvizScreen.VALUE;
        };
    }
}
