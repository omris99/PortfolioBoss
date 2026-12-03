import type { KeyboardEvent, MouseEvent } from 'react';
import { LoaderCircle, Star } from 'lucide-react';
import { Hint } from '../Hint';

/** A click or a key on the star is not the row's: it never opens the drawer. */
function keepFromTheRow(event: MouseEvent | KeyboardEvent) {
  event.stopPropagation();
}

/**
 * The star beside a stock of the Recommendations page (session 5): empty, a press follows the stock — it then stays in
 * Following, with its change since the star, whether or not it stays in the lists; full, a press asks before it stops
 * following it. The spinner while the follow is being saved.
 */
export function FollowStar({
  symbol,
  isFollowed,
  isBeingFollowed,
  onPress,
}: {
  symbol: string;
  isFollowed: boolean;
  isBeingFollowed: boolean;
  onPress: () => void;
}) {
  const words = isFollowed ? `Stop following ${symbol}` : `Follow ${symbol}`;
  return (
    <span onClick={keepFromTheRow} onKeyDown={keepFromTheRow} className="inline-flex">
      <Hint text={words} focusable={false}>
        <button
          type="button"
          aria-label={words}
          aria-pressed={isFollowed}
          disabled={isBeingFollowed}
          onClick={onPress}
          className="inline-flex h-7 w-7 items-center justify-center rounded-md text-muted hover:bg-accent-soft hover:text-accent disabled:cursor-default disabled:hover:bg-transparent"
        >
          {isBeingFollowed ? (
            <LoaderCircle size={16} className="turning-icon text-accent" aria-hidden="true" />
          ) : (
            <Star
              size={16}
              aria-hidden="true"
              className={isFollowed ? 'text-accent' : undefined}
              fill={isFollowed ? 'currentColor' : 'none'}
            />
          )}
        </button>
      </Hint>
    </span>
  );
}
