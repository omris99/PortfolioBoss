import type { ReactNode } from 'react';
import { Info } from 'lucide-react';
import { CARD_CLASS, COUNT_CHIP_CLASS, TAG_CLASS } from '../../lib/styles';
import type {
  ListedStock,
  RecommendationListName,
  RecommendationLists,
  RecommendationListWithItsStocks,
} from '../../types/recommendationLists';
import { RiskSigns } from '../companyInfo/RiskSigns';
import { HelpOnHover } from '../HelpOnHover';
import { useInvestors } from '../InvestorsContext';
import { MomentumMark } from '../Momentum';
import {
  heldByText,
  LIST_WORDS,
  listNamesText,
  LISTED_STOCK_NOT_CHECKED_HINTS,
  ordinalText,
} from './listTexts';
import { namedMetricsText } from './metricTexts';

/** A list's recommendations in their order: the first is its first recommendation. */
function recommendedStocksOf(list: RecommendationListWithItsStocks): ListedStock[] {
  return list.stocks
    .filter((stock) => stock.placeAmongTheRecommendations !== null)
    .sort((first, second) => (first.placeAmongTheRecommendations ?? 0) - (second.placeAmongTheRecommendations ?? 0));
}

/** The other lists the stock is recommended in too. */
function otherListsRecommendingIt(stock: ListedStock, lists: RecommendationListWithItsStocks[]): RecommendationListName[] {
  return lists
    .filter((list) => stock.alsoInLists.includes(list.recommendationList))
    .filter((list) =>
      list.stocks.some(
        (other) => other.figures.symbol === stock.figures.symbol && other.placeAmongTheRecommendations !== null,
      ),
    )
    .map((list) => list.recommendationList);
}

/** "2nd in the list · gross margin 85.0% · target +29.1% · also recommended in Value": why, from the rule's checks. */
function pickReasonText(stock: ListedStock, placeInTheList: number, otherLists: RecommendationListName[]): string {
  const parts = [
    `${ordinalText(placeInTheList)} in the list`,
    ...stock.recommendationChecks.map((check) => namedMetricsText(stock, check.metrics)),
  ];
  if (otherLists.length > 0) parts.push(`also recommended in ${listNamesText(otherLists)}`);
  return parts.join(' · ');
}

/** One recommendation: its number, the stock, why, and its momentum and company risks beside it — shown, not counted. */
function PickRow({
  stock,
  list,
  lists,
  starOf,
  onOpen,
}: {
  stock: ListedStock;
  list: RecommendationListWithItsStocks;
  lists: RecommendationListWithItsStocks[];
  starOf: (stock: ListedStock) => ReactNode;
  onOpen: (symbol: string) => void;
}) {
  const investors = useInvestors();
  const heldBy = heldByText(stock, investors);
  const placeInTheList = list.stocks.indexOf(stock) + 1;
  return (
    <li className="flex flex-col gap-1 border-t py-2.5">
      <div className="flex items-center gap-2">
        <span className="text-caption font-medium text-faint">{stock.placeAmongTheRecommendations}</span>
        {starOf(stock)}
        <button
          type="button"
          onClick={() => onOpen(stock.figures.symbol)}
          className="text-[15px] font-semibold hover:text-accent"
        >
          {stock.figures.symbol}
        </button>
        <span className="min-w-0 truncate text-muted">{stock.figures.companyName}</span>
        {heldBy !== '' && <span className={TAG_CLASS}>held{heldBy === 'Held' ? '' : ` · ${heldBy}`}</span>}
      </div>
      <span className="text-caption text-muted">
        {pickReasonText(stock, placeInTheList, otherListsRecommendingIt(stock, lists))}
      </span>
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-[13px]">
        <MomentumMark momentum={stock.momentum} showScore />
        <RiskSigns
          companyInfo={stock.companyInfo}
          yearReturnPercent={stock.momentum?.yearReturnPercent ?? null}
          showFigures
          notCheckedHints={LISTED_STOCK_NOT_CHECKED_HINTS}
        />
      </div>
    </li>
  );
}

/** One list's column: its name, its rule, then its recommendations — or why it has none. */
function PicksOfAList({
  list,
  lists,
  starOf,
  onOpen,
}: {
  list: RecommendationListWithItsStocks;
  lists: RecommendationListWithItsStocks[];
  starOf: (stock: ListedStock) => ReactNode;
  onOpen: (symbol: string) => void;
}) {
  const recommendedStocks = recommendedStocksOf(list);
  return (
    <div className="flex flex-col bg-surface px-5 py-4">
      <span className="text-caption font-medium text-muted">{LIST_WORDS[list.recommendationList].title}</span>
      <span className="text-caption text-faint">{list.recommendationRule.map((rule) => rule.words).join(' · ')}</span>
      {recommendedStocks.length === 0 ? (
        <p className="mt-2 border-t py-2.5 text-muted">
          None of the list’s {list.stocks.length} passes its rule.
        </p>
      ) : (
        <ul className="mt-2">
          {recommendedStocks.map((stock) => (
            <PickRow
              key={stock.listedStockId}
              stock={stock}
              list={list}
              lists={lists}
              starOf={starOf}
              onOpen={onOpen}
            />
          ))}
        </ul>
      )}
    </div>
  );
}

/** The "?": how the recommendations are picked, each list's rule in the API's words. */
function HowTheyArePicked({ recommendationLists }: { recommendationLists: RecommendationLists }) {
  return (
    <HelpOnHover label="How the recommendations are picked">
      <p className="font-semibold">How they are picked</p>
      <p className="mt-1.5">
        Down each list in its order, the first {recommendationLists.mostRecommendationsInAList} stocks that pass every
        check of its rule:
      </p>
      <ul className="mt-1.5 list-disc pl-[18px]">
        {recommendationLists.lists.map((list) => (
          <li key={list.recommendationList}>
            {LIST_WORDS[list.recommendationList].title}: {list.recommendationRule.map((rule) => rule.words).join('; ')}.
          </li>
        ))}
      </ul>
      <p className="mt-2">
        A stock you hold, or one in two lists, can be recommended. Momentum and company risks are shown, not counted.
      </p>
    </HelpOnHover>
  );
}

/**
 * The recommendations (session 3ג, the drawing of 29.11.2026): up to three from each list, picked by rules in code when
 * the lists were downloaded — a column per list, each with its rule. A symbol opens its drawer.
 */
export function RecommendationsCard({
  recommendationLists,
  starOf,
  onOpen,
}: {
  recommendationLists: RecommendationLists;
  starOf: (stock: ListedStock) => ReactNode;
  onOpen: (symbol: string) => void;
}) {
  const lists = recommendationLists.lists;
  const recommendationCount = lists.reduce((count, list) => count + recommendedStocksOf(list).length, 0);
  return (
    <section aria-label="Recommendations" className={`overflow-hidden ${CARD_CLASS}`}>
      <div className="flex min-h-[52px] items-center gap-2 border-b px-5 py-3">
        <h2 className="text-section-title">Recommendations</h2>
        <span className={COUNT_CHIP_CLASS}>{recommendationCount}</span>
        <span className="inline-flex items-center gap-1">
          <span className="text-[13px] text-muted">
            up to {recommendationLists.mostRecommendationsInAList} from each list, from the latest screens
          </span>
          <HowTheyArePicked recommendationLists={recommendationLists} />
        </span>
      </div>
      <div className="grid grid-cols-3 gap-px bg-line">
        {lists.map((list) => (
          <PicksOfAList key={list.recommendationList} list={list} lists={lists} starOf={starOf} onOpen={onOpen} />
        ))}
      </div>
      <div className="flex items-center gap-1.5 border-t bg-subtle px-5 py-2.5 text-caption text-muted">
        <Info size={14} aria-hidden="true" />
        <span>
          Picked by rules in code from each list’s order, its rule and the analysts’ target, not a price forecast.
          Nothing is bought.
        </span>
      </div>
    </section>
  );
}
