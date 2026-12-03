import { useState, type KeyboardEvent, type ReactNode } from 'react';
import { ArrowDown, ArrowUp } from 'lucide-react';
import { CARD_CLASS, COUNT_CHIP_CLASS, LINK_BUTTON_CLASS } from '../../lib/styles';
import type { ListedStock, RecommendationListWithItsStocks } from '../../types/recommendationLists';
import { HelpOnHover } from '../HelpOnHover';
import { RowReachedAsAWhole } from '../Hint';
import { useInvestors } from '../InvestorsContext';
import { COLUMNS_OF_EACH_LIST, type ListColumn } from './listColumns';
import { LIST_WORDS } from './listTexts';
import { METRIC_WORDS } from './metricTexts';

/** Folded, a list shows its first 10; "Show all 40" unfolds it. Its recommendations are in the card above anyway. */
const FIRST_ROWS_SHOWN = 10;

// The table: 13px cells on two lines (the figure, then a smaller one), top-aligned; the outer cells padded like the card.
const HEADER_CELL_CLASS =
  'h-9 border-b bg-subtle px-2 py-1.5 align-bottom text-label text-muted first:pl-5 last:pr-5';
/** A row's bottom rule; none under the table's last row, which the card's edge or "Show all" closes. */
const CELL_CLASS =
  'h-[60px] whitespace-nowrap border-b px-2 py-2 align-top first:pl-5 last:pr-5 [tr:last-child_&]:border-b-0';
const ANALYZE_COLUMN_WIDTH_CLASS = 'w-[52px]';
/** The star's cell: the card's 20px edge and the 28px button (session 5). */
const STAR_COLUMN_WIDTH_CLASS = 'w-[48px]';

function alignmentClassOf(column: ListColumn): string {
  return column.alignment === 'right' ? 'text-right' : 'text-left';
}

/**
 * A recommended stock's row is bold on the pale yellow (the user's pick of 29.11.2026); the open one `selected`; any
 * other row lights on hover.
 */
function rowClassOf(isRecommended: boolean, isSelected: boolean): string {
  const focusClass =
    'cursor-pointer outline-none focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-accent';
  if (isSelected) return `${focusClass} bg-selected ${isRecommended ? 'font-semibold' : ''}`;
  if (isRecommended) return `${focusClass} bg-recommended font-semibold`;
  return `${focusClass} hover:bg-subtle`;
}

/** "Sorted by Sales 5Y, highest first": the right end of the heading, the arrow's meaning in words. */
function sortedByText(list: RecommendationListWithItsStocks): string {
  const direction = list.sortedFromTheHighest ? 'highest first' : 'lowest first';
  return `Sorted by ${METRIC_WORDS[list.sortedByMetric].columnTitle}, ${direction}`;
}

/** The list's "?": the screen's filters — and its own P/B rule —, its order, and the rule of its recommendations. */
function ListHelp({ list }: { list: RecommendationListWithItsStocks }) {
  const title = LIST_WORDS[list.recommendationList].title;
  return (
    <HelpOnHover label={`The ${title} screen`}>
      <p className="font-semibold">The Finviz screen</p>
      <ul className="mt-1.5 list-disc pl-[18px]">
        {list.screenRules.map((rule) => (
          <li key={rule.words}>{rule.words}</li>
        ))}
      </ul>
      <p className="mt-2">{list.orderInWords}</p>
      <p className="mt-2">
        Recommended: the first stocks that pass every check —{' '}
        {list.recommendationRule.map((rule) => rule.words.toLowerCase()).join('; ')}.
      </p>
    </HelpOnHover>
  );
}

/** "40 of 453": the list keeps the first 40 the screen passed (and the value list only a P/B up to 1.2). */
function countText(list: RecommendationListWithItsStocks): string {
  const kept = list.stocks.length;
  const inTheScreen = list.stockCountInTheScreen;
  return inTheScreen === null || inTheScreen === kept ? `${kept}` : `${kept} of ${inTheScreen}`;
}

function ListHeading({ list }: { list: RecommendationListWithItsStocks }) {
  const { title, meaning } = LIST_WORDS[list.recommendationList];
  return (
    <div className="flex min-h-[52px] items-center gap-2 border-b px-5 py-3">
      <h2 className="text-section-title">{title}</h2>
      <span className={COUNT_CHIP_CLASS}>{countText(list)}</span>
      <span className="inline-flex items-center gap-1">
        <span className="text-[13px] text-muted">{meaning}</span>
        <ListHelp list={list} />
      </span>
      <span className="ml-auto text-caption text-faint">{sortedByText(list)}</span>
    </div>
  );
}

/** A header cell: its lines, and the arrow when the list is sorted by its metric. */
function HeaderCell({ column, list }: { column: ListColumn; list: RecommendationListWithItsStocks }) {
  const isSortedByIt = column.metric !== null && column.metric === list.sortedByMetric;
  const Arrow = list.sortedFromTheHighest ? ArrowDown : ArrowUp;
  return (
    <th scope="col" className={`${HEADER_CELL_CLASS} ${alignmentClassOf(column)}`}>
      <span className="inline-flex items-end gap-0.5">
        {isSortedByIt && (
          <Arrow
            size={12}
            strokeWidth={2.5}
            className="mb-0.5 shrink-0"
            aria-label={list.sortedFromTheHighest ? 'Sorted by this column, highest first' : 'Sorted by this column, lowest first'}
          />
        )}
        <span>
          {column.titleLines.map((line, index) => (
            <span key={`${index}-${line}`} className="block whitespace-nowrap">
              {line}
            </span>
          ))}
        </span>
      </span>
    </th>
  );
}

/** One stock's row: a click, or Enter, opens its drawer; its first cell is its star, its last its Analyze. */
function ListedStockRow({
  stock,
  columns,
  isSelected,
  star,
  analyzeButton,
  onOpen,
}: {
  stock: ListedStock;
  columns: ListColumn[];
  isSelected: boolean;
  star: ReactNode;
  analyzeButton: ReactNode;
  onOpen: (symbol: string) => void;
}) {
  const investors = useInvestors();
  const isRecommended = stock.placeAmongTheRecommendations !== null;
  const openOnEnter = (event: KeyboardEvent) => {
    if (event.key === 'Enter') onOpen(stock.figures.symbol);
  };
  return (
    <RowReachedAsAWhole>
      <tr
        tabIndex={0}
        onClick={() => onOpen(stock.figures.symbol)}
        onKeyDown={openOnEnter}
        className={rowClassOf(isRecommended, isSelected)}
      >
        <td className={`${CELL_CLASS} ${STAR_COLUMN_WIDTH_CLASS} pr-0 py-[14px]`}>{star}</td>
        {columns.map((column) => (
          <td key={column.key} className={`${CELL_CLASS} ${alignmentClassOf(column)}`}>
            {column.renderValue(stock, investors)}
          </td>
        ))}
        <td className={`${CELL_CLASS} py-[14px] text-right`}>{analyzeButton}</td>
      </tr>
    </RowReachedAsAWhole>
  );
}

/**
 * One of the three lists (session 3ג, the drawing of 29.11.2026): its heading — the count, what it means, the "?" with
 * its screen, its order and its rule —, then its table in its order, the recommended rows bold on the pale yellow. The
 * first 10 show until "Show all 40".
 */
export function ListCard({
  list,
  openSymbol,
  onOpen,
  starOf,
  analyzeButtonOf,
}: {
  list: RecommendationListWithItsStocks;
  openSymbol: string | null;
  onOpen: (symbol: string) => void;
  starOf: (stock: ListedStock) => ReactNode;
  analyzeButtonOf: (stock: ListedStock) => ReactNode;
}) {
  const [isShowingAll, setIsShowingAll] = useState(false);
  const columns = COLUMNS_OF_EACH_LIST[list.recommendationList];
  const title = LIST_WORDS[list.recommendationList].title;
  const isFolded = !isShowingAll && list.stocks.length > FIRST_ROWS_SHOWN;
  const stocksShown = isFolded ? list.stocks.slice(0, FIRST_ROWS_SHOWN) : list.stocks;
  return (
    <section aria-label={title} className={`overflow-hidden ${CARD_CLASS}`}>
      <ListHeading list={list} />
      {list.stocks.length === 0 ? (
        <p className="px-5 py-6 text-center text-muted">No stock passed the {title.toLowerCase()} screen.</p>
      ) : (
        <>
          <div className="overflow-x-auto">
            <table className="w-full border-collapse text-[13px]">
              <thead>
                <tr>
                  <th scope="col" className={`${HEADER_CELL_CLASS} ${STAR_COLUMN_WIDTH_CLASS} pr-0`}>
                    <span className="sr-only">Follow</span>
                  </th>
                  {columns.map((column) => (
                    <HeaderCell key={column.key} column={column} list={list} />
                  ))}
                  <th scope="col" className={`${HEADER_CELL_CLASS} ${ANALYZE_COLUMN_WIDTH_CLASS}`}>
                    <span className="sr-only">Analyze</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {stocksShown.map((stock) => (
                  <ListedStockRow
                    key={stock.listedStockId}
                    stock={stock}
                    columns={columns}
                    isSelected={stock.figures.symbol === openSymbol}
                    star={starOf(stock)}
                    analyzeButton={analyzeButtonOf(stock)}
                    onOpen={onOpen}
                  />
                ))}
              </tbody>
            </table>
          </div>
          {list.stocks.length > FIRST_ROWS_SHOWN && (
            <div className="flex items-center gap-3 border-t px-5 py-2.5 text-caption">
              <button type="button" onClick={() => setIsShowingAll(!isShowingAll)} className={LINK_BUTTON_CLASS}>
                {isShowingAll ? `Show the first ${FIRST_ROWS_SHOWN}` : `Show all ${list.stocks.length}`}
              </button>
              {isFolded && <span className="text-faint">The first {FIRST_ROWS_SHOWN} in the list’s order</span>}
            </div>
          )}
        </>
      )}
    </section>
  );
}
