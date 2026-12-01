import { RefreshCw } from 'lucide-react';
import type { ReadingFromTwsState } from '../hooks/useReadingFromTws';
import { SMALL_SECONDARY_BUTTON_CLASS } from '../lib/styles';

/**
 * A button that asks the server to read TWS — Sync now, in the top bar: ↻ and `idleText`; while its reading runs, the ↻
 * turning once every 1.2 seconds (round 6's Motion; still under reduce motion) and `readingText`, disabled until it ends
 * — and while `disabled` (during the first load). What happened after is the caller's to say. `className` adds to the
 * button's own classes (Sync now's least width).
 */
export function ReadingFromTwsButton({
  readingState,
  idleText,
  readingText,
  disabled = false,
  className = '',
  onClick,
}: {
  readingState: ReadingFromTwsState;
  idleText: string;
  readingText: string;
  disabled?: boolean;
  className?: string;
  onClick: () => void;
}) {
  const isReading = readingState.kind === 'reading';
  return (
    <button
      type="button"
      disabled={isReading || disabled}
      onClick={onClick}
      className={`${SMALL_SECONDARY_BUTTON_CLASS} ${className}`}
    >
      <RefreshCw size={14} className={isReading ? 'turning-icon' : undefined} aria-hidden="true" />
      {isReading ? readingText : idleText}
    </button>
  );
}
