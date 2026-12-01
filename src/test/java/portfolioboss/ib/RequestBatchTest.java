package portfolioboss.ib;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link RequestBatch#awaitWhileIbKeepsAnswering}: made-up contract-details requests, ended by a thread of the test one
 * after another, as IB's answers end them on the reader thread. The times are short, with room around them: the tests
 * check which of the wait's three ends ended it.
 */
class RequestBatchTest {

    private static final Duration A_MINUTE = Duration.ofMinutes(1);
    /** IB ends a request every 100 ms; a silence of 500 ms is five of them without an answer. */
    private static final Duration ONE_ANSWER_EVERY = Duration.ofMillis(100);
    private static final Duration LONGEST_SILENCE = Duration.ofMillis(500);

    private final RequestBatch<String, StockContractDetails> contractDetailsRequests =
            new RequestBatch<>("contract details of", 100);

    @Test
    void endsAtOnceWhenEveryRequestHasEnded() throws InterruptedException {
        requestIdsOf(contractDetailsRequests.expect(List.of("AAAA", "BBBB"))).forEach(contractDetailsRequests::finish);

        long startedAt = System.nanoTime();
        assertThat(contractDetailsRequests.awaitWhileIbKeepsAnswering(A_MINUTE, A_MINUTE)).isTrue();
        assertThat(millisecondsSince(startedAt)).isLessThan(1_000);
    }

    /** Ten requests, one every 100 ms, take a second — twice the silence allowed —, and every one of them comes. */
    @Test
    void goesOnWaitingWhileIbKeepsAnswering() throws InterruptedException {
        List<Integer> requestIds = requestIdsOf(contractDetailsRequests.expect(symbols("S", 10)));
        endOneAfterAnother(requestIds);

        assertThat(contractDetailsRequests.awaitWhileIbKeepsAnswering(LONGEST_SILENCE, A_MINUTE)).isTrue();
    }

    /** IB answers one request and then nothing: the wait ends after the silence, long before a minute. */
    @Test
    void endsWhenIbStopsAnswering() throws InterruptedException {
        List<Integer> requestIds = requestIdsOf(contractDetailsRequests.expect(List.of("AAAA", "BBBB")));
        contractDetailsRequests.finish(requestIds.getFirst());

        long startedAt = System.nanoTime();
        assertThat(contractDetailsRequests.awaitWhileIbKeepsAnswering(LONGEST_SILENCE, A_MINUTE)).isFalse();
        assertThat(millisecondsSince(startedAt)).isBetween(LONGEST_SILENCE.toMillis(), 5_000L);
    }

    /** IB keeps answering, but forty requests would take four seconds: the longest wait, 800 ms, ends the wait. */
    @Test
    void endsAfterTheLongestWaitEvenWhileIbKeepsAnswering() throws InterruptedException {
        List<Integer> requestIds = requestIdsOf(contractDetailsRequests.expect(symbols("S", 40)));
        endOneAfterAnother(requestIds);

        long startedAt = System.nanoTime();
        assertThat(contractDetailsRequests.awaitWhileIbKeepsAnswering(A_MINUTE, Duration.ofMillis(800))).isFalse();
        assertThat(millisecondsSince(startedAt)).isBetween(800L, 3_000L);
    }

    /**
     * The morning of 2026-12-01: the holdings' requests were sent while the scan's were still being answered, one after
     * another. The scan's requests ending is IB answering: the holdings' wait goes on through them — 800 ms before the
     * first holding's, longer than the silence allowed — and gets both of its own.
     */
    @Test
    void anEarlierSendsRequestsEndingCountAsIbAnswering() throws InterruptedException {
        List<Integer> scansRequestIds = requestIdsOf(contractDetailsRequests.expect(symbols("SCAN", 8)));
        List<Integer> holdingsRequestIds = requestIdsOf(contractDetailsRequests.expect(List.of("HLDA", "HLDB")));
        List<Integer> inTheOrderIbAnswers = new ArrayList<>(scansRequestIds);
        inTheOrderIbAnswers.addAll(holdingsRequestIds);
        endOneAfterAnother(inTheOrderIbAnswers);

        assertThat(contractDetailsRequests.awaitWhileIbKeepsAnswering(LONGEST_SILENCE, A_MINUTE)).isTrue();
    }

    /** Ends the requests one after another, one every {@link #ONE_ANSWER_EVERY}, on a thread of its own. */
    private void endOneAfterAnother(List<Integer> requestIds) {
        Thread.ofVirtual().start(() -> {
            for (int requestId : requestIds) {
                try {
                    Thread.sleep(ONE_ANSWER_EVERY);
                } catch (InterruptedException e) {
                    return;
                }
                contractDetailsRequests.finish(requestId);
            }
        });
    }

    /** "S1", "S2", … — made-up symbols, one per request. */
    private List<String> symbols(String prefix, int count) {
        return IntStream.rangeClosed(1, count).mapToObj(number -> prefix + number).toList();
    }

    /** The request ids {@link RequestBatch#expect} gave, in the order of the keys. */
    private List<Integer> requestIdsOf(Map<Integer, String> keyByRequestId) {
        return List.copyOf(keyByRequestId.keySet());
    }

    private long millisecondsSince(long nanoTime) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - nanoTime);
    }
}
