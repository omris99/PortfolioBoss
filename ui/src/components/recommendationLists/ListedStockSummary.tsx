import type { ReactNode } from 'react';
import { Check, X } from 'lucide-react';
import { EMPTY_VALUE, formatDayOf } from '../../lib/format';
import type {
  FollowedStock,
  ListedStock,
  RecommendationListWithItsStocks,
  RuleInWords,
} from '../../types/recommendationLists';
import { useInvestors } from '../InvestorsContext';
import { heldByText, LIST_WORDS, ordinalText } from './listTexts';
import { METRIC_WORDS, metricsText, metricText, metricValueOf } from './metricTexts';
import { MovesWithYourHoldings } from './MovesWithYourHoldings';

/** A listed stock as one list has it: its place, its recommendation and its checks are that list's. */
export interface StockInAList {
  list: RecommendationListWithItsStocks;
  stock: ListedStock;
}

/** The stock of `symbol` as each list it is in has it, in the page's order; empty when no list has it. */
export function stockInEachListOf(lists: RecommendationListWithItsStocks[], symbol: string): StockInAList[] {
  return lists.flatMap((list) =>
    list.stocks.filter((stock) => stock.figures.symbol === symbol).map((stock) => ({ list, stock })),
  );
}

function SummarySection({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="mb-5">
      <h3 className="mb-2 text-label text-muted">{title}</h3>
      {children}
    </section>
  );
}

/** A small heading inside a list's part. */
function PartLabel({ children }: { children: ReactNode }) {
  return <p className="mb-1.5 mt-3.5 text-label text-muted">{children}</p>;
}

/** A fact, not a score: the ✓ and ✗ are grey. */
function CheckMark({ passes }: { passes: boolean }) {
  return passes ? (
    <Check size={16} strokeWidth={2.5} className="text-muted" aria-label="Passes" />
  ) : (
    <X size={16} strokeWidth={2.5} className="text-muted" aria-label="Fails" />
  );
}

/** One rule in a bordered list: ✓ or ✗, its words, and the stock's metric on the right. */
function RuleRow({ rule, passes, stock, isTheRecommendationsRule }: {
  rule: RuleInWords;
  passes: boolean;
  stock: ListedStock;
  isTheRecommendationsRule: boolean;
}) {
  return (
    <li className="grid grid-cols-[20px_1fr_auto] items-center gap-3 px-4 py-2.5">
      <CheckMark passes={passes} />
      <span className={isTheRecommendationsRule ? '' : 'text-muted'}>{rule.words}</span>
      <span className={`tabular-nums ${isTheRecommendationsRule ? 'font-medium' : 'text-muted'}`}>
        {metricsText(stock, rule.metrics)}
      </span>
    </li>
  );
}

/** "Sorted by PEG, lowest first: 0.61" — or, for a stock without the metric, why it is at the end. */
function sortedByWithTheStocksMetric({ list, stock }: StockInAList): string {
  const direction = list.sortedFromTheHighest ? 'highest first' : 'lowest first';
  const sortedBy = `Sorted by ${METRIC_WORDS[list.sortedByMetric].columnTitle}, ${direction}`;
  if (metricValueOf(stock, list.sortedByMetric) === null) return `${sortedBy}: it has none, so it is at the end`;
  return `${sortedBy}: ${metricText(stock, list.sortedByMetric)}`;
}

/** The band's words: recommended with its place, or why not — the rule failed, or the list's picks came first. */
function verdictOf({ list, stock }: StockInAList): { verdict: string; detail: string; isRecommended: boolean } {
  const place = stock.placeAmongTheRecommendations;
  if (place !== null) {
    return {
      verdict: `Recommended #${place}`,
      detail: `the ${ordinalText(place)} stock in the list’s order to pass the rule`,
      isRecommended: true,
    };
  }
  const failedCount = stock.recommendationChecks.filter((check) => !check.passes).length;
  if (failedCount > 0) {
    const checkCount = stock.recommendationChecks.length;
    return {
      verdict: 'Not recommended',
      detail: `it fails ${failedCount} of the rule’s ${checkCount} checks`,
      isRecommended: false,
    };
  }
  const recommendedSymbols = list.stocks
    .filter((other) => other.placeAmongTheRecommendations !== null)
    .map((other) => other.figures.symbol);
  return {
    verdict: 'Not recommended',
    detail: `it passes the rule, but the list’s recommendations come before it: ${recommendedSymbols.join(', ')}`,
    isRecommended: false,
  };
}

/**
 * The stock in one of its lists: its place, the recommendation's band — on the pale yellow when recommended —, the
 * rule's checks with the stock's metric each, and how it passes the screen.
 */
function ListSection({ stockInAList }: { stockInAList: StockInAList }) {
  const { list, stock } = stockInAList;
  const title = LIST_WORDS[list.recommendationList].title;
  const placeInTheList = list.stocks.indexOf(stock) + 1;
  const { verdict, detail, isRecommended } = verdictOf(stockInAList);
  return (
    <section aria-label={title} className="mb-7">
      <div className="flex flex-wrap items-baseline gap-2">
        <h3 className="text-[15px] font-semibold leading-5">{title}</h3>
        <span className="text-muted">
          {ordinalText(placeInTheList)} of the list’s {list.stocks.length}
        </span>
        <span className="ml-auto text-caption text-faint">{sortedByWithTheStocksMetric(stockInAList)}</span>
      </div>
      <div className={`mt-2.5 rounded-lg px-4 py-2.5 ${isRecommended ? 'bg-recommended' : 'bg-subtle'}`}>
        <b className="font-semibold">{verdict}</b>
        <span aria-hidden="true" className="px-1.5 text-faint">
          ·
        </span>
        <span>{detail}</span>
      </div>
      <PartLabel>The recommendation’s rule</PartLabel>
      <ul className="divide-y rounded-lg border">
        {stock.recommendationChecks.map((check) => (
          <RuleRow key={check.words} rule={check} passes={check.passes} stock={stock} isTheRecommendationsRule />
        ))}
      </ul>
      <PartLabel>The Finviz screen it passes</PartLabel>
      <ul className="divide-y rounded-lg border">
        {list.screenRules.map((rule) => (
          <RuleRow key={rule.words} rule={rule} passes stock={stock} isTheRecommendationsRule={false} />
        ))}
      </ul>
    </section>
  );
}

function StockRow({ label, children }: { label: string; children: ReactNode }) {
  return (
    <li className="flex min-h-10 items-center justify-between gap-3 px-3 py-2">
      <span className="text-muted">{label}</span>
      <span className="text-right">{children}</span>
    </li>
  );
}

function TheStock({ stock }: { stock: ListedStock }) {
  const investors = useInvestors();
  const sectorWords = [stock.figures.sector, stock.figures.industry].filter((words) => words !== null);
  return (
    <ul className="divide-y rounded-lg border">
      <StockRow label="Sector (Finviz)">{sectorWords.length === 0 ? EMPTY_VALUE : sectorWords.join(' · ')}</StockRow>
      <StockRow label="Country">{stock.figures.country ?? EMPTY_VALUE}</StockRow>
      <StockRow label="In the portfolio">{heldByText(stock, investors) || 'Not held'}</StockRow>
    </ul>
  );
}

/** A followed stock the latest download has in no list (session 5): there is no list's part to show. */
function NotInTheLists({ followedStock }: { followedStock: FollowedStock | null }) {
  return (
    <SummarySection title="The lists">
      <p>
        Not in the latest download’s lists.
        {followedStock !== null && ` You follow it since ${formatDayOf(new Date(followedStock.followedAt))}.`}
      </p>
    </SummarySection>
  );
}

/**
 * A listed stock's Summary (session 3ג, the drawing of 30.11.2026): a part for each list it is in — a stock in two lists
 * has one drawer —, or, for a followed stock that left them, that it did; then the stock and the holdings it moves with.
 */
export function ListedStockSummary({
  stock,
  stockInEachList,
  followedStock,
}: {
  stock: ListedStock;
  stockInEachList: StockInAList[];
  followedStock: FollowedStock | null;
}) {
  return (
    <>
      {stockInEachList.length === 0 && <NotInTheLists followedStock={followedStock} />}
      {stockInEachList.map((stockInAList) => (
        <ListSection key={stockInAList.list.recommendationList} stockInAList={stockInAList} />
      ))}
      <SummarySection title="The stock">
        <TheStock stock={stock} />
      </SummarySection>
      <SummarySection title="Moves with your holdings">
        <MovesWithYourHoldings correlations={stock.correlations} />
      </SummarySection>
    </>
  );
}
