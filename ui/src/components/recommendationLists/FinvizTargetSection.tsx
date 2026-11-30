import { formatMoney, formatSignedPercentOneDecimal, profitLossColorClass } from '../../lib/format';
import type { ListedStock } from '../../types/recommendationLists';
import { SubHeading } from '../AnalysisPanel';

/**
 * The top of a listed stock's "Analysts & news": the analysts' average target from the screen — Finviz's, in place of
 * the Dow Jones headlines a holding's comes from (the user's choice of 29.11.2026) —, with its upside against the price,
 * and the analysts' average rating. There before any paid analysis.
 */
export function FinvizTargetSection({ stock }: { stock: ListedStock }) {
  const { analystTargetPrice, analystRecommendation } = stock.figures;
  const upside = stock.upsideToTheAnalystsTargetPercent;
  return (
    <section className="mb-5">
      <SubHeading>Analysts’ target · Finviz</SubHeading>
      {analystTargetPrice === null ? (
        <p className="text-unknown">No target: Finviz shows none for this stock.</p>
      ) : (
        <p>
          Average {formatMoney(analystTargetPrice)}{' '}
          <span className={profitLossColorClass(upside)}>{formatSignedPercentOneDecimal(upside)}</span>
          <span className="text-muted"> against the screen’s price, {formatMoney(stock.figures.price)}</span>
        </p>
      )}
      {analystRecommendation !== null && (
        <p className="mt-1 text-muted">
          Average rating {analystRecommendation.toFixed(1)}, from 1 (strong buy) to 5 (strong sell)
        </p>
      )}
    </section>
  );
}
