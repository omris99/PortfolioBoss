import { Link2 } from 'lucide-react';
import { EMPTY_VALUE, formatCorrelation } from '../../lib/format';
import type { Correlation } from '../../types/recommendationLists';
import { Hint } from '../Hint';
import { NO_CORRELATION_REASON } from './listTexts';

/** From 0.7 two stocks move together: the tick on each correlation's bar. */
const MOVES_TOGETHER_FROM = 0.7;

/** Information, neither good nor bad: grey, its rule in its hint. */
function MovesTogetherMark() {
  return (
    <Hint text="A correlation of 0.7 or more with a holding: buying it adds little spread to what you hold.">
      <span className="inline-flex h-[18px] items-center gap-1 whitespace-nowrap rounded-sm bg-subtle pl-1 pr-[5px] text-[11px] font-medium text-muted">
        <Link2 size={12} aria-hidden="true" />
        Moves together
      </span>
    </Hint>
  );
}

/** A 0–1 bar, with a tick at 0.7 where moving together starts; a negative correlation draws no bar. */
function CorrelationBar({ coefficient }: { coefficient: number }) {
  const filledPercent = Math.max(0, Math.min(1, coefficient)) * 100;
  return (
    <span aria-hidden="true" className="relative h-1.5 flex-1 rounded-full bg-subtle">
      <span
        className="absolute inset-y-0 left-0 rounded-full bg-[var(--color-text-faint)]"
        style={{ width: `${filledPercent}%` }}
      />
      <span className="absolute -top-[3px] h-3 w-px bg-line-strong" style={{ left: `${MOVES_TOGETHER_FROM * 100}%` }} />
    </span>
  );
}

function CorrelationRow({ correlation }: { correlation: Correlation }) {
  return (
    <li className="flex min-h-10 items-center gap-3 px-3 py-2">
      <span className="w-14 font-semibold">{correlation.symbol}</span>
      <CorrelationBar coefficient={correlation.coefficient} />
      <span className="w-12 text-right">{formatCorrelation(correlation.coefficient)}</span>
      <span className="w-[118px]">{correlation.movesTogether && <MovesTogetherMark />}</span>
    </li>
  );
}

/** The drawer's "Moves with your holdings": the open holdings it moves with most, highest first. */
export function MovesWithYourHoldings({ correlations }: { correlations: Correlation[] }) {
  if (correlations.length === 0) {
    return (
      <p className="text-muted">
        {EMPTY_VALUE} {NO_CORRELATION_REASON}
      </p>
    );
  }
  return (
    <>
      <ul className="divide-y rounded-lg border">
        {correlations.map((correlation) => (
          <CorrelationRow key={correlation.holdingId} correlation={correlation} />
        ))}
      </ul>
      <p className="mt-2 text-caption text-faint">
        1 = they move exactly together, 0 = unrelated. From 0.7 a purchase adds little spread to what you hold.
      </p>
    </>
  );
}
