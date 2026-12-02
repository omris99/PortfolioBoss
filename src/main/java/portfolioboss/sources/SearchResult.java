package portfolioboss.sources;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.regex.Pattern;

/**
 * One result a source of web text gives about a stock: a page a search found (Tavily's), or a headline of a news feed
 * (Finviz's, RECOMMENDATIONS_FINVIZ_TODO.md, session 4) — read straight from Tavily's JSON, so the names are Tavily's.
 * Untrusted text from the web: it goes to Claude only as data (AI_ANALYSIS_TODO.md, decision 13). Stored as JSON with
 * each analysis ({@code stock_analysis.search_results}), so a component may be added, never renamed.
 *
 * @param publishedDate as the source writes it; {@code null} when it doesn't know
 * @param content       the parts of the page that match the search, not the whole page (decision 3); {@code null} when
 *                      the source gives only the headline, as Finviz's news does
 * @param publisher     who published it ("GlobeNewswire"); {@code null} when the source doesn't say, as Tavily doesn't
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SearchResult(
        String title,
        String url,
        @JsonProperty("published_date") String publishedDate,
        String content,
        String publisher) {

    /**
     * The symbol as a whole word in any case, in the title or the text: "AEVA", "$AEVA" and "Aeva Technologies" count,
     * "AEVAX" doesn't.
     */
    public boolean mentions(String symbol) {
        Pattern wholeWord = Pattern.compile("\\b" + Pattern.quote(symbol) + "\\b", Pattern.CASE_INSENSITIVE);
        return containsWord(title, wholeWord) || containsWord(content, wholeWord);
    }

    private boolean containsWord(String text, Pattern wholeWord) {
        return text != null && wholeWord.matcher(text).find();
    }
}
