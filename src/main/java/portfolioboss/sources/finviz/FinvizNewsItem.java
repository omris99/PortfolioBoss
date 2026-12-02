package portfolioboss.sources.finviz;

import java.time.LocalDateTime;

/**
 * One headline of Finviz's news export of a stock (RECOMMENDATIONS_FINVIZ_TODO.md, session 4), as Finviz wrote it.
 * Finviz gives no text of the article: the headline and the address are all there is.
 *
 * @param symbol                 the stock, as Finviz writes it ("BRK-B")
 * @param publisher              who published it, Finviz's "Source" ("GlobeNewswire")
 * @param publishedAtNewYorkTime when, in New York's time, as Finviz writes it
 * @param url                    the article: on the publisher's site, or a page of Finviz's own
 */
record FinvizNewsItem(String symbol, String title, String publisher, LocalDateTime publishedAtNewYorkTime, String url) {
}
