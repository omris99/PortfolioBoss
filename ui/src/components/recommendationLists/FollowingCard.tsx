import type { ReactNode } from 'react';
import { CARD_CLASS, COUNT_CHIP_CLASS } from '../../lib/styles';
import { EMPTY_VALUE, formatDayOf, formatMoney, formatSignedPercentOneDecimal } from '../../lib/format';
import type { FollowedStock, RecommendationListWithItsStocks } from '../../types/recommendationLists';
import { RiskSignsLine } from '../companyInfo/RiskSigns';
import { ListedStockKeyFigures, ListedStockTags } from './ListedStockDrawer';
import { stockInEachListOf } from './ListedStockSummary';
import { LISTED_STOCK_NOT_CHECKED_HINTS } from './listTexts';

/**
 * "Starred 30/11/2026 at 170.86 · +8.2% since the star" — the one thing the card adds to the drawer's header —, and
 * for a stock that left the lists the day of its figures: "Finviz's figures of 02/12/2026". The change is the price's,
 * not the user's profit: in the text's color.
 */
function StarredLine({ followedStock }: { followedStock: FollowedStock }) {
  const priceText = followedStock.priceAtTheStar === null ? '' : ` at ${formatMoney(followedStock.priceAtTheStar)}`;
  return (
    <p className="text-[13px] text-muted">
      Starred {formatDayOf(new Date(followedStock.followedAt))}
      {priceText}
      {' · '}
      <span className="font-medium text-ink">
        {followedStock.changeSinceTheStarPercent === null
          ? EMPTY_VALUE
          : formatSignedPercentOneDecimal(followedStock.changeSinceTheStarPercent)}
      </span>{' '}
      since the star
      {!followedStock.inTheLists &&
        ` · Finviz’s figures of ${formatDayOf(new Date(followedStock.figuresDownloadedAt))}`}
    </p>
  );
}

/**
 * One followed stock: what its drawer's header shows — the star, the symbol, the tags, the company, the five figures,
 * the company risks — and the line of its star. The symbol opens the same drawer.
 */
function FollowedStockRow({
  followedStock,
  lists,
  star,
  onOpen,
}: {
  followedStock: FollowedStock;
  lists: RecommendationListWithItsStocks[];
  star: ReactNode;
  onOpen: (symbol: string) => void;
}) {
  const stock = followedStock.stock;
  const sublineParts = [stock.figures.companyName, stock.figures.sector, stock.figures.industry].filter(
    (part) => part !== null,
  );
  return (
    <li className="flex flex-col gap-3 border-t px-5 py-4 first:border-t-0">
      <div className="flex flex-col gap-1">
        <div className="flex items-center gap-2">
          {star}
          <button
            type="button"
            onClick={() => onOpen(followedStock.symbol)}
            className="text-[17px] font-semibold hover:text-accent"
          >
            {followedStock.symbol}
          </button>
          <ListedStockTags stock={stock} stockInEachList={stockInEachListOf(lists, followedStock.symbol)} />
        </div>
        <span className="text-muted">{sublineParts.length === 0 ? EMPTY_VALUE : sublineParts.join(' · ')}</span>
        <StarredLine followedStock={followedStock} />
      </div>
      <ListedStockKeyFigures stock={stock} />
      <RiskSignsLine
        companyInfo={stock.companyInfo}
        yearReturnPercent={stock.momentum?.yearReturnPercent ?? null}
        notCheckedHints={LISTED_STOCK_NOT_CHECKED_HINTS}
      />
    </li>
  );
}

/**
 * Following (RECOMMENDATIONS_FINVIZ_TODO.md, session 5): the stocks marked with a star, the latest first — each as its
 * drawer's header shows it, with its change since the star —, whether or not they are still in the lists. Not shown
 * while no stock has a star.
 */
export function FollowingCard({
  followedStocks,
  lists,
  starOf,
  onOpen,
}: {
  followedStocks: FollowedStock[];
  lists: RecommendationListWithItsStocks[];
  starOf: (followedStock: FollowedStock) => ReactNode;
  onOpen: (symbol: string) => void;
}) {
  if (followedStocks.length === 0) return null;
  return (
    <section aria-label="Following" className={`overflow-hidden ${CARD_CLASS}`}>
      <div className="flex min-h-[52px] items-center gap-2 border-b px-5 py-3">
        <h2 className="text-section-title">Following</h2>
        <span className={COUNT_CHIP_CLASS}>{followedStocks.length}</span>
        <span className="text-[13px] text-muted">
          stocks you marked with a star, kept up to date whether or not they stay in the lists
        </span>
      </div>
      <ul>
        {followedStocks.map((followedStock) => (
          <FollowedStockRow
            key={followedStock.followedStockId}
            followedStock={followedStock}
            lists={lists}
            star={starOf(followedStock)}
            onOpen={onOpen}
          />
        ))}
      </ul>
    </section>
  );
}
