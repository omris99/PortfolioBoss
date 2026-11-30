import type { ReactNode } from 'react';
import { EMPTY_VALUE, formatMoney, formatSignedPercentOneDecimal } from '../../lib/format';
import { TAG_CLASS } from '../../lib/styles';
import type { Investor } from '../../types/portfolio';
import type { ListedStock, MetricName, RecommendationListName } from '../../types/recommendationLists';
import { RiskSignTagList } from '../companyInfo/RiskSigns';
import { Hint } from '../Hint';
import { MomentumMark } from '../Momentum';
import { ShortenedText } from '../ShortenedText';
import { heldByText, listNamesText } from './listTexts';
import { METRIC_WORDS, metricText } from './metricTexts';

/**
 * One column of a list's table (the drawing of 29.11.2026): its header — on two lines when it holds two figures —, its
 * alignment, the metric it shows when the list may be sorted by it (the arrow), and how it shows a stock. A cell has two
 * lines: the figure, then a smaller one under it. A new column is one entry.
 */
export interface ListColumn {
  key: string;
  titleLines: string[];
  alignment: 'left' | 'right';
  /** The metric the header's arrow is for, when the list is sorted by it. */
  metric: MetricName | null;
  renderValue: (stock: ListedStock, investors: Investor[]) => ReactNode;
}

/** The smaller line under a cell's figure. */
function SecondLine({ children }: { children: ReactNode }) {
  return <div className="text-caption font-normal text-muted">{children}</div>;
}

/**
 * The symbol, "held" when anyone holds it; under it the company — cut at 220px, whole in its hint —, "also in Value",
 * and the company risks each with its figure: shown, never counted in the pick.
 */
function SymbolCell({ stock, investors }: { stock: ListedStock; investors: Investor[] }) {
  const heldBy = heldByText(stock, investors);
  return (
    <>
      <div className="flex items-center gap-1.5">
        <span className="font-semibold">{stock.figures.symbol}</span>
        {heldBy !== '' && (
          <Hint text={heldBy === 'Held' ? 'You hold it' : `Held by ${heldBy}`}>
            <span className={TAG_CLASS}>held</span>
          </Hint>
        )}
      </div>
      <SecondLine>
        <span className="inline-flex max-w-[280px] flex-wrap items-baseline gap-x-1">
          {stock.figures.companyName === null ? (
            EMPTY_VALUE
          ) : (
            <ShortenedText text={stock.figures.companyName} className="max-w-[220px]" />
          )}
          {stock.alsoInLists.length > 0 && <span>· also in {listNamesText(stock.alsoInLists)}</span>}
          {(stock.companyInfo.riskSigns ?? []).length > 0 && (
            <span className="text-ink">
              ·{' '}
              <RiskSignTagList
                companyInfo={stock.companyInfo}
                yearReturnPercent={stock.momentum?.yearReturnPercent ?? null}
                showFigures
              />
            </span>
          )}
        </span>
      </SecondLine>
    </>
  );
}

/** Finviz's two words, the sector then its industry under it. */
function SectorCell({ stock }: { stock: ListedStock }) {
  return (
    <>
      <div>{stock.figures.sector ?? EMPTY_VALUE}</div>
      {stock.figures.industry !== null && (
        <SecondLine>
          <ShortenedText text={stock.figures.industry} className="max-w-[170px]" />
        </SecondLine>
      )}
    </>
  );
}

/** The screen's price, the market cap under it. */
function PriceCell({ stock }: { stock: ListedStock }) {
  return (
    <>
      <div>{formatMoney(stock.figures.price)}</div>
      <SecondLine>{metricText(stock, 'marketCapMillions')}</SecondLine>
    </>
  );
}

/** The upside to Finviz's target — not the user's P&L, so in the text's color —, the target under it. */
function TargetCell({ stock }: { stock: ListedStock }) {
  if (stock.figures.analystTargetPrice === null) {
    return <Hint text="Finviz shows no analysts’ target for this stock">{EMPTY_VALUE}</Hint>;
  }
  return (
    <>
      <div>{formatSignedPercentOneDecimal(stock.upsideToTheAnalystsTargetPercent)}</div>
      <SecondLine>{formatMoney(stock.figures.analystTargetPrice)}</SecondLine>
    </>
  );
}

/** "—" with why, while IB hasn't found the stock's contract: no closes yet. */
function MomentumCell({ stock }: { stock: ListedStock }) {
  if (stock.momentum === null) {
    return (
      <Hint text="No daily closes yet: they are read from IB once it finds the stock's contract, with the next sync">
        <span className="text-faint">{EMPTY_VALUE}</span>
      </Hint>
    );
  }
  return <MomentumMark momentum={stock.momentum} showScore />;
}

const SYMBOL_COLUMN: ListColumn = {
  key: 'symbol',
  titleLines: ['Symbol'],
  alignment: 'left',
  metric: null,
  renderValue: (stock, investors) => <SymbolCell stock={stock} investors={investors} />,
};

const SECTOR_COLUMN: ListColumn = {
  key: 'sector',
  titleLines: ['Sector'],
  alignment: 'left',
  metric: null,
  renderValue: (stock) => <SectorCell stock={stock} />,
};

const PRICE_COLUMN: ListColumn = {
  key: 'price',
  titleLines: ['Price', 'Market cap'],
  alignment: 'right',
  metric: null,
  renderValue: (stock) => <PriceCell stock={stock} />,
};

const TARGET_COLUMN: ListColumn = {
  key: 'target',
  titleLines: ['Analysts’', 'target'],
  alignment: 'right',
  metric: null,
  renderValue: (stock) => <TargetCell stock={stock} />,
};

const MOMENTUM_COLUMN: ListColumn = {
  key: 'momentum',
  titleLines: ['Momentum'],
  alignment: 'left',
  metric: null,
  renderValue: (stock) => <MomentumCell stock={stock} />,
};

/** A column of one metric, its title the metric's own. */
function metricColumn(metric: MetricName): ListColumn {
  return {
    key: metric,
    titleLines: [METRIC_WORDS[metric].columnTitle],
    alignment: 'right',
    metric,
    renderValue: (stock) => metricText(stock, metric),
  };
}

/** The slow growth list's P/E, and the forward P/E under it: the rule compares the two. */
const PE_AND_FORWARD_PE_COLUMN: ListColumn = {
  key: 'peAndForwardPe',
  titleLines: ['P/E', 'Fwd P/E'],
  alignment: 'right',
  metric: null,
  renderValue: (stock) => (
    <>
      <div>{metricText(stock, 'pe')}</div>
      <SecondLine>{metricText(stock, 'forwardPe')}</SecondLine>
    </>
  ),
};

/** Each list's columns, in their order: the metrics its screen and its rule are about, as the drawing has them. */
export const COLUMNS_OF_EACH_LIST: Record<RecommendationListName, ListColumn[]> = {
  FAST_GROWTH: [
    SYMBOL_COLUMN,
    SECTOR_COLUMN,
    PRICE_COLUMN,
    metricColumn('salesGrowthPast5YearsPercent'),
    metricColumn('salesGrowthQuarterOverQuarterPercent'),
    metricColumn('grossMarginPercent'),
    metricColumn('pe'),
    TARGET_COLUMN,
    MOMENTUM_COLUMN,
  ],
  SLOW_GROWTH: [
    SYMBOL_COLUMN,
    SECTOR_COLUMN,
    PRICE_COLUMN,
    metricColumn('peg'),
    metricColumn('salesGrowthPast5YearsPercent'),
    PE_AND_FORWARD_PE_COLUMN,
    metricColumn('operatingMarginPercent'),
    TARGET_COLUMN,
    MOMENTUM_COLUMN,
  ],
  VALUE: [
    SYMBOL_COLUMN,
    SECTOR_COLUMN,
    PRICE_COLUMN,
    metricColumn('salesGrowthPast5YearsPercent'),
    metricColumn('priceToBook'),
    metricColumn('forwardPe'),
    metricColumn('priceToFreeCashFlow'),
    metricColumn('netProfitMarginPercent'),
    TARGET_COLUMN,
    MOMENTUM_COLUMN,
  ],
};
