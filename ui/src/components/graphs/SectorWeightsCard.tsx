import { useState } from 'react';
import { formatMoney, formatPercent } from '../../lib/format';
import { SkeletonBar } from '../firstLoad/SkeletonBar';
import { Hint } from '../Hint';
import { DonutChart, DonutChartSkeleton, type DonutSlice } from './DonutChart';
import { PORTFOLIO_STOCKS_NAME, type InvestmentsAndCash } from './investmentsAndCash';
import { heaviestWeightsOf, type NoSectorWeight, type SectorWeight, type Weight } from './portfolioWeights';
import { WeightsCard, accountShareText, countText, hintOf } from './WeightsCard';

/** How a slice of the ring and its swatch in the legend are painted. */
interface SlicePaint {
  fillClass: string;
  swatchClass: string;
}

/** The colored sectors, heaviest first, in the ring's order (index.css explains the order). */
const SECTOR_PAINTS: SlicePaint[] = [
  { fillClass: 'fill-chart-1', swatchClass: 'bg-chart-1' },
  { fillClass: 'fill-chart-2', swatchClass: 'bg-chart-2' },
  { fillClass: 'fill-chart-3', swatchClass: 'bg-chart-3' },
  { fillClass: 'fill-chart-4', swatchClass: 'bg-chart-4' },
];

/** The lighter sectors, added together once every color is taken. */
const OTHER_SECTORS_PAINT: SlicePaint = { fillClass: 'fill-chart-rest', swatchClass: 'bg-chart-rest' };

/** Only an outline, like a holding with no signal: a sector IB doesn't give is unknown, not a sector of its own. */
const NO_SECTOR_PAINT: SlicePaint = {
  fillClass: 'fill-surface stroke-signal-none stroke-[1.5]',
  swatchClass: 'ring-[1.5px] ring-inset ring-signal-none',
};

/** The size of the figure in the ring's hole: the number of sectors, or the percent of the slice pointed at. */
const RING_CENTER_FIGURE_CLASS = 'text-[20px] font-semibold leading-6';

/** One slice of the ring, with its row in the legend. */
interface SectorSlice {
  key: string;
  name: string;
  weight: Weight;
  /** What the row's hint says. */
  hint: string;
  paint: SlicePaint;
}

function coloredSectorSlicesOf(sectorWeights: SectorWeight[], wholeName: string): SectorSlice[] {
  return sectorWeights.map((sectorWeight, index) => ({
    key: `sector:${sectorWeight.sector}`,
    name: sectorWeight.sector,
    weight: sectorWeight,
    hint: hintOf([countText(sectorWeight.holdingCount, 'holding'), accountShareText(sectorWeight, wholeName)]),
    paint: SECTOR_PAINTS[index],
  }));
}

/** Its hint names the sectors and counts their holdings: "Financials: 1 holding · 9.1% of the whole account". */
function otherSectorsSliceOf(otherSectorWeights: SectorWeight[], total: Weight, wholeName: string): SectorSlice {
  const sectorNames = otherSectorWeights.map((sectorWeight) => sectorWeight.sector).join(', ');
  const holdingCountOfAllOtherSectors = otherSectorWeights.reduce(
    (runningCount, sectorWeight) => runningCount + sectorWeight.holdingCount,
    0,
  );
  return {
    key: 'other-sectors',
    name: `Other (${countText(otherSectorWeights.length, 'sector')})`,
    weight: total,
    hint: hintOf([
      `${sectorNames}: ${countText(holdingCountOfAllOtherSectors, 'holding')}`,
      accountShareText(total, wholeName),
    ]),
    paint: OTHER_SECTORS_PAINT,
  };
}

function noSectorSliceOf(noSectorWeight: NoSectorWeight, wholeName: string): SectorSlice {
  return {
    key: 'no-sector',
    name: 'No sector',
    weight: noSectorWeight,
    hint: hintOf([
      `${countText(noSectorWeight.holdingCount, 'holding')} IB gives no sector for`,
      accountShareText(noSectorWeight, wholeName),
    ]),
    paint: NO_SECTOR_PAINT,
  };
}

/**
 * The heaviest sectors in their colors, then the others together, then the holdings with no sector. `wholeName` names
 * the tab's whole account in the hints: "the whole account", "all of Shay's money".
 */
function sectorSlicesOf(
  sectorWeights: SectorWeight[],
  noSectorWeight: NoSectorWeight | null,
  wholeName: string,
): SectorSlice[] {
  const { heaviest, rest } = heaviestWeightsOf(sectorWeights, SECTOR_PAINTS.length);
  const slices = coloredSectorSlicesOf(heaviest, wholeName);
  if (rest !== null) slices.push(otherSectorsSliceOf(rest.weights, rest.total, wholeName));
  if (noSectorWeight !== null) slices.push(noSectorSliceOf(noSectorWeight, wholeName));
  return slices;
}

function donutSliceOf(sectorSlice: SectorSlice): DonutSlice {
  return { key: sectorSlice.key, amount: sectorSlice.weight.percentOfStocks, paintClass: sectorSlice.paint.fillClass };
}

/** The ring's hole: the slice pointed at — its percent over its name —, or else how many sectors there are. */
function RingCenter({ highlightedSlice, sectorCount }: { highlightedSlice: SectorSlice | null; sectorCount: number }) {
  if (highlightedSlice !== null) {
    return (
      <>
        <span className={RING_CENTER_FIGURE_CLASS}>{formatPercent(highlightedSlice.weight.percentOfStocks)}</span>
        <span className="line-clamp-2 text-caption text-muted">{highlightedSlice.name}</span>
      </>
    );
  }
  return (
    <>
      <span className={RING_CENTER_FIGURE_CLASS}>{sectorCount}</span>
      <span className="text-caption text-muted">{sectorCount === 1 ? 'sector' : 'sectors'}</span>
    </>
  );
}

/**
 * One row of the legend: swatch · name · percent · value. Pointing at it or reaching it with the keyboard highlights it
 * and its slice, and its hint says what it holds. Pointing at the slice highlights the row only (the user's choice): a
 * hint shows on the item pointed at.
 */
function LegendRow({
  slice,
  isHighlighted,
  onHighlight,
}: {
  slice: SectorSlice;
  isHighlighted: boolean;
  onHighlight: (key: string | null) => void;
}) {
  return (
    <Hint text={slice.hint} wrapInSpan={false}>
      <li
        tabIndex={0}
        onMouseEnter={() => onHighlight(slice.key)}
        onMouseLeave={() => onHighlight(null)}
        onFocus={() => onHighlight(slice.key)}
        onBlur={() => onHighlight(null)}
        className={`-mx-1.5 grid h-[30px] grid-cols-[10px_minmax(0,1fr)_48px_84px] items-center gap-x-2 rounded-sm px-1.5 text-[13px] ${
          isHighlighted ? 'bg-subtle' : ''
        }`}
      >
        <span className={`h-2.5 w-2.5 rounded-[2px] ${slice.paint.swatchClass}`} />
        <span className="min-w-0 truncate">{slice.name}</span>
        <span className="text-right font-semibold">{formatPercent(slice.weight.percentOfStocks)}</span>
        <span className="text-right text-muted">{formatMoney(slice.weight.marketValue)}</span>
      </li>
    </Hint>
  );
}

const CARD_TITLE = 'By sector';
/** The ring centered at the top, and 20px under it the legend, as wide as the half. */
const RING_AND_LEGEND_CLASS = 'flex flex-col items-center gap-5';

/**
 * The money in stocks by sector — the tab's: an investor's own on their tab —: a ring, and under it a legend naming every
 * slice with its percent and value. Pointing at a slice or at its row highlights both; the row's hint says what it holds.
 */
export function SectorWeightsCard({
  tab,
  sectorWeights,
  noSectorWeight,
}: {
  tab: InvestmentsAndCash;
  sectorWeights: SectorWeight[];
  noSectorWeight: NoSectorWeight | null;
}) {
  const [highlightedKey, setHighlightedKey] = useState<string | null>(null);
  const slices = sectorSlicesOf(sectorWeights, noSectorWeight, tab.wholeName);
  const highlightedSlice = slices.find((slice) => slice.key === highlightedKey) ?? null;

  return (
    <WeightsCard title={CARD_TITLE} caption={`Share of ${tab.stocksName}`}>
      <div className={RING_AND_LEGEND_CLASS}>
        <DonutChart slices={slices.map(donutSliceOf)} highlightedKey={highlightedKey} onHighlight={setHighlightedKey}>
          <RingCenter highlightedSlice={highlightedSlice} sectorCount={sectorWeights.length} />
        </DonutChart>
        <ul className="w-full">
          {slices.map((slice) => (
            <LegendRow
              key={slice.key}
              slice={slice}
              isHighlighted={slice.key === highlightedKey}
              onHighlight={setHighlightedKey}
            />
          ))}
        </ul>
      </div>
    </WeightsCard>
  );
}

/** How wide each of the legend's three grey lines is. */
const SKELETON_LEGEND_WIDTHS = ['60%', '72%', '52%'];

/**
 * The same half during the first load (Portfolio's words): its title, the ring in grey and under it three grey legend
 * lines.
 */
export function SectorWeightsCardSkeleton() {
  return (
    <WeightsCard title={CARD_TITLE} caption={`Share of ${PORTFOLIO_STOCKS_NAME}`}>
      <div className={RING_AND_LEGEND_CLASS}>
        <DonutChartSkeleton />
        <div className="flex w-full flex-col gap-[18px] pt-1">
          {SKELETON_LEGEND_WIDTHS.map((width) => (
            <SkeletonBar key={width} width={width} height={12} />
          ))}
        </div>
      </div>
    </WeightsCard>
  );
}
