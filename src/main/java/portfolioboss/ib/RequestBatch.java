package portfolioboss.ib;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * A batch of IB requests sent together — the two scans, the contract details of the stocks found, the daily closes of
 * many contracts —, each for one key (a scan code, a contract id), each answered with any number of answers and then an
 * end: its own end callback, or an error. The answers arrive on the reader thread while the startup thread waits, and on
 * a timeout reads what came so far — hence the concurrent collections.
 * <p>
 * A batch can be sent more than once on the same connection — the holdings' contract details after the scan's, the daily
 * closes in rounds —, and each send counts its own requests: a request of an earlier send that ends late, during a later
 * send's wait, counts for its own send only. With one count for every send, the scan's late contract details ended the
 * holdings' wait before any of the holdings' own requests had ended (the live check of 2026-11-26: "0 of 7").
 *
 * @param <Key>    what each request asks about: a scan code, a contract id
 * @param <Answer> one answer to a request: a scan's row, a contract's details, a daily close
 */
class RequestBatch<Key, Answer> {

    /** Names a request in an error line: "daily closes of contract" + " 756733". */
    private final String whatEachRequestReads;
    /**
     * The batch's requests are numbered from its first request id, so that no two batches share one; a second send on
     * the same connection goes on from where the first one stopped.
     */
    private int nextRequestId;
    private final Map<Integer, Key> keyByRequestId = new ConcurrentHashMap<>();
    private final Map<Integer, List<Answer>> answersByRequestId = new ConcurrentHashMap<>();
    private final Set<Integer> finishedRequestIds = ConcurrentHashMap.newKeySet();
    /** Under each request id, the count of its own send's requests not ended yet: a request counts down only that one. */
    private final Map<Integer, CountDownLatch> requestsOfItsSendNotFinishedByRequestId = new ConcurrentHashMap<>();
    /** The latest send's count: what {@link #awaitAllFinished} waits on. */
    private volatile CountDownLatch requestsOfTheLatestSendNotFinished = new CountDownLatch(0);

    protected RequestBatch(String whatEachRequestReads, int firstRequestId) {
        this.whatEachRequestReads = whatEachRequestReads;
        this.nextRequestId = firstRequestId;
    }

    /**
     * Called before the requests go out: gives each key a request id of its own, counting up in the order given, and
     * returns them — request id to key — for the requests to be sent with. Called again on the same connection (the
     * holdings' contract details after the scan's, the next round of daily closes), it counts on from the last id, and
     * the wait is for the new requests only — an earlier request that ends now counts for its own send —; the answers
     * of the earlier ones are kept.
     */
    protected Map<Integer, Key> expect(Collection<Key> keys) {
        CountDownLatch requestsOfThisSendNotFinished = new CountDownLatch(keys.size());
        Map<Integer, Key> keyByNewRequestId = new LinkedHashMap<>();
        for (Key key : keys) {
            int requestId = nextRequestId++;
            keyByNewRequestId.put(requestId, key);
            requestsOfItsSendNotFinishedByRequestId.put(requestId, requestsOfThisSendNotFinished);
            answersByRequestId.put(requestId, Collections.synchronizedList(new ArrayList<>()));
            keyByRequestId.put(requestId, key);
        }
        requestsOfTheLatestSendNotFinished = requestsOfThisSendNotFinished;
        return keyByNewRequestId;
    }

    /** What the request asks about, or {@code null} when the request id is not one of this batch. */
    protected Key keyOf(int requestId) {
        return keyByRequestId.get(requestId);
    }

    /** Kept only while the request is running: an answer after its end (a scan updating itself) is dropped. */
    protected void addAnswer(int requestId, Answer answer) {
        List<Answer> answers = answersByRequestId.get(requestId);
        if (answers != null && !finishedRequestIds.contains(requestId)) {
            answers.add(answer);
        }
    }

    /**
     * Counts a request down once, in its own send's count; {@code true} only the first time, and only for a request of
     * this batch.
     */
    protected boolean finish(int requestId) {
        if (keyByRequestId.containsKey(requestId) && finishedRequestIds.add(requestId)) {
            requestsOfItsSendNotFinishedByRequestId.get(requestId).countDown();
            return true;
        }
        return false;
    }

    /**
     * An error ends a running request without more answers, and is printed. One that comes after the request has ended
     * — IB confirming a cancelled scan — is dropped without a line. {@code false} when the request id is not one of this
     * batch, so the error is someone else's.
     */
    protected boolean finishWithError(int requestId, int errorCode, String errorMessage) {
        Key key = keyOf(requestId);
        if (key == null) {
            return false;
        }
        if (finish(requestId)) {
            System.err.println("[ib error] " + whatEachRequestReads + " " + key + ": code=" + errorCode
                    + " — " + errorMessage);
        }
        return true;
    }

    /**
     * Blocks until every request of the latest send has ended — with its answers or with an error — or the timeout
     * elapses.
     */
    protected boolean awaitAllFinished(long timeout, TimeUnit unit) throws InterruptedException {
        return requestsOfTheLatestSendNotFinished.await(timeout, unit);
    }

    /**
     * By key, the answers of every request that has ended with at least one; one still running when this is called (a
     * timeout) is left out rather than served half-received.
     */
    protected Map<Key, List<Answer>> answersOfFinishedRequests() {
        Map<Key, List<Answer>> answersByKey = new LinkedHashMap<>();
        for (int requestId : finishedRequestIds) {
            List<Answer> answers = List.copyOf(answersByRequestId.get(requestId));
            if (!answers.isEmpty()) {
                answersByKey.put(keyByRequestId.get(requestId), answers);
            }
        }
        return answersByKey;
    }
}
