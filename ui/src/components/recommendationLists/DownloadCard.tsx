import { Fragment } from 'react';
import { formatDateTime } from '../../lib/format';
import { CARD_CLASS } from '../../lib/styles';
import type { RecommendationLists } from '../../types/recommendationLists';
import { FreeCash } from './FreeCash';
import { listNameInASentence } from './listTexts';

function Separator() {
  return (
    <span aria-hidden="true" className="px-1.5 text-faint">
      ·
    </span>
  );
}

/** "40 fast growth · 453 slow growth · 247 value": how many stocks each screen passed (each list keeps its first 40). */
function ScreenCounts({ recommendationLists }: { recommendationLists: RecommendationLists }) {
  return (
    <>
      {recommendationLists.lists.map((list) => (
        <Fragment key={list.recommendationList}>
          <Separator />
          {list.stockCountInTheScreen ?? list.stocks.length} {listNameInASentence(list.recommendationList)}
        </Fragment>
      ))}
    </>
  );
}

/** The line itself, and its smaller line under it: one of the four states Finviz and the lists can be in. */
function DownloadLine({ recommendationLists }: { recommendationLists: RecommendationLists }) {
  const { finvizConnected, downloadedAt } = recommendationLists;
  if (!finvizConnected) {
    return (
      <>
        <p>
          <b className="font-semibold">Finviz is not connected.</b>
        </p>
        <p className="mt-0.5 text-caption text-faint">
          {downloadedAt === null
            ? 'No list was ever downloaded: the lists come from Finviz Elite’s screens (FINVIZ_TOKEN in config/local.env).'
            : `The lists below are from ${formatDateTime(downloadedAt)}. Their momentum is still worked out from IB’s ` +
              'daily closes on every sync.'}
        </p>
      </>
    );
  }
  if (downloadedAt === null) {
    return (
      <>
        <p>
          <b className="font-semibold">No lists yet.</b>
        </p>
        <p className="mt-0.5 text-caption text-faint">
          They are downloaded from Finviz with the next sync — once a trading day.
        </p>
      </>
    );
  }
  return (
    <>
      <p>
        <b className="font-semibold">From Finviz {formatDateTime(downloadedAt)}</b>
        <ScreenCounts recommendationLists={recommendationLists} />
      </p>
      <p className="mt-0.5 text-caption text-faint">
        A new download comes once a trading day, with the sync. The momentum is worked out from IB’s daily closes.
      </p>
    </>
  );
}

/**
 * The card at the top of the page (session 3ג): where the lists come from and when, then each investor's free cash —
 * in the same card, so that cash and picks are read together.
 */
export function DownloadCard({ recommendationLists }: { recommendationLists: RecommendationLists }) {
  return (
    <section aria-label="Finviz download" className={`overflow-hidden ${CARD_CLASS}`}>
      <div className="px-5 py-4">
        <DownloadLine recommendationLists={recommendationLists} />
      </div>
      <FreeCash />
    </section>
  );
}
