import type { NewsEvent, NewsEventType } from '../../types/portfolio';
import { siteOf, SourceLink, SubHeading } from '../AnalysisPanel';
import { Hint } from '../Hint';

/**
 * The month's events in the news, as Claude classified them in a listed stock's paid analysis — shown without points: the
 * news counts for nothing in the recommendation (the user's choice of 29.11.2026).
 */

/** Each kind of event, in words. */
const EVENT_NAMES: Record<NewsEventType, string> = {
  PARTNERSHIP: 'Partnership',
  MAJOR_CONTRACT: 'Major contract',
  PRODUCT_LAUNCH: 'Product launch',
  GUIDANCE_RAISED: 'Guidance raised',
  EARNINGS_BEAT: 'Earnings beat',
  REGULATORY_APPROVAL: 'Regulatory approval',
  GUIDANCE_CUT: 'Guidance cut',
  EARNINGS_MISS: 'Earnings miss',
  SHARE_OFFERING: 'Share offering',
  LAWSUIT_OR_REGULATION: 'Lawsuit or regulation',
  NOT_IN_THE_LIST: 'Not in the list',
};

/** "Partnership · high: VELQ teams up with … · examplewire.com". */
function NewsEventRow({ event }: { event: NewsEvent }) {
  return (
    <li className="py-1">
      {event.type === 'NOT_IN_THE_LIST' ? (
        <Hint text="No kind of event fits it." term>
          <span className="font-medium">{EVENT_NAMES[event.type]}</span>
        </Hint>
      ) : (
        <span className="font-medium">
          {EVENT_NAMES[event.type]}
          {event.magnitude !== null && ` · ${event.magnitude.toLowerCase()}`}
        </span>
      )}
      : {event.summary}{' '}
      <SourceLink url={event.url} hint={event.title}>
        {siteOf(event.url)}
      </SourceLink>
    </li>
  );
}

/** Under the news of Analysts & news: "Events in the news", each once; one line when there is none. */
export function NewsEvents({ events }: { events: NewsEvent[] }) {
  return (
    <>
      <SubHeading>Events in the news</SubHeading>
      {events.length === 0 ? (
        <p className="text-muted">No event in the month’s news.</p>
      ) : (
        <ul>
          {events.map((event) => (
            <NewsEventRow key={event.url + event.type} event={event} />
          ))}
        </ul>
      )}
    </>
  );
}
